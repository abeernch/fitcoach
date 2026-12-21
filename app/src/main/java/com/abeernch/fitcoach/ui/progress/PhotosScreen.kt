package com.abeernch.fitcoach.ui.progress

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.abeernch.fitcoach.BuildConfig
import com.abeernch.fitcoach.FitApp
import com.abeernch.fitcoach.data.Measurement
import com.abeernch.fitcoach.data.Pose
import com.abeernch.fitcoach.data.Profile
import com.abeernch.fitcoach.data.ProgressPhoto
import com.abeernch.fitcoach.data.today
import com.abeernch.fitcoach.domain.TrendPoint
import com.abeernch.fitcoach.domain.Units
import com.abeernch.fitcoach.ui.ConfirmDialog
import com.abeernch.fitcoach.ui.FitCard
import com.abeernch.fitcoach.ui.Note
import com.abeernch.fitcoach.ui.Pill
import com.abeernch.fitcoach.ui.PillChoice
import com.abeernch.fitcoach.ui.SectionLabel
import com.abeernch.fitcoach.ui.SubPage
import com.abeernch.fitcoach.ui.dayLabel
import com.abeernch.fitcoach.ui.loadScaled
import com.abeernch.fitcoach.ui.theme.LocalExtra
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

/** A stored (encrypted) photo, decrypted on a background thread at the size asked for. */
@Composable
fun StoredPhoto(app: FitApp, file: String, maxPx: Int, modifier: Modifier = Modifier, crop: Boolean = true) {
    val bmp by produceState<Bitmap?>(null, file, maxPx) { value = withContext(Dispatchers.IO) { app.photos.bitmap(file, maxPx) } }
    Box(modifier.clip(RoundedCornerShape(12.dp)).background(LocalExtra.current.track)) {
        bmp?.let {
            Image(it.asImageBitmap(), contentDescription = "Progress photo", contentScale = if (crop) ContentScale.Crop else ContentScale.Fit, modifier = Modifier.fillMaxSize())
        }
    }
}

/** Emulator test build only: a drawn figure, so the photo flow can be checked without a camera. */
fun testBody(pose: Pose, width: Float): Bitmap {
    val b = Bitmap.createBitmap(600, 800, Bitmap.Config.ARGB_8888)
    val c = AndroidCanvas(b)
    c.drawColor(AndroidColor.rgb(210, 214, 220))
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.rgb(196, 140, 110) }
    c.drawCircle(300f, 150f, 70f, p)
    val half = 110f * width * (if (pose == Pose.SIDE) 0.6f else 1f)
    c.drawRoundRect(RectF(300 - half, 230f, 300 + half, 560f), 60f, 60f, p)
    c.drawRect(RectF(300 - half * 0.8f, 540f, 300 - 10f, 780f), p)
    c.drawRect(RectF(310f, 540f, 300 + half * 0.8f, 780f), p)
    p.color = AndroidColor.DKGRAY; p.textSize = 36f
    c.drawText("TEST ${pose.label.uppercase()}", 20f, 50f, p)
    return b
}

