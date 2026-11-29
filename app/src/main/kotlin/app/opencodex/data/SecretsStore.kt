package app.opencodex.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Credenciais sensíveis (chave de API OpenAI, token git) guardadas com
 * EncryptedSharedPreferences (Android Keystore). Nunca trafegam em texto puro
 * no app, nunca vão para logs nem para o git.
 */
class SecretsStore(context: Context) {

    private val sp: SharedPreferences = try {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "opencodex_secrets",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    } catch (e: Exception) {
        // Em aparelhos com keystore corrompida, degrada para prefs normais
        // para o app continuar utilizável (documentado em docs/ARCHITECTURE.md).
        Log.e("SecretsStore", "Keystore indisponível; usando fallback não cifrado", e)
        context.getSharedPreferences("opencodex_secrets_fallback", Context.MODE_PRIVATE)
    }

    var openAiApiKey: String
        get() = sp.getString("openai_api_key", null) ?: ""
        set(v) = sp.edit().putString("openai_api_key", v).apply()

    var gitToken: String
        get() = sp.getString("git_token", null) ?: ""
        set(v) = sp.edit().putString("git_token", v).apply()

    fun clearAll() = sp.edit().clear().apply()
}
