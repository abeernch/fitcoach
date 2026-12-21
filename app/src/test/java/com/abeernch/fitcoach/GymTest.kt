package com.abeernch.fitcoach

import com.abeernch.fitcoach.domain.Readiness
import com.abeernch.fitcoach.domain.RunType
import com.abeernch.fitcoach.domain.Running
import com.abeernch.fitcoach.gym.Advice
import com.abeernch.fitcoach.gym.EXERCISES
import com.abeernch.fitcoach.gym.EXERCISE_BY_ID
import com.abeernch.fitcoach.gym.Kind
import com.abeernch.fitcoach.gym.Pattern
import com.abeernch.fitcoach.gym.ProgrammeBuilder
import com.abeernch.fitcoach.gym.ProgrammeInputs
import com.abeernch.fitcoach.gym.Progression
import com.abeernch.fitcoach.gym.SetResult
import com.abeernch.fitcoach.gym.Stress
import com.abeernch.fitcoach.gym.available
import com.abeernch.fitcoach.gym.stressesFrom
import com.abeernch.fitcoach.ui.onboarding.EQUIPMENT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GymTest {
    private val fullGym = EQUIPMENT.map { it.first }.toSet()
    private val dumbbellsOnly = setOf("dumbbells", "bench")

    @Test
    fun libraryIsConsistent() {
        assertEquals(EXERCISES.size, EXERCISES.map { it.id }.toSet().size)
        val keys = EQUIPMENT.map { it.first }.toSet()
        EXERCISES.forEach { e -> e.needs.flatten().forEach { assertTrue("${e.id} needs unknown $it", it in keys) } }
        // Every pattern used by programmes has a no-equipment or dumbbell option.
        Pattern.entries.filter { it != Pattern.CARDIO }.forEach { p ->
            assertTrue("no home option for $p", EXERCISES.any { it.pattern == p && it.available(dumbbellsOnly + "bands" + "pullupbar") })
        }
        assertTrue(EXERCISES.size >= 70)
    }

    @Test
    fun threeDaysIsFullBodyAndFitsTheTime() {
        val r = ProgrammeBuilder.build(ProgrammeInputs(listOf(0, 2, 4), 80, "INTERMEDIATE", fullGym, emptySet()))
        assertEquals("Full body A/B/C", r.split)
        assertEquals(listOf(0, 2, 4), r.days.map { it.weekday })
        r.days.forEach { d ->
            val minutes = 8 + d.slots.sumOf { ProgrammeBuilder.estimateMinutes(it.sets, it.restSec) }
            assertTrue("${d.name} takes $minutes min", minutes <= 80 + 12)
            assertTrue(d.slots.size >= 4)
            d.slots.forEach { s -> assertTrue(EXERCISE_BY_ID.getValue(s.exerciseId).available(fullGym)) }
        }
        // Main lifts first, heavier rep range.
        assertEquals(6, r.days[0].slots[0].repMin)
        // Same pattern twice in the week gets a different exercise.
        val squats = r.days.flatMap { it.slots }.filter { it.pattern == Pattern.SQUAT }.map { it.exerciseId }
        assertEquals(squats.size, squats.toSet().size)
    }

    @Test
    fun fourDaysIsUpperLowerAndFiveIsPpl() {
        assertEquals("Upper/lower", ProgrammeBuilder.build(ProgrammeInputs(listOf(0, 1, 3, 4), 60, "INTERMEDIATE", fullGym, emptySet())).split)
        assertEquals("Push/pull/legs", ProgrammeBuilder.build(ProgrammeInputs(listOf(0, 1, 2, 3, 4), 60, "INTERMEDIATE", fullGym, emptySet())).split)
    }

    @Test
    fun equipmentAndInjuriesAreRespected() {
        val r = ProgrammeBuilder.build(ProgrammeInputs(listOf(0, 2, 4), 75, "BEGINNER", dumbbellsOnly, setOf(Stress.KNEE)))
        val all = r.days.flatMap { it.slots }
        all.forEach { s ->
            val e = EXERCISE_BY_ID.getValue(s.exerciseId)
            assertTrue("${e.id} not available", e.available(dumbbellsOnly))
        }
        // Squat pattern with knee trouble and only dumbbells: goblet squat loads the knee, but it is all there is, so it is marked.
        val lunges = all.filter { it.pattern == Pattern.LUNGE }.map { it.exerciseId }
        assertTrue(lunges.all { it == "reverse_lunge" })
        // Beginners get 2 sets on isolation work.
        assertTrue(all.filter { EXERCISE_BY_ID.getValue(it.exerciseId).kind == Kind.ISOLATION }.all { it.sets == 2 })
        assertEquals(setOf(Stress.KNEE, Stress.BACK), stressesFrom("Left knee pain, lower back stiff"))
        assertTrue(stressesFrom("none").isEmpty())
    }

    @Test
    fun swapPreferencesSteerTheChoice() {
        val base = ProgrammeInputs(listOf(0, 2, 4), 80, "INTERMEDIATE", fullGym, emptySet())
        val first = ProgrammeBuilder.pick(Pattern.H_PUSH, base, 0)!!.first.id
        val liked = ProgrammeBuilder.pick(Pattern.H_PUSH, base.copy(preference = mapOf("machine_chest" to 3)), 0)!!
        assertEquals("machine_chest", liked.first.id)
        assertTrue(liked.second.isNotBlank())
        val avoided = ProgrammeBuilder.pick(Pattern.H_PUSH, base.copy(preference = mapOf(first to -2)), 0)!!.first.id
        assertTrue(avoided != first)
    }

    @Test
    fun doubleProgression() {
        val bench = EXERCISE_BY_ID.getValue("bb_bench")
        val first = Progression.suggest(bench, 6, 10, emptyList(), null, true)
        assertEquals(Advice.FIRST_TIME, first.advice); assertNull(first.weightKg)
        val top = listOf(SetResult(60.0, 10), SetResult(60.0, 10), SetResult(60.0, 10))
        val up = Progression.suggest(bench, 6, 10, top, null, true)
        assertEquals(Advice.INCREASE, up.advice); assertEquals(62.5, up.weightKg!!, 1e-9)
        assertEquals(Advice.HOLD, Progression.suggest(bench, 6, 10, top, null, false).advice)
        val mid = listOf(SetResult(60.0, 9), SetResult(60.0, 8), SetResult(60.0, 7))
        assertEquals(Advice.ADD_REPS, Progression.suggest(bench, 6, 10, mid, null, true).advice)
        val short = listOf(SetResult(60.0, 4), SetResult(60.0, 4), SetResult(60.0, 3))
        val down = Progression.suggest(bench, 6, 10, short, short, true)
        assertEquals(Advice.DELOAD, down.advice); assertEquals(52.5, down.weightKg!!, 1e-9)
        assertEquals(Advice.ADD_REPS, Progression.suggest(EXERCISE_BY_ID.getValue("pushup"), 8, 15, top, null, true).advice)
        assertEquals(80.0, Progression.e1rm(60.0, 10), 1e-9)
    }

    @Test
    fun runningPacesAndPlan() {
        // 32:30 5K = 6:30 /km. Easy 7:56 to 8:35, tempo about 6:50 to 7:01, intervals about 6:18 to 6:26.
        val p = Running.paces(32 * 60 + 30)
        assertEquals(476, p.easy.fast); assertEquals(515, p.easy.slow)
        assertEquals(410, p.threshold.fast)
        assertEquals(378, p.interval.fast)
        assertEquals("7:56 /km to 8:35 /km", p.easy.text())
        // Riegel: 10K from 25:00 5K is 52:07.
        assertEquals(3127, Running.predict(1500, 10.0))
        assertEquals(10.0, Running.weeklyKm(10.0, 1), 1e-9)
        assertEquals(11.0, Running.weeklyKm(10.0, 2), 1e-9)
        assertEquals(10.5, Running.weeklyKm(10.0, 4), 1e-9) // cut-back week: 13.31 × 0.8
        val small = Running.week(32 * 60 + 30, 12.0, 1, listOf(1, 3, 5))
        assertEquals(RunType.EASY, small.runs[0].type) // under 5 km: strides instead of a tempo session
        assertTrue("strides" in small.runs[0].detail)
        val wk = Running.week(32 * 60 + 30, 25.0, 1, listOf(1, 3, 5))
        assertEquals(listOf(RunType.QUALITY_TEMPO, RunType.EASY, RunType.LONG), wk.runs.map { it.type })
        assertTrue(wk.runs.last().km > wk.runs[1].km)
        val cut = Running.week(32 * 60 + 30, 25.0, 4, listOf(1, 3, 5))
        assertTrue(cut.cutBack); assertEquals(RunType.EASY, cut.runs[0].type)
        // Never adds running: rest drops it, reduced makes it easy.
        val tempo = wk.runs[0]
        assertEquals(0.0, Running.adjust(tempo, Readiness.REST, null, 8000, p).first.km, 1e-9)
        assertEquals(RunType.EASY, Running.adjust(tempo, Readiness.REDUCED, null, 8000, p).first.type)
        val easy = wk.runs[1]
        assertTrue(Running.adjust(easy, Readiness.NORMAL, 14000, 8000, p).first.km < easy.km)
        assertEquals(easy, Running.adjust(easy, Readiness.NORMAL, 5000, 8000, p).first)
    }
}
