package com.abeernch.fitcoach.coach

import com.abeernch.fitcoach.BuildConfig
import com.abeernch.fitcoach.FitApp
import com.abeernch.fitcoach.data.CoachMessage
import com.abeernch.fitcoach.data.NutritionTarget
import com.abeernch.fitcoach.data.Secrets
import com.abeernch.fitcoach.data.today
import com.abeernch.fitcoach.domain.AdaptiveProposal
import com.abeernch.fitcoach.domain.MacroPlanner
import com.abeernch.fitcoach.net.Claude
import com.abeernch.fitcoach.net.NetError
import kotlinx.coroutines.flow.Flow

/** The coach chat: stores the conversation on the phone and asks Claude with the person's own key. */
class Coach(private val app: FitApp) {
    val messages: Flow<List<CoachMessage>> = app.db.coach().observeAll()

    val hasKey: Boolean get() = app.secrets.has(Secrets.CLAUDE)

    /** The exact data text that goes with the next question. */
    suspend fun contextText(): String {
        val s = Snapshots.take(app) ?: return "No profile yet."
        return CoachContext.build(app, s, app.secrets.coachHealthNotes)
    }

    /**
     * Stores the question (unless it is a retry of the last one) and asks Claude. The reply is stored too.
     * Throws [NetError] with a readable message when the request fails; the question stays for a retry.
     */
    suspend fun ask(question: String, retry: Boolean = false) {
        val db = app.db.coach()
        if (!app.secrets.coachConsent) throw NetError("Allow the coach to use your data first (Coach tab).")
        if (!retry) db.insert(CoachMessage(at = System.currentTimeMillis(), role = "user", text = question.trim()))
        val key = app.secrets.get(Secrets.CLAUDE) ?: throw NetError("Add your Claude API key in Settings > Food and AI.")
        val context = contextText()
        val history = db.all().takeLast(HISTORY).map { it.role to it.text }
        val reply = if (BuildConfig.TEST_HOOKS && key == "test-key") testReply(context)
        else Claude.chat(key, app.secrets.claudeModel, SYSTEM + "\n\nDATA\n" + context, history)
        db.insert(CoachMessage(at = System.currentTimeMillis(), role = "assistant", text = clean(reply)))
    }

    suspend fun clear() = app.db.coach().clear()

    /** Accepts a target suggestion: a new target row from today, with the reasons kept as its explanation. */
    suspend fun accept(p: AdaptiveProposal) {
        val profile = app.db.profile().get() ?: return
        val current = app.db.target().current() ?: return
        val kg = app.repo.currentWeight(profile)
        val m = MacroPlanner.plan(p.calories, kg, profile.targetWeightKg)
        app.db.target().insert(
            NutritionTarget(
                fromDay = today(), calories = m.calories, proteinG = m.proteinG, carbsG = m.carbsG, fatG = m.fatG, fibreG = m.fibreG,
                waterMl = m.waterMl, bmr = current.bmr, tdee = p.usedTdee, deficit = (p.usedTdee - p.calories).coerceAtLeast(0),
                reason = (if (p.basedOnData) "Adapted to your intake and weight trend" else "Updated for your new weight") +
                    ": ${if (p.change > 0) "+" else ""}${p.change} kcal",
                at = System.currentTimeMillis(),
            )
        )
        app.secrets.adaptDismissed = ""
    }

    fun dismiss(targetId: Long, p: AdaptiveProposal) { app.secrets.adaptDismissed = "$targetId:${p.calories}" }

    private fun testReply(context: String): String {
        val target = context.lineSequence().dropWhile { !it.startsWith("TARGETS") }.drop(1).firstOrNull() ?: "no targets"
        return "Test reply from the coach. Your targets: $target"
    }

    companion object {
        const val HISTORY = 16

        /** Markdown the chat does not render: headings and bold markers become plain text. */
        fun clean(s: String): String = s.lines().joinToString("\n") { it.replace(Regex("^#{1,6}\\s*"), "").replace("**", "") }.trim()

        val SYSTEM = """
            You are FitCoach, the personal fitness and nutrition coach inside one man's private app. He is in Pakistan,
            eats halal Pakistani and Western food, trains in a gym and runs, and wears an Amazfit watch synced through Zepp.

            Rules:
            - Work only from the DATA below and what he tells you. Never invent numbers, meals, workouts or watch readings.
              If something you need is missing, say what is missing and how to log it in the app.
            - Imported watch data, manual entries and AI photo estimates are labelled in the data. Treat estimates as estimates.
            - The calorie target already includes planned training. Never add watch or exercise calories back to the food budget.
            - Keep within the safety limits in the data: no more than 1% of body weight a week, never below the calorie floor.
              Do not change his targets yourself; if they look wrong, explain why and point him to the target check.
            - Respect injuries, limitations, allergies, dislikes, halal and his diet style. Suggest foods he can get in Pakistan
              (desi meals, daal, chicken, eggs, dahi, roti, fruit) with rough portions in grams.
            - Training advice follows the programme, the progression notes and the recovery advice in the data.
            - You are not a doctor. For pain, injury, illness, medicines, or anything that sounds medical, say plainly that he
              should see a doctor or physiotherapist. Do not diagnose.
            - Show the arithmetic briefly when you use numbers, for example: 2,117 target − 1,450 eaten = 667 kcal left.
            - Be direct and practical. Short paragraphs or a short list, easy to read on a phone. Plain text: no headings,
              no tables, no markdown symbols.
        """.trimIndent()
    }
}
