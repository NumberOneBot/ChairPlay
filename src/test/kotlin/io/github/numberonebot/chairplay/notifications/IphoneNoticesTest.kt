package io.github.numberonebot.chairplay.notifications

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * IphoneNotices: each new iPhone notification a Windows notification, as the calls' (owner, 2026-12-05): its text asked
 * of the iPhone one request at a time, its app's name once; the ones already on the iPhone and the calls (shown from
 * iAP2) left out; one the iPhone removes taken out.
 */
class IphoneNoticesTest {
    private val written = mutableListOf<ByteArray>()
    private val shown = mutableListOf<IphoneNotice>()
    private val removed = mutableListOf<Long>()
    private val notices = IphoneNotices(written::add, shown::add, removed::add)

    private fun event(kind: Int, uid: Int, category: Int = 4, flags: Int = 0) =
        notices.source(byteArrayOf(kind.toByte(), flags.toByte(), category.toByte(), 1, uid.toByte(), 0, 0, 0))

    private fun attributes(uid: Int, app: String = "ph.telegra.Telegraph") = notices.data(
        byteArrayOf(0, uid.toByte(), 0, 0, 0, 0, app.length.toByte(), 0) + app.toByteArray() +
            byteArrayOf(1, 4, 0) + "Anna".toByteArray() + byteArrayOf(3, 2, 0) + "Hi".toByteArray(),
    )

    private fun appName(app: String, name: String) =
        notices.data(byteArrayOf(1) + app.toByteArray() + byteArrayOf(0, 0, name.length.toByte(), 0) + name.toByteArray())

    @Test fun `a new notification is asked for, its app named, and shown popping up`() {
        event(0, 5)
        attributes(5)
        appName("ph.telegra.Telegraph", "Telegram")
        assertEquals(listOf(Ancs.attributesRequest(5L).toList(), Ancs.appNameRequest("ph.telegra.Telegraph").toList()), written.map { it.toList() })
        assertEquals(listOf(IphoneNotice(5L, "Telegram", "Anna", "Hi", popup = true)), shown)
    }

    @Test fun `an app is named once`() {
        event(0, 5)
        attributes(5)
        appName("ph.telegra.Telegraph", "Telegram")
        event(0, 6)
        attributes(6)
        assertEquals(3, written.size)
        assertEquals("Telegram", shown.last().app)
    }

    @Test fun `the ones already on the iPhone and the calls are left out`() {
        event(0, 5, flags = 0x04)
        event(0, 6, category = 1)
        event(0, 7, category = 2)
        assertEquals(emptyList<ByteArray>(), written)
    }

    @Test fun `requests go one at a time`() {
        event(0, 5)
        event(0, 6)
        assertEquals(1, written.size)
        attributes(5)
        appName("ph.telegra.Telegraph", "Telegram")
        assertEquals(Ancs.attributesRequest(6L).toList(), written.last().toList())
    }

    // Delivered quietly on the iPhone (its Silent flag): no pop-up here either, only the notification center (owner, 2026-12-05).
    @Test fun `a silent notification goes to the notification center without popping up`() {
        event(0, 5, flags = 0x01)
        attributes(5)
        appName("ph.telegra.Telegraph", "Telegram")
        assertEquals(listOf(false), shown.map { it.popup })
    }

    @Test fun `a changed notification is shown again without popping up`() {
        event(0, 5)
        attributes(5)
        appName("ph.telegra.Telegraph", "Telegram")
        event(1, 5)
        attributes(5)
        assertEquals(listOf(true, false), shown.map { it.popup })
    }

    @Test fun `a shown notification the iPhone removes is taken out, one never shown is not`() {
        event(0, 5)
        attributes(5)
        appName("ph.telegra.Telegraph", "Telegram")
        event(2, 5)
        event(2, 9)
        assertEquals(listOf(5L), removed)
    }

    @Test fun `an app name that never comes leaves the app's id`() {
        event(0, 5)
        attributes(5)
        notices.stalled()
        assertEquals("ph.telegra.Telegraph", shown.single().app)
    }

    @Test fun `a removal while its request waits drops it`() {
        event(0, 5)
        event(0, 6)
        event(2, 6)
        attributes(5)
        appName("ph.telegra.Telegraph", "Telegram")
        assertEquals(listOf(5L), shown.map { it.uid })
        assertEquals(2, written.size)
    }
}
