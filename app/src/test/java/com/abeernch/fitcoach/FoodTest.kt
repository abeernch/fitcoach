package com.abeernch.fitcoach

import com.abeernch.fitcoach.backup.Backup
import com.abeernch.fitcoach.backup.BackupError
import com.abeernch.fitcoach.data.FoodLog
import com.abeernch.fitcoach.data.Reminder
import com.abeernch.fitcoach.data.builtinFoods
import com.abeernch.fitcoach.data.forGrams
import com.abeernch.fitcoach.data.totals
import com.abeernch.fitcoach.net.Claude
import com.abeernch.fitcoach.net.NetError
import com.abeernch.fitcoach.net.OpenFoodFacts
import com.abeernch.fitcoach.net.Usda
import com.abeernch.fitcoach.reminders.Reminders
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.LocalDateTime
import kotlin.math.abs

class FoodTest {

    @Test
    fun builtinFoodsAreConsistent() {
        val foods = builtinFoods()
        assertTrue(foods.size >= 80)
        assertEquals("ids are unique", foods.size, foods.map { it.externalId }.toSet().size)
        for (f in foods) {
            // Calories should roughly match 4/4/9 kcal per gram of protein, carbohydrate and fat.
            val calc = 4 * f.protein100 + 4 * f.carbs100 + 9 * f.fat100
            assertTrue("${f.name}: ${f.kcal100} vs $calc", abs(calc - f.kcal100) / f.kcal100 < 0.2)
            assertTrue(f.servingGrams > 0)
        }
        val names = foods.joinToString(" ") { (it.name + " " + it.aliases).lowercase() }
        listOf("roti", "chapati", "naan", "paratha", "daal", "sabzi", "biryani", "pulao", "karahi", "tikka", "seekh", "bbq", "haleem", "nihari", "egg", "rice", "yogurt")
            .forEach { assertTrue("missing $it", it in names) }
    }

    @Test
    fun portionScalesNutrition() {
        val roti = builtinFoods().first { it.externalId == "roti" }
        val two = roti.forGrams(80.0)
        assertEquals(297.0 * 0.8, two.kcal, 1e-9)
        val logs = listOf(
            FoodLog(day = 1, meal = "LUNCH", name = "a", grams = 1.0, kcal = 100.0, protein = 10.0, carbs = 5.0, fat = 2.0, fibre = 1.0, method = "quick", estimated = false, at = 0),
            FoodLog(day = 1, meal = "LUNCH", name = "b", grams = 1.0, kcal = 50.0, protein = 1.0, carbs = 5.0, fat = 2.0, fibre = 0.0, method = "quick", estimated = false, at = 0),
        )
        val t = logs.totals()
        assertEquals(150.0, t.kcal, 1e-9)
        assertEquals(11.0, t.protein, 1e-9)
    }

    @Test
    fun usdaSearchResponseIsRead() {
        val json = """{"foods":[
            {"fdcId":171287,"description":"EGG, WHOLE, RAW, FRESH","dataType":"SR Legacy","foodNutrients":[
              {"nutrientId":1008,"unitName":"KCAL","value":143},{"nutrientId":1003,"unitName":"G","value":12.6},
              {"nutrientId":1005,"unitName":"G","value":0.72},{"nutrientId":1004,"unitName":"G","value":9.51}]},
            {"fdcId":1,"description":"Mystery","dataType":"Foundation","foodNutrients":[
              {"nutrientId":2047,"unitName":"KCAL","value":200},{"nutrientId":1003,"unitName":"G","value":10},{"nutrientId":1079,"unitName":"G","value":3}]},
            {"fdcId":2,"description":"No energy","foodNutrients":[]}]}"""
        val r = Usda.parseSearch(json)
        assertEquals(2, r.size)
        assertEquals("Egg, whole, raw, fresh", r[0].name)
        assertEquals(143.0, r[0].kcal100, 1e-9)
        assertEquals("171287", r[0].externalId)
        assertEquals(200.0, r[1].kcal100, 1e-9)
        assertEquals(3.0, r[1].fibre100, 1e-9)
    }

