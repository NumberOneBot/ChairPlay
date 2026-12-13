package io.github.numberonebot.chairplay.session

import io.github.numberonebot.chairplay.guardStart
import io.github.numberonebot.chairplay.log.AppLog
import io.github.numberonebot.chairplay.mfi.DemoMfiBundle
import io.github.numberonebot.chairplay.ui.mfiFilesPresent
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DesktopMfiTest {
    @get:Rule val temp = TemporaryFolder()

    @Test
    fun `only the absence of both user files selects the bundled identity`() {
        val root = temp.root.toPath()
        val directory = root.resolve("offline-mfi")
        val source = DesktopMfi(directory)
        source.checkUserAtStartup()
        assertFalse(mfiFilesPresent(directory))

        val generated = temp.newFolder("generated").toPath()
        writeMfiFiles(generated.toFile())
        val demoCert = Files.readAllBytes(generated.resolve("certificate.p7b"))
        val demo = Files.createDirectories(root.resolve("runtime/lib")).resolve("ifm.bin")
        DemoMfiBundle(Files.readAllBytes(generated.resolve("identity.pk8")), demoCert).write(demo)
        assertArrayEquals(demoCert, source.load().readCertificate())
        assertTrue(mfiFilesPresent(directory))
        assertFalse(Files.exists(directory))

        writeMfiFiles(directory.toFile())
        val key = directory.resolve("identity.pk8")
        val cert = directory.resolve("certificate.p7b")
        val goodKey = Files.readAllBytes(key)
        val goodCert = Files.readAllBytes(cert)
        fun rejectsUser() {
            val events = mutableListOf<String>()
            guardStart(AppLog(), show = { events += "dialog" }, exit = { events += "exit $it" }) {
                source.checkUserAtStartup()
                events += "continued"
            }
            assertEquals(listOf("dialog", "exit 1"), events)
            assertThrows(IllegalArgumentException::class.java) { source.load() }
            assertFalse(mfiFilesPresent(directory))
        }
        Files.delete(cert)
        rejectsUser()
        Files.write(cert, goodCert)
        Files.delete(key)
        rejectsUser()
        Files.write(key, byteArrayOf(0))
        rejectsUser()
        Files.write(key, goodKey)
        Files.write(cert, demoCert)
        rejectsUser()
        Files.write(cert, goodCert)
        source.checkUserAtStartup()
        assertArrayEquals(goodCert, source.load().readCertificate())

        Files.delete(key)
        Files.delete(cert)
        assertArrayEquals(demoCert, source.load().readCertificate())
        val damaged = Files.readAllBytes(demo)
        damaged[damaged.lastIndex] = damaged.last().inc()
        Files.write(demo, damaged)
        assertFalse(mfiFilesPresent(directory))
    }
}
