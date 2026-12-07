package io.github.numberonebot.chairplay.notifications

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * IphoneLink: what the pages show of the iPhone's Bluetooth LE side (owner, 2026-12-05): Pair's progress, Forget's
 * "pair it again", and the notifications' channel.
 */
class IphoneLinkTest {
    private var result = 0
    private var unpairs = 0
    private var changes = 0
    private val later = mutableListOf<() -> Unit>()
    private val link = IphoneLink(pair = { result }, unpair = { unpairs++ }, run = { later += it }).apply { changed = { changes++ } }

    private fun field(name: String) = link.fields()[name]

    @Test fun `Pair asks the iPhone, and paired it clears the asking and the pairing again`() {
        link.forgotten()
        assertEquals(true, link.pair())
        assertEquals("asking", field("pairing"))
        later.removeAt(0)()
        assertEquals(null, field("pairing"))
        assertEquals(false, field("pairAgain"))
    }

    @Test fun `a pairing that failed says so and keeps the pairing again`() {
        link.forgotten()
        result = 19
        link.pair()
        later.removeAt(0)()
        assertEquals("failed", field("pairing"))
        assertEquals(true, field("pairAgain"))
    }

    @Test fun `Pair pressed again while the iPhone asks starts nothing`() {
        link.pair()
        assertEquals(false, link.pair())
        assertEquals(1, later.size)
    }

    @Test fun `Forget removes the pairing on this PC`() {
        link.forgotten()
        assertEquals(1, unpairs)
        assertEquals(true, field("pairAgain"))
    }

    @Test fun `the channel's report changes the page only when it changes`() {
        link.reported("receiving")
        link.reported("receiving")
        assertEquals("receiving", field("notifications"))
        assertEquals(1, changes)
    }

    // Where the notifications are off (owner, 2026-12-06) the pages get none of it: Forget's "pair again" would keep
    // the pairing step open, as only Pair, hidden there, clears it. Forget still removes the pairing on this PC.
    @Test fun `off, the pages get nothing of it, and Forget still unpairs`() {
        val off = IphoneLink(pair = { 0 }, unpair = { unpairs++ }, run = { later += it }, shown = { false })
        off.forgotten()
        off.reported("unpaired")
        assertEquals(mapOf<String, Any?>("messages" to null), off.fields())
        assertEquals(1, unpairs)
    }

    // The messages come over the plain pairing, so the pages hear of them with the LE side or without it.
    @Test fun `the messages' state reaches the pages, each change told once`() {
        val off = IphoneLink(pair = { 0 }, unpair = {}, run = { later += it }, shown = { false })
        var told = 0
        off.changed = { told++ }

        off.messages("forbidden")
        off.messages("forbidden")

        assertEquals("forbidden", off.fields()["messages"])
        assertEquals(1, told)
    }
}
