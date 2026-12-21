package com.abeernch.fitcoach.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.max

/** One food the model thinks is on the plate. Every number is an estimate. */
data class PhotoItem(
    val name: String,
    val grams: Double,
    val kcal: Double,
    val protein: Double,
    val carbs: Double,
    val fat: Double,
    val fibre: Double,
    val confidence: String,
    val note: String,
)

data class PhotoEstimate(val items: List<PhotoItem>, val notes: String)

/** Claude Messages API. The key is the person's own, read from encrypted storage on the phone. */
object Claude {
    val MODELS = listOf(
        "claude-sonnet-5-5" to "Sonnet (balanced)",
        "claude-haiku-5-5" to "Haiku (fastest, cheapest)",
        "claude-opus-5-5" to "Opus (most capable)",
    )
    const val DEFAULT_MODEL = "claude-sonnet-5-5"

    suspend fun message(apiKey: String, model: String, system: String, content: JSONArray, maxTokens: Int = 1500): String =
        withContext(Dispatchers.IO) {
            val body = JSONObject()
                .put("model", model)
                .put("max_tokens", maxTokens)
                .put("system", system)
                .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", content)))
            val (code, text) = Http.request(
                "https://api.anthropic.com/v1/messages",
                method = "POST",
                headers = mapOf("x-api-key" to apiKey, "anthropic-version" to "2023-06-01", "content-type" to "application/json"),
                body = body.toString(),
            )
            if (code != 200) {
                val msg = runCatching { JSONObject(text).getJSONObject("error").getString("message") }.getOrNull()
                throw NetError(
                    when (code) {
                        401 -> "Claude rejected the API key. Check it in Settings > Food and AI."
                        429 -> "Claude's rate limit was reached. Wait a minute and try again."
                        529, 503 -> "Claude is busy right now. Try again shortly."
                        else -> "Claude request failed (HTTP $code)" + (msg?.let { ": $it" } ?: ".")
                    }
                )
            }
            val blocks = JSONObject(text).getJSONArray("content")
            buildString {
                for (i in 0 until blocks.length()) {
                    val b = blocks.getJSONObject(i)
                    if (b.optString("type") == "text") append(b.optString("text"))
                }
            }
        }

    /**
     * A conversation: [turns] are (role, text) pairs, oldest first. Turns from the same side in a row are
     * joined, and the list starts with the person, as the API requires.
     */
    suspend fun chat(apiKey: String, model: String, system: String, turns: List<Pair<String, String>>, maxTokens: Int = 1200): String =
        withContext(Dispatchers.IO) {
            val merged = mutableListOf<Pair<String, String>>()
            turns.dropWhile { it.first != "user" }.forEach { (role, text) ->
                if (merged.isNotEmpty() && merged.last().first == role) merged[merged.size - 1] = role to (merged.last().second + "\n\n" + text)
                else merged += role to text
            }
            val msgs = JSONArray()
            merged.forEach { (role, text) -> msgs.put(JSONObject().put("role", role).put("content", text)) }
            val body = JSONObject().put("model", model).put("max_tokens", maxTokens).put("system", system).put("messages", msgs)
            send(apiKey, body)
        }

    private fun send(apiKey: String, body: JSONObject): String {
        val (code, text) = Http.request(
            "https://api.anthropic.com/v1/messages",
            method = "POST",
            headers = mapOf("x-api-key" to apiKey, "anthropic-version" to "2023-06-01", "content-type" to "application/json"),
            body = body.toString(),
        )
        if (code != 200) {
            val msg = runCatching { JSONObject(text).getJSONObject("error").getString("message") }.getOrNull()
            throw NetError(
                when (code) {
                    401 -> "Claude rejected the API key. Check it in Settings > Food and AI."
                    429 -> "Claude's rate limit was reached. Wait a minute and try again."
                    529, 503 -> "Claude is busy right now. Try again shortly."
                    else -> "Claude request failed (HTTP $code)" + (msg?.let { ": $it" } ?: ".")
                }
            )
        }
        val blocks = JSONObject(text).getJSONArray("content")
        return buildString {
            for (i in 0 until blocks.length()) {
                val b = blocks.getJSONObject(i)
                if (b.optString("type") == "text") append(b.optString("text"))
            }
        }
    }

    /** A tiny request to check that a key works. */
    suspend fun test(apiKey: String, model: String): String =
        message(apiKey, model, "Reply with the single word OK.", JSONArray().put(JSONObject().put("type", "text").put("text", "Test")), maxTokens = 5)

    private val PHOTO_SYSTEM = """
        You estimate the nutrition of a meal from one photo for a personal food log in Pakistan.
        The person eats Pakistani and Western food, halal. Recognise desi dishes by name (roti, chapati, naan, paratha,
        daal, sabzi, biryani, pulao, karahi, tikka, seekh kebab, haleem, nihari, qorma, chai, lassi and so on).
        Estimate each separate item: what it is, the portion in grams, and its calories, protein, carbohydrate, fat and fibre.
        Use plate, bowl, roti and hand size as scale. Restaurant and home curries carry a lot of oil or ghee: include it.
        A medium roti is about 40 g, a tandoori naan about 90 g, a plate of biryani about 300 g.
        If something is hidden or unclear, give your best guess and say so in its note, with low confidence.
        Never claim precision: these are visual estimates.
        Answer with JSON only, no other text, in exactly this shape:
        {"items":[{"name":"","grams":0,"kcal":0,"protein_g":0,"carbs_g":0,"fat_g":0,"fibre_g":0,"confidence":"low|medium|high","note":""}],"notes":""}
    """.trimIndent()

    suspend fun estimatePhoto(apiKey: String, model: String, jpegBase64: String, hint: String): PhotoEstimate {
        val content = JSONArray()
            .put(JSONObject().put("type", "image").put("source", JSONObject().put("type", "base64").put("media_type", "image/jpeg").put("data", jpegBase64)))
            .put(JSONObject().put("type", "text").put("text", if (hint.isBlank()) "Estimate this meal." else "Estimate this meal. The person says: $hint"))
        return parsePhoto(message(apiKey, model, PHOTO_SYSTEM, content))
    }

    /** Pulls the JSON object out of the reply (tolerating stray text or code fences) and reads it. */
    fun parsePhoto(reply: String): PhotoEstimate {
        val start = reply.indexOf('{')
        val end = reply.lastIndexOf('}')
        if (start < 0 || end <= start) throw NetError("Claude did not return an estimate. Try another photo.")
        val o = runCatching { JSONObject(reply.substring(start, end + 1)) }.getOrElse { throw NetError("Could not read Claude's estimate. Try again.") }
        val arr = o.optJSONArray("items") ?: JSONArray()
        val items = (0 until arr.length()).map { i ->
            val x = arr.getJSONObject(i)
            PhotoItem(
                name = x.optString("name").ifBlank { "Item ${i + 1}" },
                grams = max(0.0, x.optDouble("grams", 0.0)),
                kcal = max(0.0, x.optDouble("kcal", 0.0)),
                protein = max(0.0, x.optDouble("protein_g", 0.0)),
                carbs = max(0.0, x.optDouble("carbs_g", 0.0)),
                fat = max(0.0, x.optDouble("fat_g", 0.0)),
                fibre = max(0.0, x.optDouble("fibre_g", 0.0)),
                confidence = x.optString("confidence", "low"),
                note = x.optString("note"),
            )
        }
        return PhotoEstimate(items, o.optString("notes"))
    }
}
