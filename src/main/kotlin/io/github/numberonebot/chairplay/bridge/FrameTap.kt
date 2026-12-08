package io.github.numberonebot.chairplay.bridge

import io.github.numberonebot.chairplay.media.DecodedFrame
import io.github.numberonebot.chairplay.phone.ScreenKind

/** Sees each decoded picture of a screen stream before its window takes it, and when the stream starts and stops. */
interface FrameTap {
    /** On the decoder's thread; [frame]'s planes are valid only during the call, and the tap never releases it. */
    fun frame(screen: ScreenKind, frame: DecodedFrame)
    fun active(screen: ScreenKind, active: Boolean)

    /** Gives the tap a way to ask the phone for a new picture of the main screen; it may be called from any thread. */
    fun attach(requestPicture: () -> Unit) {}

    companion object {
        val NONE: FrameTap = object : FrameTap {
            override fun frame(screen: ScreenKind, frame: DecodedFrame) {}
            override fun active(screen: ScreenKind, active: Boolean) {}
        }
    }
}
