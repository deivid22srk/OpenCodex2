package app.opencodex

import app.opencodex.codex.ChatItem
import app.opencodex.codex.CodexClient
import app.opencodex.codex.CodexClient.Companion.str
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Testes do parser contra amostras REAIS capturadas do `codex app-server`
 * (codex 0.172.0) durante o desenvolvimento (ver docs/ARCHITECTURE.md).
 */
class CodexParsingTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `parse commandExecution item`() {
        val line = """
            {"item":{"id":"item_01","type":"commandExecution","command":"python export_ads.py --since 2026-11-01","cwd":"/root/workspace/proj","status":"completed","exitCode":0,"durationMs":1840,"aggregatedOutput":"1,620 clicks\n44 conversions"},"threadId":"t1","turnId":"u1","startedAtMs":1}
        """.trimIndent()
        val item = CodexClient.Parser.parseItem(json.parseToJsonElement(line).jsonObject["item"]!!.jsonObject)
        val cmd = item as ChatItem.CommandExecution
        assertEquals("item_01", cmd.id)
        assertEquals("python export_ads.py --since 2026-11-01", cmd.command)
        assertEquals(0, cmd.exitCode)
        assertEquals(1840L, cmd.durationMs)
        assertTrue(cmd.output.contains("1,620 clicks"))
    }

    @Test
    fun `parse agentMessage item`() {
        val line = """
            {"item":{"id":"m1","type":"agentMessage","text":"**Clicks** subiram 18% semana a semana."},"threadId":"t1","turnId":"u1"}
        """.trimIndent()
        val item = CodexClient.Parser.parseItem(json.parseToJsonElement(line).jsonObject["item"]!!.jsonObject)
        val msg = item as ChatItem.AgentMessage
        assertEquals("m1", msg.id)
        assertTrue(msg.text.contains("18%"))
    }

    @Test
    fun `parse reasoning item com summary`() {
        val line = """
            {"item":{"id":"r1","type":"reasoning","summary":["Analisando dados da campanha.","Comparando com semana anterior."],"content":[]},"threadId":"t1","turnId":"u1"}
        """.trimIndent()
        val item = CodexClient.Parser.parseItem(json.parseToJsonElement(line).jsonObject["item"]!!.jsonObject)
        val r = item as ChatItem.Reasoning
        assertTrue(r.summary.contains("Comparando"))
    }

    @Test
    fun `parse fileChange item com changes array`() {
        val line = """
            {"item":{"id":"f1","type":"fileChange","status":"completed","changes":[{"path":"src/main.py","kind":"modify","diff":"--- a/src/main.py\n+++ b/src/main.py\n@@ -1,3 +1,4 @@\n+import os"}]},"threadId":"t1","turnId":"u1"}
        """.trimIndent()
        val item = CodexClient.Parser.parseItem(json.parseToJsonElement(line).jsonObject["item"]!!.jsonObject)
        val fc = item as ChatItem.FileChange
        assertEquals("completed", fc.status)
        assertEquals(1, fc.changes.size)
        assertEquals("src/main.py", fc.changes[0].path)
        assertTrue(fc.changes[0].diff.contains("+import os"))
    }

    @Test
    fun `fileChanges como mapa (v2 applyPatch approval)`() {
        val el = """
            {"fileChanges":{"src/app.py":{"path":"src/app.py","kind":"add","diff":"+x=1"},"other.py":{"kind":"delete","diff":"-gone"}}}
        """.trimIndent()
        val changes = CodexClient.Parser.parseChanges(json.parseToJsonElement(el).jsonObject["fileChanges"])
        assertEquals(2, changes.size)
        assertTrue(changes.any { it.path == "src/app.py" && it.diff == "+x=1" })
    }

    @Test
    fun `userMessage não vira item duplicado`() {
        val line = """
            {"item":{"id":"u1","type":"userMessage","content":[{"type":"text","text":"oi"}]},"threadId":"t1","turnId":"u1"}
        """.trimIndent()
        val item = CodexClient.Parser.parseItem(json.parseToJsonElement(line).jsonObject["item"]!!.jsonObject)
        assertNull(item)
    }

    @Test
    fun `item desconhecido vira Generic (tolerância)`() {
        val line = """
            {"item":{"id":"x1","type":"collabAgentToolCall","agentsStates":{}},"threadId":"t1","turnId":"u1"}
        """.trimIndent()
        val item = CodexClient.Parser.parseItem(json.parseToJsonElement(line).jsonObject["item"]!!.jsonObject)
        assertTrue(item is ChatItem.Generic)
        assertEquals("collabAgentToolCall", (item as ChatItem.Generic).type)
    }

    @Test
    fun `helper str percorre caminho`() {
        val obj = json.parseToJsonElement("""{"thread":{"id":"abc"}}""").jsonObject
        assertEquals("abc", obj.str("thread", "id"))
        assertEquals(null, obj.str("nao", "existe"))
    }
}
