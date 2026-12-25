package io.github.mayueanyou.lifetracker.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.mayueanyou.lifetracker.engine.DayBuilder
import io.github.mayueanyou.lifetracker.money.Category
import io.github.mayueanyou.lifetracker.money.Money
import io.github.mayueanyou.lifetracker.money.MoneyApps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot

/** What the Money tab shows for the day, and for the month it is in. */
private class Spending(val day: LocalDate, val dayTotal: Double?, val dayBy: Map<Category, Double>, val daySpent: List<Money.Spent>,
                       val month: Money.Month, val currency: String?)

/**
 * Where the money went, by category: the day or its month as a ring -- each
 * slice its share, named and priced below -- and, under any category tapped,
 * what was bought in it. A purchase's category is changed from its stay.
 */
@Composable
fun MoneyScreen(day: LocalDate, onDay: (LocalDate) -> Unit) {
    val context = LocalContext.current
    var month by rememberSaveable { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    var data by remember { mutableStateOf<Spending?>(null) }
    var picked by remember(day, month) { mutableStateOf<Category?>(null) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }
    // A purchase read, or a category changed: added up again at once.
    DisposableEffect(Unit) {
        val stop = MoneyApps.watch(context) { refresh++ }
        onDispose { stop() }
    }
    LaunchedEffect(YearMonth.from(day)) { data = null }
    LaunchedEffect(day, refresh) {
        while (true) {
            data = withContext(Dispatchers.IO) {
                val zone = ZoneId.systemDefault()
                val money = DayBuilder.build(context, day, zone, withScreen = false).money
                val m = Money.month(context, YearMonth.from(day), zone)
                Spending(day, money.total, money.byCategory, Money.spent(money), m, money.currency ?: m.currency)
            }
            if (day != LocalDate.now()) break
            delay(60_000)
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp)) {
        DayBar(day, onDay = onDay)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(selected = !month, onClick = { month = false }, shape = SegmentedButtonDefaults.itemShape(0, 2)) {
                Text("This day")
            }
            SegmentedButton(selected = month, onClick = { month = true }, shape = SegmentedButtonDefaults.itemShape(1, 2)) {
                Text(day.month.getDisplayName(TextStyle.FULL, Locale.getDefault()))
            }
        }
        val d = data ?: return@Column
        val by = if (month) d.month.byCategory else d.dayBy
        val total = if (month) d.month.total else d.dayTotal
        val spent = if (month) d.month.spent else d.daySpent
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        if (total == null || total <= 0.0 || by.isEmpty()) {
            Text(if (month) "Nothing spent this month yet." else "Nothing spent on this day.",
                Modifier.padding(top = 32.dp).fillMaxWidth(), color = muted, textAlign = TextAlign.Center)
            return@Column
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            item {
                Box(Modifier.fillMaxWidth().padding(vertical = 20.dp), contentAlignment = Alignment.Center) {
                    Ring(by, picked, onPick = { picked = if (picked == it) null else it })
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        val shown = picked?.let { by[it] } ?: total
                        Text(Money.format(shown, d.currency), fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
                        Text(picked?.label ?: if (month) "in ${d.day.month.getDisplayName(TextStyle.FULL, Locale.getDefault())}" else "this day",
                            color = muted, fontSize = 13.sp)
                    }
                }
            }
            // The legend is the table: every slice named, with its share and amount -- never colour alone.
            Category.entries.filter { (by[it] ?: 0.0) > 0 }.sortedByDescending { by[it] }.forEach { c ->
                val amount = by.getValue(c)
                item(key = c.name) {
                    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small)
                        .background(if (picked == c) c.color().copy(alpha = .12f) else androidx.compose.ui.graphics.Color.Transparent)
                        .clickable { picked = if (picked == c) null else c }.padding(vertical = 10.dp, horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(12.dp).clip(CircleShape).background(c.color()))
                        Spacer(Modifier.width(10.dp))
                        Text("${c.icon}  ${c.label}", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Text("${Math.round(amount / total * 100)}%", Modifier.width(52.dp), color = muted, textAlign = TextAlign.End)
                        Text(Money.format(amount, d.currency), Modifier.width(96.dp), fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End)
                    }
                }
                if (picked == c) item(key = c.name + "-list") { Bought(spent.filter { it.category == c }, month, d.currency) }
            }
            item {
                Text("Tap a slice or a row to see what was bought. To move a purchase to another category, " +
                    "tap its category in its stay — that shop goes there from then on.",
                    fontSize = 12.sp, color = muted, modifier = Modifier.padding(top = 12.dp, bottom = 24.dp))
            }
        }
    }
}

