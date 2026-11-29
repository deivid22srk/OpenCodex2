package app.opencodex.ui

import android.content.Context
import app.opencodex.AppContainer
import app.opencodex.codex.AgentEvent
import app.opencodex.codex.ApprovalRequest
import app.opencodex.codex.ChatItem
import app.opencodex.codex.CodexClient
import app.opencodex.codex.CodexClient.Companion.obj
import app.opencodex.codex.CodexClient.Companion.str
import app.opencodex.codex.DeltaTarget
import app.opencodex.codex.FileUpdate
import app.opencodex.data.Project
import app.opencodex.data.Prefs
import app.opencodex.data.ProjectStore
import app.opencodex.runtime.AgentService
import app.opencodex.runtime.Paths
import app.opencodex.runtime.RuntimeManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

/** Telas do app (navegação manual, sem dependência de Navigation). */
sealed class Screen {
    data object Setup : Screen()
    data object Login : Screen()
    data object Home : Screen()
    data class Agent(val projectId: String) : Screen()
    data class Review(val projectId: String) : Screen()
    data class Files(val projectId: String, val subPath: String = "") : Screen()
    data object Settings : Screen()
    data object Logs : Screen()
}

/**
 * Estado central do app. Um único holder (sem Hilt) alimentado por Fluxos.
 */
