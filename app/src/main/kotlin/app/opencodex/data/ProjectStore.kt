package app.opencodex.data

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class Project(
    val id: String,
    val name: String,
    val createdAt: Long,
    var lastOpenedAt: Long,
    var lastThreadId: String = "",
)

/**
 * Lista de projetos do usuário, persistida como JSON em filesDir.
 * Cada projeto mapeia 1:1 para um diretório em /root/workspace/<name>.
 */
class ProjectStore(context: Context) {

    private val file = File(context.filesDir, "projects.json")
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    @Volatile
    private var cache: MutableList<Project> = load()

    private fun load(): MutableList<Project> = try {
        if (file.exists()) json.decodeFromString<MutableList<Project>>(file.readText())
        else mutableListOf()
    } catch (e: Exception) {
        mutableListOf()
    }

    val all: List<Project> get() = synchronized(cache) { cache.sortedByDescending { it.lastOpenedAt } }

    fun byId(id: String): Project? = synchronized(cache) { cache.firstOrNull { it.id == id } }

    fun byName(name: String): Project? = synchronized(cache) { cache.firstOrNull { it.name == name } }

    fun create(name: String, workspaceDir: File): Project {
        val dir = File(workspaceDir, name)
        dir.mkdirs()
        val p = Project(
            id = System.currentTimeMillis().toString(36) + "-" + (0..999).random(),
            name = name,
            createdAt = System.currentTimeMillis(),
            lastOpenedAt = System.currentTimeMillis(),
        )
        synchronized(cache) {
            cache.add(p)
            persist()
        }
        return p
    }

    fun touch(id: String) {
        synchronized(cache) {
            cache.firstOrNull { it.id == id }?.lastOpenedAt = System.currentTimeMillis()
            persist()
        }
    }

    fun setThread(id: String, threadId: String) {
        synchronized(cache) {
            cache.firstOrNull { it.id == id }?.lastThreadId = threadId
            persist()
        }
    }

    private fun persist() {
        file.writeText(json.encodeToString(cache))
    }
}