/**
 * The share of each category as a ring, in the categories' own order --
 * the order their colours were checked in -- with a hairline of surface
 * between slices. The one picked stands out; a tap on a slice picks it.
 */
@Composable
private fun Ring(by: Map<Category, Double>, picked: Category?, onPick: (Category) -> Unit) {
    val slices = Category.entries.mapNotNull { c -> by[c]?.takeIf { it > 0 }?.let { c to it } }
    val total = slices.sumOf { it.second }
    val colours = slices.map { it.first.color() }
    Canvas(Modifier.size(220.dp).pointerInput(slices) {
        detectTapGestures { at ->
            val cx = size.width / 2f
            val cy = size.height / 2f
            val r = hypot(at.x - cx, at.y - cy)
            if (r < size.width * 0.25f || r > size.width * 0.52f) return@detectTapGestures
            // Clockwise from twelve o'clock, as the slices are drawn.
            val deg = ((Math.toDegrees(atan2((at.y - cy).toDouble(), (at.x - cx).toDouble())) + 90 + 360) % 360)
            var from = 0.0
            for ((c, v) in slices) {
                val sweep = v / total * 360
                if (deg < from + sweep) { onPick(c); return@detectTapGestures }
                from += sweep
            }
        }
    }) {
        val thick = 30.dp.toPx()
        val ringR = size.minDimension / 2 - thick / 2 - 6.dp.toPx()
        // A 2 dp gap of surface between slices, as an angle at the ring's middle.
        val gapDeg = if (slices.size > 1) (2.dp.toPx() / (2 * PI * ringR) * 360).toFloat() else 0f
        var start = -90f
        slices.forEachIndexed { i, (c, v) ->
            val sweep = (v / total * 360).toFloat()
            val on = picked == null || picked == c
            val w = if (picked == c) thick + 10.dp.toPx() else thick
            drawArc(
                color = colours[i].copy(alpha = if (on) 1f else 0.3f),
                startAngle = start + gapDeg / 2, sweepAngle = (sweep - gapDeg).coerceAtLeast(0.5f), useCenter = false,
                topLeft = Offset(size.width / 2 - ringR, size.height / 2 - ringR), size = Size(ringR * 2, ringR * 2),
                style = Stroke(width = w),
            )
            start += sweep
        }
    }
}

/** What was bought in a category: the day's purchases one by one, or the month's by shop, largest first. */
@Composable
private fun Bought(spent: List<Money.Spent>, month: Boolean, currency: String?) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxWidth().padding(start = 28.dp, end = 6.dp, bottom = 6.dp)) {
        if (!month) spent.forEach { s ->
            Row(Modifier.padding(vertical = 3.dp)) {
                Text("${timeOfDay(s.time)}  ${s.name}", Modifier.weight(1f), fontSize = 14.sp, color = muted,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(Money.format(s.amount, currency), fontSize = 14.sp, color = muted)
            }
        } else spent.groupBy { it.name.lowercase(Locale.ROOT) }.values
            .map { list -> Triple(list.first().name, list.size, list.sumOf { it.amount }) }
            .sortedByDescending { it.third }
            .forEach { (name, times, sum) ->
                Row(Modifier.padding(vertical = 3.dp)) {
                    Text(name + if (times > 1) "  ×$times" else "", Modifier.weight(1f), fontSize = 14.sp, color = muted,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(Money.format(sum, currency), fontSize = 14.sp, color = muted)
                }
            }
    }
}
