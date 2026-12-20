package com.abeernch.fitcoach.ui.food

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.abeernch.fitcoach.BuildConfig
import com.abeernch.fitcoach.data.FoodRepo
import com.abeernch.fitcoach.data.Meal
import com.abeernch.fitcoach.data.Secrets
import com.abeernch.fitcoach.domain.Units
import com.abeernch.fitcoach.net.Claude
import com.abeernch.fitcoach.net.NetError
import com.abeernch.fitcoach.net.PhotoItem
import com.abeernch.fitcoach.ui.Field
import com.abeernch.fitcoach.ui.FitCard
import com.abeernch.fitcoach.ui.Note
import com.abeernch.fitcoach.ui.PillChoice
import com.abeernch.fitcoach.ui.SectionLabel
import com.abeernch.fitcoach.ui.theme.LocalExtra
import com.abeernch.fitcoach.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/** One estimated item while it is being checked. Changing grams scales the nutrition. */
private class EditItem(val base: PhotoItem) {
    var name by mutableStateOf(base.name)
    var grams by mutableStateOf(base.grams.roundToInt().toString())
    var kcal by mutableStateOf(base.kcal.roundToInt().toString())
    var protein by mutableStateOf(Units.round1(base.protein))
    var carbs by mutableStateOf(Units.round1(base.carbs))
    var fat by mutableStateOf(Units.round1(base.fat))

    fun changeGrams(text: String) {
        grams = text
        val g = Units.parse(text) ?: return
        if (base.grams <= 0) return
        val k = g / base.grams
        kcal = (base.kcal * k).roundToInt().toString()
        protein = Units.round1(base.protein * k)
        carbs = Units.round1(base.carbs * k)
        fat = Units.round1(base.fat * k)
    }

    fun result(): PhotoItem? {
        val g = Units.parse(grams) ?: return null
        val k = Units.parse(kcal) ?: return null
        val ratio = if (base.grams > 0) g / base.grams else 1.0
        return base.copy(
            name = name.trim().ifBlank { base.name }, grams = g, kcal = k,
            protein = Units.parse(protein) ?: 0.0, carbs = Units.parse(carbs) ?: 0.0, fat = Units.parse(fat) ?: 0.0,
            fibre = base.fibre * ratio,
        )
    }
}

/** Reads a picture, turns it upright, shrinks it to at most 1280 px and returns it as JPEG. */
private fun loadForUpload(context: Context, uri: Uri): Bitmap? {
    val cr = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1280) sample *= 2
    val bmp = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return null
    val rotation = runCatching {
        cr.openInputStream(uri)?.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
    }.getOrDefault(0f)
    val scale = minOf(1f, 1280f / max(bmp.width, bmp.height))
    val m = Matrix().apply { postScale(scale, scale); postRotate(rotation) }
    return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
}

private fun Bitmap.toJpegBase64(): String {
    val out = ByteArrayOutputStream()
    compress(Bitmap.CompressFormat.JPEG, 85, out)
    return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
}

/** Emulator test build only: a drawn plate, so the flow can be checked without a camera. */
private fun samplePlate(): Bitmap {
    val b = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888)
    val c = AndroidCanvas(b)
    c.drawColor(AndroidColor.rgb(120, 85, 60))
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.color = AndroidColor.WHITE; c.drawCircle(400f, 300f, 260f, p)
    p.color = AndroidColor.rgb(230, 190, 120); c.drawCircle(320f, 260f, 110f, p)
    p.color = AndroidColor.rgb(170, 60, 30); c.drawCircle(490f, 340f, 90f, p)
    return b
}

private const val TEST_REPLY = """{"items":[{"name":"Chicken karahi","grams":250,"kcal":450,"protein_g":40,"carbs_g":10,"fat_g":28,"fibre_g":2,"confidence":"medium","note":"Oil estimated"},{"name":"Roti","grams":80,"kcal":238,"protein_g":7.7,"carbs_g":44,"fat_g":3.2,"fibre_g":5.6,"confidence":"high","note":"Two medium"}],"notes":"Test estimate"}"""

