package com.abeernch.fitcoach

import com.abeernch.fitcoach.domain.DayWeight
import com.abeernch.fitcoach.domain.Energy
import com.abeernch.fitcoach.domain.EnergyInputs
import com.abeernch.fitcoach.domain.GoalInputs
import com.abeernch.fitcoach.domain.Goals
import com.abeernch.fitcoach.domain.Lifestyle
import com.abeernch.fitcoach.domain.MacroPlanner
import com.abeernch.fitcoach.domain.Sex
import com.abeernch.fitcoach.domain.Trend
import com.abeernch.fitcoach.domain.Units
import com.abeernch.fitcoach.ui.onboarding.Draft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class CalculationsTest {

    @Test
    fun mifflinMatchesHandCalculation() {
        // 10*107 + 6.25*180 - 5*30 + 5 = 1070 + 1125 - 150 + 5 = 2050
        assertEquals(2050.0, Energy.bmrMifflin(Sex.MALE, 30, 180.0, 107.0), 1e-9)
        // 10*70 + 6.25*165 - 5*40 - 161 = 700 + 1031.25 - 200 - 161 = 1370.25
        assertEquals(1370.25, Energy.bmrMifflin(Sex.FEMALE, 40, 165.0, 70.0), 1e-9)
    }

    @Test
    fun trainingIsAddedOnceAndNetOfRest() {
        val e = Energy.estimate(EnergyInputs(Sex.MALE, 30, 180.0, 107.0, Lifestyle.DESK, 3, 80, 15.0))
        assertEquals(2050, e.bmr)
        assertEquals(2460, e.baseline) // 2050 * 1.2
        // Gym: 3 * (4 MET * 107 kg * 80/60 h) = 1712; runs: 0.9 * 107 * 15 = 1444.5; per day = 450.9
        assertEquals(451, e.trainingPerDay)
        assertEquals(2911, e.tdee)
    }

    @Test
    fun noTrainingMeansBaselineOnly() {
        val e = Energy.estimate(EnergyInputs(Sex.MALE, 30, 180.0, 107.0, Lifestyle.LIGHT, 0, 60, 0.0))
        assertEquals(0, e.trainingPerDay)
        assertEquals(e.baseline, e.tdee)
    }

    @Test
    fun goalWithinLimitsIsUsedAsAsked() {
        // 6 kg over 12 weeks = 0.5 kg/week = 550 kcal/day, under every cap.
        val p = Goals.plan(GoalInputs(Sex.MALE, 100.0, 94.0, 12, 3000))
        assertEquals(0.5, p.requestedKgPerWeek, 1e-9)
        assertEquals(550, p.deficit)
        assertEquals(2450, p.calories)
        assertEquals(12, p.weeksNeeded)
        assertTrue(p.limits.isEmpty())
    }

    @Test
    fun aggressiveGoalIsCappedAndTimelineExtended() {
        // 12 kg in 16 weeks from 107 kg asks 0.75 kg/week = 825 kcal/day; a quarter of 2911 is 727.75.
        val p = Goals.plan(GoalInputs(Sex.MALE, 107.0, 95.0, 16, 2911))
        assertEquals(728, p.deficit)
        assertEquals(2183, p.calories)
        assertTrue(p.plannedKgPerWeek < p.requestedKgPerWeek)
        assertEquals(19, p.weeksNeeded)
        assertEquals(1, p.limits.size)
    }

    @Test
    fun weeklyRateNeverAboveOnePercent() {
        val p = Goals.plan(GoalInputs(Sex.MALE, 80.0, 60.0, 4, 6000))
        assertTrue(p.plannedKgPerWeek <= 0.8 + 1e-9)
    }

    @Test
    fun calorieFloorHolds() {
        val p = Goals.plan(GoalInputs(Sex.FEMALE, 60.0, 50.0, 4, 1500))
        assertEquals(1200, p.calories)
        assertEquals(300, p.deficit)
    }

    @Test
    fun macrosAddUpToTheBudget() {
        val m = MacroPlanner.plan(2183, 107.0, 95.0)
        assertEquals(190, m.proteinG) // 2.0 g/kg of 95 kg
        assertEquals(61, m.fatG) // 25% of 2183 / 9 = 60.6
        val kcal = m.proteinG * 4 + m.carbsG * 4 + m.fatG * 9
        assertTrue("macros give $kcal kcal", abs(kcal - 2183) <= 4)
        assertEquals(31, m.fibreG) // 14 g per 1000 kcal
        assertEquals(3750, m.waterMl) // 35 ml * 107 kg = 3745, rounded to 50 ml
    }

    @Test
    fun navyBodyFatIsInTheExpectedRange() {
        // 180 cm, neck 42, waist 110: about 31 to 33% by the published equation.
        val bf = Energy.navyBodyFat(Sex.MALE, 180.0, 42.0, 110.0, null)
        assertNotNull(bf)
        assertTrue("got $bf", bf!! in 29.0..35.0)
        assertNull(Energy.navyBodyFat(Sex.MALE, 180.0, 50.0, 45.0, null))
        assertNull(Energy.navyBodyFat(Sex.FEMALE, 165.0, 33.0, 80.0, null))
    }

    @Test
    fun trendSmoothsDailyNoise() {
        val days = (0L until 28L).map { d -> DayWeight(d, 107.0 - d * 0.1 + if (d % 2 == 0L) 0.6 else -0.6) }
        val t = Trend.smooth(days)
        assertEquals(28, t.size)
        // The raw series jumps 1.2 kg day to day; the trend moves far less.
        val maxStep = t.zipWithNext { a, b -> abs(b.trend - a.trend) }.max()
        assertTrue("max trend step $maxStep", maxStep < 0.2)
        val rate = Trend.weeklyRate(t)
        assertNotNull(rate)
        assertTrue("rate $rate", rate!! < -0.3 && rate > -1.0)
    }

    @Test
    fun trendHandlesGapsAndSameDayWeighIns() {
        val t = Trend.smooth(listOf(DayWeight(0, 100.0), DayWeight(0, 102.0), DayWeight(10, 95.0)))
        assertEquals(2, t.size)
        assertEquals(101.0, t[0].trend, 1e-9)
        // After 10 days the step weight is 1 - 0.9^10 = 0.651
        assertEquals(101.0 + 0.6513215599 * (95.0 - 101.0), t[1].trend, 1e-6)
        assertNull(Trend.weeklyRate(t))
    }

    @Test
    fun unitsRoundTrip() {
        assertEquals(107.0, Units.displayToKg(Units.kgToDisplay(107.0, false), false), 1e-9)
        assertEquals(180.0, Units.displayToCm(Units.cmToDisplay(180.0, false), false), 1e-9)
        assertEquals(72.5, Units.parse(" 72,5 ")!!, 1e-9)
        assertEquals("5′ 11″", Units.heightLabel(180.34, false))
    }

    @Test
    fun clockParsing() {
        assertEquals(810, Draft.parseClock("13:30"))
        assertEquals(1950, Draft.parseClock("32:30"))
        assertNull(Draft.parseClock("13.30"))
        assertNull(Draft.parseClock("12:75"))
    }
}
