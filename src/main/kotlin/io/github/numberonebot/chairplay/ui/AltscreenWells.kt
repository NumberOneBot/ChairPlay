package io.github.numberonebot.chairplay.ui

import io.github.numberonebot.chairplay.drive.gaugeWells

/**
 * The virtual car's wells in the AltScreen frame, for the page to draw in a custom area.
 * From the saved [values]; none while the AltScreen is off.
 */
internal fun altscreenWellsState(values: Map<String, String>): List<Map<String, Float>> {
    if (values["altscreen.enabled"]?.trim() != "true") return emptyList()
    val (width, height) = altscreenFrameSize(values)
    val small = values["gps.gauges"]?.trim() == "small"
    return gaugeWells(width, height, small).map { mapOf("x" to it.x, "y" to it.y, "radius" to it.radius) }
}
