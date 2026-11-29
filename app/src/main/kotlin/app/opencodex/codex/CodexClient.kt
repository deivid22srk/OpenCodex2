package app.opencodex.codex

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.BufferedWriter
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/** Eventos de alto nível que a UI consome. */
sealed class AgentEvent {
    data class ItemUpserted(val item: ChatItem) : AgentEvent()
    data class Delta(val itemId: String, val text: String, val target: DeltaTarget) : AgentEvent()
    data class ApprovalRequested(val approval: ApprovalRequest) : AgentEvent()
    data class TurnCompleted(val status: String, val error: String?, val durationMs: Long?) : AgentEvent()
    data class LoginCompleted(val success: Boolean, val error: String?) : AgentEvent()
    data class Error(val message: String) : AgentEvent()
    data class TokenUsage(val inputTokens: Long?, val outputTokens: Long?) : AgentEvent()
    object TurnStarted : AgentEvent()
}

enum class DeltaTarget { AGENT_MESSAGE, REASONING, COMMAND_OUTPUT }

/** Itens do chat, derivados do protocolo (ThreadItem) com tolerância a campos novos. */
sealed class ChatItem {
    abstract val id: String

    data class AgentMessage(override val id: String, val text: String) : ChatItem()
    data class Reasoning(override val id: String, val summary: String) : ChatItem()
    data class Plan(override val id: String, val text: String) : ChatItem()
    data class CommandExecution(
        override val id: String,
        val command: String,
        val cwd: String?,
        val status: String,
        val exitCode: Int?,
        val durationMs: Long?,
        val output: String,
    ) : ChatItem()
    data class FileChange(
        override val id: String,
        val status: String,
        val changes: List<FileUpdate>,
    ) : ChatItem()
    data class McpToolCall(override val id: String, val server: String, val tool: String, val status: String) : ChatItem()
    data class WebSearch(override val id: String, val query: String) : ChatItem()
    data class Generic(override val id: String, val type: String) : ChatItem()
}

data class FileUpdate(val path: String, val kind: String, val diff: String)

data class ApprovalRequest(
    val serverRequestId: Long,
    val kind: String,        // command | fileChange
    val itemId: String,
    val command: String?,
    val cwd: String?,
    val reason: String?,
    val changes: List<FileUpdate>,
)

data class ModelInfo(
    val id: String,
    val displayName: String,
    val description: String,
    val isDefault: Boolean,
    val efforts: List<String>,
    val defaultEffort: String,
)

/**
 * Cliente do `codex app-server` (JSON-RPC sobre stdio, NDJSON, sem campo "jsonrpc").
 * Protocolo validado contra codex 0.172.0 (docs/ARCHITECTURE.md).
 */
