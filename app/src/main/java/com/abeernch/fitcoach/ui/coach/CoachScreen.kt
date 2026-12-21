package com.abeernch.fitcoach.ui.coach

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abeernch.fitcoach.FitApp
import com.abeernch.fitcoach.coach.Briefing
import com.abeernch.fitcoach.coach.Snapshot
import com.abeernch.fitcoach.coach.Snapshots
import com.abeernch.fitcoach.data.CoachMessage
import com.abeernch.fitcoach.data.today
import com.abeernch.fitcoach.domain.Units
import com.abeernch.fitcoach.net.NetError
import com.abeernch.fitcoach.ui.ConfirmDialog
import com.abeernch.fitcoach.ui.FitCard
import com.abeernch.fitcoach.ui.Note
import com.abeernch.fitcoach.ui.SectionLabel
import com.abeernch.fitcoach.ui.SubPage
import com.abeernch.fitcoach.ui.TabPage
import com.abeernch.fitcoach.ui.activity.readinessColor
import com.abeernch.fitcoach.ui.dayLabel
import com.abeernch.fitcoach.ui.theme.LocalExtra
import com.abeernch.fitcoach.ui.theme.Palette
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalTime

val QUICK_QUESTIONS = listOf(
    "What should I eat for the rest of today?",
    "Should I train hard today?",
    "How is my progress going?",
    "Why is my weight not moving?",
    "Plan tomorrow's meals for my targets.",
    "What should I change next week?",
)

@Composable
private fun Lines(lines: List<String>) {
    lines.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 3.dp)) }
}

