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
    saved["display.theme"]?.let(theme::saved)
    audio.saved(saved, config)
    game.saved(saved)
    windows.saved(saved)
    saved["log.level"]?.let { LogLevel.of(it) }?.let { appLog.level = it }
    // A saved view area applies at once, among the areas this connection declared.
    if (saved.keys.any { key -> AreaGroup.entries.any { areaKey(it) == key } }) {
        runCatching { config.now() }.onSuccess(altView::areasSaved)
    }
    // A saved start or heading moves the GPS car; a saved power or mass rebuilds it in place.
    if (saved.keys.any { it.startsWith("gps.") || it == "bridge.telemetry" }) {
        runCatching { config.now() }.onSuccess { now -> driving.saved(now.gps, saved.keys) }
    }
    // A saved turn card moves at once, as Shift+F11 moves it.
    saved["altscreen.cards"]?.let(altView::cardsSaved)
}

/** Puts the bindings the Keyboard page saved in force at once, and logs their summary. */
internal fun bindingsApplies(controls: AppControls, window: VideoWindow): (ControlsConfig) -> Unit = { saved ->
    controls.gate.set(saved)
    window.repaint()
    saved.report(::log) { appLog.log(LogLevel.WARNING, it) }
}
