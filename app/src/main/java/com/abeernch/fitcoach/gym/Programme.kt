package com.abeernch.fitcoach.gym

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** One exercise in a planned session. */
data class SlotPlan(
    val pattern: Pattern,
    val exerciseId: String,
    val sets: Int,
    val repMin: Int,
    val repMax: Int,
    val restSec: Int,
    /** Why this exercise was picked over others for the pattern, when it was not the first choice. */
    val note: String = "",
)

data class DayPlan(val name: String, val weekday: Int, val slots: List<SlotPlan>)

data class ProgrammeInputs(
    val gymDays: List<Int>,
    val minutes: Int,
    val experience: String,
    val equipment: Set<String>,
    val avoid: Set<Stress>,
    /** Per exercise: positive = preferred (chosen in swaps), negative = avoided. */
    val preference: Map<String, Int> = emptyMap(),
)

data class ProgrammeResult(val split: String, val days: List<DayPlan>, val notes: List<String>)

/**
 * Builds the weekly gym programme from patterns.
 *
 * Split by days a week: 1 to 3 days full body, 4 days upper/lower, 5 to 6 days push/pull/legs. Each session is
 * a list of patterns in priority order; patterns are added until the session's estimated time fills the
 * minutes available. For each pattern the best exercise is picked: possible with the equipment, not loading
 * an injured joint, the person's preferences, then compound before bodyweight. Repeated patterns in a week get
 * different exercises for variety.
 *
 * Volume and intensity suit a fat-loss phase while keeping muscle: about 3 hard sets per exercise, 6 to 15
 * reps, 1 to 3 reps in reserve. Strength is kept by keeping the loads, not by adding volume.
 */
object ProgrammeBuilder {
    private val FULL_A = listOf(Pattern.SQUAT, Pattern.H_PUSH, Pattern.H_PULL, Pattern.HINGE, Pattern.SIDE_DELT, Pattern.BICEPS, Pattern.CORE_STABLE, Pattern.CALVES)
    private val FULL_B = listOf(Pattern.HINGE, Pattern.V_PUSH, Pattern.V_PULL, Pattern.LUNGE, Pattern.TRICEPS, Pattern.REAR_DELT, Pattern.CORE_FLEX, Pattern.CALVES)
    private val FULL_C = listOf(Pattern.SQUAT, Pattern.H_PUSH, Pattern.V_PULL, Pattern.HAM_ISO, Pattern.H_PULL, Pattern.CHEST_ISO, Pattern.BICEPS, Pattern.TRICEPS)
    private val UPPER_A = listOf(Pattern.H_PUSH, Pattern.V_PULL, Pattern.V_PUSH, Pattern.H_PULL, Pattern.SIDE_DELT, Pattern.BICEPS, Pattern.TRICEPS)
    private val LOWER_A = listOf(Pattern.SQUAT, Pattern.HINGE, Pattern.LUNGE, Pattern.HAM_ISO, Pattern.CALVES, Pattern.CORE_STABLE)
    private val UPPER_B = listOf(Pattern.V_PUSH, Pattern.H_PULL, Pattern.H_PUSH, Pattern.V_PULL, Pattern.REAR_DELT, Pattern.TRICEPS, Pattern.BICEPS)
    private val LOWER_B = listOf(Pattern.HINGE, Pattern.SQUAT, Pattern.QUAD_ISO, Pattern.GLUTE, Pattern.CALVES, Pattern.CORE_FLEX)
    private val PUSH = listOf(Pattern.H_PUSH, Pattern.V_PUSH, Pattern.CHEST_ISO, Pattern.SIDE_DELT, Pattern.TRICEPS, Pattern.CORE_STABLE)
    private val PULL = listOf(Pattern.V_PULL, Pattern.H_PULL, Pattern.REAR_DELT, Pattern.BICEPS, Pattern.CORE_FLEX)
    private val LEGS = listOf(Pattern.SQUAT, Pattern.HINGE, Pattern.LUNGE, Pattern.HAM_ISO, Pattern.CALVES)

