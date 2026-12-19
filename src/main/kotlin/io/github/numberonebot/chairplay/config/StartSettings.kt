package io.github.numberonebot.chairplay.config

import java.nio.file.Path
import java.util.Properties

/**
 * [file] as the app's start reads it: rewritten from [template] when missing or different, then read.
 *
 * A default written as a plain line becomes a comment. Returns every setting, the file's values over the defaults.
 * [remedy] goes into the error of a file that cannot be read.
 */
internal fun startSettings(file: Path, template: ConfigTemplate, remedy: String): Properties {
    renderConfig(file, template, remedy)
    return settingsProperties(template, file, remedy)
}

/** Every setting of [file]: its own values over [template]'s defaults, without writing it. */
internal fun settingsProperties(template: ConfigTemplate, file: Path, remedy: String): Properties =
    Properties().apply { putAll(template.effective(readPlain(file, remedy))) }
