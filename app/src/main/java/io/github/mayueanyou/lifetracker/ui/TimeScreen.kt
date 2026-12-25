package io.github.mayueanyou.lifetracker.ui

import androidx.compose.foundation.background
import io.github.mayueanyou.lifetracker.engine.TimeDays
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.clickable
import java.time.YearMonth
import io.github.mayueanyou.lifetracker.money.Categories
import io.github.mayueanyou.lifetracker.money.Category
import io.github.mayueanyou.lifetracker.money.DayMoney
import io.github.mayueanyou.lifetracker.money.Money
import io.github.mayueanyou.lifetracker.money.MoneyApps
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.mayueanyou.lifetracker.engine.DayBuilder
import io.github.mayueanyou.lifetracker.engine.DaySummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale


/**
 * The day added up: how long at each place -- every visit to it summed --
 * and how long travelling, by each way of getting about.
 */
@Composable
fun TimeScreen(day: LocalDate, onDay: (LocalDate) -> Unit) {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    var month by rememberSaveable { mutableStateOf(false) }
    var summary by remember { mutableStateOf<DaySummary?>(null) }
    var picked by remember(day, month) { mutableStateOf<String?>(null) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }
    LaunchedEffect(day, month) { summary = null }
    LaunchedEffect(day, month, refresh) {
        while (true) {
            withContext(Dispatchers.IO) {
                val zone = ZoneId.systemDefault()
                summary = if (month) {
                    val ym = YearMonth.from(day)
                    TimeDays.summary(TimeDays.month(context, ym, zone), ym, zone)
                } else {
                    val start = day.atStartOfDay(zone).toInstant().toEpochMilli()
                    val end = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
                    DaySummary.of(DayBuilder.build(context, day, zone, withScreen = false).entries, start, minOf(end, System.currentTimeMillis()))
                }
            }
            if (YearMonth.from(day) != YearMonth.now() || (!month && day != LocalDate.now())) break
            delay(60_000)      // today keeps adding up
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp)) {
        DayBar(day, onDay = onDay, figures = ::journeyFigures)
        DayOrMonth(month) { month = it }
        val s = summary
        if (s == null) return@Column
        if (s.stays.isEmpty() && s.journeys.isEmpty()) {
            Text(if (month) "Nothing recorded this month." else "Nothing recorded on this day.",
                Modifier.padding(top = 24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Column
        }
        val parts = parts(s)
        val colorOf = parts.associate { it.key to it.color }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { TimeRing(s, parts, picked, month) { picked = if (picked == it) null else it } }
            if (s.stays.isNotEmpty()) {
                item { Heading("STAYS", s.staysMs, MaterialTheme.colorScheme.primary, null) }
                items(s.stays) { ItemRow(it, s.staysMs, colorOf[it.name] ?: colorOf[OTHER_PLACES]!!, spans = !month) }
            }
            if (s.journeys.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(4.dp))
                    Heading("JOURNEYS", s.journeysMs, colorOf.getValue(JOURNEYS), s.journeysM)
                }
                items(s.journeys) { ItemRow(it, s.journeysMs, colorOf.getValue(JOURNEYS), spans = !month) }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

private const val JOURNEYS = "\u0000journeys"
private const val OTHER_PLACES = "\u0000other"
private const val NOT_RECORDED = "\u0000none"

/** One part of the ring and its row: a place, the places after the top three, or all the journeys. */
private class Part(val key: String, val label: String, val ms: Long, val color: Color)

/**
 * Journeys, then the three places stayed at longest, then the rest -- in the
 * ring order the colours were checked in (journeys orange beside the first
 * place's blue), each with a light and a dark step.
 */
@Composable
private fun parts(s: DaySummary): List<Part> {
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    fun c(light: Long, darkStep: Long) = Color(if (dark) darkStep else light)
    val places = listOf(c(0xFF2A78D6, 0xFF3987E5), c(0xFF1BAF7A, 0xFF199E70), c(0xFF4A3AA7, 0xFF9085E9))
    val top = s.stays.take(3)
    val rest = s.stays.drop(3)
    return buildList {
        if (s.journeysMs > 0) add(Part(JOURNEYS, "Journeys", s.journeysMs, c(0xFFEB6834, 0xFFD95926)))
        top.forEachIndexed { i, it -> add(Part(it.name, it.name, it.totalMs, places[i])) }
        if (rest.isNotEmpty()) add(Part(OTHER_PLACES, "${rest.size} other place${if (rest.size == 1) "" else "s"}",
            rest.sumOf { it.totalMs }, c(0xFF8B8F97, 0xFF6B7079)))
    }
}

/** The ring, the total in its middle, and a row for each part with its share -- the legend is the table. */
@Composable
private fun TimeRing(s: DaySummary, parts: List<Part>, picked: String?, month: Boolean, onPick: (String) -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    // A day's ring leaves its unrecorded hours as an empty track; a month's, which may hold
    // whole days the phone was off, shares out only the time recorded -- the rest is said below.
    val whole = (s.staysMs + s.journeysMs + if (month) 0 else s.unrecordedMs).coerceAtLeast(1)
    Column {
        Box(Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
            RingChart(parts.map { Slice(it.key, it.color, it.ms.toDouble()) }, picked, onPick, whole = whole.toDouble())
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val p = parts.firstOrNull { it.key == picked }
                Text(spellMs(p?.ms ?: (s.staysMs + s.journeysMs)), fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
                Text(p?.label ?: if (month) "recorded this month" else "recorded this day", color = muted, fontSize = 13.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(140.dp), textAlign = TextAlign.Center)
            }
        }
        val rows = parts.map { Triple(it.key, it.label, it.ms) to it.color } +
            (if (!month && s.unrecordedMs >= 60_000) listOf(Triple(NOT_RECORDED, "Not recorded", s.unrecordedMs) to MaterialTheme.colorScheme.surfaceVariant) else emptyList())
        rows.forEach { (row, color) ->
            val (key, label, ms) = row
            Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small)
                .background(if (picked == key) color.copy(alpha = .12f) else Color.Transparent)
                .clickable(enabled = key != NOT_RECORDED) { onPick(key) }.padding(vertical = 8.dp, horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(color))
                Spacer(Modifier.width(10.dp))
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (key == NOT_RECORDED) muted else MaterialTheme.colorScheme.onSurface)
                Text("${Math.round(ms * 100.0 / whole)}%", Modifier.width(52.dp), color = muted, textAlign = TextAlign.End)
                Text(spellMs(ms), Modifier.width(84.dp), fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End)
            }
        }
        if (month && s.unrecordedMs >= 3600_000) Text("Shares of the time recorded. Not recorded this month: ${spellMs(s.unrecordedMs)}" +
            " — when the phone was off or recording was stopped.", fontSize = 12.sp, color = muted, modifier = Modifier.padding(6.dp))
    }
}

