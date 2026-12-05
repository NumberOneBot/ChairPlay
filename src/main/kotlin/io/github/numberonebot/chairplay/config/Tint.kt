package io.github.numberonebot.chairplay.config

import io.github.numberonebot.chairplay.platform.TitleBarLook

/** ui.tint's palettes: the greys of the settings and the controls window (tints.css); white is the light theme. */
val TINTS = listOf("black", "graphite", "slate", "teal", "white", "dracula")

/** The tint a new settings file gets, and what a value no palette has falls back to (owner, 2026-11-12). */
const val DEFAULT_TINT = "slate"

/** The controls window's greys unless ui.tint.controls lets the tint reach it. */
const val CONTROLS_TINT = "black"

/** [value] as one of [TINTS]; [DEFAULT_TINT] for anything else, so a value typed by hand never leaves the pages uncoloured. */
fun tintOf(value: String?): String = value?.trim()?.lowercase()?.takeIf { it in TINTS } ?: DEFAULT_TINT

/**
 * ui.skin: Fluent, Windows 11's look, light or dark by ui.theme, the default since 1.2.3, or Classic, ChairPlay's own
 * look in the tints above (owner, 2026-12-01, 2026-12-05). The controls window is dark in both.
 */
val SKINS = listOf("fluent", "classic")

const val DEFAULT_SKIN = "fluent"

/** ui.theme, Fluent's: Windows' app mode with system, or light or dark whatever Windows uses. */
val THEMES = listOf("system", "light", "dark")

const val DEFAULT_THEME = "system"

/**
 * The main window's title bar under the settings page's look (webui accent.ts tintFor; owner, 2026-12-02): on the
 * page's light ground with Classic's white tint and Fluent's light theme, and with Fluent's system theme while Windows'
 * apps are light; dark otherwise.
 */
fun titleBarLook(values: Map<String, String>): TitleBarLook =
    if (skinOf(values["ui.skin"]) == "fluent") when (themeOf(values["ui.theme"])) {
        "light" -> TitleBarLook(FLUENT_LIGHT_GROUND)
        "system" -> TitleBarLook(FLUENT_LIGHT_GROUND, followsSystem = true)
        else -> TitleBarLook.DARK
    } else if (tintOf(values["ui.tint"]) == "white") TitleBarLook(CLASSIC_LIGHT_GROUND) else TitleBarLook.DARK

// The light pages' --bg: tints.css's white tint, and fluent/tokens.css's light theme.
private const val CLASSIC_LIGHT_GROUND = 0xF2F2F7
private const val FLUENT_LIGHT_GROUND = 0xF3F3F3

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
