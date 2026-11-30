package io.github.numberonebot.chairplay.ui

/** What the start screen hears of the phone's sessions: one going active, one ending, and the car button. */
interface UiSessions {
    fun sessionActive()

    fun sessionEnded()

    /** The settings screen covers the phone's. */
    fun carButton()
}
