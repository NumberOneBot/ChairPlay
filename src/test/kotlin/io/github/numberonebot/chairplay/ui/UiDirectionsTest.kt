package io.github.numberonebot.chairplay.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** POST directions: another app's destination, from the API to the controls. */
class UiDirectionsTest : UiControllerFixture() {
    private val api = FakeUiApi()

    private fun post(vararg body: Pair<String, Any?>) = postRoute(api, "directions", mapOf(*body)).first

    @Test
    fun `a place on the earth is taken, and refused without an iPhone`() {
        assertTrue("directions" in POST_ROUTES)
        assertEquals(200, post("latitude" to 50.3447, "longitude" to -6.5))
        api.directed = false
        assertEquals(409, post("latitude" to -90, "longitude" to 180))
        assertEquals(listOf("directions 50.3447 -6.5", "directions -90.0 180.0"), api.calls)
    }

    @Test
    fun `no place, or one off the earth, is a bad request`() {
        assertEquals(400, post("latitude" to 50.3))
        assertEquals(400, post("latitude" to "50", "longitude" to 6))
        assertEquals(400, post("latitude" to 90.1, "longitude" to 6))
        assertEquals(400, post("latitude" to 50, "longitude" to -180.1))
        assertEquals(emptyList<String>(), api.calls)
    }

    @Test
    fun `directions go to the controls`() {
        val controls = FakeControls()

        assertTrue(controller(controls = controls).directions(50.5, 7.0))

        assertEquals(listOf("directions 50.5 7.0"), controls.calls)
        assertFalse(controller().directions(50.5, 7.0))
    }
}
