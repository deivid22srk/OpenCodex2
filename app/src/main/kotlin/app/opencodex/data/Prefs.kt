package app.opencodex.data

import android.content.Context
import android.content.SharedPreferences

/**
 * Preferências simples (não sensíveis) em SharedPreferences.
 * Credenciais ficam em [SecretsStore].
 */
class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.getSharedPreferences("opencodex_prefs", Context.MODE_PRIVATE)

    var setupDone: Boolean
        get() = sp.getBoolean("setup_done", false)
        set(v) = sp.edit().putBoolean("setup_done", v).apply()

    var rootfsVersion: String
        get() = sp.getString("rootfs_version", null) ?: ""
        set(v) = sp.edit().putString("rootfs_version", v).apply()

    var codexVersion: String
        get() = sp.getString("codex_version", null) ?: ""
        set(v) = sp.edit().putString("codex_version", v).apply()

    /** Modelo escolhido; vazio = padrão do servidor Codex. */
    var model: String
        get() = sp.getString("model", null) ?: ""
        set(v) = sp.edit().putString("model", v).apply()

    /** esforço de raciocínio: low | medium | high | xhigh | max | ultra | "" (padrão) */
    var reasoningEffort: String
        get() = sp.getString("reasoning_effort", null) ?: ""
        set(v) = sp.edit().putString("reasoning_effort", v).apply()

    /** Política de aprovação: untrusted | on-request | never */
    var approvalPolicy: String
        get() = sp.getString("approval_policy", null) ?: "on-request"
        set(v) = sp.edit().putString("approval_policy", v).apply()

    /** Último projeto aberto (id). */
    var lastProjectId: String
        get() = sp.getString("last_project_id", null) ?: ""
        set(v) = sp.edit().putString("last_project_id", v).apply()

    /** Threads Codex por projeto (projectId -> threadId), para continuar conversas. */
    fun getThreadId(projectId: String): String =
        sp.getString("thread_$projectId", null) ?: ""

    fun setThreadId(projectId: String, threadId: String) =
        sp.edit().putString("thread_$projectId", threadId).apply()

    /** Configuração extra de MCP servers (TOML bruto) anexada ao config.toml. */
    var mcpToml: String
        get() = sp.getString("mcp_toml", null) ?: ""
        set(v) = sp.edit().putString("mcp_toml", v).apply()

    /** Fallback de seccomp do proot detectado como necessário. */
    var prootNoSeccomp: Boolean
        get() = sp.getBoolean("proot_no_seccomp", false)
        set(v) = sp.edit().putBoolean("proot_no_seccomp", v).apply()
}