    @Test
    fun openFoodFactsProductIsRead() {
        val json = """{"status":1,"product":{"product_name":"Hazelnut spread","brands":"Nutella,Ferrero","serving_size":"15 g","serving_quantity":15,
            "nutriments":{"energy-kcal_100g":539,"proteins_100g":6.3,"carbohydrates_100g":57.5,"fat_100g":30.9,"fiber_100g":0}}}"""
        val f = OpenFoodFacts.parseProduct("3017620422003", json)
        assertNotNull(f)
        assertEquals("Nutella Hazelnut spread", f!!.name)
        assertEquals(15.0, f.servingGrams, 1e-9)
        assertEquals(539.0, f.kcal100, 1e-9)
        assertEquals("3017620422003", f.barcode)
        assertNull(OpenFoodFacts.parseProduct("1", """{"status":0}"""))
    }

    @Test
    fun claudePhotoReplyIsRead() {
        val reply = "Here you go:\n```json\n{\"items\":[{\"name\":\"Chicken biryani\",\"grams\":320,\"kcal\":560,\"protein_g\":28,\"carbs_g\":64,\"fat_g\":21,\"fibre_g\":3,\"confidence\":\"medium\",\"note\":\"\"}],\"notes\":\"Raita not counted\"}\n```"
        val e = Claude.parsePhoto(reply)
        assertEquals(1, e.items.size)
        assertEquals("Chicken biryani", e.items[0].name)
        assertEquals(320.0, e.items[0].grams, 1e-9)
        assertEquals("Raita not counted", e.notes)
        try { Claude.parsePhoto("Sorry, I can't see food."); fail() } catch (_: NetError) { }
    }

    @Test
    fun reminderNextTime() {
        val breakfast = Reminder("BREAKFAST", true, 8 * 60)
        val mon7 = LocalDateTime.of(2026, 12, 21, 7, 0) // a Monday
        assertEquals(LocalDateTime.of(2026, 12, 21, 8, 0), Reminders.nextTime(breakfast, mon7))
        assertEquals(LocalDateTime.of(2026, 12, 22, 8, 0), Reminders.nextTime(breakfast, mon7.withHour(9)))
        // Weekdays only: Saturday morning moves to Monday.
        val weekdays = breakfast.copy(days = 0b0011111)
        assertEquals(LocalDateTime.of(2026, 12, 28, 8, 0), Reminders.nextTime(weekdays, LocalDateTime.of(2026, 12, 26, 7, 0)))
        // Water every 2 h from 10:00 to 21:00: 10, 12, ..., 20.
        val water = Reminder("WATER", true, 10 * 60, intervalMin = 120, endMinute = 21 * 60)
        assertEquals(LocalDateTime.of(2026, 12, 21, 14, 0), Reminders.nextTime(water, mon7.withHour(12).withMinute(30)))
        assertEquals(LocalDateTime.of(2026, 12, 22, 10, 0), Reminders.nextTime(water, mon7.withHour(20).withMinute(30)))
        assertNull(Reminders.nextTime(breakfast.copy(days = 0), mon7))
    }

    @Test
    fun backupEncryptsAndRejectsWrongPassword() {
        val data = "{\"hello\":\"world\"}".toByteArray()
        val sealed = Backup.encrypt(data, "correct horse".toCharArray())
        assertTrue(String(sealed, Charsets.ISO_8859_1).startsWith("FCBK1"))
        assertTrue("payload not visible", !String(sealed, Charsets.ISO_8859_1).contains("hello"))
        assertArrayEquals(data, Backup.decrypt(sealed, "correct horse".toCharArray()))
        try { Backup.decrypt(sealed, "wrong".toCharArray()); fail() } catch (_: BackupError) { }
        try { Backup.decrypt("not a backup".toByteArray(), "x".toCharArray()); fail() } catch (_: BackupError) { }
    }
}
