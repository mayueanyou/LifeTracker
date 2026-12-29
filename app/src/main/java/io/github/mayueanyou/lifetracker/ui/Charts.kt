package io.github.mayueanyou.lifetracker.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.fillMaxWidth
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot

/** One part of a ring: what it stands for, its colour and its size. */
class Slice<K>(val key: K, val color: Color, val value: Double)

/**
 * Parts of a whole as a ring, clockwise from twelve o'clock, a hairline of
 * surface between slices. [whole] larger than the slices leaves the rest of
 * the ring as an empty track -- time not recorded, say. The picked slice
 * stands out and the others fade; a tap on a slice picks it.
 */
@Composable
fun <K> RingChart(slices: List<Slice<K>>, picked: K?, onPick: (K) -> Unit, whole: Double = slices.sumOf { it.value }) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    val shown = slices.filter { it.value > 0 }
    val total = maxOf(whole, shown.sumOf { it.value }).takeIf { it > 0 } ?: return
    Canvas(Modifier.size(220.dp).pointerInput(shown, total) {
        detectTapGestures { at ->
            val cx = size.width / 2f
            val cy = size.height / 2f
            val r = hypot(at.x - cx, at.y - cy)
            if (r < size.width * 0.25f || r > size.width * 0.52f) return@detectTapGestures
            val deg = ((Math.toDegrees(atan2((at.y - cy).toDouble(), (at.x - cx).toDouble())) + 90 + 360) % 360)
            var from = 0.0
            for (s in shown) {
                val sweep = s.value / total * 360
                if (deg < from + sweep) { onPick(s.key); return@detectTapGestures }
                from += sweep
            }
        }
    }) {
        val thick = 30.dp.toPx()
        val ringR = size.minDimension / 2 - thick / 2 - 6.dp.toPx()
        val box = Offset(size.width / 2 - ringR, size.height / 2 - ringR)
        val boxSize = Size(ringR * 2, ringR * 2)
        if (whole > shown.sumOf { it.value }) drawArc(track, 0f, 360f, false, box, boxSize, style = Stroke(width = thick))
        // A 2 dp gap of surface between slices, as an angle at the ring's middle.
        val gapDeg = if (shown.size > 1 || whole > shown.sumOf { it.value }) (2.dp.toPx() / (2 * PI * ringR) * 360).toFloat() else 0f
        var start = -90f
        shown.forEach { s ->
            val sweep = (s.value / total * 360).toFloat()
            val on = picked == null || picked == s.key
            drawArc(
                color = s.color.copy(alpha = if (on) 1f else 0.3f),
                startAngle = start + gapDeg / 2, sweepAngle = (sweep - gapDeg).coerceAtLeast(0.5f), useCenter = false,
                topLeft = box, size = boxSize,
                style = Stroke(width = if (picked == s.key) thick + 10.dp.toPx() else thick),
            )
            start += sweep
        }
    }
}

/** "This day" or "This month" -- the same switch on Time, Money and Screen. */
@Composable
fun DayOrMonth(month: Boolean, onMonth: (Boolean) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        SegmentedButton(selected = !month, onClick = { onMonth(false) }, shape = SegmentedButtonDefaults.itemShape(0, 2)) {
            Text("This day")
        }
        SegmentedButton(selected = month, onClick = { onMonth(true) }, shape = SegmentedButtonDefaults.itemShape(1, 2)) {
            Text("This month")
        }
    }
}

/** A purchase's fields beyond shop and amount, on one line: where, which card, which bank, online. */
@Composable
fun TransactionFields(t: io.github.mayueanyou.lifetracker.money.Reading.Transaction?) {
    if (t == null) return
    val parts = listOfNotNull(
        t.location?.let { "📍 $it" },
        t.card?.let { "💳 •$it" },
        t.bank?.let { "🏦 $it" },
        if (t.online) "🌐 online" else null,
    )
    if (parts.isEmpty()) return
    Text(parts.joinToString("   "), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
}
