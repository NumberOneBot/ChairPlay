package io.github.numberonebot.chairplay.config

/** ui.tint's palettes: the greys of the settings and the controls window (tints.css); white is the light theme. */
val TINTS = listOf("black", "graphite", "slate", "teal", "white", "dracula")

/** The tint a new settings file gets, and what a value no palette has falls back to (owner, 2026-11-12). */
const val DEFAULT_TINT = "slate"

/** The controls window's greys unless ui.tint.controls lets the tint reach it. */
const val CONTROLS_TINT = "black"

/** A tint's page ground, tints.css's --bg, as opaque ARGB: the web view shows it where the page has not drawn yet. */
fun tintBackground(tint: String): Int = when (tint) {
    "graphite" -> 0xFF0D0F13
    "slate" -> 0xFF0D1117
    "teal" -> 0xFF0B1213
    "white" -> 0xFFF2F2F7
    "dracula" -> 0xFF110E17
    else -> 0xFF000000
}.toInt()

/** [value] as one of [TINTS]; [DEFAULT_TINT] for anything else, so a value typed by hand never leaves the pages uncoloured. */
fun tintOf(value: String?): String = value?.trim()?.lowercase()?.takeIf { it in TINTS } ?: DEFAULT_TINT
