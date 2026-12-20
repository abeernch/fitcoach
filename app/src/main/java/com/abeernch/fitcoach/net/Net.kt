package com.abeernch.fitcoach.net

import com.abeernch.fitcoach.BuildConfig
import com.abeernch.fitcoach.data.Food
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** A failed online lookup, with a message that can be shown as it is. */
class NetError(message: String) : Exception(message)

private const val USER_AGENT = "FitCoach/${BuildConfig.VERSION_NAME} (personal app; github.com/abeernch/fitcoach)"

/** Small blocking HTTP helper, always called on the IO dispatcher. */
internal object Http {
    fun request(
        url: String,
        method: String = "GET",
        headers: Map<String, String> = emptyMap(),
        body: String? = null,
        timeoutMs: Int = 20_000,
    ): Pair<Int, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = timeoutMs
            c.readTimeout = if (body != null) 90_000 else timeoutMs
            c.setRequestProperty("User-Agent", USER_AGENT)
            c.setRequestProperty("Accept", "application/json")
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (body != null) {
                c.doOutput = true
                c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            return code to text
        } catch (e: IOException) {
            throw NetError("No connection, or the service did not answer. Check the internet and try again.")
        } finally {
            c.disconnect()
        }
    }

    fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
}

/**
 * USDA FoodData Central: generic foods (Foundation, SR Legacy, survey foods). Values are per 100 g.
 * Works with the shared DEMO_KEY (a few dozen searches an hour); a free personal key raises that to 1,000.
 */
object Usda {
    const val DEMO_KEY = "DEMO_KEY"

    suspend fun search(query: String, apiKey: String?): List<Food> = withContext(Dispatchers.IO) {
        val key = apiKey?.takeIf { it.isNotBlank() } ?: DEMO_KEY
        // The documented POST form: dataType must be a JSON array, which the GET form cannot carry reliably.
        val body = JSONObject()
            .put("query", query)
            .put("pageSize", 20)
            .put("dataType", JSONArray().put("Foundation").put("SR Legacy").put("Survey (FNDDS)"))
        val (code, text) = Http.request(
            "https://api.nal.usda.gov/fdc/v1/foods/search?api_key=${Http.enc(key)}",
            method = "POST",
            headers = mapOf("Content-Type" to "application/json"),
            body = body.toString(),
        )
        when (code) {
            200 -> Unit
            429 -> throw NetError(if (key == DEMO_KEY) "USDA's shared demo key is used up for now. Add your free USDA key in Settings > Food and AI." else "USDA rate limit reached. Try again in an hour.")
            403 -> throw NetError("USDA rejected the API key. Check it in Settings > Food and AI.")
            // USDA currently answers every demo-key search with 400 "Invalid request" (checked from CI, Dec 2026).
            400 -> if (key == DEMO_KEY) throw NetError("USDA is not accepting the shared demo key. Add your free USDA key in Settings > Food and AI (sign-up takes a minute).")
                   else throw NetError("USDA search failed (HTTP 400): " + text.take(160))
            else -> throw NetError("USDA search failed (HTTP $code): " + text.take(160))
        }
        parseSearch(text)
    }

    /** Reads the foods/search response. Public so a unit test can check it on a saved response. */
    fun parseSearch(text: String): List<Food> {
        val foods = JSONObject(text).optJSONArray("foods") ?: return emptyList()
        val out = ArrayList<Food>()
        for (i in 0 until foods.length()) {
            val f = foods.getJSONObject(i)
            val n = nutrients(f.optJSONArray("foodNutrients"))
            val protein = n["protein"] ?: 0.0
            val carbs = n["carbs"] ?: 0.0
            val fat = n["fat"] ?: 0.0
            val kcal = n["kcal"] ?: (protein * 4 + carbs * 4 + fat * 9)
            if (kcal <= 0.0) continue
            out += Food(
                name = f.optString("description").lowercase().replaceFirstChar { it.uppercase() },
                servingName = "100 g",
                servingGrams = 100.0,
                kcal100 = kcal,
                protein100 = protein,
                carbs100 = carbs,
                fat100 = fat,
                fibre100 = n["fibre"] ?: 0.0,
                source = "usda",
                externalId = f.optLong("fdcId").toString(),
                note = "USDA FoodData Central, ${f.optString("dataType")}",
            )
        }
        return out
    }

    private fun nutrients(arr: JSONArray?): Map<String, Double> {
        val m = HashMap<String, Double>()
        if (arr == null) return m
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val id = o.optInt("nutrientId")
            val unit = o.optString("unitName").uppercase()
            val v = o.optDouble("value", Double.NaN)
            if (v.isNaN()) continue
            when (id) {
                1008 -> if (unit == "KCAL") m["kcal"] = v
                2047, 2048 -> if (unit == "KCAL" && "kcal" !in m) m["kcal"] = v
                1003 -> m["protein"] = v
                1005 -> m["carbs"] = v
                1004 -> m["fat"] = v
                1079 -> m["fibre"] = v
            }
        }
        return m
    }
}

/** Open Food Facts: packaged products by barcode. No key needed; at most 15 lookups a minute. */
object OpenFoodFacts {
    suspend fun byBarcode(code: String): Food? = withContext(Dispatchers.IO) {
        val clean = code.filter { it.isDigit() }
        if (clean.length < 6) throw NetError("That does not look like a barcode.")
        val url = "https://world.openfoodfacts.org/api/v2/product/$clean.json?fields=product_name,brands,nutriments,serving_size,serving_quantity"
        val (status, text) = Http.request(url)
        if (status == 404) return@withContext null
        if (status != 200) throw NetError("Open Food Facts lookup failed (HTTP $status).")
        parseProduct(clean, text)
    }

    fun parseProduct(barcode: String, text: String): Food? {
        val root = JSONObject(text)
        if (root.optInt("status", 0) != 1) return null
        val p = root.optJSONObject("product") ?: return null
        val n = p.optJSONObject("nutriments") ?: return null
        fun v(k: String) = n.optDouble(k, Double.NaN).takeIf { !it.isNaN() }
        val kcal = v("energy-kcal_100g") ?: v("energy_100g")?.let { it / 4.184 } ?: return null
        val name = listOf(p.optString("brands").split(",").firstOrNull()?.trim().orEmpty(), p.optString("product_name").trim())
            .filter { it.isNotEmpty() }.joinToString(" ").ifEmpty { "Product $barcode" }
        val servingQ = p.optDouble("serving_quantity", Double.NaN).takeIf { !it.isNaN() && it > 0 }
        return Food(
            name = name,
            servingName = p.optString("serving_size").takeIf { it.isNotBlank() && servingQ != null } ?: "100 g",
            servingGrams = servingQ ?: 100.0,
            kcal100 = kcal,
            protein100 = v("proteins_100g") ?: 0.0,
            carbs100 = v("carbohydrates_100g") ?: 0.0,
            fat100 = v("fat_100g") ?: 0.0,
            fibre100 = v("fiber_100g") ?: 0.0,
            source = "off",
            externalId = barcode,
            barcode = barcode,
            note = "Open Food Facts (label data entered by volunteers)",
        )
    }
}