class AppViewModel(val container: AppContainer) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val prefs: Prefs = container.prefs
    private val projects: ProjectStore = container.projects
    private val codex = container.codex
    private val runtime: RuntimeManager = container.runtime

    // ---- navegação ----------------------------------------------------------
    private val _screen = MutableStateFlow<Screen>(Screen.Home)
    val screen: StateFlow<Screen> = _screen.asStateFlow()

    fun navigate(s: Screen) { _screen.value = s }
    fun back() {
        _screen.value = when (val s = _screen.value) {
            is Screen.Agent, is Screen.Review, is Screen.Files, is Screen.Settings, is Screen.Logs -> Screen.Home
            else -> Screen.Home
        }
        if (_screen.value == Screen.Home) decideHome()
    }

    fun startFlow() {
        scope.launch {
            val installer = container.installer
            if (!prefs.setupDone || !installer.isRootfsInstalled() || !installer.isCodexInstalled()) {
                _screen.value = Screen.Setup
                installer.installAll()
            } else {
                decideHome()
            }
        }
    }

    private fun decideHome() {
        _screen.value = if (isAuthenticated()) Screen.Home else Screen.Login
    }

    // ---- autenticação --------------------------------------------------------
    private val _authenticated = MutableStateFlow(false)
    val authenticated: StateFlow<Boolean> = _authenticated.asStateFlow()

    fun isAuthenticated(): Boolean = _authenticated.value

    fun checkAuth() {
        scope.launch {
            try {
                val status = codex.authStatus()
                val authMethod = status.str("authMethod")
                _authenticated.value = !authMethod.isNullOrBlank()
            } catch (e: Exception) {
                _authenticated.value = false
            }
        }
    }

    // ---- setup ----------------------------------------------------------------
    val setupState = container.installer.state

    fun retrySetup(reinstallRootfs: Boolean = false, reinstallCodex: Boolean = false) {
        scope.launch { container.installer.installAll(reinstallRootfs, reinstallCodex) }
    }

    fun reapplyConfigs() {
        scope.launch { container.installer.reapplyConfigs() }
    }

    fun cancelSetup() = container.installer.cancel()

    fun afterSetup() {
        checkAuth()
        scope.launch {
            delay(200)
            _screen.value = if (_authenticated.value) Screen.Home else Screen.Login
        }
    }

    // ---- projetos -------------------------------------------------------------
    val projectsList = MutableStateFlow(projects.all)

    fun refreshProjects() { projectsList.value = projects.all }

    fun newProject(name: String): Project? {
        val clean = name.trim().replace(Regex("[^a-zA-Z0-9._-]"), "-").take(48)
        if (clean.isBlank() || projects.byName(clean) != null) return null
        val p = projects.create(clean, Paths.workspaceDir(container.filesDir))
        refreshProjects()
        return p
    }

    suspend fun cloneRepo(url: String, name: String, token: String?): Boolean = withContext(Dispatchers.IO) {
        val clean = name.trim().replace(Regex("[^a-zA-Z0-9._-]"), "-").take(48).ifBlank { "repo" }
        val p = newProject(clean) ?: return@withContext false
        val authUrl = if (!token.isNullOrBlank()) url.replace("https://", "https://x-access-token:$token@") else url
        val res = runtime.execCommand(
            cwdGuest = "/root/workspace",
            guestCmd = listOf("git", "clone", authUrl, clean),
            timeoutMs = 300_000,
        )
        return@withContext res.exitCode == 0
    }

    // ---- chat do agente ---------------------------------------------------------
    private val _items = MutableStateFlow<List<ChatItem>>(emptyList())
    val items: StateFlow<List<ChatItem>> = _items.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _currentProject = MutableStateFlow<Project?>(null)
    val currentProject: StateFlow<Project?> = _currentProject.asStateFlow()

    private val _approval = MutableStateFlow<ApprovalRequest?>(null)
    val approval: StateFlow<ApprovalRequest?> = _approval.asStateFlow()

    private val _statusText = MutableStateFlow("")
    val statusText: StateFlow<String> = _statusText.asStateFlow()

    private val pendingDeltas = HashMap<String, StringBuilder>()
    private val deltaTargets = HashMap<String, DeltaTarget>()
    private val deltaMutex = Mutex()
    private var deltaFlushJob: Job? = null
    private var eventsJob: Job? = null

    fun openProject(project: Project) {
        projects.touch(project.id)
        prefs.lastProjectId = project.id
        _currentProject.value = project
        _items.value = emptyList()
        _approval.value = null
        startEventsCollector()
        scope.launch {
            runCatching {
                codex.connect(
                    projectName = project.name,
                    approvalPolicy = prefs.approvalPolicy,
                    model = prefs.model.takeIf { it.isNotBlank() },
                    effort = prefs.reasoningEffort.takeIf { it.isNotBlank() },
                )
                checkAuth()
            }.onFailure { e ->
                _statusText.value = "Falha ao iniciar o Codex: ${e.message}"
            }
        }
        _screen.value = Screen.Agent(project.id)
    }

    private fun startEventsCollector() {
        eventsJob?.cancel()
        eventsJob = scope.launch {
            codex.events.collect { ev -> onEvent(ev) }
        }
    }

    private suspend fun onEvent(ev: AgentEvent) {
        when (ev) {
            is AgentEvent.ItemUpserted -> applyItem(ev.item)
            is AgentEvent.Delta -> bufferDelta(ev)
            is AgentEvent.ApprovalRequested -> {
                _approval.value = ev.approval
                AgentService.start(context())
            }
            is AgentEvent.TurnCompleted -> {
                _busy.value = false
                _statusText.value = if (ev.status == "failed") "Erro: ${ev.error ?: "turno falhou"}" else ""
                // Volta para keep-alive (sem wake lock); o FGS só encerra quando
                // o app-server cair por ociosidade (RuntimeManager.stopAppServer).
                AgentService.keepAlive(context())
                runtime.scheduleIdleShutdown()
                _approval.value = null
            }
            is AgentEvent.Error -> _statusText.value = ev.message
            is AgentEvent.LoginCompleted -> checkAuth()
            is AgentEvent.TokenUsage -> { /* v1: não exibido */ }
            AgentEvent.TurnStarted -> {
                _statusText.value = "Respondendo…"
            }
        }
    }

    private suspend fun applyItem(item: ChatItem) {
        if (item is ChatItem.AgentMessage || item is ChatItem.Reasoning || item is ChatItem.CommandExecution) {
            // limpa buffers pendentes para este item (item completo chega)
            pendingDeltas.remove(item.id)
        }
        if (item is ChatItem.AgentMessage && item.text.isBlank()) return
        withContext(Dispatchers.Main.immediate) {
            val list = _items.value.toMutableList()
            val idx = list.indexOfFirst { it.id == item.id }
            if (idx >= 0) list[idx] = item else list.add(item)
            _items.value = list
        }
    }

    private suspend fun bufferDelta(ev: AgentEvent.Delta) {
        deltaMutex.withLock {
            val sb = pendingDeltas.getOrPut(ev.itemId) { StringBuilder() }
            sb.append(ev.text)
            deltaTargets[ev.itemId] = ev.target
        }
        if (deltaFlushJob?.isActive != true) {
            deltaFlushJob = scope.launch {
                delay(60) // coalesce: atualiza no máximo ~16 fps
                flushDeltas()
            }
        }
    }

    private suspend fun flushDeltas() {
        val snapshot: Map<String, Pair<DeltaTarget, String>> = deltaMutex.withLock {
            val m = pendingDeltas.mapValues { (deltaTargets[it.key] ?: DeltaTarget.AGENT_MESSAGE) to it.value.toString() }
            pendingDeltas.clear()
            m
        }
        if (snapshot.isEmpty()) return
        withContext(Dispatchers.Main.immediate) {
            val list = _items.value.toMutableList()
            snapshot.forEach { (id, pair) ->
                val (target, text) = pair
                val idx = list.indexOfFirst { it.id == id }
                if (idx < 0) {
                    when (target) {
                        DeltaTarget.AGENT_MESSAGE -> list.add(ChatItem.AgentMessage(id, text))
                        DeltaTarget.REASONING -> list.add(ChatItem.Reasoning(id, text))
                        DeltaTarget.COMMAND_OUTPUT -> list.add(ChatItem.CommandExecution(id, "…", null, "inProgress", null, null, text))
                    }
                } else {
                    list[idx] = when (val cur = list[idx]) {
                        is ChatItem.AgentMessage -> cur.copy(text = cur.text + text)
                        is ChatItem.Reasoning -> cur.copy(summary = cur.summary + text)
                        is ChatItem.CommandExecution -> cur.copy(output = cur.output + text)
                        else -> cur
                    }
                }
            }
            _items.value = list
        }
    }

    fun sendMessage(text: String, imagePath: String? = null) {
        if (text.isBlank() && imagePath == null) return
        val localId = "local-${System.currentTimeMillis()}"
        scope.launch {
            applyItem(ChatItem.AgentMessage(localId, text)) // eco local como userMessage visual
            _busy.value = true
            _statusText.value = "Respondendo…"
            runtime.cancelIdleShutdown()
            AgentService.start(context())
            runCatching {
                val ok = codex.startTurn(text, imagePath)
                if (!ok) _statusText.value = "Sessão não iniciada — reabra o projeto."
            }.onFailure { e ->
                _busy.value = false
                _statusText.value = "Falha: ${e.message}"
            }
        }
    }

    fun interruptTurn() {
        scope.launch {
            runCatching { codex.interrupt() }
        }
    }

    fun respondApproval(decision: String) {
        val req = _approval.value ?: return
        _approval.value = null
        scope.launch {
            runCatching { codex.respondApproval(req.serverRequestId, decision) }
        }
    }

    fun disconnectAgent() {
        scope.launch { codex.disconnect() }
        eventsJob?.cancel()
    }

    // ---- arquivos e revisão -----------------------------------------------------

    fun workspaceFile(project: Project, sub: String): File {
        val ws = Paths.workspaceDir(container.filesDir)
        return File(ws, project.name + (if (sub.isBlank()) "" else "/$sub"))
    }

    fun listDir(project: Project, sub: String): List<File> {
        val f = workspaceFile(project, sub)
        return f.listFiles()?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() })) ?: emptyList()
    }

    fun readFile(project: Project, sub: String, limit: Int = 200_000): String = try {
        val f = workspaceFile(project, sub)
        if (f.exists() && f.length() < limit.toLong() * 4) f.readText().take(limit) else "(arquivo muito grande para exibir)"
    } catch (e: Exception) {
        "(não foi possível ler: ${e.message})"
    }

    /** Diffs reais do projeto via git (dentro do rootfs). */
    suspend fun gitDiff(project: Project): Map<String, String> = withContext(Dispatchers.IO) {
        val res = runtime.execCommand(
            cwdGuest = Paths.projectGuestPath(project.name),
            guestCmd = listOf("git", "-c", "core.quotepath=false", "diff", "HEAD"),
            timeoutMs = 60_000,
        )
        if (res.exitCode != 0 && res.stdout.isBlank()) return@withContext mapOf()
        splitDiffByFile(res.stdout)
    }

    private fun splitDiffByFile(diff: String): Map<String, String> {
        if (diff.isBlank()) return emptyMap()
        val out = LinkedHashMap<String, StringBuilder>()
        var current: StringBuilder? = null
        diff.lines().forEach { line ->
            if (line.startsWith("diff --git ")) {
                val path = line.substringAfter(" b/").trim()
                current = StringBuilder().also { out[path] = it }
            }
            current?.appendLine(line)
        }
        return out.mapValues { it.value.toString() }
    }

    // ---- utilidades --------------------------------------------------------------
    private fun context(): Context = container.context()

    fun runtimeLog(): String = runtime.logSnapshot().joinToString("\n")

    fun collectLog(): kotlinx.coroutines.flow.SharedFlow<String> = runtime.log

    fun saveImageToWorkspace(project: Project, bytes: ByteArray, ext: String): String? {
        val dir = File(workspaceFile(project, ""), ".attachments").apply { mkdirs() }
        val f = File(dir, "img-${System.currentTimeMillis()}.$ext")
        return try {
            f.writeBytes(bytes)
            "/root/workspace/${project.name}/.attachments/${f.name}"
        } catch (e: Exception) {
            null
        }
    }
}