@Composable
fun CoachScreen(app: FitApp, onSettings: () -> Unit, onChat: (String?) -> Unit, onContext: () -> Unit, onAiSettings: () -> Unit) {
    val scope = rememberCoroutineScope()
    val target by app.repo.currentTarget.collectAsState(initial = null)
    var refresh by remember { mutableIntStateOf(0) }
    val snap by produceState<Snapshot?>(null, refresh, target?.id) { value = withContext(Dispatchers.IO) { Snapshots.take(app) } }
    var consent by remember { mutableStateOf(app.secrets.coachConsent) }
    var health by remember { mutableStateOf(app.secrets.coachHealthNotes) }
    val messages by app.coach.messages.collectAsState(initial = emptyList())
    val hasKey = remember { app.coach.hasKey }
    val evening = LocalTime.now().hour >= 16

    TabPage("Coach", subtitle = dayLabel(today()), onSettings = onSettings) {
        val s = snap
        if (s == null) {
            CircularProgressIndicator(Modifier.padding(20.dp))
            return@TabPage
        }
        if (evening) { ReviewCard(s, true, consent, onChat); Spacer(Modifier.height(10.dp)); BriefingCard(s, consent, onChat) }
        else { BriefingCard(s, consent, onChat); Spacer(Modifier.height(10.dp)); ReviewCard(s, false, consent, onChat) }

        SectionLabel("Target check")
        FitCard(Modifier.testTag("target_check")) {
            val p = s.adaptive.proposal
            val current = s.target
            if (p != null && current != null) {
                Text("Suggested: ${Units.thousands(current.calories)} → ${Units.thousands(p.calories)} kcal", style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("proposal_title"))
                Spacer(Modifier.height(4.dp))
                p.reasons.forEach { Note(it, Modifier.padding(vertical = 2.dp)) }
                Note("Protein, carbs and fat are worked out again from the new calories. Nothing changes unless you choose it.", Modifier.padding(top = 4.dp))
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { scope.launch { withContext(Dispatchers.IO) { app.coach.accept(p) }; refresh++ } }, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).testTag("accept_target")) { Text("Use new target") }
                    OutlinedButton(onClick = { app.coach.dismiss(current.id, p); refresh++ }, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).testTag("dismiss_target")) { Text("Keep current") }
                }
            } else {
                Note(s.adaptive.note, Modifier.testTag("target_note"))
                current?.let { Note("Current: ${Units.thousands(it.calories)} kcal since ${dayLabel(it.fromDay)} (${it.reason}).", Modifier.padding(top = 4.dp)) }
            }
        }

        SectionLabel("Ask the coach")
        FitCard(Modifier.testTag("ask_card")) {
            if (!consent) {
                Text("Share your data with Claude?", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Note("The coach is Claude, run with your own API key. Each question sends Claude the data below, from this phone to Anthropic's API under your Anthropic account. Nothing is sent until you allow it, and you can stop at any time. The briefings and the target check above work without it.")
                Spacer(Modifier.height(6.dp))
                Lines(
                    listOf(
                        "Profile and goals: age, height, training, equipment, injuries, food preferences",
                        "Targets, weigh-ins and the weight trend",
                        "Today's food log and daily totals for 14 days",
                        "Programme, gym log and today's suggestions",
                        "Watch data for 7 days: steps, sleep, resting heart rate, workouts",
                        "Measurements and the target check",
                        "Never: body photos, API keys or your name",
                    )
                )
                HealthSwitch(health) { health = it; app.secrets.coachHealthNotes = it }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { app.secrets.coachConsent = true; consent = true }, shape = RoundedCornerShape(14.dp), modifier = Modifier.testTag("coach_allow")) { Text("Allow") }
                    TextButton(onClick = onContext, modifier = Modifier.testTag("show_context")) { Text("See the exact data") }
                }
            } else {
                if (!hasKey) {
                    Note("Add your Claude API key to ask questions. Briefings and the target check work without it.")
                    TextButton(onClick = onAiSettings, modifier = Modifier.testTag("coach_add_key")) { Text("Add the key") }
                }
                QUICK_QUESTIONS.forEachIndexed { i, q ->
                    OutlinedButton(onClick = { onChat(q) }, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp).testTag("q_$i")) { Text(q) }
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { onChat(null) }, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).testTag("open_chat")) { Text("Open chat") }
                    OutlinedButton(onClick = onContext, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).testTag("show_context")) { Text("What is sent") }
                }
                HealthSwitch(health) { health = it; app.secrets.coachHealthNotes = it }
                TextButton(onClick = { app.secrets.coachConsent = false; consent = false }, modifier = Modifier.testTag("coach_revoke")) { Text("Stop sharing with Claude") }
                messages.lastOrNull { it.role == "assistant" }?.let { m ->
                    Spacer(Modifier.height(6.dp))
                    Text("Last reply", style = MaterialTheme.typography.labelLarge, color = LocalExtra.current.subtle)
                    Text(m.text.take(400) + if (m.text.length > 400) "…" else "", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("last_reply"))
                }
            }
        }
    }
}

@Composable
private fun HealthSwitch(on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Include health conditions and medications", style = MaterialTheme.typography.bodyMedium)
            Note("Off by default. Lets the coach take them into account.")
        }
        Switch(checked = on, onCheckedChange = onChange, modifier = Modifier.testTag("share_health"))
    }
}

@Composable
private fun BriefingCard(s: Snapshot, consent: Boolean, onChat: (String?) -> Unit) {
    FitCard(Modifier.testTag("briefing_card")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(readinessColor(s.recovery.readiness)))
            Spacer(Modifier.width(8.dp))
            Text("Morning briefing", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(6.dp))
        Lines(Briefing.morning(s))
        if (consent) TextButton(onClick = { onChat("Give me my plan for today: what to eat at each meal to hit my targets, and how to train given my recovery.") }, modifier = Modifier.testTag("ask_today")) {
            Text("Ask the coach for today's plan")
        }
    }
}

