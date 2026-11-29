package app.opencodex.runtime

import android.content.Context
import android.system.ErrnoException
import android.system.Os
import app.opencodex.data.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.tukaani.xz.XZInputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.GZIPInputStream

/**
 * Instala o ambiente Linux do agente:
 *   1. baixa o rootfs Debian (release `rootfs-v1` deste repositório);
 *   2. verifica sha256, extrai preservando permissões/symlinks/hardlinks;
 *   3. escreve /etc/resolv.conf e ~/.codex/config.toml;
 *   4. baixa o binário oficial do Codex (openai/codex, arm64 musl);
 *   5. smoke test: `codex --version` dentro do proot.
 *
 * Suporta retomada de download (Range), progresso e cancelamento.
 */
class EnvInstaller(
    private val context: Context,
    private val prefs: Prefs,
    private val runtime: RuntimeManager,
) {

    // ---- constantes versionadas (o app lê URL+hash do código) --------------
    // Após o rootfs.yml publicar o artefato, o SHA256 é fixado aqui.
    val rootfsUrl: String =
        "https://github.com/deivid22srk/OpenCodex2/releases/download/rootfs-v1/rootfs-debian-arm64.tar.xz"
    val rootfsSha256: String = ROOTFS_SHA256_PLACEHOLDER
    val codexVersion: String = "rust-v0.172.0"
    val codexAssetUrl: String =
        "https://github.com/openai/codex/releases/download/$codexVersion/codex-aarch64-unknown-linux-musl.tar.gz"

    sealed class Step {
        abstract val label: String
        data class Idle(override val label: String = "Aguardando") : Step()
        data class RootfsDownload(val progress: Float, val bytes: Long, val total: Long, override val label: String = "Baixando ambiente Debian") : Step()
        data class Verify(override val label: String = "Verificando integridade (sha256)") : Step()
        data class Extract(val progress: Float, override val label: String = "Extraindo ambiente") : Step()
        data class Configs(override val label: String = "Configurando ambiente") : Step()
        data class CodexDownload(val progress: Float, val bytes: Long, val total: Long, override val label: String = "Baixando Codex") : Step()
        data class CodexInstall(override val label: String = "Instalando Codex") : Step()
        data class SmokeTest(override val label: String = "Testando o Codex") : Step()
        data class Done(override val label: String = "Ambiente pronto") : Step()
        data class Failed(override val label: String, val message: String) : Step()
    }

    private val _state = MutableStateFlow<Step>(Step.Idle())
    val state: StateFlow<Step> = _state.asStateFlow()

    @Volatile
    var cancelled = false
        private set

    fun cancel() { cancelled = true }

    private val client = OkHttpClient.Builder()
        .connectTimeout(java.time.Duration.ofSeconds(20))
        .readTimeout(java.time.Duration.ofSeconds(60))
        .build()

    private val filesDir = context.filesDir
    private val cacheDir = context.cacheDir

    fun isRootfsInstalled(): Boolean =
        Paths.resolvConf(filesDir).exists() && Paths.rootfsDir(filesDir).resolve("usr/bin").exists()

    fun isCodexInstalled(): Boolean = Paths.codexBin(filesDir).exists()

    suspend fun installAll(reinstallRootfs: Boolean = false, reinstallCodex: Boolean = false) {
        cancelled = false
        try {
            if (reinstallRootfs || !isRootfsInstalled()) {
                downloadRootfs()
                verifyRootfs()
                extractRootfs()
                writeConfigs()
            }
            if (reinstallCodex || !isCodexInstalled()) {
                downloadCodex()
                installCodex()
            }
            smokeTest()
            prefs.setupDone = true
            _state.value = Step.Done()
        } catch (e: Exception) {
            if (!cancelled) {
                _state.value = Step.Failed("Falha na instalação", e.message ?: e.javaClass.simpleName)
            } else {
                _state.value = Step.Idle("Cancelado")
            }
        }
    }

    // ---- download com retomada --------------------------------------------
    private suspend fun download(url: String, dest: File, sha256: String?, onProgress: (Float, Long, Long) -> Unit) =
        withContext(Dispatchers.IO) {
            val part = File(dest.absolutePath + ".part")
            var startByte = if (part.exists()) part.length() else 0L
            var expected: Long = -1
            var attempts = 0
            while (attempts < 5) {
                if (cancelled) throw IOException("cancelado")
                attempts++
                val reqB = Request.Builder().url(url)
                if (startByte > 0) reqB.header("Range", "bytes=$startByte-")
                val resp = client.newCall(reqB.build()).execute()
                resp.use { r ->
                    if (!r.isSuccessful) throw IOException("HTTP ${r.code} ao baixar $url")
                    val body = r.body ?: throw IOException("corpo vazio")
                    expected = if (r.code == 206) startByte + (body.contentLength() ?: 0) else body.contentLength()
                    part.parentFile?.mkdirs()
                    val out = if (r.code == 206 && part.exists()) {
                        java.io.FileOutputStream(part, true)
                    } else {
                        startByte = 0
                        java.io.FileOutputStream(part, false)
                    }
                    val buf = ByteArray(64 * 1024)
                    var written = startByte
                    body.byteStream().use { ins ->
                        out.use { os ->
                            while (true) {
                                if (cancelled) throw IOException("cancelado")
                                val n = ins.read(buf)
                                if (n < 0) break
                                os.write(buf, 0, n)
                                written += n
                                onProgress(
                                    if (expected > 0) written.toFloat() / expected else -1f,
                                    written,
                                    expected,
                                )
                            }
                        }
                    }
                }
                // completa?
                if (expected <= 0 || part.length() >= expected) break
                startByte = part.length()
            }
            if (sha256 != null) {
                val actual = sha256OfFile(part)
                if (!actual.equals(sha256, ignoreCase = true)) {
                    part.delete()
                    throw IOException("sha256 divergente: esperado $sha256, obtido $actual")
                }
            }
            if (dest.exists()) dest.delete()
            if (!part.renameTo(dest)) throw IOException("falha ao finalizar ${dest.name}")
        }

    private fun sha256OfFile(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        FileInputStream(f).use { ins ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = ins.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** Reaplica resolv.conf/config.toml (após mudar modelo, política, MCP…). */
    suspend fun reapplyConfigs() = writeConfigs()

    // ---- etapas -------------------------------------------------------------
    private suspend fun downloadRootfs() {
        val dest = Paths.rootfsArchive(cacheDir)
        download(rootfsUrl, dest, rootfsSha256.ifBlank { null }) { p, b, t ->
            _state.value = Step.RootfsDownload(p, b, t)
        }
    }

    private fun verifyRootfs() {
        _state.value = Step.Verify()
        val f = Paths.rootfsArchive(cacheDir)
        if (!f.exists() || f.length() < 1_000_000) throw IOException("rootfs baixado está incompleto")
    }

    private suspend fun extractRootfs() = withContext(Dispatchers.IO) {
        val tar = Paths.rootfsArchive(cacheDir)
        val root = Paths.rootfsDir(filesDir)
        root.deleteRecursively()
        root.mkdirs()
        TarArchiveInputStream(XZInputStream(FileInputStream(tar)), 8 * 1024).use { tais ->
            // conta entradas para progresso
            var total = 0L
            var done = 0L
            var entry: TarArchiveEntry? = tais.nextTarEntry
            while (entry != null) { total++; entry = tais.nextTarEntry }
            tais.close()
            TarArchiveInputStream(XZInputStream(FileInputStream(tar)), 8 * 1024).use { t2 ->
                var e: TarArchiveEntry? = t2.nextTarEntry
                while (e != null) {
                    if (cancelled) throw IOException("cancelado")
                    installEntry(t2, e!!, root)
                    done++
                    if (done % 200 == 0L) _state.value = Step.Extract(done.toFloat() / total)
                    e = t2.nextTarEntry
                }
            }
        }
        _state.value = Step.Extract(1f)
    }

    private fun installEntry(tais: TarArchiveInputStream, entry: TarArchiveEntry, root: File) {
        val name = entry.name.removePrefix("./")
        val out = Paths.safeEntry(root, name) ?: return
        when {
            entry.isDirectory -> out.mkdirs()
            entry.isSymbolicLink -> {
                out.parentFile?.mkdirs()
                out.delete()
                try { Os.symlink(entry.linkName, out.absolutePath) } catch (_: ErrnoException) {
                    // alguns filesystems não permitem symlink: copia o alvo se for interno
                    val target = File(out.parentFile, entry.linkName)
                    if (target.exists()) target.copyTo(out, overwrite = true)
                }
            }
            entry.isLink -> {
                out.parentFile?.mkdirs()
                val src = Paths.safeEntry(root, entry.linkName.removePrefix("./")) ?: return
                out.delete()
                try { Os.link(src.absolutePath, out.absolutePath) } catch (_: ErrnoException) {
                    if (src.exists()) src.copyTo(out, overwrite = true)
                }
            }
            entry.isFIFO || entry.isBlockDevice || entry.isCharacterDevice -> {
                // dispositivos não são criáveis em appdirs — desnecessários (proot binda /dev)
            }
            entry.isFile -> {
                out.parentFile?.mkdirs()
                out.outputStream().use { tais.copyTo(it) }
                try { Os.chmod(out.absolutePath, entry.mode.toInt()) } catch (_: ErrnoException) {
                    out.setWritable(true, false)
                }
            }
        }
    }

    private suspend fun writeConfigs() {
        _state.value = Step.Configs()
        withContext(Dispatchers.IO) {
            val rootfs = Paths.rootfsDir(filesDir)
            // resolv.conf: o Android não tem /etc/resolv.conf, o rootfs precisa de DNS
            Paths.resolvConf(filesDir).apply { parentFile?.mkdirs() }.writeText(
                """
                # Gerado pelo OpenCodex — DNS público
                nameserver 1.1.1.1
                nameserver 8.8.8.8
                options timeout:3 attempts:2
                """.trimIndent() + "\n",
            )
            // sandbox do Codex: Landlock/seccomp/bubblewrap não funcionam dentro do proot;
            // o isolamento real é o sandbox de apps do Android + o rootfs. Controle por aprovações.
            val cfgDir = Paths.codexHome(filesDir).apply { mkdirs() }
            val modelLine = if (prefs.model.isNotBlank()) "model = \"${prefs.model}\"\n" else ""
            Paths.configToml(filesDir).writeText(
                """
                # Gerado pelo OpenCodex
                approval_policy = "${prefs.approvalPolicy}"
                sandbox_mode = "danger-full-access"
                $modelLine
                ${prefs.mcpToml.trim()}
                """.trimIndent() + "\n",
            )
            // workspace
            Paths.workspaceDir(filesDir).mkdirs()
            File(rootfs, "tmp").mkdirs()
            prefs.rootfsVersion = "rootfs-v1"
        }
    }

    private suspend fun downloadCodex() {
        val dest = Paths.codexArchive(cacheDir)
        download(codexAssetUrl, dest, null) { p, b, t ->
            _state.value = Step.CodexDownload(p, b, t)
        }
    }

    private suspend fun installCodex() = withContext(Dispatchers.IO) {
        _state.value = Step.CodexInstall()
        val tar = Paths.codexArchive(cacheDir)
        val rootfs = Paths.rootfsDir(filesDir)
        var installed = false
        TarArchiveInputStream(GZIPInputStream(FileInputStream(tar), 64 * 1024)).use { tais ->
            var e = tais.nextTarEntry
            while (e != null) {
                if (e!!.isFile && e.name.contains("codex") && e.name.endsWith("linux-musl")) {
                    val bin = Paths.codexBin(filesDir)
                    bin.parentFile?.mkdirs()
                    bin.outputStream().use { tais.copyTo(it) }
                    Os.chmod(bin.absolutePath, 493) // 0755
                    installed = true
                    break
                }
                e = tais.nextTarEntry
            }
        }
        if (!installed) throw IOException("binário do Codex não encontrado no tarball")
        prefs.codexVersion = codexVersion
    }

    private suspend fun smokeTest() {
        _state.value = Step.SmokeTest()
        val res = runtime.execCommand(
            guestCmd = listOf("/usr/local/bin/codex", "--version"),
            timeoutMs = 60_000,
        )
        if (res.exitCode != 0 || !res.stdout.contains("codex")) {
            throw IOException("smoke test falhou: exit=${res.exitCode} out=${res.stdout.take(120)} err=${res.stderr.take(120)}")
        }
    }

    /** Verifica (sem baixar) se há versão mais nova do Codex publicada. */
    suspend fun checkCodexUpdate(): String? = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("https://api.github.com/repos/openai/codex/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .build()
            client.newCall(req).execute().use { r ->
                if (!r.isSuccessful) return@withContext null
                val body = r.body?.string() ?: return@withContext null
                val tag = Regex("\"tag_name\"\\s*:\\s*\"([^\"]+)\"").find(body)?.groupValues?.get(1)
                if (tag != null && tag != codexVersion && tag != prefs.codexVersion) tag else null
            }
        } catch (e: Exception) {
            null
        }
    }

    companion object {
        /** sha256 do rootfs-debian-arm64.tar.xz publicado no release rootfs-v1. */
        const val ROOTFS_SHA256_PLACEHOLDER = "faac5fdc17d8cbae32d80d37edf4bc3ebc063466cb101092d57a891fa47e123f"
    }
}
