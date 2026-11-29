package app.opencodex.codex

import app.opencodex.data.Prefs
import app.opencodex.data.SecretsStore
import app.opencodex.runtime.Paths
import app.opencodex.runtime.RuntimeManager
import java.io.File

/**
 * Autenticação REAL com o Codex, sem simulação:
 *
 *  - Chave de API: escrita no `auth.json` do CODEX_HOME pelo próprio CLI oficial
 *    (`codex login --with-api-key`, lendo a chave pela stdin) — formato garantido
 *    pela versão instalada.
 *  - Conta ChatGPT: fluxo OAuth oficial via app-server
 *    (`account/login/start {type:"chatgpt"}` → authUrl → callback local em
 *    127.0.0.1:1455 → notificação account/login/completed).
 */
class AuthManager(
    private val runtime: RuntimeManager,
    private val secrets: SecretsStore,
    private val prefs: Prefs,
    private val filesDir: java.io.File,
) {

    sealed class ApiKeyResult {
        object Ok : ApiKeyResult()
        data class Failed(val message: String) : ApiKeyResult()
    }

    /** Salva a chave cifrada e registra no ambiente via CLI oficial do Codex. */
    suspend fun loginWithApiKey(apiKey: String): ApiKeyResult {
        if (!apiKey.startsWith("sk-")) return ApiKeyResult.Failed("Chave inválida (esperado sk-…)")
        secrets.openAiApiKey = apiKey
        val res = runtime.execCommand(
            guestCmd = listOf("/usr/local/bin/codex", "login", "--with-api-key"),
            stdin = apiKey + "\n",
            timeoutMs = 30_000,
        )
        val authJson = Paths.authJson(filesDir)
        return if (res.exitCode == 0 && authJson.exists()) {
            ApiKeyResult.Ok
        } else {
            ApiKeyResult.Failed(res.stderr.take(180).ifBlank { "exit=${res.exitCode}" })
        }
    }

    fun hasApiKey(): Boolean = secrets.openAiApiKey.isNotBlank()

    fun storedApiKey(): String = secrets.openAiApiKey

    fun logout() {
        secrets.clearAll()
    }
}
