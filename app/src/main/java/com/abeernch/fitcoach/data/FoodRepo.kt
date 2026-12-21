package com.abeernch.fitcoach.data

import androidx.room.withTransaction
import com.abeernch.fitcoach.net.OpenFoodFacts
import com.abeernch.fitcoach.net.PhotoItem
import com.abeernch.fitcoach.net.Usda
import kotlinx.coroutines.flow.Flow

/** Food, meals, water and reminders. */
class FoodRepo(private val db: AppDatabase, val secrets: Secrets) {

    val recent: Flow<List<Food>> = db.food().observeRecent()
    val savedMeals: Flow<List<SavedMeal>> = db.savedMeal().observeAll()
    val reminders: Flow<List<Reminder>> = db.reminder().observeAll()

    fun dayLogs(day: Long): Flow<List<FoodLog>> = db.foodLog().observeDay(day)
    fun dayWater(day: Long): Flow<Int> = db.water().observeDay(day)
    fun totals(from: Long, to: Long): Flow<List<DayTotal>> = db.foodLog().observeTotals(from, to)

    /** Adds the built-in foods the first time, and any new ones after an update. Existing rows are kept. */
    suspend fun ensureBuiltins() {
        val list = builtinFoods()
        if (db.food().builtinCount() < list.size) db.food().insertAll(list)
    }

    suspend fun search(q: String): List<Food> = if (q.isBlank()) emptyList() else db.food().search(q.trim())

    suspend fun searchUsda(q: String): List<Food> = Usda.search(q.trim(), secrets.get(Secrets.USDA))

    /** The phone's own copy first, then Open Food Facts. Found products are kept for next time. */
    suspend fun barcode(code: String): Food? {
        val clean = code.filter { it.isDigit() }
        db.food().byBarcode(clean)?.let { return it }
        val found = OpenFoodFacts.byBarcode(clean) ?: return null
        return persist(found)
    }

    /** Saves a food from an online source (or returns the copy already saved). */
    suspend fun persist(f: Food): Food {
        if (f.id != 0L) return f
        val ext = f.externalId
        if (ext != null) db.food().byExternal(f.source, ext)?.let { return it }
        val id = db.food().insert(f)
        return if (id > 0) f.copy(id = id) else (ext?.let { db.food().byExternal(f.source, it) } ?: f)
    }

    suspend fun createCustom(name: String, servingName: String, servingGrams: Double, perServing: Totals): Food {
        val k = 100.0 / servingGrams
        val f = Food(
            name = name.trim(), servingName = servingName.ifBlank { "1 serving" }, servingGrams = servingGrams,
            kcal100 = perServing.kcal * k, protein100 = perServing.protein * k, carbs100 = perServing.carbs * k,
            fat100 = perServing.fat * k, fibre100 = perServing.fibre * k,
            source = "custom", externalId = "custom-${System.currentTimeMillis()}", note = "Added by you",
        )
        return f.copy(id = db.food().insert(f))
    }

    suspend fun logFood(food: Food, grams: Double, meal: Meal, day: Long, method: String) {
        val saved = persist(food)
        val t = saved.forGrams(grams)
        val now = System.currentTimeMillis()
        db.foodLog().insert(
            FoodLog(
                day = day, meal = meal.name, foodId = saved.id, name = saved.name, grams = grams,
                kcal = t.kcal, protein = t.protein, carbs = t.carbs, fat = t.fat, fibre = t.fibre,
                method = method, estimated = saved.source == "builtin" || saved.source == "ai", at = now,
            )
        )
        if (saved.id != 0L) db.food().markUsed(saved.id, now)
    }

    suspend fun logPhotoItems(items: List<PhotoItem>, meal: Meal, day: Long) {
        val now = System.currentTimeMillis()
        db.foodLog().insertAll(items.mapIndexed { i, it ->
            FoodLog(
                day = day, meal = meal.name, name = it.name, grams = it.grams, kcal = it.kcal, protein = it.protein,
                carbs = it.carbs, fat = it.fat, fibre = it.fibre, method = "photo", estimated = true, at = now + i,
            )
        })
    }

