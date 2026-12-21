package com.abeernch.fitcoach.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/** The four meals of the day, in order. */
enum class Meal(val label: String) { BREAKFAST("Breakfast"), LUNCH("Lunch"), SNACK("Snack"), DINNER("Dinner") }

fun mealOf(key: String): Meal = runCatching { Meal.valueOf(key) }.getOrDefault(Meal.SNACK)

/**
 * A food that can be logged. Nutrition is per 100 g (or 100 ml for drinks).
 * [servingName] and [servingGrams] give the usual portion, so "1 roti" means 40 g.
 * Source: "builtin" (typical recipe values shipped with the app), "usda", "off" (Open Food Facts),
 * "custom" (typed in by the person) or "ai" (from a meal photo estimate).
 */
@Serializable
@Entity(
    tableName = "food",
    indices = [Index(value = ["source", "externalId"], unique = true), Index("barcode")],
)
data class Food(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val aliases: String = "",
    val servingName: String = "100 g",
    val servingGrams: Double = 100.0,
    val kcal100: Double,
    val protein100: Double,
    val carbs100: Double,
    val fat100: Double,
    val fibre100: Double = 0.0,
    val source: String,
    val externalId: String? = null,
    val barcode: String? = null,
    val favorite: Boolean = false,
    val useCount: Int = 0,
    val lastUsedAt: Long = 0,
    val note: String = "",
)

/** One item eaten. Nutrition is stored as eaten, so later edits to the food do not change history. */
@Serializable
@Entity(tableName = "food_log", indices = [Index("day")])
data class FoodLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: Long,
    val meal: String,
    val foodId: Long? = null,
    val name: String,
    val grams: Double,
    val kcal: Double,
    val protein: Double,
    val carbs: Double,
    val fat: Double,
    val fibre: Double,
    /** "search", "barcode", "photo", "saved", "custom" or "quick". */
    val method: String,
    /** True when the numbers are an estimate (AI photo or a typical recipe), not a label. */
    val estimated: Boolean,
    val at: Long,
)

@Serializable
@Entity(tableName = "saved_meal")
data class SavedMeal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long,
    val useCount: Int = 0,
)

@Serializable
@Entity(tableName = "saved_meal_item", indices = [Index("mealId")])
data class SavedMealItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mealId: Long,
    val foodId: Long? = null,
    val name: String,
    val grams: Double,
    val kcal: Double,
    val protein: Double,
    val carbs: Double,
    val fat: Double,
    val fibre: Double,
    val estimated: Boolean,
)

@Serializable
@Entity(tableName = "water", indices = [Index("day")])
data class WaterLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: Long,
    val ml: Int,
    val at: Long,
)

/**
 * One reminder's settings. [key] is a meal name, or WATER, WEIGH_IN, EVENING.
 * [minute] is minutes after midnight. Water repeats every [intervalMin] until [endMinute].
 * [followUpMin] > 0 sends one more reminder that long after, if the thing still is not logged.
 */
@Serializable
@Entity(tableName = "reminder")
data class Reminder(
    @PrimaryKey val key: String,
    val enabled: Boolean,
    val minute: Int,
    val followUpMin: Int = 45,
    val snoozeMin: Int = 15,
    val intervalMin: Int = 0,
    val endMinute: Int = 0,
    /** Days it repeats on, Monday = bit 0. 127 = every day. */
    val days: Int = 127,
)

/** Water drunk on one day. */
data class DayWater(val day: Long, val ml: Int)

/** Totals for one day, from the food log. */
data class DayTotal(val day: Long, val kcal: Double, val protein: Double, val carbs: Double, val fat: Double, val fibre: Double)

/** The sum of a list of logged items. */
data class Totals(val kcal: Double = 0.0, val protein: Double = 0.0, val carbs: Double = 0.0, val fat: Double = 0.0, val fibre: Double = 0.0) {
    operator fun plus(l: FoodLog) = Totals(kcal + l.kcal, protein + l.protein, carbs + l.carbs, fat + l.fat, fibre + l.fibre)
}

fun List<FoodLog>.totals(): Totals = fold(Totals()) { t, l -> t + l }

/** Nutrition for [grams] of a food. */
fun Food.forGrams(grams: Double): Totals {
    val f = grams / 100.0
    return Totals(kcal100 * f, protein100 * f, carbs100 * f, fat100 * f, fibre100 * f)
}
