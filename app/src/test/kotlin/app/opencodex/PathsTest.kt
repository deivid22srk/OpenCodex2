package app.opencodex

import app.opencodex.runtime.Paths
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class PathsTest {

    @Test
    fun `safeEntry bloqueia path traversal`() {
        assertNull(Paths.safeEntry(File("/tmp/root"), "../etc/passwd"))
        assertNull(Paths.safeEntry(File("/tmp/root"), ".."))
        assertNull(Paths.safeEntry(File("/tmp/root"), ""))
    }

    @Test
    fun `safeEntry aceita entradas normais do tar`() {
        assertEquals(
            File("/tmp/root/usr/local/bin/codex").canonicalPath.takeLast(30),
            Paths.safeEntry(File("/tmp/root"), "./usr/local/bin/codex")!!.canonicalPath.takeLast(30),
        )
    }
}