    /** Changes the amount of a logged item, scaling its nutrition. */
    suspend fun changeGrams(l: FoodLog, grams: Double) {
        if (l.grams <= 0) return
        val k = grams / l.grams
        db.foodLog().update(l.copy(grams = grams, kcal = l.kcal * k, protein = l.protein * k, carbs = l.carbs * k, fat = l.fat * k, fibre = l.fibre * k))
    }

    suspend fun moveTo(l: FoodLog, meal: Meal) = db.foodLog().update(l.copy(meal = meal.name))

    suspend fun delete(l: FoodLog) = db.foodLog().delete(l)

    suspend fun setFavorite(f: Food, fav: Boolean) { if (f.id != 0L) db.food().setFavorite(f.id, fav) }

    suspend fun saveMeal(name: String, logs: List<FoodLog>) {
        db.withTransaction {
            val id = db.savedMeal().insert(SavedMeal(name = name.trim(), createdAt = System.currentTimeMillis()))
            db.savedMeal().insertItems(logs.map {
                SavedMealItem(mealId = id, foodId = it.foodId, name = it.name, grams = it.grams, kcal = it.kcal, protein = it.protein,
                    carbs = it.carbs, fat = it.fat, fibre = it.fibre, estimated = it.estimated)
            })
        }
    }

    suspend fun savedMealItems(id: Long): List<SavedMealItem> = db.savedMeal().items(id)

    suspend fun logSavedMeal(m: SavedMeal, meal: Meal, day: Long) {
        val now = System.currentTimeMillis()
        val items = db.savedMeal().items(m.id)
        db.withTransaction {
            db.foodLog().insertAll(items.mapIndexed { i, it ->
                FoodLog(day = day, meal = meal.name, foodId = it.foodId, name = it.name, grams = it.grams, kcal = it.kcal,
                    protein = it.protein, carbs = it.carbs, fat = it.fat, fibre = it.fibre, method = "saved", estimated = it.estimated, at = now + i)
            })
            db.savedMeal().markUsed(m.id)
        }
    }

    suspend fun deleteSavedMeal(m: SavedMeal) {
        db.withTransaction { db.savedMeal().deleteItems(m.id); db.savedMeal().deleteMeal(m.id) }
    }

    suspend fun addWater(ml: Int, day: Long) { db.water().insert(WaterLog(day = day, ml = ml, at = System.currentTimeMillis())) }
    suspend fun undoWater(day: Long) = db.water().undoLast(day)

    suspend fun mealLogged(day: Long, meal: Meal) = db.foodLog().countMeal(day, meal.name) > 0
    suspend fun dayLogsNow(day: Long) = db.foodLog().day(day)
    suspend fun waterNow(day: Long) = db.water().day(day)

    /** Reminder settings, created from the profile's meal times the first time. */
    suspend fun ensureReminders(p: Profile): List<Reminder> {
        val have = db.reminder().all().associateBy { it.key }
        val defaults = listOf(
            Reminder(Meal.BREAKFAST.name, true, p.breakfastMin),
            Reminder(Meal.LUNCH.name, true, p.lunchMin),
            Reminder(Meal.SNACK.name, true, p.snackMin),
            Reminder(Meal.DINNER.name, true, p.dinnerMin),
            Reminder(KEY_WATER, true, 10 * 60, followUpMin = 0, intervalMin = 120, endMinute = 21 * 60),
            Reminder(KEY_WEIGH_IN, true, 7 * 60 + 30, followUpMin = 60),
            Reminder(KEY_EVENING, true, 22 * 60, followUpMin = 0),
            Reminder(KEY_MORNING, true, 7 * 60 + 45, followUpMin = 0),
            Reminder(KEY_WEEKLY, true, 9 * 60, followUpMin = 0, days = 1),
        )
        val missing = defaults.filter { it.key !in have }
        if (missing.isNotEmpty()) db.reminder().saveAll(missing)
        return db.reminder().all()
    }

    suspend fun saveReminder(r: Reminder) = db.reminder().save(r)
    suspend fun reminder(key: String) = db.reminder().get(key)
    suspend fun allReminders() = db.reminder().all()

    companion object {
        const val KEY_WATER = "WATER"
        const val KEY_WEIGH_IN = "WEIGH_IN"
        const val KEY_EVENING = "EVENING"
        const val KEY_MORNING = "MORNING"
        /** Mondays: last week's report. */
        const val KEY_WEEKLY = "WEEKLY"
    }
}
