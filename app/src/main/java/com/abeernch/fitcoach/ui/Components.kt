package com.abeernch.fitcoach.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.abeernch.fitcoach.ui.theme.LocalExtra

@Composable
fun FitCard(modifier: Modifier = Modifier, padding: Dp = 18.dp, content: @Composable ColumnScope.() -> Unit) {
    val extra = LocalExtra.current
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(extra.card)
            .padding(padding),
        content = content,
    )
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = LocalExtra.current.subtle,
        modifier = modifier.padding(start = 4.dp, top = 18.dp, bottom = 8.dp),
    )
}

/** A number with a small label above and an optional unit, for dashboard tiles. */
@Composable
fun Stat(label: String, value: String, unit: String = "", color: Color = MaterialTheme.colorScheme.onSurface, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = LocalExtra.current.subtle)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, style = MaterialTheme.typography.headlineSmall, color = color)
            if (unit.isNotEmpty()) {
                Spacer(Modifier.width(3.dp))
                Text(unit, style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.subtle, modifier = Modifier.padding(bottom = 3.dp))
            }
        }
    }
}

/** A circular progress ring that animates to [fraction] (0..1, drawn capped at 1). */
@Composable
fun Ring(fraction: Float, color: Color, size: Dp = 120.dp, stroke: Dp = 12.dp, content: @Composable () -> Unit = {}) {
    val track = LocalExtra.current.track
    val shown by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(900), label = "ring")
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(size)) {
        Canvas(Modifier.size(size)) {
            val s = stroke.toPx()
            val arc = Size(this.size.width - s, this.size.height - s)
            val tl = Offset(s / 2, s / 2)
            drawArc(track, -90f, 360f, false, tl, arc, style = Stroke(s, cap = StrokeCap.Round))
            if (shown > 0f) drawArc(color, -90f, 360f * shown, false, tl, arc, style = Stroke(s, cap = StrokeCap.Round))
        }
        content()
    }
}

/** A labelled horizontal bar: consumed against target. */
@Composable
fun TargetBar(label: String, consumed: Int?, target: Int, unit: String, color: Color) {
    val extra = LocalExtra.current
    val fraction = if (consumed == null || target <= 0) 0f else consumed.toFloat() / target
    val shown by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(800), label = "bar")
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(color))
                Spacer(Modifier.width(8.dp))
                Text(label, style = MaterialTheme.typography.bodyMedium)
            }
            Text(
                (if (consumed == null) "– / " else "$consumed / ") + "$target $unit",
                style = MaterialTheme.typography.bodyMedium,
                color = extra.subtle,
            )
        }
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)).background(extra.track)) {
            Box(Modifier.fillMaxWidth(shown).height(7.dp).clip(RoundedCornerShape(4.dp)).background(color))
        }
    }
}

/**
 * A small line chart. [raw] points are drawn as dots, [line] as a smooth line. Both share x (day) and y.
 * Draws nothing below two points.
 */
@Composable
fun LineChart(
    line: List<Pair<Long, Double>>,
    raw: List<Pair<Long, Double>> = emptyList(),
    color: Color,
    target: Double? = null,
    modifier: Modifier = Modifier,
    height: Dp = 160.dp,
) {
    val extra = LocalExtra.current
    val all = line + raw
    Canvas(modifier.fillMaxWidth().height(height)) {
        if (all.size < 2) return@Canvas
        val xMin = all.minOf { it.first }.toFloat()
        val xMax = all.maxOf { it.first }.toFloat().let { if (it == xMin) xMin + 1 else it }
        var yMin = all.minOf { it.second }
        var yMax = all.maxOf { it.second }
        if (target != null && target > yMin - 3 && target < yMax + 3) { yMin = minOf(yMin, target); yMax = maxOf(yMax, target) }
        val pad = maxOf(0.5, (yMax - yMin) * 0.15)
        yMin -= pad; yMax += pad
        val w = size.width
        val h = size.height
        fun px(x: Long) = (x - xMin) / (xMax - xMin) * w
        fun py(y: Double) = (h - (y - yMin) / (yMax - yMin) * h).toFloat()

        for (i in 0..3) {
            val y = h * i / 3f
            drawLine(extra.faint, Offset(0f, y), Offset(w, y), strokeWidth = 1.5f)
        }
        if (target != null && target in yMin..yMax) {
            val y = py(target)
            var x = 0f
            while (x < w) { drawLine(extra.subtle, Offset(x, y), Offset(minOf(x + 12f, w), y), 2f); x += 22f }
        }
        raw.forEach { drawCircle(color.copy(alpha = 0.35f), 4.dp.toPx(), Offset(px(it.first), py(it.second))) }
        if (line.size >= 2) {
            val path = Path()
            line.forEachIndexed { i, p -> if (i == 0) path.moveTo(px(p.first), py(p.second)) else path.lineTo(px(p.first), py(p.second)) }
            drawPath(path, color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
            val last = line.last()
            drawCircle(color, 5.dp.toPx(), Offset(px(last.first), py(last.second)))
        }
    }
}

/** A text field for numbers or text, findable in tests by [tag]. */
@Composable
fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    tag: String,
    modifier: Modifier = Modifier,
    suffix: String = "",
    number: Boolean = true,
    singleLine: Boolean = true,
    supporting: String? = null,
) {
    val suffixSlot: (@Composable () -> Unit)? = if (suffix.isNotEmpty()) { { Text(suffix) } } else null
    val supportingSlot: (@Composable () -> Unit)? = if (supporting != null) { { Text(supporting) } } else null
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        suffix = suffixSlot,
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 2,
        keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Decimal else KeyboardType.Text),
        supportingText = supportingSlot,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp).testTag(tag),
    )
}

/** A pill that can be switched on and off. */
@Composable
fun Pill(text: String, selected: Boolean, tag: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val extra = LocalExtra.current
    Box(
        Modifier
            .padding(end = 8.dp, bottom = 8.dp)
            .clip(RoundedCornerShape(50))
            .background(if (selected) scheme.primary else extra.card)
            .border(1.dp, if (selected) scheme.primary else scheme.outline, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .testTag(tag)
            .padding(horizontal = 14.dp, vertical = 9.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) scheme.onPrimary else scheme.onSurface,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PillChoice(options: List<Pair<String, String>>, selected: Set<String>, tagPrefix: String, onToggle: (String) -> Unit) {
    FlowRow(Modifier.fillMaxWidth()) {
        options.forEach { (key, text) -> Pill(text, key in selected, "${tagPrefix}_$key") { onToggle(key) } }
    }
}

val DAY_NAMES = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

/** Seven day toggles backed by a bitmask, Monday = bit 0. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DayPicker(mask: Int, tagPrefix: String, onChange: (Int) -> Unit) {
    FlowRow(Modifier.fillMaxWidth()) {
        DAY_NAMES.forEachIndexed { i, d ->
            val on = mask and (1 shl i) != 0
            Pill(d, on, "${tagPrefix}_$d") { onChange(mask xor (1 shl i)) }
        }
    }
}

fun daysText(mask: Int): String =
    DAY_NAMES.filterIndexed { i, _ -> mask and (1 shl i) != 0 }.joinToString(", ").ifEmpty { "None" }

/** A muted note, for honest "not yet available" messages. Never a button. */
@Composable
fun Note(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.subtle, modifier = modifier)
}
