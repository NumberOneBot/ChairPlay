package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.config.AreaGroup
import io.github.numberonebot.chairplay.config.DesktopConfig
import io.github.numberonebot.chairplay.config.areaKey
import io.github.numberonebot.chairplay.drive.Driving
import io.github.numberonebot.chairplay.input.ControlsConfig
import io.github.numberonebot.chairplay.log.LogLevel
import io.github.numberonebot.chairplay.media.VideoWindow

/**
 * Applies the settings a save changed that take effect at once, without a new connection.
 *
 * The rest wait for the next connection ([connectionApplies]).
 */
internal fun settingsApplies(
    config: DesktopConfig,
    theme: CarPlayTheme,
    audio: AppAudio,
    game: GameScreens,
    windows: AppWindows,
    altView: AltscreenView,
    driving: Driving,
): (Map<String, String>) -> Unit = { saved ->
    val now = config.nowOrNull()
    saved["display.theme"]?.let(theme::saved)
    windows.saved(saved, now)
    saved["log.level"]?.let { LogLevel.of(it) }?.let { appLog.level = it }
    // A saved turn card moves at once, as Shift+F11 moves it.
    saved["altscreen.cards"]?.let(altView::cardsSaved)
    if (now != null) {
        audio.saved(saved.keys, now)
        game.saved(saved.keys, now)
        // A saved view area applies at once, among the areas this connection declared.
        if (saved.keys.any { key -> AreaGroup.entries.any { areaKey(it) == key } }) altView.areasSaved(now)
        // A saved start or heading moves the GPS car; a saved power or mass rebuilds it in place.
        if (saved.keys.any { it.startsWith("gps.") || it == "bridge.telemetry" }) driving.saved(now.gps, saved.keys)
    }
}

/** The settings as the file has them now, or null when it cannot be read; [tell] then hears why. */
internal fun DesktopConfig.nowOrNull(tell: (String) -> Unit = ::warn): DesktopConfig? =
    runCatching { now() }.onFailure { tell("settings not read, the last ones stay: ${it.message ?: it}") }.getOrNull()

/** Puts the bindings the Keyboard page saved in force at once, and logs their summary. */
internal fun bindingsApplies(controls: AppControls, window: VideoWindow): (ControlsConfig) -> Unit = { saved ->
    controls.gate.set(saved)
    window.repaint()
    saved.report(::log) { appLog.log(LogLevel.WARNING, it) }
}
