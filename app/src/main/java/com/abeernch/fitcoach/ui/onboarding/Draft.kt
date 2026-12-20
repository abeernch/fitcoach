package com.abeernch.fitcoach.ui.onboarding

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.abeernch.fitcoach.data.Measurement
import com.abeernch.fitcoach.data.Profile
import com.abeernch.fitcoach.data.joinList
import com.abeernch.fitcoach.data.splitList
import com.abeernch.fitcoach.domain.Units
import java.time.LocalDate
import java.util.Locale

val EQUIPMENT = listOf(
    "dumbbells" to "Dumbbells", "barbell" to "Barbell & plates", "rack" to "Squat rack", "bench" to "Adjustable bench",
    "cable" to "Cable machine", "latpulldown" to "Lat pulldown", "legpress" to "Leg press", "smith" to "Smith machine",
    "machines" to "Weight machines", "pullupbar" to "Pull-up bar", "dipstation" to "Dip station", "kettlebells" to "Kettlebells",
    "bands" to "Resistance bands", "treadmill" to "Treadmill", "bike" to "Stationary bike", "rower" to "Rowing machine",
    "elliptical" to "Elliptical",
)

val CUISINES = listOf(
    "pakistani" to "Pakistani", "western" to "Western", "chinese" to "Chinese", "middle_eastern" to "Middle Eastern",
    "turkish" to "Turkish", "italian" to "Italian", "thai" to "Thai", "fast_food" to "Fast food",
)

val GOALS = listOf(
    "FAT_LOSS" to "Fat loss", "MUSCLE" to "Keep muscle and strength", "STAMINA" to "Fitness and stamina", "RUNNING" to "Running performance",
)

/**
 * What the person has typed in onboarding, kept as text until it is saved. Units follow [metric]:
 * switching units converts the numbers already typed.
 */
class Draft(start: Profile, firstMeasurement: Measurement?) {
    var metric by mutableStateOf(start.metric)
    var name by mutableStateOf(start.name)
    var age by mutableStateOf(if (start.heightCm > 0) (LocalDate.now().year - start.birthYear).toString() else "")
    var sex by mutableStateOf(start.sex)
    var height by mutableStateOf(len(start.heightCm, start.metric))
    var weight by mutableStateOf(wt(start.startWeightKg, start.metric))
    var target by mutableStateOf(wt(start.targetWeightKg, start.metric))
    var weeks by mutableStateOf(if (start.heightCm > 0) start.timelineWeeks.toString() else "16")
    var bodyFat by mutableStateOf(start.knownBodyFatPct?.let { Units.round1(it) } ?: "")

    var waist by mutableStateOf(len(firstMeasurement?.waist, start.metric))
    var chest by mutableStateOf(len(firstMeasurement?.chest, start.metric))
    var neck by mutableStateOf(len(firstMeasurement?.neck, start.metric))
    var armL by mutableStateOf(len(firstMeasurement?.armLeft, start.metric))
    var armR by mutableStateOf(len(firstMeasurement?.armRight, start.metric))
    var thighL by mutableStateOf(len(firstMeasurement?.thighLeft, start.metric))
    var thighR by mutableStateOf(len(firstMeasurement?.thighRight, start.metric))
    var hips by mutableStateOf(len(firstMeasurement?.hips, start.metric))

    var experience by mutableStateOf(start.experience)
    var gymHistory by mutableStateOf(start.gymHistory)
    var routine by mutableStateOf(start.currentRoutine)
    var lifestyle by mutableStateOf(start.lifestyle)
    var steps by mutableStateOf(start.avgSteps.toString())
    var gymDays by mutableIntStateOf(start.gymDays)
    var gymMinutes by mutableStateOf(start.gymMinutes.toString())
    var runDays by mutableIntStateOf(start.runDays)
    var runKm by mutableStateOf(if (start.runKmPerWeek > 0) Units.round1(start.runKmPerWeek) else "")
    var best5k by mutableStateOf(start.best5kSeconds?.let { "%d:%02d".format(Locale.US, it / 60, it % 60) } ?: "")
    var runningGoal by mutableStateOf(start.runningGoal)

    var injuries by mutableStateOf(start.injuries)
    var limitations by mutableStateOf(start.limitations)
    var conditions by mutableStateOf(start.conditions)
    var medications by mutableStateOf(start.medications)

    var equipment by mutableStateOf(start.equipment.splitList().toSet())

    var cuisines by mutableStateOf(start.cuisines.splitList().toSet().ifEmpty { setOf("pakistani", "western") })
    var halal by mutableStateOf(start.halal)
    var dietStyle by mutableStateOf(start.dietStyle)
    var allergies by mutableStateOf(start.allergies)
    var dislikes by mutableStateOf(start.dislikes)
    var restrictions by mutableStateOf(start.restrictions)
    var breakfast by mutableStateOf(clock(start.breakfastMin))
    var lunch by mutableStateOf(clock(start.lunchMin))
    var snack by mutableStateOf(clock(start.snackMin))
    var dinner by mutableStateOf(clock(start.dinnerMin))

    var primaryGoal by mutableStateOf(start.primaryGoal)
    var priorities by mutableStateOf(start.priorities.splitList().toSet().ifEmpty { setOf("FAT_LOSS", "MUSCLE") })

    private val base = start

    /** Converts every typed length and weight when the unit switch is flipped. */
    fun switchUnits(toMetric: Boolean) {
        if (toMetric == metric) return
        fun cw(s: String) = Units.parse(s)?.let { Units.round1(Units.kgToDisplay(Units.displayToKg(it, metric), toMetric)) } ?: s
        fun cl(s: String) = Units.parse(s)?.let { Units.round1(Units.cmToDisplay(Units.displayToCm(it, metric), toMetric)) } ?: s
        weight = cw(weight); target = cw(target)
        height = cl(height); waist = cl(waist); chest = cl(chest); neck = cl(neck)
        armL = cl(armL); armR = cl(armR); thighL = cl(thighL); thighR = cl(thighR); hips = cl(hips)
        metric = toMetric
    }

