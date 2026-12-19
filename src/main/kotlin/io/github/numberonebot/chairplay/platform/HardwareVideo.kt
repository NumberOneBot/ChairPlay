package io.github.numberonebot.chairplay.platform

/**
 * The GPU video decoding FFmpeg offers on a system.
 *
 * [deviceType] is an `AV_HWDEVICE_TYPE_*`; [pixelFormat] is the `AV_PIX_FMT_*` it decodes into; the log uses the names.
 */
internal data class HardwareVideo(val deviceType: Int, val pixelFormat: Int, val name: String, val apiName: String)