@Composable
private fun ReviewCard(s: Snapshot, evening: Boolean, consent: Boolean, onChat: (String?) -> Unit) {
    FitCard(Modifier.testTag("review_card")) {
        Text(if (evening) "Evening review" else "Today so far", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Lines(Briefing.evening(s))
        if (consent) TextButton(onClick = { onChat("Review my day: what went well, what I missed, and what to eat for the rest of today to reach my targets.") }, modifier = Modifier.testTag("ask_review")) {
            Text("Ask the coach to review today")
        }
    }
}

/** The conversation. Each question goes to Claude with the data shown on the "What is sent" page. */
@Composable
fun ChatScreen(app: FitApp, prompt: String?, onBack: () -> Unit, onPromptUsed: () -> Unit) {
    val scope = rememberCoroutineScope()
    val messages by app.coach.messages.collectAsState(initial = emptyList())
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    val list = rememberLazyListState()

    fun send(text: String, retry: Boolean = false) {
        if (text.isBlank() || busy) return
        busy = true; error = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) { app.coach.ask(text, retry) }
            } catch (e: NetError) {
                error = e.message
            } catch (e: Exception) {
                error = "Could not reach the coach: ${e.message ?: e.javaClass.simpleName}"
            } finally { busy = false }
        }
    }
    LaunchedEffect(prompt) { if (prompt != null) { send(prompt); onPromptUsed() } }
    LaunchedEffect(messages.size, busy, error) {
        val n = messages.size + (if (busy || error != null) 1 else 0)
        if (n > 0) list.animateScrollToItem(n - 1)
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back")) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back") }
            Text("Coach", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            TextButton(onClick = { confirmClear = true }, enabled = messages.isNotEmpty(), modifier = Modifier.testTag("clear_chat")) { Text("Clear") }
        }
        LazyColumn(Modifier.weight(1f).padding(horizontal = 12.dp), state = list, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (messages.isEmpty() && !busy) item {
                Note("Ask about your food, training, recovery or progress. The coach sees the data listed on the Coach tab, fresh with every question.", Modifier.padding(8.dp))
            }
            items(messages, key = { it.id }) { Bubble(it) }
            if (busy) item {
                Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Thinking…", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("chat_busy"))
                }
            }
            error?.let { e ->
                item {
                    Column(Modifier.padding(8.dp)) {
                        Text(e, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("chat_error"))
                        val last = messages.lastOrNull()
                        if (last?.role == "user") TextButton(onClick = { send(last.text, retry = true) }, modifier = Modifier.testTag("chat_retry")) { Text("Try again") }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = input, onValueChange = { input = it }, placeholder = { Text("Ask the coach") }, maxLines = 4,
                shape = RoundedCornerShape(16.dp), modifier = Modifier.weight(1f).testTag("chat_input"),
            )
            IconButton(onClick = { val t = input; input = ""; send(t) }, enabled = input.isNotBlank() && !busy, modifier = Modifier.testTag("chat_send")) {
                Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Send")
            }
        }
        Text(
            "Replies come from Claude and can be wrong. Not medical advice.",
            style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.subtle, modifier = Modifier.padding(start = 16.dp, bottom = 6.dp),
        )
    }

    if (confirmClear) {
        ConfirmDialog("Clear the chat?", "Every message in this conversation is deleted from the phone. Your logged data is not affected.", "Clear", { confirmClear = false }) {
            confirmClear = false
            scope.launch(Dispatchers.IO) { app.coach.clear() }
        }
    }
}

@Composable
private fun Bubble(m: CoachMessage) {
    val mine = m.role == "user"
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        Box(
            Modifier
                .widthIn(max = 320.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)
                .padding(12.dp)
                .testTag(if (mine) "msg_user" else "msg_assistant")
        ) {
            SelectionContainer { Text(m.text, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

/** The exact text sent with each question, so nothing leaves the phone unseen. */
@Composable
fun ContextScreen(app: FitApp, onBack: () -> Unit) {
    val text by produceState("Loading…") { value = withContext(Dispatchers.IO) { app.coach.contextText() } }
    SubPage("What the coach sees", onBack) {
        Note("This text, worked out fresh from your data, goes to Claude with every question, together with the recent chat. Body photos, API keys and your name are never included.")
        Spacer(Modifier.height(8.dp))
        FitCard {
            SelectionContainer {
                Text(text, fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 15.sp, modifier = Modifier.testTag("context_text"))
            }
        }
    }
}
