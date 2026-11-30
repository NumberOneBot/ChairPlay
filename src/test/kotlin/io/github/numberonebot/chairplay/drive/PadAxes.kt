package io.github.numberonebot.chairplay.drive

import io.github.numberonebot.chairplay.input.InputBinding
import io.github.numberonebot.chairplay.input.PadAxis
import io.github.numberonebot.chairplay.input.axisProgress

/** GLFW's six gamepad axes (left stick X first, the triggers last, -1 let go) as the default drive bindings read them. */
fun padAxes(axes: FloatArray): Map<InputBinding, Float> = mapOf(
    PadAxis(0, 0) to axes[0],
    PadAxis(4, 1) to axisProgress(axes[4], -1f, 1),
    PadAxis(5, 1) to axisProgress(axes[5], -1f, 1),
)
