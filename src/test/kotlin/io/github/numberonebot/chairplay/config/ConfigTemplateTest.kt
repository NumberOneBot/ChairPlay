package io.github.numberonebot.chairplay.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.FileInputStream
import java.io.StringReader
import java.nio.file.Files
import java.util.Properties
import kotlin.concurrent.thread

class ConfigTemplateTest {
    private val template = ConfigTemplate("# Test file.\n", listOf(SettingBlock("First.", "a" to "1"), SettingBlock("Second.", "b" to "2")))

    private fun parsed(text: String): Map<String, String> =
        Properties().apply { load(StringReader(text)) }.let { p -> p.stringPropertyNames().associateWith { p.getProperty(it) } }

    // Only what the user changed is read; a default stays in the file as a comment, so it still lists every setting.
    @Test
    fun `a default is written commented and a change plainly`() {
        val text = template.render(mapOf("a" to "5"))

        assertEquals(mapOf("a" to "5"), parsed(text))
        assertTrue(text.lines().contains("#b=2"))
    }

    @Test
    fun `a value equal to its default is commented whatever its spaces`() {
        assertEquals(emptyMap<String, String>(), parsed(template.render(mapOf("a" to " 1 "))))
    }

    // A key from another version, or typed by hand, is never lost.
    @Test
    fun `a key the template does not know is kept`() {
        assertEquals(mapOf("x.old" to "y"), parsed(template.render(mapOf("x.old" to "y"))))
    }

    @Test
    fun `special characters survive a round trip`() {
        for (value in listOf("back\\slash", "  leading", "#hash", "a=b", "Ünï", "a\nb", "c\rd")) {
            assertEquals(value, parsed(template.render(mapOf("a" to value)))["a"])
        }
    }

    @Test
    fun `effective overlays the plain lines on the defaults`() {
        assertEquals(mapOf("a" to "5", "b" to "2"), template.effective(mapOf("a" to "5")))
    }

    // Commented lines are the defaults: reading a file takes its plain lines only.
    @Test
    fun `reading a file takes its plain lines only`() {
        val file = Files.createTempDirectory("chairplay-template").resolve("test.properties")
        Files.writeString(file, template.render(mapOf("a" to "5")))

        assertEquals(mapOf("a" to "5"), readPlain(file, "delete it"))
        assertEquals(emptyMap<String, String>(), readPlain(file.resolveSibling("missing.properties"), "delete it"))
    }

    // Defender or the search indexer opens a file without FILE_SHARE_DELETE for a moment: the replace waits for it.
    @Test
    fun `a write waits while another reader holds the file`() {
        val file = Files.createTempDirectory("chairplay-template").resolve("held.properties")
        Files.writeString(file, "old\n")
        val reader = FileInputStream(file.toFile())
        val release = thread { Thread.sleep(150); reader.close() }

        writeConfigText(file, "new\n")

        release.join()
        assertEquals("new\n", Files.readString(file))
    }
}
