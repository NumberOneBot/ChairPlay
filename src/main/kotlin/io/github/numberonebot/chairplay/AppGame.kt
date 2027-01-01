package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.config.CarDisplay
import io.github.numberonebot.chairplay.config.DesktopConfig
import io.github.numberonebot.chairplay.drive.GameTelemetry
import io.github.numberonebot.chairplay.input.Control
import io.github.numberonebot.chairplay.input.GameProfile
import io.github.numberonebot.chairplay.input.TouchQueue
import io.github.numberonebot.chairplay.phone.PhoneLink
import java.util.concurrent.ExecutorService

/**
 * Wires a game's requests to the app: its keys, pause, touches, car display, input profile, screen, and brightness.
 *
 * [changed] refreshes the controls window's and the settings' pages.
 */
internal fun wireGame(
    game: GameTelemetry,
    controls: AppControls,
    config: DesktopConfig,
    screens: GameScreens,
    touchSender: ExecutorService,
    active: () -> PhoneLink?,
    changed: () -> Unit,
) {
    // A game's knob and buttons act as keys do; the knob has its own owner so the two don't mix.
    game.controls.send = { controls.send(it, owner = "bridge") }
    game.controls.wheel = { controls.keys.scroll(-it.toDouble()) }  // scroll's dy is + up
    // Pausing the game (its menus) pauses the iPhone's music, as switching a car off does.
    game.pause.send = { controls.send(it) }
    game.pause.playing = { controls.playing() }
    // A game's touches share the touch sender with the window's clicks, so they stay in order.
    // Their own queue keeps one source's moves from replacing the other's.
    val gameTouches = TouchQueue()
    game.touch.send = { point ->
        if (active() != null) {
            gameTouches.offer(point)
            touchSender.execute { gameTouches.poll()?.let { active()?.control?.touch(listOf(it)) } }
        }
    }
    // A game's car display holds until the app restarts or a Display page value replaces it.
    // A running session moves to a safe area it declared, and reconnects to take anything else.
    // After the game quits, the display stays but is no longer held.
    game.display = { display ->
        val before = config.gameDisplay()
        // This runs on the window loop, where an error closes ChairPlay: with an unreadable file, the last display stays.
        fun taken(new: CarDisplay) = runCatching { config.takeGameDisplay(new) }
            .onFailure { warn("the game's display not taken, the last one stays: ${it.message ?: it}") }.getOrDefault(false)
        if (display == null) config.leaveGameDisplay() else if (taken(display)) {
            val side = display.rightHandDrive?.let { if (it) "right" else "left" } ?: "as set"
            val dock = display.dock?.name?.lowercase() ?: "as set"
            log("CarPlay display from the game: ${display.width}x${display.height} px, ${display.widthMm} mm wide, " +
                "driver side $side, dock $dock")
            touchSender.execute {
                val link = active() ?: return@execute
                val now = config.nowOrNull() ?: return@execute
                val moved = before?.copy(safe = display.safe, dock = display.dock) == display && link.showSafeArea(now.screen)
                if (moved) {
                    log("CarPlay moved to the safe area ${display.safe}, dock $dock")
                    screens.connected(now)
                } else controls.send(Control.Reconnect)
            }
        }
        changed()  // the Display page locks or unlocks its fields at once
    }
    // A game's input profile holds while the game sends it; the user's choice returns after.
    game.profile = { name, over -> GameProfile.select(name, over, config.dir, controls.gate::set, ::log).also { changed() } }
    game.appScreen = screens.screen::app
    game.screenOff = { off -> if (controls.gate.screen(off, screens.screen.carShown, screens.screen.appShown(phone = active() != null))) changed() }
    // The brightness a game app asks for its screens, taken once per change.
    game.brightness = screens.brightness::given
}