    fun build(i: ProgrammeInputs): ProgrammeResult {
        val days = i.gymDays.sorted()
        val notes = mutableListOf<String>()
        val (split, templates) = when (days.size) {
            0 -> return ProgrammeResult("No gym days", emptyList(), listOf("Pick gym days in your profile to get a programme."))
            1 -> "Full body" to listOf("Full body" to FULL_A)
            2 -> "Full body A/B" to listOf("Full body A" to FULL_A, "Full body B" to FULL_B)
            3 -> "Full body A/B/C" to listOf("Full body A" to FULL_A, "Full body B" to FULL_B, "Full body C" to FULL_C)
            4 -> "Upper/lower" to listOf("Upper A" to UPPER_A, "Lower A" to LOWER_A, "Upper B" to UPPER_B, "Lower B" to LOWER_B)
            else -> "Push/pull/legs" to (0 until days.size).map { k -> listOf("Push" to PUSH, "Pull" to PULL, "Legs" to LEGS)[k % 3] }
        }
        val used = mutableMapOf<Pattern, Int>()
        val skipped = mutableSetOf<Pattern>()
        val plans = days.mapIndexed { idx, weekday ->
            val (name, patterns) = templates[idx % templates.size]
            var minutesLeft = i.minutes - 8 // warm-up
            val slots = ArrayList<SlotPlan>()
            for ((pos, p) in patterns.withIndex()) {
                val occurrence = used.getOrDefault(p, 0)
                val pick = pick(p, i, occurrence) ?: run { skipped += p; null } ?: continue
                val (ex, note) = pick
                val main = pos < 2 && ex.kind == Kind.COMPOUND
                val sets = when {
                    i.experience == "BEGINNER" && ex.kind != Kind.COMPOUND -> 2
                    else -> 3
                }
                val (lo, hi) = when {
                    ex.kind == Kind.BODYWEIGHT && p in setOf(Pattern.CORE_STABLE) -> 30 to 60
                    ex.kind == Kind.BODYWEIGHT -> 8 to 15
                    main && i.experience != "BEGINNER" -> 6 to 10
                    ex.kind == Kind.COMPOUND -> 8 to 12
                    else -> 10 to 15
                }
                val rest = when { main -> 150; ex.kind == Kind.COMPOUND -> 120; else -> 75 }
                val cost = estimateMinutes(sets, rest)
                if (slots.size >= 4 && cost > minutesLeft) break
                minutesLeft -= cost
                slots += SlotPlan(p, ex.id, sets, lo, hi, rest, note)
                used[p] = occurrence + 1
            }
            DayPlan(name, weekday, slots)
        }
        if (skipped.isNotEmpty()) notes += "No suitable exercise for: ${skipped.joinToString { it.label.lowercase() }}. Add equipment in your profile to include it."
        if (i.avoid.isNotEmpty()) notes += "Exercises that load your ${i.avoid.joinToString { it.name.lowercase() }} are avoided where an alternative exists."
        return ProgrammeResult(split, plans, notes)
    }

    /** Minutes for an exercise: about 45 s per set, the rests, and a minute to set up. */
    fun estimateMinutes(sets: Int, restSec: Int): Int = ceil((sets * 45 + (sets - 1) * restSec + 60) / 60.0).toInt()

    /**
     * The exercise for a pattern. [occurrence] > 0 means the pattern already appeared this week, so the next
     * ranked exercise is used if there is more than one good choice.
     */
    fun pick(p: Pattern, i: ProgrammeInputs, occurrence: Int): Pair<Exercise, String>? {
        val candidates = EXERCISES.filter { it.pattern == p && it.available(i.equipment) && it.kind != Kind.CARDIO }
        if (candidates.isEmpty()) return null
        val safe = candidates.filter { (it.stress intersect i.avoid).isEmpty() }
        val pool = safe.ifEmpty { candidates }
        val ranked = pool.sortedWith(
            compareByDescending<Exercise> { i.preference[it.id] ?: 0 }
                .thenBy { kindRank(it.kind) }
                .thenBy { if (it.unilateral) 1 else 0 }
                .thenBy { EXERCISES.indexOf(it) }
        ).filter { (i.preference[it.id] ?: 0) > -2 }.ifEmpty { pool }
        val ex = ranked[occurrence % ranked.size.coerceAtMost(2)]
        val note = when {
            safe.isEmpty() && i.avoid.isNotEmpty() -> "Loads a joint you listed: use light weight and stop if it hurts."
            (i.preference[ex.id] ?: 0) > 0 -> "Chosen because you swapped to it before."
            else -> ""
        }
        return ex to note
    }

