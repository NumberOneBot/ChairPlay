package io.github.numberonebot.chairplay.input

/**
 * Codes for the keyboard's own track keys, which GLFW has none for.
 *
 * The window hooks report them under these codes, above every GLFW key.
 * input.properties names them MediaPrevious, MediaPlayPause and MediaNext, and they are pinned to their actions.
 * The volume keys are not here: they stay Windows'.
 */
object MediaKeys {
    const val PREVIOUS = 0x1000
    const val PLAY_PAUSE = 0x1001
    const val NEXT = 0x1002
}