    fun heightCm() = Units.parse(height)?.let { Units.displayToCm(it, metric) }
    fun weightKg() = Units.parse(weight)?.let { Units.displayToKg(it, metric) }
    fun targetKg() = Units.parse(target)?.let { Units.displayToKg(it, metric) }
    private fun cm(s: String) = Units.parse(s)?.let { Units.displayToCm(it, metric) }

    /** Problems on the "About you" step, in the order they appear. Empty when it can be saved. */
    fun personalErrors(): List<String> {
        val e = mutableListOf<String>()
        val a = age.toIntOrNull()
        if (a == null || a !in 16..90) e += "Age must be between 16 and 90."
        val h = heightCm()
        if (h == null || h !in 120.0..230.0) e += "Height looks wrong (120 to 230 cm)."
        val w = weightKg()
        if (w == null || w !in 35.0..300.0) e += "Current weight looks wrong."
        val t = targetKg()
        if (t == null || t !in 35.0..300.0) e += "Target weight looks wrong."
        if (w != null && t != null && t > w) e += "This app plans weight loss: the target should be below the current weight."
        val wk = weeks.toIntOrNull()
        if (wk == null || wk !in 1..104) e += "Timeline must be 1 to 104 weeks."
        return e
    }

    fun trainingErrors(): List<String> {
        val e = mutableListOf<String>()
        if (steps.toIntOrNull() == null) e += "Average daily steps must be a whole number."
        val m = gymMinutes.toIntOrNull()
        if (m == null || m !in 15..180) e += "Session length must be 15 to 180 minutes."
        if (runKm.isNotBlank() && Units.parse(runKm) == null) e += "Weekly running distance must be a number."
        if (best5k.isNotBlank() && parseClock(best5k) == null) e += "Write the 5K time as minutes:seconds, for example 27:30."
        return e
    }

    fun foodErrors(): List<String> =
        listOf(breakfast, lunch, snack, dinner).filter { parseClock(it) == null }.map { "Meal times use 24-hour hh:mm, for example 13:30." }.take(1)

    fun measurement(): Measurement? {
        val m = Measurement(
            day = 0, waist = cm(waist), chest = cm(chest), neck = cm(neck), armLeft = cm(armL), armRight = cm(armR),
            thighLeft = cm(thighL), thighRight = cm(thighR), hips = cm(hips), bodyFatPct = Units.parse(bodyFat),
            note = "Onboarding",
        )
        val any = listOf(m.waist, m.chest, m.neck, m.armLeft, m.armRight, m.thighLeft, m.thighRight, m.hips, m.bodyFatPct).any { it != null }
        return if (any) m else null
    }

    fun toProfile(): Profile = base.copy(
        name = name.trim(),
        birthYear = LocalDate.now().year - (age.toIntOrNull() ?: 30),
        sex = sex,
        heightCm = heightCm() ?: base.heightCm,
        startWeightKg = if (base.onboarded) base.startWeightKg else (weightKg() ?: base.startWeightKg),
        targetWeightKg = targetKg() ?: base.targetWeightKg,
        timelineWeeks = weeks.toIntOrNull() ?: base.timelineWeeks,
        knownBodyFatPct = Units.parse(bodyFat),
        experience = experience,
        gymHistory = gymHistory.trim(),
        currentRoutine = routine.trim(),
        lifestyle = lifestyle,
        avgSteps = steps.toIntOrNull() ?: base.avgSteps,
        gymDays = gymDays,
        gymMinutes = gymMinutes.toIntOrNull() ?: base.gymMinutes,
        runDays = runDays,
        runKmPerWeek = Units.parse(runKm) ?: 0.0,
        runningGoal = runningGoal.trim(),
        best5kSeconds = parseClock(best5k),
        injuries = injuries.trim(),
        limitations = limitations.trim(),
        conditions = conditions.trim(),
        medications = medications.trim(),
        equipment = equipment.toList().joinList(),
        cuisines = cuisines.toList().joinList(),
        halal = halal,
        dietStyle = dietStyle.trim(),
        allergies = allergies.trim(),
        dislikes = dislikes.trim(),
        restrictions = restrictions.trim(),
        breakfastMin = parseClock(breakfast) ?: base.breakfastMin,
        lunchMin = parseClock(lunch) ?: base.lunchMin,
        snackMin = parseClock(snack) ?: base.snackMin,
        dinnerMin = parseClock(dinner) ?: base.dinnerMin,
        primaryGoal = primaryGoal,
        priorities = priorities.toList().joinList(),
        metric = metric,
    )

    companion object {
        private fun wt(kg: Double, metric: Boolean) = if (kg > 0) Units.round1(Units.kgToDisplay(kg, metric)) else ""
        private fun len(cm: Double?, metric: Boolean) = if (cm != null && cm > 0) Units.round1(Units.cmToDisplay(cm, metric)) else ""
        fun clock(min: Int) = "%02d:%02d".format(Locale.US, min / 60, min % 60)

        /** "mm:ss" or "hh:mm" to total units (seconds or minutes). Null if it is not that shape. */
        fun parseClock(s: String): Int? {
            val parts = s.trim().split(":")
            if (parts.size != 2) return null
            val a = parts[0].toIntOrNull() ?: return null
            val b = parts[1].toIntOrNull() ?: return null
            if (a < 0 || b !in 0..59) return null
            return a * 60 + b
        }
    }
}
