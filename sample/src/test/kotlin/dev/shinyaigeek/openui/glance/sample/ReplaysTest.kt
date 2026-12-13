package dev.shinyaigeek.openui.glance.sample

import com.openui.lang.OpenUIObject
import com.openui.lang.OpenUIValue
import dev.shinyaigeek.openui.glance.OpenUIGlanceLibrary
import dev.shinyaigeek.openui.glance.runtime.OpenUISession
import dev.shinyaigeek.openui.glance.runtime.ToolProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReplaysTest {
    private val library = OpenUIGlanceLibrary.Default

    private fun chunks(name: String) = File("src/main/assets/replays/$name.jsonl").readLines().filter { it.isNotBlank() }
        .map { (OpenUIValue.fromJson(it) as OpenUIObject)["text"]!!.stringOrNull()!! }

    @Test
    fun `the default library draws every component of its spec`() = assertEquals(emptyList<String>(), library.undrawn)

    @Test
    fun `each recording is the committed program and streams to a clean tree`() = runBlocking {
        for (name in Streams.replays.keys) {
            val chunks = chunks(name)
            assertEquals(File("replays/$name.oui").readText(), chunks.joinToString(""))
            val session = OpenUISession(library.runtime, ToolProvider { Tasks.tools[it] })
            var drawn = 0
            for (chunk in chunks) {
                session.append(chunk)
                if (session.frame.value.root != null) drawn++
            }
            session.finish()
            session.awaitIdle()
            val frame = session.frame.value
            assertNotNull(name, frame.root)
            assertEquals(name, emptyList<String>(), frame.errors.map { "${it.code.wire} ${it.statementId}: ${it.message}" })
            assertTrue("$name draws while it streams", drawn > chunks.size / 2)
        }
    }
}
