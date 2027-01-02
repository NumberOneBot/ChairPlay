package io.github.numberonebot.chairplay.hud

import io.github.numberonebot.chairplay.platform.SystemFont
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Path
import org.lwjgl.nanovg.NanoVG.nvgAddFallbackFont
import org.lwjgl.nanovg.NanoVG.nvgCreateFontMem

/**
 * Gives a NanoVG context the HUD's faces ([HUD_FONTS]) and, for the letters they lack, the [system]'s fonts.
 *
 * The app's fonts have no Chinese, Japanese, Korean, Hebrew or Arabic letters, and fonts that do are too large to ship.
 */
internal class HudFonts(private val system: List<SystemFont>, private val log: (String) -> Unit) {
    // NanoVG reads the font files from these buffers for as long as the context lives.
    private val data = mutableListOf<ByteBuffer>()

    /** Loads the fonts into [vg]; false when one of the app's own is missing. */
    fun open(vg: Long): Boolean {
        fun add(name: String, buffer: ByteBuffer): Boolean {
            data += buffer
            return nvgCreateFontMem(vg, name, buffer, false) >= 0
        }
        val own = HUD_FONTS.all { face ->
            val bytes = HudFonts::class.java.getResourceAsStream("/fonts/${face.file}")?.use { it.readBytes() } ?: return@all false
            add(face.name, ByteBuffer.allocateDirect(bytes.size).put(bytes).flip())
        }
        if (!own) return false
        HUD_FONTS.forEach { face -> face.fallback?.let { nvgAddFallbackFont(vg, face.name, it) } }
        // NanoVG tries the fallbacks in the order they are added, so the app's own come first.
        system.forEachIndexed { i, font ->
            for ((name, file) in listOf("system-$i" to font.regular, "system-$i-bold" to font.bold)) {
                val added = runCatching { add(name, mapped(file)) }.onFailure { log("HUD: cannot read $file: $it") }.getOrDefault(false)
                if (added) HUD_FONTS.filter { (it.name == REGULAR) == (file == font.regular) }.forEach { nvgAddFallbackFont(vg, it.name, name) }
            }
        }
        return true
    }

    fun close() = data.clear()

    /** [file] in memory as the system pages it in: these fonts are up to 20 MB, and few of their letters are drawn. */
    private fun mapped(file: Path): ByteBuffer =
        FileChannel.open(file).use { it.map(FileChannel.MapMode.READ_ONLY, 0, it.size()) }
}