/** Meal photo → Claude's estimate → checked and corrected → logged. */
@Composable
fun PhotoScreen(food: FoodRepo, startMeal: Meal, day: Long, onOpenAiSettings: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var meal by remember { mutableStateOf(startMeal) }
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var hint by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var notes by remember { mutableStateOf("") }
    val items = remember { mutableStateListOf<EditItem>() }
    val hasKey = remember { food.secrets.has(Secrets.CLAUDE) }

    val photoFile = remember { File(context.cacheDir, "photos/meal.jpg").also { it.parentFile?.mkdirs() } }
    val photoUri = remember { FileProvider.getUriForFile(context, "${context.packageName}.files", photoFile) }
    fun load(uri: Uri) {
        scope.launch {
            error = null; items.clear()
            bitmap = withContext(Dispatchers.IO) { runCatching { loadForUpload(context, uri) }.getOrNull() }
            if (bitmap == null) error = "Could not open that picture."
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) load(photoUri) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) load(uri) }

    fun estimate() {
        val bmp = bitmap ?: return
        busy = true; error = null
        scope.launch {
            try {
                val key = food.secrets.get(Secrets.CLAUDE)
                val est = if (BuildConfig.TEST_HOOKS && key == "test-key") Claude.parsePhoto(TEST_REPLY)
                else {
                    if (key == null) throw NetError("Add your Claude API key first.")
                    val b64 = withContext(Dispatchers.Default) { bmp.toJpegBase64() }
                    Claude.estimatePhoto(key, food.secrets.claudeModel, b64, hint)
                }
                items.clear(); items.addAll(est.items.map { EditItem(it) }); notes = est.notes
                if (est.items.isEmpty()) error = "No food was recognised. Try a clearer photo from above."
            } catch (e: NetError) {
                error = e.message
            } finally { busy = false }
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.padding(start = 4.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDone, modifier = Modifier.testTag("photo_back")) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back") }
            Text("Meal photo", style = MaterialTheme.typography.headlineSmall)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            PillChoice(Meal.entries.map { it.name to it.label }, setOf(meal.name), "photomeal") { meal = Meal.valueOf(it) }
            if (!hasKey) {
                FitCard {
                    Text("Needs your Claude API key", style = MaterialTheme.typography.titleMedium)
                    Note("Photo estimates are made by Claude with your own key, stored encrypted on this phone. Each photo costs a fraction of a cent to a few cents, depending on the model.")
                    TextButton(onClick = onOpenAiSettings, modifier = Modifier.testTag("open_ai_settings")) { Text("Add the key") }
                }
                Spacer(Modifier.height(8.dp))
            }
            val bmp = bitmap
            if (bmp != null) {
                Image(bmp.asImageBitmap(), contentDescription = "Meal photo", contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(18.dp)))
                Spacer(Modifier.height(8.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { camera.launch(photoUri) }, modifier = Modifier.weight(1f).testTag("take_photo"), shape = RoundedCornerShape(14.dp)) { Text("Take photo") }
                OutlinedButton(onClick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.weight(1f).testTag("pick_photo"), shape = RoundedCornerShape(14.dp)) { Text("From gallery") }
            }
            if (BuildConfig.TEST_HOOKS) TextButton(onClick = { bitmap = samplePlate(); items.clear() }, modifier = Modifier.testTag("sample_photo")) { Text("Use test picture") }
            Note("Best from above, whole plate in view, with a roti or spoon for scale.")
            Field("What's in it (optional)", hint, { hint = it }, "f_hint", number = false, supporting = "For example: chicken karahi, 2 rotis, cooked in desi ghee.")
            Button(onClick = { estimate() }, enabled = bmp != null && !busy && hasKey, modifier = Modifier.fillMaxWidth().height(50.dp).testTag("estimate"), shape = RoundedCornerShape(14.dp)) {
                Text(if (items.isEmpty()) "Estimate" else "Estimate again")
            }
            if (busy) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(8.dp)) { CircularProgressIndicator(); Spacer(Modifier.width(10.dp)); Text("Claude is looking at the photo…") }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 6.dp).testTag("photo_error")) }

            if (items.isNotEmpty()) {
                SectionLabel("Check the estimate")
                Text("AI estimate from a photo. Portions are guesses: correct the grams before saving.", style = MaterialTheme.typography.bodySmall, color = Palette.Warning)
                items.forEachIndexed { i, item ->
                    Spacer(Modifier.height(8.dp))
                    FitCard(padding = 12.dp, modifier = Modifier.testTag("photo_item_$i")) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Confidence: ${item.base.confidence}", style = MaterialTheme.typography.labelMedium, color = LocalExtra.current.subtle, modifier = Modifier.weight(1f))
                            IconButton(onClick = { items.removeAt(i) }) { Icon(Icons.Outlined.Close, contentDescription = "Remove item") }
                        }
                        Field("Food", item.name, { v -> item.name = v }, "p_name_$i", number = false)
                        Row {
                            Field("Grams", item.grams, { v -> item.changeGrams(v) }, "p_grams_$i", Modifier.weight(1f), "g"); Spacer(Modifier.width(8.dp))
                            Field("Calories", item.kcal, { v -> item.kcal = v }, "p_kcal_$i", Modifier.weight(1f), "kcal")
                        }
                        Row {
                            Field("Protein", item.protein, { v -> item.protein = v }, "p_p_$i", Modifier.weight(1f), "g"); Spacer(Modifier.width(6.dp))
                            Field("Carbs", item.carbs, { v -> item.carbs = v }, "p_c_$i", Modifier.weight(1f), "g"); Spacer(Modifier.width(6.dp))
                            Field("Fat", item.fat, { v -> item.fat = v }, "p_f_$i", Modifier.weight(1f), "g")
                        }
                        if (item.base.note.isNotBlank()) Note(item.base.note)
                    }
                }
                if (notes.isNotBlank()) { Spacer(Modifier.height(6.dp)); Note(notes) }
                val total = items.mapNotNull { it.result() }
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { scope.launch { food.logPhotoItems(total, meal, day); onDone() } },
                    enabled = total.size == items.size,
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_photo"),
                    shape = RoundedCornerShape(14.dp),
                ) { Text("Add ${total.size} items · ${total.sumOf { it.kcal }.roundToInt()} kcal to ${meal.label.lowercase()}") }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