    private fun kindRank(k: Kind) = when (k) { Kind.COMPOUND -> 0; Kind.ISOLATION -> 1; Kind.BODYWEIGHT -> 2; Kind.CARDIO -> 3 }
}

/** One set as logged. Weight 0 = bodyweight. */
data class SetResult(val weightKg: Double, val reps: Int)

enum class Advice { FIRST_TIME, INCREASE, ADD_REPS, HOLD, DELOAD }

data class LoadSuggestion(val advice: Advice, val weightKg: Double?, val text: String)

/**
 * Double progression. Work inside a rep range (say 8 to 12). When every set reaches the top of the range,
 * the next session adds the exercise's load step. When sets fall well short twice in a row, the load drops
 * about 10%. Nothing increases on a day the recovery advice says to go easier.
 */
object Progression {
    fun suggest(ex: Exercise, repMin: Int, repMax: Int, last: List<SetResult>, previous: List<SetResult>?, recoveryOk: Boolean): LoadSuggestion {
        if (last.isEmpty()) {
            return if (ex.increment == 0.0) LoadSuggestion(Advice.FIRST_TIME, null, "Aim for $repMin to $repMax reps with good form.")
            else LoadSuggestion(Advice.FIRST_TIME, null, "First time: pick a weight you can lift $repMax times with 2 reps to spare.")
        }
        val w = last.maxOf { it.weightKg }
        val working = last.filter { it.weightKg >= w - 0.01 }
        val allTop = working.all { it.reps >= repMax } && working.size >= 2
        val shortNow = working.count { it.reps < repMin - 1 }
        val shortBefore = previous?.let { p -> val pw = p.maxOfOrNull { it.weightKg } ?: 0.0; p.count { it.weightKg >= pw - 0.01 && it.reps < repMin - 1 } } ?: 0
        val bestReps = working.maxOf { it.reps }
        return when {
            ex.increment == 0.0 && allTop -> LoadSuggestion(Advice.ADD_REPS, null, "You hit $repMax on every set: go for more reps, slower lowering, or a harder version.")
            ex.increment == 0.0 -> LoadSuggestion(Advice.ADD_REPS, null, "Beat last time: best was $bestReps reps.")
            !recoveryOk -> LoadSuggestion(Advice.HOLD, w, "Recovery is low today: keep ${fmt(w)} kg and aim to match last time.")
            allTop -> LoadSuggestion(Advice.INCREASE, w + ex.increment, "All sets reached $repMax last time: add ${fmt(ex.increment)} kg.")
            shortNow >= 2 && shortBefore >= 2 -> {
                val down = floor(w * 0.9 / ex.increment) * ex.increment
                LoadSuggestion(Advice.DELOAD, down.coerceAtLeast(0.0), "Fell short of $repMin reps two sessions running: drop to ${fmt(down)} kg and build back up.")
            }
            else -> LoadSuggestion(Advice.ADD_REPS, w, "Stay at ${fmt(w)} kg and add a rep or two (best set: $bestReps).")
        }
    }

    /** Epley estimate of one-rep max, used only to compare performances over time. */
    fun e1rm(weightKg: Double, reps: Int): Double = if (reps <= 0 || weightKg <= 0) 0.0 else weightKg * (1 + reps / 30.0)

    fun fmt(kg: Double): String = if (kg % 1.0 == 0.0) kg.roundToInt().toString() else "%.1f".format(java.util.Locale.US, kg)
}
