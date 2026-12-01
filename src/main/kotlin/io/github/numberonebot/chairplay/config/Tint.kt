package io.github.numberonebot.chairplay.config

/** ui.tint's palettes: the greys of the settings and the controls window (tints.css); white is the light theme. */
val TINTS = listOf("black", "graphite", "slate", "teal", "white", "dracula")

/** The tint a new settings file gets, and what a value no palette has falls back to (owner, 2026-11-12). */
const val DEFAULT_TINT = "slate"

/** The controls window's greys unless ui.tint.controls lets the tint reach it. */
const val CONTROLS_TINT = "black"

/** [value] as one of [TINTS]; [DEFAULT_TINT] for anything else, so a value typed by hand never leaves the pages uncoloured. */
fun tintOf(value: String?): String = value?.trim()?.lowercase()?.takeIf { it in TINTS } ?: DEFAULT_TINT

/**
 * ui.skin: Classic, ChairPlay's own look in the tints above, or Fluent, Windows 11's look, light or dark by
 * ui.theme (owner, 2026-12-01). The controls window is dark in both.
 */
val SKINS = listOf("classic", "fluent")

const val DEFAULT_SKIN = "classic"

/** ui.theme, Fluent's: Windows' app mode with system, or light or dark whatever Windows uses. */
val THEMES = listOf("system", "light", "dark")

const val DEFAULT_THEME = "system"

/** [value] as one of [SKINS]; [DEFAULT_SKIN] for anything else. */
fun skinOf(value: String?): String = value?.trim()?.lowercase()?.takeIf { it in SKINS } ?: DEFAULT_SKIN

/** [value] as one of [THEMES]; [DEFAULT_THEME] for anything else. */
fun themeOf(value: String?): String = value?.trim()?.lowercase()?.takeIf { it in THEMES } ?: DEFAULT_THEME

/**
 * ui.accent, the settings' and the controls window's, as #rrggbb in lower case; the palette's blue for anything else.
 * The HUD keeps that blue whatever this is (owner, 2026-12-01).
 */
fun accentOf(value: String?): String =
    value?.trim()?.lowercase()?.takeIf { Regex("#[0-9a-f]{6}").matches(it) } ?: DesktopConfig.DEFAULT_ACCENT
