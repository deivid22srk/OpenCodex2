package app.opencodex.runtime

import android.content.Context
import android.os.Build
import android.system.Os
import app.opencodex.data.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.InputStream
import java.util.concurrent.ConcurrentLinkedDeque
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Gerência do processo Linux (proot -> codex app-server / comandos one-shot).
 *
 * - Sobe o processo sob demanda, reinicia se cair e encerra após ociosidade.
 * - Nunca deixa processos órfãos: proot roda com --kill-on-exit e o app fecha
 *   o stdio (o codex encerra quando o stdin fecha).
 * - stderr vai para um ring buffer de diagnóstico (visível em Config > Avançado).
 */
class RuntimeManager(
    private val context: Context,
    private val prefs: Prefs,
) {

    private val filesDir = context.filesDir
    private val cacheDir = context.cacheDir
    val nativeLibDir: String get() = context.applicationInfo.nativeLibraryDir

    // ---- log de diagnóstico (ring buffer) ---------------------------------
    private val logBuffer = ConcurrentLinkedDeque<String>()
    private val _log = MutableSharedFlow<String>(extraBufferCapacity = 64)
    val log: SharedFlow<String> = _log.asSharedFlow()

    private fun logLine(line: String) {
        val stamped = "[${System.currentTimeMillis() / 1000 % 100000}] $line"
        logBuffer.addLast(stamped)
        while (logBuffer.size > 600) logBuffer.pollFirst()
        _log.tryEmit(stamped)
    }

    fun logSnapshot(): List<String> = logBuffer.toList()

    // ---- preparação de libs nativas ---------------------------------------
    /** Mantém uma cópia de libtalloc.so em cacheDir/nativelib/libtalloc.so.2 como
     *  fallback. O caminho principal hoje é direto: o CI (scripts/fetch-proot.sh)
     *  reescreve o DT_NEEDED do proot para "libtalloc.so", que resolve no
     *  nativeLibraryDir junto com libandroid-shmem.so via LD_LIBRARY_PATH. */
    private fun ensureNativeCompat(): String {
        val dir = Paths.nativeCompatDir(cacheDir).apply { mkdirs() }
        val target = File(dir, "libtalloc.so.2")
        if (!target.exists()) {
            val src = File(nativeLibDir, "libtalloc.so")
            if (src.exists()) src.copyTo(target, overwrite = true)
        }
        return dir.absolutePath
    }

    private fun prootEnv(): MutableMap<String, String> {
        val env = mutableMapOf<String, String>()
        env["PROOT_TMP_DIR"] = Paths.prootTmpDir(cacheDir).apply { mkdirs() }.absolutePath
        env["LD_LIBRARY_PATH"] = "${ensureNativeCompat()}:$nativeLibDir"
        // O build Termux do proot não embute o loader: é um binário estático à
        // parte (libproot-loader.so em jniLibs) apontado por esta variável.
        env["PROOT_LOADER"] = "$nativeLibDir/libproot-loader.so"
        if (prefs.prootNoSeccomp) env["PROOT_NO_SECCOMP"] = "1"
        return env
    }

    private fun prootArgs(cwd: String, vararg guestCmd: String): List<String> {
        val rootfs = Paths.rootfsDir(filesDir).absolutePath
        val base = mutableListOf(
            "$nativeLibDir/libproot.so",
            "--kill-on-exit",
            "--link2symlink",
            "-0",
            "-r", rootfs,
            "-b", "/dev",
            "-b", "/proc",
            "-b", "/sys",
            "-w", cwd,
            "/usr/bin/env", "-i",
            "HOME=/root",
            "LANG=C.UTF-8",
            "TERM=dumb",
            "PATH=/usr/local/bin:/usr/bin:/bin",
            "CODEX_HOME=/root/.codex",
        )
        base.addAll(guestCmd)
        return base
    }

    // ---- app-server de longa duração ---------------------------------------
    private var serverProc: AtomicReference<Process?> = AtomicReference(null)
    private val serverMutex = Mutex()
    val serverRunning: Boolean get() = serverProc.get()?.isAlive == true

    suspend fun startAppServer(): Process = serverMutex.withLock {
        serverProc.get()?.takeIf { it.isAlive }?.let { return it }
        val rootfs = Paths.rootfsDir(filesDir)
        if (!Paths.codexBin(filesDir).exists()) {
            error("Ambiente não instalado (codex ausente). Rode o setup em Configurações.")
        }
        val args = prootArgs("/root", "/usr/local/bin/codex", "app-server")
        logLine("iniciando app-server: proot … codex app-server")
        val proc = startWithFallback(args)
        serverProc.set(proc)
        // stderr do proot/codex -> log
        startDrainer(proc.errorStream) { logLine("srv: $it") }
        proc
    }

    fun stopAppServer() {
        serverProc.getAndSet(null)?.let { p ->
            try {
                p.outputStream.close()
                p.destroy()
            } catch (_: Exception) {}
            logLine("app-server encerrado")
        }
        maybeStopForegroundService()
    }

    /** Encerra o FGS keep-alive só quando não há mais nada rodando (server ou
     *  comando one-shot). */
    private fun maybeStopForegroundService() {
        if (activeExecs.get() == 0 && !serverRunning) {
            AgentService.stop(context)
        }
    }

    /** Reinicia se o processo caiu (chamado pelo cliente antes de cada uso). */
    suspend fun ensureAlive(): Process {
        val p = serverProc.get()
        return if (p == null || !p.isAlive) startAppServer() else p
    }

    // ---- comandos one-shot (git clone, codex login --with-api-key, etc.) ----
    data class ExecResult(val exitCode: Int, val stdout: String, val stderr: String)

    private val activeExecs = java.util.concurrent.atomic.AtomicInteger(0)

    suspend fun execCommand(
        cwdGuest: String = "/root",
        timeoutMs: Long = 120_000,
        stdin: String? = null,
        guestCmd: List<String>,
        onLine: ((String) -> Unit)? = null,
    ): ExecResult = withContext(Dispatchers.IO) {
        activeExecs.incrementAndGet()
        try {
            val args = prootArgs(cwdGuest, *guestCmd.toTypedArray())
            logLine("exec: ${guestCmd.joinToString(" ").take(160)}")
            val proc = startWithFallback(args)
            val outBuilder = StringBuilder()
            val errBuilder = StringBuilder()
            val outDone = startDrainer(proc.inputStream) { l ->
                outBuilder.appendLine(l); onLine?.invoke(l)
            }
            val errDone = startDrainer(proc.errorStream) { l -> errBuilder.appendLine(l); logLine("exec: $l") }
            stdin?.let { s ->
                proc.outputStream.write(s.toByteArray(Charsets.UTF_8))
                proc.outputStream.flush()
            }
            proc.outputStream.close()
            val exit = withTimeoutOrNull(timeoutMs) {
                try { proc.waitFor() } catch (e: InterruptedException) { proc.destroyForcibly(); 999 }
            } ?: run { proc.destroyForcibly(); -1 }
            outDone.awaitDone()
            errDone.awaitDone()
            ExecResult(exit, outBuilder.toString(), errBuilder.toString())
        } finally {
            activeExecs.decrementAndGet()
            maybeStopForegroundService()
        }
    }

    // ---- lançamento com fallback de seccomp --------------------------------
    private val startedAt = AtomicBoolean(false)

    private suspend fun startWithFallback(args: List<String>): Process = withContext(Dispatchers.IO) {
        var proc = launch(args)
        delay(600)
        if (!proc.isAlive && !prefs.prootNoSeccomp) {
            // Só re-tenta com seccomp desligado se o proot morreu por sinal/erro
            // (exit != 0 e != 1: exit 0/1 pode ser o comando terminando normalmente).
            val exit = try { proc.exitValue() } catch (_: Exception) { -999 }
            if (exit != 0 && exit != 1) {
                logLine("proot morreu cedo (exit=$exit); tentando PROOT_NO_SECCOMP=1")
                prefs.prootNoSeccomp = true
                proc = launch(args)
            }
        }
        startedAt.set(true)
        // Processo Linux vivo -> FGS keep-alive (protege os filhos proot do
        // phantom process killer em background; notificação discreta).
        AgentService.keepAlive(context)
        proc
    }

    private fun launch(args: List<String>): Process {
        val pb = ProcessBuilder(args)
        val env = pb.environment()
        env.putAll(prootEnv())
        pb.redirectErrorStream(false)
        return pb.start()
    }

    // ---- drainer de streams -------------------------------------------------
    private class Drainer(private val job: Thread) {
        val done = java.util.concurrent.CountDownLatch(1)
        fun awaitDone() {
            try { done.await(2_000, java.util.concurrent.TimeUnit.MILLISECONDS) } catch (_: Exception) {}
        }
        fun finish() { done.countDown() }
    }

    private fun startDrainer(stream: InputStream, onLine: (String) -> Unit): Drainer {
        val d = Drainer(Thread.currentThread())
        val t = Thread {
            try {
                stream.bufferedReader(Charsets.UTF_8).forEachLine { line ->
                    if (line.isNotBlank()) onLine(line)
                }
            } catch (_: Exception) {
            } finally {
                d.finish()
            }
        }
        t.isDaemon = true
        t.name = "codex-stream-drainer"
        t.start()
        // devolve um Drainer cujo latch completa quando a thread termina
        val wrapper = Drainer(t)
        Thread {
            try { t.join(120_000) } catch (_: Exception) {}
            wrapper.finish()
        }.start()
        return wrapper
    }

    // ---- ociosidade ---------------------------------------------------------
    @Volatile
    var idleTimeoutMs: Long = 10 * 60_000L

    private val idleThread = AtomicReference<Thread?>(null)

    fun scheduleIdleShutdown() {
        idleThread.getAndSet(null)?.interrupt()
        val t = Thread {
            try {
                Thread.sleep(idleTimeoutMs)
                // Sem turnos ativos: derruba o app-server para economizar RAM/bateria.
                stopAppServer()
            } catch (_: InterruptedException) {
            }
        }
        t.isDaemon = true
        t.name = "codex-idle-shutdown"
        t.start()
        idleThread.set(t)
    }

    fun cancelIdleShutdown() {
        idleThread.getAndSet(null)?.interrupt()
    }

    companion object {
        fun deviceSummary(): String =
            "${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})"
    }
}