class CodexClient(
    private val runtime: app.opencodex.runtime.RuntimeManager,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }

    private var writer: BufferedWriter? = null
    private var readerJob: Job? = null
    private var proc: Process? = null
    private val nextId = AtomicLong(1)
    private val pending = ConcurrentHashMap<Long, CompletableDeferred<JsonObject>>()
    private val sendMutex = Mutex()

    private val _events = MutableSharedFlow<AgentEvent>(extraBufferCapacity = 256, onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST)
    val events: SharedFlow<AgentEvent> = _events.asSharedFlow()

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    @Volatile
    var threadId: String? = null
        private set

    @Volatile
    var activeTurnId: String? = null
        private set

    @Volatile
    var cwdGuest: String = "/root"
        private set

    @Volatile
    var currentModel: String? = null
        private set

    // ---- ciclo de vida ------------------------------------------------------

    suspend fun connect(projectName: String, approvalPolicy: String, model: String?, effort: String?) {
        val p = runtime.ensureAlive()
        // se o processo mudou (crash + restart), religa os streams
        if (writer == null || proc !== p) {
            try { writer?.close() } catch (_: Exception) {}
            readerJob?.cancel()
            proc = p
            writer = p.outputStream.bufferedWriter(Charsets.UTF_8)
            readerJob = scope.launch { readLoop(p) }
        }
        // initialize + initialized (handshake oficial)
        request("initialize", buildJsonObject {
            put("clientInfo", buildJsonObject {
                put("name", "opencodex")
                put("title", "OpenCodex")
                put("version", "0.1.0")
            })
        })
        notify("initialized", buildJsonObject { })
        val cwd = "/root/workspace/$projectName"
        val result = request("thread/start", buildJsonObject {
            put("cwd", cwd)
            put("approvalPolicy", approvalPolicy)
            put("sandbox", "danger-full-access")
            if (!model.isNullOrBlank()) put("model", model)
            if (!effort.isNullOrBlank()) put("config", buildJsonObject {
                put("model_reasoning_effort", effort)
            })
        })
        threadId = result.str("thread", "id")
        currentModel = result.str("model") ?: model
        cwdGuest = cwd
        _connected.value = true
    }

    suspend fun disconnect() {
        try { writer?.close() } catch (_: Exception) {}
        writer = null
        readerJob?.cancel()
        readerJob = null
        proc = null
        _connected.value = false
        threadId = null
        activeTurnId = null
    }

    // ---- operações ----------------------------------------------------------

    suspend fun startTurn(text: String, imagePath: String? = null): Boolean {
        val tid = threadId ?: return false
        val params = buildJsonObject {
            put("threadId", tid)
            put("input", buildJsonArray {
                if (!text.isBlank()) add(buildJsonObject {
                    put("type", "text")
                    put("text", text)
                })
                if (imagePath != null) add(buildJsonObject {
                    put("type", "localImage")
                    put("path", imagePath)
                })
            })
            if (!currentModel.isNullOrBlank()) put("model", currentModel)
        }
        val result = request("turn/start", params)
        activeTurnId = result.str("turn", "id")
        return true
    }

    suspend fun interrupt() {
        val tid = threadId ?: return
        val params = buildJsonObject {
            put("threadId", tid)
            activeTurnId?.let { put("turnId", it) }
        }
        runCatching { request("turn/interrupt", params) }
    }

    suspend fun respondApproval(serverRequestId: Long, decision: String) {
        send(buildJsonObject {
            put("id", JsonPrimitive(serverRequestId))
            put("result", buildJsonObject { put("decision", decision) })
        })
    }

    suspend fun listModels(): List<ModelInfo> {
        val result = request("model/list", buildJsonObject { })
        val arr = result["data"] as? JsonArray ?: return emptyList()
        return arr.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            ModelInfo(
                id = o.str("id") ?: return@mapNotNull null,
                displayName = o.str("displayName") ?: o.str("id") ?: "",
                description = o.str("description") ?: "",
                isDefault = (o["isDefault"] as? JsonPrimitive)?.content?.toBoolean() ?: false,
                efforts = ((o["supportedReasoningEfforts"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.str("reasoningEffort") }) ?: emptyList(),
                defaultEffort = o.str("defaultReasoningEffort") ?: "",
            )
        }.filter { !it.id.isBlank() }
    }

    suspend fun authStatus(): JsonObject = request("getAuthStatus", buildJsonObject { })

    suspend fun startChatGptLogin(): String? {
        val result = request("account/login/start", buildJsonObject { put("type", "chatgpt") })
        return result.str("authUrl")
    }

    suspend fun cancelLogin() {
        runCatching { request("account/login/cancel", buildJsonObject { }) }
    }

    suspend fun logout() {
        runCatching { request("account/logout", buildJsonObject { }) }
        threadId = null
    }

    // ---- transporte ---------------------------------------------------------

    private suspend fun request(method: String, params: JsonObject): JsonObject {
        val id = nextId.getAndIncrement()
        val deferred = CompletableDeferred<JsonObject>()
        pending[id] = deferred
        send(buildJsonObject {
            put("id", JsonPrimitive(id))
            put("method", method)
            put("params", params)
        })
        return try {
            withTimeout(60_000) { deferred.await() }
        } finally {
            pending.remove(id)
        }
    }

    private fun notify(method: String, params: JsonObject) {
        send(buildJsonObject {
            put("method", method)
            put("params", params)
        })
    }

    private fun send(obj: JsonObject) {
        val line = obj.toString()
        val w = writer ?: return
        scope.launch { sendMutex.withLock {
            try {
                w.write(line)
                w.newLine()
                w.flush()
            } catch (e: Exception) {
                _connected.value = false
            }
        } }
    }

    private suspend fun readLoop(p: Process) = kotlinx.coroutines.withContext(Dispatchers.IO) {
        try {
            p.inputStream.bufferedReader(Charsets.UTF_8).forEachLine { line ->
                if (line.isBlank()) return@forEachLine
                handleLine(line)
            }
        } catch (_: Exception) {
        } finally {
            _connected.value = false
        }
    }

    private fun handleLine(line: String) {
        val obj = runCatching { json.parseToJsonElement(line).jsonObject }.getOrNull() ?: return
        val idField = obj["id"]
        val method = (obj["method"] as? JsonPrimitive)?.content
        when {
            method != null && idField != null -> handleServerRequest(idField, method, obj["params"])
            method != null -> handleNotification(method, obj["params"])
            idField != null -> resolvePending(idField, obj)
        }
    }

    private fun resolvePending(idField: JsonElement, obj: JsonObject) {
        val id = (idField as? JsonPrimitive)?.content?.toLongOrNull() ?: return
        val err = obj["error"] as? JsonObject
        val payload: JsonObject = if (err != null) {
            buildJsonObject { put("__error__", true); put("message", err.str("message") ?: "erro") }
        } else {
            obj["result"] as? JsonObject ?: buildJsonObject { }
        }
        pending[id]?.complete(payload)
    }

    private fun handleServerRequest(idField: JsonElement, method: String, params: JsonElement?) {
        val serverId = (idField as? JsonPrimitive)?.content?.toLongOrNull() ?: return
        val p = params as? JsonObject
        when (method) {
            "item/commandExecution/requestApproval" -> {
                val req = ApprovalRequest(
                    serverRequestId = serverId,
                    kind = "command",
                    itemId = p.str("itemId") ?: "",
                    command = p.str("command"),
                    cwd = p.str("cwd"),
                    reason = p.str("reason"),
                    changes = emptyList(),
                )
                _events.tryEmit(AgentEvent.ApprovalRequested(req))
            }
            "item/fileChange/requestApproval" -> {
                val changes = parseChanges(p?.get("fileChanges"))
                val req = ApprovalRequest(
                    serverRequestId = serverId,
                    kind = "fileChange",
                    itemId = p.str("itemId") ?: "",
                    command = null,
                    cwd = null,
                    reason = p.str("reason"),
                    changes = changes,
                )
                _events.tryEmit(AgentEvent.ApprovalRequested(req))
            }
            else -> {
                // Request desconhecido do servidor: responde vazio para não travar o turno.
                send(buildJsonObject {
                    put("id", JsonPrimitive(serverId))
                    put("result", buildJsonObject { })
                })
            }
        }
    }

    private fun handleNotification(method: String, params: JsonElement?) {
        val p = params as? JsonObject
        when (method) {
            "item/agentMessage/delta" -> _events.tryEmit(AgentEvent.Delta(p.str("itemId") ?: "", p.str("delta") ?: "", DeltaTarget.AGENT_MESSAGE))
            "item/reasoning/summaryTextDelta", "item/reasoning/textDelta" -> _events.tryEmit(AgentEvent.Delta(p.str("itemId") ?: "", p.str("delta") ?: "", DeltaTarget.REASONING))
            "item/commandExecution/outputDelta" -> _events.tryEmit(AgentEvent.Delta(p.str("itemId") ?: "", p.str("delta") ?: "", DeltaTarget.COMMAND_OUTPUT))
            "item/started" -> p.obj("item")?.let { item -> parseItem(item)?.let { _events.tryEmit(AgentEvent.ItemUpserted(it)) } }
            "item/completed" -> p.obj("item")?.let { item -> parseItem(item)?.let { _events.tryEmit(AgentEvent.ItemUpserted(it)) } }
            "item/fileChange/patchUpdated" -> {
                val changes = parseChanges(p?.get("changes"))
                val itemId = p.str("itemId") ?: ""
                _events.tryEmit(AgentEvent.ItemUpserted(ChatItem.FileChange(itemId, "inProgress", changes)))
            }
            "turn/started" -> _events.tryEmit(AgentEvent.TurnStarted)
            "turn/completed" -> {
                val turn = p.obj("turn")
                val status = turn?.str("status") ?: "completed"
                val err = turn?.obj("error")?.str("message")
                val dur = (turn?.get("durationMs") as? JsonPrimitive)?.content?.toLongOrNull()
                activeTurnId = null
                _events.tryEmit(AgentEvent.TurnCompleted(status, err, dur))
            }
            "account/login/completed" -> {
                val success = (p?.get("success") as? JsonPrimitive)?.content?.toBoolean() ?: false
                _events.tryEmit(AgentEvent.LoginCompleted(success, p.str("error")))
            }
            "error" -> _events.tryEmit(AgentEvent.Error(p.str("message") ?: "erro desconhecido"))
            "configWarning", "thread/started", "thread/status/changed", "turn/diff/updated", "account/updated" -> { /* informativas */ }
            else -> { /* protocolo evolui: ignorar desconhecidas */ }
        }
    }

    // ---- parser de ThreadItem (object Parser: testável em JVM puro) ----------

    private fun parseChanges(el: JsonElement?): List<FileUpdate> = Parser.parseChanges(el)

    fun parseItem(item: JsonObject): ChatItem? = Parser.parseItem(item)

    object Parser {
        fun parseChanges(el: JsonElement?): List<FileUpdate> = when (el) {
            // v2: {"fileChanges": {"path": {...}}} (map) ou {"changes": [{path,kind,diff}]} (array)
            is JsonArray -> el.mapNotNull { it as? JsonObject }.map { o ->
                FileUpdate(
                    path = o.str("path") ?: "",
                    kind = o.str("kind") ?: "modify",
                    diff = o.str("diff") ?: o.str("unifiedDiff") ?: "",
                )
            }
            is JsonObject -> el.map { (path, v) ->
                val vo = v as? JsonObject
                FileUpdate(
                    path = vo?.str("path") ?: path,
                    kind = vo?.str("kind") ?: "modify",
                    diff = vo?.str("diff") ?: vo?.str("unifiedDiff") ?: "",
                )
            }
            else -> emptyList()
        }

        fun parseItem(item: JsonObject): ChatItem? {
            val id = item.str("id") ?: return null
            return when (item.str("type")) {
                "agentMessage" -> ChatItem.AgentMessage(id, item.str("text") ?: "")
                "reasoning" -> {
                    val summary = (item["summary"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content }?.joinToString("\n") ?: ""
                    val content = (item["content"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content }?.joinToString("\n") ?: ""
                    ChatItem.Reasoning(id, if (summary.isNotBlank()) summary else content)
                }
                "plan" -> ChatItem.Plan(id, item.str("text") ?: "")
                "commandExecution" -> ChatItem.CommandExecution(
                    id,
                    command = item.str("command") ?: "",
                    cwd = item.str("cwd"),
                    status = item.str("status") ?: "inProgress",
                    exitCode = (item["exitCode"] as? JsonPrimitive)?.content?.toIntOrNull(),
                    durationMs = (item["durationMs"] as? JsonPrimitive)?.content?.toLongOrNull(),
                    output = item.str("aggregatedOutput") ?: "",
                )
                "fileChange" -> ChatItem.FileChange(
                    id,
                    status = item.str("status") ?: "inProgress",
                    changes = parseChanges(item["changes"]),
                )
                "mcpToolCall" -> ChatItem.McpToolCall(id, item.str("server") ?: "", item.str("tool") ?: "", item.str("status") ?: "")
                "webSearch" -> ChatItem.WebSearch(id, item.str("query") ?: "")
                "userMessage", "hookPrompt" -> null // ecoado pelo servidor; a UI já mostra localmente
                else -> ChatItem.Generic(id, item.str("type") ?: "item")
            }
        }
    }

    companion object {
        // helpers de acesso tolerante a JsonObject
        fun JsonObject?.str(vararg path: String): String? {
            var cur: JsonElement? = this
            for (key in path) {
                cur = (cur as? JsonObject)?.get(key) ?: return null
            }
            return (cur as? JsonPrimitive)?.content
        }

        fun JsonObject?.obj(key: String): JsonObject? = this?.get(key) as? JsonObject
    }
}