fun weightOn(trend: List<TrendPoint>, day: Long): Double? = trend.lastOrNull { it.day <= day }?.trend
fun waistOn(m: List<Measurement>, day: Long): Double? = m.filter { it.waist != null && it.day <= day }.maxByOrNull { it.day }?.waist

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun PhotosScreen(app: FitApp, profile: Profile, onBack: () -> Unit, onCompare: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val photos by app.db.photos().observeAll().collectAsState(initial = emptyList())
    val weights by app.repo.weights.collectAsState(initial = emptyList())
    val trend = remember(weights) { app.repo.trendOf(weights) }
    var pose by remember { mutableStateOf(Pose.FRONT) }
    var pending by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var viewing by remember { mutableStateOf<ProgressPhoto?>(null) }
    var deleting by remember { mutableStateOf<ProgressPhoto?>(null) }
    val file = remember { File(context.cacheDir, "photos/body.jpg").also { it.parentFile?.mkdirs() } }
    val uri = remember { FileProvider.getUriForFile(context, "${context.packageName}.files", file) }

    fun load(u: Uri) {
        scope.launch {
            error = null
            pending = withContext(Dispatchers.IO) { runCatching { loadScaled(context, u, 1600) }.getOrNull().also { file.delete() } }
            if (pending == null) error = "Could not open that picture."
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) load(uri) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u -> if (u != null) load(u) }

    SubPage("Body photos", onBack) {
        FitCard {
            Text("Private to this phone", style = MaterialTheme.typography.titleMedium)
            Note("Photos are encrypted and kept inside this app only: not in your gallery, never uploaded and never sent to Claude. Encrypted backups include them if you choose.")
        }
        SectionLabel("Add a photo")
        FitCard {
            PillChoice(Pose.entries.map { it.name to it.label }, setOf(pose.name), "pose") { pose = Pose.valueOf(it) }
            Spacer(Modifier.height(8.dp))
            val bmp = pending
            if (bmp != null) {
                Image(bmp.asImageBitmap(), contentDescription = "New photo", contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().height(320.dp).clip(RoundedCornerShape(14.dp)))
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { pending = null }, modifier = Modifier.weight(1f).testTag("cancel_body_photo"), shape = RoundedCornerShape(14.dp)) { Text("Cancel") }
                    Button(
                        onClick = {
                            busy = true
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    val name = app.photos.save(bmp)
                                    app.db.photos().insert(ProgressPhoto(day = today(), pose = pose.name, file = name, at = System.currentTimeMillis()))
                                }
                                pending = null; busy = false
                            }
                        },
                        enabled = !busy, modifier = Modifier.weight(1f).testTag("save_body_photo"), shape = RoundedCornerShape(14.dp),
                    ) { Text("Save ${pose.label.lowercase()}") }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { camera.launch(uri) }, modifier = Modifier.weight(1f).testTag("take_body_photo"), shape = RoundedCornerShape(14.dp)) { Text("Take photo") }
                    OutlinedButton(onClick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.weight(1f).testTag("pick_body_photo"), shape = RoundedCornerShape(14.dp)) { Text("From gallery") }
                }
                if (BuildConfig.TEST_HOOKS) TextButton(onClick = { pending = testBody(pose, 1f) }, modifier = Modifier.testTag("sample_body")) { Text("Use test picture") }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Spacer(Modifier.height(6.dp))
            Note("For fair comparisons: same place, same light, morning before eating, phone at chest height 2 to 3 metres away, relaxed posture, same clothes. Every 2 to 4 weeks is enough.")
        }
        val photoDays = photos.map { it.day }.distinct()
        Spacer(Modifier.height(10.dp))
        Button(onClick = onCompare, enabled = photoDays.size >= 2, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().testTag("open_compare")) {
            Text(if (photoDays.size >= 2) "Compare two dates" else "Compare (needs photos on two dates)")
        }
        SectionLabel("All photos")
        if (photos.isEmpty()) Note("No photos yet.", Modifier.padding(start = 4.dp))
        photos.groupBy { it.day }.toSortedMap(compareByDescending { it }).forEach { (day, list) ->
            FitCard(Modifier.padding(bottom = 8.dp)) {
                val w = weightOn(trend, day)
                Text(dayLabel(day) + (w?.let { " · ${Units.weight(it, profile.metric)}" } ?: ""), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    list.forEach { ph ->
                        Column(Modifier.weight(1f).clickable { viewing = ph }.testTag("thumb_${ph.pose}_$day")) {
                            StoredPhoto(app, ph.file, 360, Modifier.fillMaxWidth().aspectRatio(0.75f))
                            Text(runCatching { Pose.valueOf(ph.pose).label }.getOrDefault(ph.pose), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    repeat((3 - list.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }

    viewing?.let { ph ->
        Dialog(onDismissRequest = { viewing = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxWidth().padding(12.dp).semantics { testTagsAsResourceId = true }, shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(12.dp)) {
                    StoredPhoto(app, ph.file, 1600, Modifier.fillMaxWidth().aspectRatio(0.75f), crop = false)
                    Spacer(Modifier.height(8.dp))
                    Text("${dayLabel(ph.day)} · ${runCatching { Pose.valueOf(ph.pose).label }.getOrDefault(ph.pose)}", style = MaterialTheme.typography.titleSmall)
                    Row {
                        TextButton(onClick = { deleting = ph; viewing = null }, modifier = Modifier.testTag("delete_photo")) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { viewing = null }, modifier = Modifier.testTag("close_photo")) { Text("Close") }
                    }
                }
            }
        }
    }
    deleting?.let { ph ->
        ConfirmDialog("Delete photo?", "The ${ph.pose.lowercase()} photo from ${dayLabel(ph.day)} will be deleted from this phone.", "Delete", { deleting = null }) {
            deleting = null
            scope.launch(Dispatchers.IO) { app.photos.delete(ph.file); app.db.photos().delete(ph) }
        }
    }
}

/** Two dates side by side for one pose, with the weight and waist on each date. */
@Composable
fun CompareScreen(app: FitApp, profile: Profile, onBack: () -> Unit) {
    val photos by app.db.photos().observeAll().collectAsState(initial = emptyList())
    val weights by app.repo.weights.collectAsState(initial = emptyList())
    val measurements by app.repo.measurements.collectAsState(initial = emptyList())
    val trend = remember(weights) { app.repo.trendOf(weights) }
    var pose by remember { mutableStateOf(Pose.FRONT) }
    val byDay = photos.filter { it.pose == pose.name }.groupBy { it.day }.mapValues { it.value.last() }.toSortedMap()
    val days = byDay.keys.toList()
    var before by remember(pose, days.size) { mutableIntStateOf(0) }
    var after by remember(pose, days.size) { mutableIntStateOf(days.lastIndex) }
    var fade by remember { mutableFloatStateOf(0f) }
    val metric = profile.metric

    SubPage("Compare photos", onBack) {
        PillChoice(Pose.entries.map { it.name to it.label }, setOf(pose.name), "cmp_pose") { pose = Pose.valueOf(it) }
        Spacer(Modifier.height(8.dp))
        if (days.size < 2) {
            Note("Comparing needs ${pose.label.lowercase()} photos on two different dates.")
            return@SubPage
        }
        val b = days[before.coerceIn(0, days.lastIndex)]
        val a = days[after.coerceIn(0, days.lastIndex)]
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(b to "Before", a to "After").forEach { (day, label) ->
                Column(Modifier.weight(1f).testTag("cmp_${label.lowercase()}")) {
                    StoredPhoto(app, byDay.getValue(day).file, 900, Modifier.fillMaxWidth().aspectRatio(0.75f))
                    Text("$label · ${dayLabel(day)}", style = MaterialTheme.typography.titleSmall)
                    weightOn(trend, day)?.let { Text(Units.weight(it, metric), style = MaterialTheme.typography.bodySmall) }
                    waistOn(measurements, day)?.let { Text("Waist ${Units.length(it, metric)}", style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        FitCard(Modifier.testTag("cmp_summary")) {
            val gap = a - b
            Text("${abs(gap)} days apart", style = MaterialTheme.typography.titleMedium)
            val wb = weightOn(trend, b); val wa = weightOn(trend, a)
            if (wb != null && wa != null) Note("Weight trend ${if (wa <= wb) "down" else "up"} ${Units.weight(abs(wa - wb), metric)}.")
            val mb = waistOn(measurements, b); val ma = waistOn(measurements, a)
            if (mb != null && ma != null && mb != ma) Note("Waist ${if (ma <= mb) "down" else "up"} ${Units.length(abs(ma - mb), metric)} (nearest measurements on or before each date).")
        }
        SectionLabel("Fade from before to after")
        Box(Modifier.fillMaxWidth().aspectRatio(0.75f)) {
            StoredPhoto(app, byDay.getValue(b).file, 900, Modifier.fillMaxSize(), crop = false)
            StoredPhoto(app, byDay.getValue(a).file, 900, Modifier.fillMaxSize().alpha(fade), crop = false)
        }
        Slider(value = fade, onValueChange = { fade = it }, modifier = Modifier.testTag("fade_slider"))
        SectionLabel("Before")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            itemsIndexed(days) { i, d -> Pill(dayLabel(d), i == before, "before_$i") { before = i } }
        }
        SectionLabel("After")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            itemsIndexed(days) { i, d -> Pill(dayLabel(d), i == after, "after_$i") { after = i } }
        }
    }
}
