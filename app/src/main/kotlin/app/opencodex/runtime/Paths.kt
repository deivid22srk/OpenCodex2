package app.opencodex.runtime

import java.io.File

/**
 * Caminhos canônicos do ambiente. Tudo vive dentro dos diretórios privados do
 * app (filesDir/cacheDir) — não há necessidade de permissões de armazenamento.
 */
object Paths {

    fun rootfsDir(filesDir: File): File = File(filesDir, "rootfs")

    /** /root/workspace dentro do rootfs — projetos ficam aqui. */
    fun workspaceDir(filesDir: File): File =
        File(rootfsDir(filesDir), "root/workspace")

    /** Diretório do projeto dentro do rootfs (caminho "guest"). */
    fun projectGuestPath(name: String): String = "/root/workspace/$name"

    fun codexBin(filesDir: File): File =
        File(rootfsDir(filesDir), "usr/local/bin/codex")

    fun codexHome(filesDir: File): File =
        File(rootfsDir(filesDir), "root/.codex")

    fun authJson(filesDir: File): File =
        File(codexHome(filesDir), "auth.json")

    fun configToml(filesDir: File): File =
        File(codexHome(filesDir), "config.toml")

    fun resolvConf(filesDir: File): File =
        File(rootfsDir(filesDir), "etc/resolv.conf")

    fun prootTmpDir(cacheDir: File): File = File(cacheDir, "proot-tmp")

    /** Diretório onde colocamos libtalloc.so.2 (copiado do APK no 1º uso). */
    fun nativeCompatDir(cacheDir: File): File = File(cacheDir, "nativelib")

    fun rootfsArchive(cacheDir: File): File = File(cacheDir, "rootfs-debian-arm64.tar.xz")

    fun codexArchive(cacheDir: File): File = File(cacheDir, "codex-aarch64-musl.tar.gz")

    /** Defesa contra path traversal (zip-slip) na extração: rejeita qualquer
     *  entrada com "..", vazia ou que escape do root. */
    fun safeEntry(root: File, entryName: String): File? {
        if (entryName.contains("..")) return null
        val cleaned = entryName.trimStart('.').replace(Regex("^/+"), "").trim()
        if (cleaned.isBlank()) return null
        val f = File(root, cleaned)
        val rootPath = root.canonicalPath + File.separator
        if (!f.canonicalPath.startsWith(rootPath)) return null
        return f
    }
}