/** Each day's time travelling, for the calendar on the Time tab. */
private suspend fun journeyFigures(context: android.content.Context, month: YearMonth): CalendarFigures {
    val days = TimeDays.month(context, month)
    val byDay = days.mapValues { TimeDays.journeyMs(it.value) }.filterValues { it >= 60_000 }
    return CalendarFigures(byDay.mapValues { spellMs(it.value) },
        byDay.values.sum().takeIf { it > 0 }?.let { spellMs(it) + " travelling" }, Color(0xFFEB6834))
}

@Composable
private fun Heading(title: String, ms: Long, colour: Color, metres: Double?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = 12.sp, letterSpacing = .5.sp, color = colour, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.weight(1f))
        Text(spellMs(ms) + (metres?.takeIf { it > 0 }?.let { " · " + km(it) } ?: ""),
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** One place or way of travelling: its total, a bar against the others, and each time it happened. */
@Composable
private fun ItemRow(item: DaySummary.Item, of: Long, colour: Color, spans: Boolean = true) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text((item.mode?.icon?.plus(" ") ?: "") + item.name, Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(spellMs(item.totalMs), fontWeight = FontWeight.SemiBold)
        }
        val times = item.spans.size
        Text(
            (if (item.mode == null) "$times visit${if (times == 1) "" else "s"}" else "$times trip${if (times == 1) "" else "s"}") +
                (item.distanceM.takeIf { it > 0 }?.let { " · " + km(it) } ?: ""),
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)) {
            Box(Modifier.fillMaxWidth((item.totalMs.toFloat() / of.coerceAtLeast(1)).coerceIn(0.02f, 1f))
                .fillMaxHeight().background(colour))
        }
        Spacer(Modifier.height(4.dp))
        // Each time, so the total can be checked against the day: "12:00 AM – 10:00 AM · 10h".
        if (spans) item.spans.forEach { span ->
            Row {
                Text("${timeOfDay(span.start)} – ${timeOfDay(span.end)}" +
                    (if (span.what.isNotEmpty()) "  ${span.what}" else ""),
                    Modifier.weight(1f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(spellMs(span.end - span.start), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** To the nearest minute, so a day's parts add up to its whole. */
private fun spellMs(ms: Long) = if (ms < 30_000) "<1m" else spellMinutes((ms + 30_000) / 60_000)

private fun km(metres: Double) = String.format(Locale.getDefault(), "%.1f km", metres / 1000)
