package io.github.numberonebot.chairplay.config

import io.github.numberonebot.chairplay.input.CONTROLS_TEMPLATE
import io.github.numberonebot.chairplay.input.ControlsConfig
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.writeText

/**
 * Writes the default settings.properties and input.properties into [dir] where missing; returns the names written.
 * deploy runs it so the Wi-Fi can be filled in before the first start; the app also writes them as it starts.
 */
fun writeAppDefaults(dir: Path): List<String> {
    Files.createDirectories(dir)
    val written = mutableListOf<String>()
    fun write(name: String, content: () -> Unit) {
        if (!dir.resolve(name).exists()) {
            content()
            written += name
        }
    }
    write(DesktopConfig.SETTINGS_FILE) { dir.resolve(DesktopConfig.SETTINGS_FILE).writeText(DesktopConfig.defaultSettingsText()) }
    write(ControlsConfig.FILE) { dir.resolve(ControlsConfig.FILE).writeText(CONTROLS_TEMPLATE.render(emptyMap())) }
    return written
}

/** `gradlew deploy` runs this with the app folder as its argument. */
fun main(args: Array<String>) {
    val dir = Path.of(args.singleOrNull() ?: error("usage: AppDefaults <app folder>"))
    val written = writeAppDefaults(dir)
    println(if (written.isEmpty()) "app folder already has its settings" else "wrote ${written.joinToString()} into $dir")
}
