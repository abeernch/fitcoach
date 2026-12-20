package com.abeernch.fitcoach.ui.food

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import com.abeernch.fitcoach.data.Food
import com.abeernch.fitcoach.data.FoodRepo
import com.abeernch.fitcoach.data.Meal
import com.abeernch.fitcoach.data.SavedMeal
import com.abeernch.fitcoach.data.Totals
import com.abeernch.fitcoach.data.forGrams
import com.abeernch.fitcoach.domain.Units
import com.abeernch.fitcoach.net.NetError
import com.abeernch.fitcoach.ui.Field
import com.abeernch.fitcoach.ui.Note
import com.abeernch.fitcoach.ui.PillChoice
import com.abeernch.fitcoach.ui.SectionLabel
import com.abeernch.fitcoach.ui.dayLabel
import com.abeernch.fitcoach.ui.theme.LocalExtra
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private fun sourceLabel(f: Food) = when (f.source) {
    "builtin" -> "Typical recipe ≈"
    "usda" -> "USDA"
    "off" -> "Open Food Facts"
    "custom" -> "Your food"
    else -> f.source
}

/**
 * Adding food to one meal: search the phone's foods, search USDA, scan a barcode, take a photo,
 * pick a saved meal or type a new food.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun AddFoodScreen(food: FoodRepo, startMeal: Meal, day: Long, onPhoto: (Meal) -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var meal by remember { mutableStateOf(startMeal) }
    var query by remember { mutableStateOf("") }
    var local by remember { mutableStateOf(emptyList<Food>()) }
    var online by remember { mutableStateOf<List<Food>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var picked by remember { mutableStateOf<Food?>(null) }
    var showSaved by remember { mutableStateOf(false) }
    var custom by remember { mutableStateOf(false) }
    var typingBarcode by remember { mutableStateOf(false) }
    val recent by food.recent.collectAsState(initial = emptyList())
    val saved by food.savedMeals.collectAsState(initial = emptyList())

    // Local search as the person types, after a short pause.
    LaunchedEffect(query) {
        online = null
        delay(150)
        local = food.search(query)
    }

    fun lookupBarcode(code: String) {
        busy = true; message = null
        scope.launch {
            try {
                val f = food.barcode(code)
                if (f == null) message = "Barcode $code is not in Open Food Facts. Add it as your own food instead." else picked = f
            } catch (e: NetError) {
                message = e.message
            } finally { busy = false }
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.padding(start = 4.dp, end = 12.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDone, modifier = Modifier.testTag("addfood_back")) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back") }
            Column(Modifier.weight(1f)) {
                Text("Add food", style = MaterialTheme.typography.headlineSmall)
                Text(dayLabel(day), style = MaterialTheme.typography.labelMedium, color = LocalExtra.current.subtle)
            }
        }
        Column(Modifier.padding(horizontal = 16.dp)) {
            PillChoice(Meal.entries.map { it.name to it.label }, setOf(meal.name), "addmeal") { meal = Meal.valueOf(it) }
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                placeholder = { Text("Search foods: roti, biryani, egg…") },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("food_search"),
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Action("Scan", Icons.Outlined.QrCodeScanner, "act_scan", Modifier.weight(1f)) {
                    message = null
                    GmsBarcodeScanning.getClient(context).startScan()
                        .addOnSuccessListener { b -> b.rawValue?.let { lookupBarcode(it) } }
                        .addOnFailureListener { typingBarcode = true; message = "The camera scanner is not available. Type the barcode instead." }
                }
                Action("Photo", Icons.Outlined.CameraAlt, "act_photo", Modifier.weight(1f)) { onPhoto(meal) }
                Action("Meals", Icons.Outlined.Restaurant, "act_saved", Modifier.weight(1f)) { showSaved = !showSaved }
                Action("New", Icons.Outlined.Edit, "act_custom", Modifier.weight(1f)) { custom = true }
            }
            TextButton(onClick = { typingBarcode = true }, modifier = Modifier.testTag("type_barcode")) { Text("Type a barcode") }
            if (busy) Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.padding(8.dp)); Text("Looking up…") }
            message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("addfood_message")) }
        }

        LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            if (showSaved) {
                item { SectionLabel("Saved meals") }
                if (saved.isEmpty()) item { Note("No saved meals yet. On the Food tab, use \"Save meal\" on any meal you have logged.") }
                items(saved, key = { "m${it.id}" }) { m ->
                    SavedMealRow(m, food) {
                        scope.launch { food.logSavedMeal(m, meal, day); onDone() }
                    }
                }
            }
            if (query.isBlank()) {
                item { SectionLabel("Recent and favourites") }
                if (recent.isEmpty()) item { Note("Foods you log will show here. Search above to start: Pakistani dishes, everyday foods and USDA's database are all searchable.") }
                items(recent, key = { "r${it.id}" }) { f -> FoodRow(f) { picked = f } }
            } else {
                item { SectionLabel("On this phone") }
                if (local.isEmpty()) item { Note("No match on the phone.") }
                items(local, key = { "l${it.id}" }) { f -> FoodRow(f) { picked = f } }
                item {
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            busy = true; message = null
                            scope.launch {
                                try { online = food.searchUsda(query) } catch (e: NetError) { message = e.message } finally { busy = false }
                            }
                        },
                        enabled = !busy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("search_usda"),
                    ) { Text("Search USDA for \"${query.trim()}\"") }
                }
                online?.let { list ->
                    item { SectionLabel("USDA FoodData Central") }
                    if (list.isEmpty()) item { Note("USDA has nothing for that. Try a simpler word, or add it as your own food.") }
                    items(list, key = { "u${it.externalId}" }) { f -> FoodRow(f) { picked = f } }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    picked?.let { f ->
        PortionDialog(
            f, meal,
            onDismiss = { picked = null },
            onFavorite = { fav -> scope.launch { food.setFavorite(f, fav) }; picked = f.copy(favorite = fav) },
        ) { grams ->
            picked = null
            scope.launch {
                food.logFood(f, grams, meal, day, if (f.barcode != null) "barcode" else "search")
                onDone()
            }
        }
    }
    if (custom) {
        CustomFoodDialog(onDismiss = { custom = false }) { name, servingName, grams, t ->
            custom = false
            scope.launch { picked = food.createCustom(name, servingName, grams, t) }
        }
    }
    if (typingBarcode) {
        var code by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { typingBarcode = false },
            modifier = Modifier.semantics { testTagsAsResourceId = true },
            title = { Text("Barcode") },
            text = { Field("Digits under the barcode", code, { code = it }, "f_barcode") },
            confirmButton = { TextButton(onClick = { typingBarcode = false; lookupBarcode(code) }, modifier = Modifier.testTag("lookup_barcode")) { Text("Look up") } },
            dismissButton = { TextButton(onClick = { typingBarcode = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Action(label: String, icon: ImageVector, tag: String, modifier: Modifier, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, shape = RoundedCornerShape(14.dp), modifier = modifier.testTag(tag), contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 10.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null)
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun FoodRow(f: Food, onClick: () -> Unit) {
    val serving = f.forGrams(f.servingGrams)
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).testTag("food_${f.externalId ?: f.id}").padding(vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(f.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            if (f.favorite) Icon(Icons.Outlined.Star, contentDescription = "Favourite", tint = MaterialTheme.colorScheme.primary)
        }
        Text(
            "${f.servingName} (${f.servingGrams.roundToInt()} g): ${serving.kcal.roundToInt()} kcal, ${Units.round1(serving.protein)} g protein · ${sourceLabel(f)}",
            style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.subtle,
        )
    }
    HorizontalDivider(color = LocalExtra.current.faint)
}

@Composable
private fun SavedMealRow(m: SavedMeal, food: FoodRepo, onClick: () -> Unit) {
    var summary by remember { mutableStateOf("") }
    LaunchedEffect(m.id) {
        val items = food.savedMealItems(m.id)
        summary = "${items.size} items · ${items.sumOf { it.kcal }.roundToInt()} kcal · ${items.sumOf { it.protein }.roundToInt()} g protein"
    }
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).testTag("saved_${m.id}").padding(vertical = 10.dp)) {
        Text(m.name, style = MaterialTheme.typography.bodyLarge)
        Text(summary, style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.subtle)
    }
    HorizontalDivider(color = LocalExtra.current.faint)
}

/** Choosing how much: in servings or grams, with the nutrition updating as it is typed. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun PortionDialog(f: Food, meal: Meal, onDismiss: () -> Unit, onFavorite: (Boolean) -> Unit, onAdd: (Double) -> Unit) {
    var inGrams by remember { mutableStateOf(f.servingGrams == 100.0 && f.servingName == "100 g") }
    var amount by remember { mutableStateOf(if (inGrams) "100" else "1") }
    val n = Units.parse(amount)
    val grams = n?.let { if (inGrams) it else it * f.servingGrams }
    val t: Totals? = grams?.let { f.forGrams(it) }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.semantics { testTagsAsResourceId = true },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(f.name, modifier = Modifier.weight(1f))
                IconButton(onClick = { onFavorite(!f.favorite) }, modifier = Modifier.testTag("fav")) {
                    Icon(if (f.favorite) Icons.Outlined.Star else Icons.Outlined.StarBorder, contentDescription = "Favourite")
                }
            }
        },
        text = {
            Column {
                PillChoice(listOf("serving" to f.servingName, "grams" to "grams"), setOf(if (inGrams) "grams" else "serving"), "unit") {
                    val toGrams = it == "grams"
                    if (toGrams != inGrams) {
                        val cur = Units.parse(amount)
                        amount = if (cur == null) "" else if (toGrams) (cur * f.servingGrams).roundToInt().toString() else Units.round1(cur / f.servingGrams)
                        inGrams = toGrams
                    }
                }
                Field(if (inGrams) "Grams" else "Servings", amount, { amount = it }, "f_amount", suffix = if (inGrams) "g" else "× ${f.servingGrams.roundToInt()} g")
                if (t != null) {
                    Text("${t.kcal.roundToInt()} kcal", style = MaterialTheme.typography.headlineSmall)
                    Text("Protein ${Units.round1(t.protein)} g · Carbs ${Units.round1(t.carbs)} g · Fat ${Units.round1(t.fat)} g · Fibre ${Units.round1(t.fibre)} g", style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(6.dp))
                Note(sourceLabel(f) + (if (f.note.isNotBlank()) " · ${f.note}" else "") + ". Adding to ${meal.label.lowercase()}.")
            }
        },
        confirmButton = {
            TextButton(onClick = { if (grams != null && grams > 0) onAdd(grams) }, enabled = grams != null && grams > 0, modifier = Modifier.testTag("add_portion")) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** A food typed in from a label or a recipe, per serving. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun CustomFoodDialog(onDismiss: () -> Unit, onSave: (String, String, Double, Totals) -> Unit) {
    var name by remember { mutableStateOf("") }
    var serving by remember { mutableStateOf("1 serving") }
    var grams by remember { mutableStateOf("100") }
    var kcal by remember { mutableStateOf("") }
    var protein by remember { mutableStateOf("") }
    var carbs by remember { mutableStateOf("") }
    var fat by remember { mutableStateOf("") }
    var fibre by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.semantics { testTagsAsResourceId = true },
        title = { Text("New food") },
        text = {
            LazyColumn {
                item {
                    Field("Name", name, { name = it }, "c_name", number = false)
                    Field("Serving name", serving, { serving = it }, "c_serving", number = false)
                    Field("Serving weight", grams, { grams = it }, "c_grams", suffix = "g")
                    Note("Nutrition for one serving:")
                    Field("Calories", kcal, { kcal = it }, "c_kcal", suffix = "kcal")
                    Field("Protein", protein, { protein = it }, "c_protein", suffix = "g")
                    Field("Carbohydrate", carbs, { carbs = it }, "c_carbs", suffix = "g")
                    Field("Fat", fat, { fat = it }, "c_fat", suffix = "g")
                    Field("Fibre", fibre, { fibre = it }, "c_fibre", suffix = "g")
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val g = Units.parse(grams)
                    val k = Units.parse(kcal)
                    if (name.isBlank() || g == null || g <= 0 || k == null) {
                        error = "Name, serving weight and calories are needed."
                    } else {
                        onSave(name, serving, g, Totals(k, Units.parse(protein) ?: 0.0, Units.parse(carbs) ?: 0.0, Units.parse(fat) ?: 0.0, Units.parse(fibre) ?: 0.0))
                    }
                },
                modifier = Modifier.testTag("c_save"),
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

