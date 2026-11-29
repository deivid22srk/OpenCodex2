package app.opencodex

import android.app.Application
import app.opencodex.codex.AuthManager
import app.opencodex.codex.CodexClient
import app.opencodex.data.Prefs
import app.opencodex.data.ProjectStore
import app.opencodex.data.SecretsStore
import app.opencodex.runtime.EnvInstaller
import app.opencodex.runtime.RuntimeManager

/**
 * DI manual (sem Hilt/Dagger): um único container construído no boot do app.
 * Mais leve em tamanho de APK e custo de build.
 */
class OpenCodexApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

class AppContainer(app: OpenCodexApp) {
    val appContext: android.content.Context = app.applicationContext
    val filesDir: java.io.File = app.filesDir
    val prefs = Prefs(app)
    val secrets = SecretsStore(app)
    val projects = ProjectStore(app)
    val runtime = RuntimeManager(app, prefs)
    val installer = EnvInstaller(app, prefs, runtime)
    val codex = CodexClient(runtime)
    val auth = AuthManager(runtime, secrets, prefs, app.filesDir)

    fun context(): android.content.Context = appContext
}
