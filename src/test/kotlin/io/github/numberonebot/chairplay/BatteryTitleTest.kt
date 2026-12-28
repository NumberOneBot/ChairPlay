package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.data.BatteryChargingState
import io.github.numberonebot.chairplay.data.Communications
import io.github.numberonebot.chairplay.data.Power
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The iPhone's battery in the CarPlay window's title, its percent and a bolt on the charger, and its signal.
 *
 * The title's wording may change, so these check only which facts it carries.
 */
class BatteryTitleTest {
    private val bolt = "⚡"

    private fun facts(power: Power) = batteryNotice(power)!!.let { Pair(Regex("\\d+").find(it)?.value?.toInt(), bolt in it) }

    @Test fun `the percent, with a bolt while charging or charged`() {
        assertEquals(Pair(85, false), facts(Power(chargeLevel = 85, chargingState = BatteryChargingState.DISABLED)))
        assertEquals(Pair(85, true), facts(Power(chargeLevel = 85, chargingState = BatteryChargingState.CHARGING)))
        assertEquals(Pair(100, true), facts(Power(chargeLevel = 104, chargingState = BatteryChargingState.CHARGED)))
    }

    // The iPhone reports the charger first and starts charging about 20 s later.
    @Test fun `a bolt as soon as the charger is connected`() {
        assertEquals(Pair(85, true), facts(Power(chargeLevel = 85, externalChargerConnected = true)))
        assertEquals(Pair(85, false), facts(Power(chargeLevel = 85, externalChargerConnected = false)))
    }

    // Unplugged at 100 %, the iPhone reports only the charger; its state stays charged.
    @Test fun `no bolt once the charger is gone, whatever the state left behind`() {
        assertEquals(
            Pair(100, false),
            facts(Power(chargeLevel = 100, chargingState = BatteryChargingState.CHARGED, externalChargerConnected = false)),
        )
        assertEquals(Pair(85, false), facts(Power(chargeLevel = 85, chargingState = BatteryChargingState.CHARGING, externalChargerConnected = false)))
    }

    @Test fun `the signal has no more bars than the four the iPhone draws`() {
        assertEquals(listOf(0, 1, 2, 3, 4, 4), (0..5).map { Communications(signalStrength = it).signalBars })
        assertNull(Communications().signalBars)
    }

    // The iPhone counts its bars from 0 to 4.
    @Test fun `each signal reads its own way, and an unknown one adds nothing`() {
        assertNull(signalNotice(null))
        assertEquals(5, (0..4).map { signalNotice(it)!! }.toSet().size)
    }

    @Test fun `nothing before the iPhone has told its charge`() {
        assertNull(batteryNotice(null))
        assertNull(batteryNotice(Power(chargingState = BatteryChargingState.CHARGING)))
    }
}
