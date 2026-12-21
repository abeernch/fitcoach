package com.abeernch.fitcoach

import com.abeernch.fitcoach.domain.Adaptive
import com.abeernch.fitcoach.domain.AdaptiveInputs
import com.abeernch.fitcoach.domain.Periods
import com.abeernch.fitcoach.domain.ReportRules
import com.abeernch.fitcoach.domain.ReportStats
import com.abeernch.fitcoach.domain.Sex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CoachTest {
    private fun inputs(
        logged: List<Double> = List(18) { 2300.0 },
        rate: Double? = -0.9,
        current: Int = 2100,
        formula: Int = 2800,
        weighIns: Int = 15,
    ) = AdaptiveInputs(Sex.MALE, 105.0, 98.0, 16, formula, current, logged, 21, weighIns, rate)

    @Test fun dataShowsHigherBurn_raisesTarget() {
        // 2,300 a day while losing 0.9 kg a week: 2,300 + 990 = 3,290 burned. Limited to 3,360 (formula + 20%),
        // not needed here. Average with the formula: (2,800 + 3,290) / 2 = 3,045.
        val p = Adaptive.evaluate(inputs())
        assertNotNull(p)
        p!!
        assertTrue(p.basedOnData)
        assertEquals(3290, p.impliedTdee)
        assertEquals(3045, p.usedTdee)
        assertTrue(p.change > 0)
        assertTrue(p.change <= Adaptive.MAX_STEP)
    }

    @Test fun incompleteDaysAreIgnored() {
        // Mostly half-logged days: under 800 kcal they do not count, so the formula is used instead.
        val logs = List(10) { 600.0 } + List(8) { 2300.0 }
        val p = Adaptive.evaluate(inputs(logged = logs, current = 2100, formula = 2800))
        if (p != null) assertFalse(p.basedOnData)
    }

    @Test fun noChangeWhenFormulaMatchesCurrent() {
        // Not enough data, and the target already matches the formula at this weight.
        val formula = 2800
        val plannedCalories = com.abeernch.fitcoach.domain.Goals.plan(
            com.abeernch.fitcoach.domain.GoalInputs(Sex.MALE, 105.0, 98.0, 16, formula)
        ).calories
        assertNull(Adaptive.evaluate(inputs(logged = List(5) { 2000.0 }, current = plannedCalories, formula = formula)))
    }

    @Test fun stepIsCapped() {
        val p = Adaptive.evaluate(inputs(current = 1600))!!
        assertEquals(Adaptive.MAX_STEP, p.change)
        assertTrue(p.reasons.any { "limited" in it })
    }

    @Test fun neverBelowFloor() {
        // Gaining on little food (likely under-logging): the implied burn is low, but the floor holds.
        val p = Adaptive.evaluate(inputs(logged = List(18) { 1200.0 }, rate = 0.3, current = 1600, formula = 2000))
        if (p != null) assertTrue(p.calories >= 1500)
    }

    @Test fun weeksRunMondayToSunday() {
        val wed = LocalDate.of(2026, 12, 23)
        val thisWeek = Periods.week(0, wed)
        assertEquals(LocalDate.of(2026, 12, 21).toEpochDay(), thisWeek.start)
        assertEquals(wed.toEpochDay(), thisWeek.end)
        assertFalse(thisWeek.complete)
        val last = Periods.week(-1, wed)
        assertEquals(7, last.days)
        assertTrue(last.complete)
        val month = Periods.month(-1, wed)
        assertEquals(30, month.days) // November
        assertEquals("November 2026", month.label)
    }

    @Test fun reportRulesNameTheNumbers() {
        val s = ReportStats(
            days = 7, weightStart = 105.0, weightEnd = 104.3, loggedDays = 3, avgKcal = 2600.0, targetKcal = 2100,
            avgProtein = 120.0, targetProtein = 196, gymDone = 2, gymPlanned = 3, avgSleepH = 6.2,
        )
        val focus = ReportRules.focus(s, null, 0.7)
        assertTrue(focus.any { "3 of 7 days" in it })
        assertTrue(focus.any { "120 g of 196 g" in it })
        assertTrue(focus.size <= 4)
        val good = ReportRules.highlights(s, null, 0.7)
        assertTrue(good.any { "down 0.70 kg" in it && "on plan" in it })
        // One day into a week: the change is reported, but no weekly rate is made up from it.
        val oneDay = ReportRules.highlights(s.copy(days = 1, weightEnd = 104.9), null, 0.7)
        assertTrue(oneDay.any { it == "Trend weight down 0.10 kg so far." })
    }
}
