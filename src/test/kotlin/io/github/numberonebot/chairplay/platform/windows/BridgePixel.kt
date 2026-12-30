package io.github.numberonebot.chairplay.platform.windows

import org.junit.Assert.assertEquals

/**
 * Asserts that [read], a look at the shared texture from another device, gives [expected] within two seconds.
 *
 * The bridge publishes without waiting for the draw, so on a slow machine a first look can still find the last picture.
 */
internal fun assertPixelSoon(expected: Int, read: () -> Int) {
    val end = System.nanoTime() + 2_000_000_000
    var pixel = read()
    while (pixel != expected && System.nanoTime() < end) {
        Thread.sleep(5)
        pixel = read()
    }
    assertEquals(expected, pixel)
}
