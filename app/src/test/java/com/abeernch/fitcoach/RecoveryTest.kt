package com.abeernch.fitcoach

import com.abeernch.fitcoach.domain.HeartZones
import com.abeernch.fitcoach.domain.Readiness
import com.abeernch.fitcoach.domain.Recovery
import com.abeernch.fitcoach.domain.RecoveryInputs
import com.abeernch.fitcoach.domain.Steps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecoveryTest {
    private val steadyHr = List(14) { 54 + it % 3 }
    private val steadyLoad = List(31) { if (it % 2 == 0) 60 else 0 }
    private val goodSleep = List(6) { 450 }
    private val bedtimes = List(7) { 330 } // 23:30 every night

    @Test
    fun wellRestedMeansNormalTraining() {
        val r = Recovery.assess(RecoveryInputs(460, goodSleep, bedtimes, 55, steadyHr, steadyLoad))
        assertEquals(Readiness.NORMAL, r.readiness)
        assertFalse(r.askHowYouFeel)
        assertTrue(r.reasons.any { "enough" in it })
    }

    @Test
    fun shortSleepAndHighRestingHeartRateReduceIt() {
        // Under 5 h (-2) and resting HR 9 above normal (-2) = -4: active recovery.
        val r = Recovery.assess(RecoveryInputs(290, goodSleep, bedtimes, 64, steadyHr, steadyLoad))
        assertEquals(-4, r.points)
        assertEquals(Readiness.ACTIVE_RECOVERY, r.readiness)
    }

    @Test
    fun feelingDrainedAndSoreOnTopMeansRest() {
        val r = Recovery.assess(RecoveryInputs(290, goodSleep, bedtimes, 64, steadyHr, steadyLoad, energy = 1, soreness = 5, stress = 3))
        assertEquals(Readiness.REST, r.readiness)
    }

    @Test
    fun noWatchDataAsksHowYouFeel() {
        val r = Recovery.assess(RecoveryInputs(null, emptyList(), emptyList(), null, emptyList(), emptyList()))
        assertEquals(Readiness.UNKNOWN, r.readiness)
        assertTrue(r.askHowYouFeel)
        val after = Recovery.assess(RecoveryInputs(null, emptyList(), emptyList(), null, emptyList(), emptyList(), energy = 4, soreness = 2, stress = 2))
        assertEquals(Readiness.NORMAL, after.readiness)
        assertFalse(after.askHowYouFeel)
    }

    @Test
    fun loadJumpIsNoticed() {
        val load = List(28) { 20 } + listOf(90, 90, 90)
        val r = Recovery.assess(RecoveryInputs(460, goodSleep, bedtimes, 55, steadyHr, load))
        assertEquals(-1, r.points)
        assertTrue(r.reasons.any { "Load jumped" in it })
    }

    @Test
    fun irregularBedtimesCount() {
        val messy = listOf(240, 420, 300, 480, 210, 450, 270)
        val r = Recovery.assess(RecoveryInputs(460, goodSleep, messy, 55, steadyHr, steadyLoad))
        assertTrue(r.reasons.any { "irregular" in it })
    }

    @Test
    fun heartRateZones() {
        // 10 minutes at 150 bpm with max 190 (79%: zone 3), 10 minutes at 175 (92%: zone 5), samples every 60 s.
        val samples = (0 until 10).map { it * 60L to 150 } + (10 until 20).map { it * 60L to 175 }
        val z = HeartZones.minutes(samples, 190)
        assertEquals(10.0, z[2], 1e-9)
        assertEquals(9.0 + 5.0 / 60, z[4], 1e-9) // the last sample counts 5 s
        // A 30-minute gap counts only 2 minutes.
        val gap = HeartZones.minutes(listOf(0L to 150, 1800L to 150), 190)
        assertEquals(2.0 + 5.0 / 60, gap[2], 1e-9)
        assertEquals(187, HeartZones.estimatedMax(30))
    }

    @Test
    fun stepTarget() {
        assertEquals(7000, Steps.target(emptyList(), 5000))
        assertEquals(9500, Steps.target(List(7) { 8600L }, 5000))
        assertEquals(12000, Steps.target(List(10) { 15000L }, 5000))
    }
}
