package io.github.mayueanyou.lifetracker.ui

import androidx.compose.foundation.background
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

private val STAY_COLOUR = Color(0xFF6366F1)
private val JOURNEY_COLOUR = Color(0xFF0EA5E9)

/**
 * The day added up: how long at each place -- every visit to it summed --
 * and how long travelling, by each way of getting about.
 */
@Composable
fun SummaryScreen() {
    val context = LocalContext.current
    var day by remember { mutableStateOf(LocalDate.now()) }
    var refresh by remember { mutableIntStateOf(0) }
    var summary by remember { mutableStateOf<DaySummary?>(null) }
    var spending by remember { mutableStateOf<Spending?>(null) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }
    // A purchase read, or a category changed: added up again at once.
    DisposableEffect(Unit) {
        val stop = MoneyApps.watch(context) { refresh++ }
        onDispose { stop() }
    }

    LaunchedEffect(day) { summary = null; spending = null }
    LaunchedEffect(day, refresh) {
        while (true) {
            withContext(Dispatchers.IO) {
                val zone = ZoneId.systemDefault()
                val start = day.atStartOfDay(zone).toInstant().toEpochMilli()
                val end = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
                val record = DayBuilder.build(context, day, zone)
                summary = DaySummary.of(record.entries, start, minOf(end, System.currentTimeMillis()))
                spending = Spending(day, record.money, Money.month(context, YearMonth.from(day), zone))
            }
            if (day != LocalDate.now()) break
            delay(60_000)      // today keeps adding up
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp)) {
        DayBar(day, onDay = { day = it })
        val s = summary
        if (s == null) return@Column
        val money = spending?.takeIf { it.hasAny }
        if (s.stays.isEmpty() && s.journeys.isEmpty() && money == null) {
            Text("Nothing recorded on this day.", Modifier.padding(top = 24.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Column
        }
        if (s.stays.isNotEmpty() || s.journeys.isNotEmpty()) Totals(s)
        Spacer(Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (money != null) item { SpendingCard(money) }
            if (s.stays.isNotEmpty()) {
                item { Heading("STAYS", s.staysMs, STAY_COLOUR, null) }
                items(s.stays) { ItemRow(it, s.staysMs, STAY_COLOUR) }
            }
            if (s.journeys.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(4.dp))
                    Heading("JOURNEYS", s.journeysMs, JOURNEY_COLOUR, s.journeysM)
                }
                items(s.journeys) { ItemRow(it, s.journeysMs, JOURNEY_COLOUR) }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

/** Stays, journeys and what was not recorded, as numbers and as one bar across the day. */
@Composable
private fun Totals(s: DaySummary) {
    val whole = (s.staysMs + s.journeysMs + s.unrecordedMs).coerceAtLeast(1)
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Total("Stays", s.staysMs, STAY_COLOUR)
        Total("Journeys", s.journeysMs, JOURNEY_COLOUR)
        if (s.unrecordedMs >= 60_000) Total("Not recorded", s.unrecordedMs, MaterialTheme.colorScheme.outlineVariant)
    }
    Row(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp))
        .background(MaterialTheme.colorScheme.surfaceVariant)) {
        if (s.staysMs > 0) Box(Modifier.weight(s.staysMs.toFloat() / whole).fillMaxHeight().background(STAY_COLOUR))
        if (s.journeysMs > 0) Box(Modifier.weight(s.journeysMs.toFloat() / whole).fillMaxHeight().background(JOURNEY_COLOUR))
        if (s.unrecordedMs > 0) Box(Modifier.weight(s.unrecordedMs.toFloat() / whole).fillMaxHeight())
    }
}

@Composable
private fun Total(label: String, ms: Long, colour: Color) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(colour))
            Spacer(Modifier.width(6.dp))
            Text(label, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(spellMs(ms), fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
    }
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
private fun ItemRow(item: DaySummary.Item, of: Long, colour: Color) {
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
        item.spans.forEach { span ->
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

/** A day's money with the month it is in, both by category, and the day's purchases to list under each. */
private class Spending(val day: LocalDate, money: DayMoney, val month: Money.Month) {
    val dayTotal = money.total
    val currency = money.currency ?: month.currency
    val byDay = money.byCategory
    val lines: List<Triple<Category, String, Pair<Long, Double>>> = buildList {
        // What was counted, the way the day's total counts it.
        money.perEntry.values.forEach { m ->
            m.charges.filter { !m.cleared && !it.sameAsItem }.forEach { c ->
                add(Triple(money.categories["p${c.payment.id}"] ?: Category.OTHER,
                    Categories.shop(c.payment) ?: c.payment.app, c.payment.time to c.payment.amount))
            }
            m.items.forEach { i ->
                add(Triple(money.categories["i${i.id}"] ?: Category.OTHER, i.what ?: "Typed cost", i.at to i.amount))
            }
        }
        money.unplaced.filter { !it.sameAsItem }.forEach { c ->
            add(Triple(money.categories["p${c.payment.id}"] ?: Category.OTHER,
                Categories.shop(c.payment) ?: c.payment.app, c.payment.time to c.payment.amount))
        }
    }.sortedBy { it.third.first }
    val hasAny = (dayTotal ?: 0.0) > 0 || (month.total ?: 0.0) > 0
}

/**
 * Where the money went: the day and its month, side by side, in five
 * categories. Tapping one lists the day's purchases in it -- each can be
 * moved to another category from its stay.
 */
@Composable
private fun SpendingCard(sp: Spending) {
    var open by remember(sp.day) { mutableStateOf<Category?>(null) }
    val monthName = sp.day.month.getDisplayName(java.time.format.TextStyle.FULL, Locale.getDefault())
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("SPENDING", fontSize = 12.sp, letterSpacing = .5.sp, color = MONEY_GREEN, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            Text((sp.dayTotal?.let { Money.format(it, sp.currency) + " this day · " } ?: "") +
                (sp.month.total?.let { Money.format(it, sp.currency) + " in $monthName" } ?: ""), fontSize = 12.sp, color = muted)
        }
        Spacer(Modifier.height(6.dp))
        // The day's split -- or, on a day with none, the month's.
        val bar = sp.byDay.ifEmpty { sp.month.byCategory }
        val whole = bar.values.sum().takeIf { it > 0 }
        if (whole != null) {
            Row(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp))) {
                Category.entries.forEach { c -> bar[c]?.let { v -> Box(Modifier.weight((v / whole).toFloat()).fillMaxHeight().background(Color(c.colour))) } }
            }
            Spacer(Modifier.height(8.dp))
        }
        Row {
            Spacer(Modifier.weight(1f))
            Text("Day", Modifier.width(84.dp), fontSize = 11.sp, color = muted, textAlign = TextAlign.End)
            Text(monthName.take(3), Modifier.width(84.dp), fontSize = 11.sp, color = muted, textAlign = TextAlign.End)
        }
        Category.entries.filter { (sp.byDay[it] ?: 0.0) > 0 || (sp.month.byCategory[it] ?: 0.0) > 0 }
            .sortedByDescending { sp.month.byCategory[it] ?: 0.0 }
            .forEach { c ->
                val dayAmount = sp.byDay[c]
                Row(Modifier.fillMaxWidth().clickable(enabled = dayAmount != null) { open = if (open == c) null else c }
                    .padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(Color(c.colour)))
                    Spacer(Modifier.width(8.dp))
                    Text("${c.icon} ${c.label}" + if (dayAmount != null) (if (open == c) "  ▴" else "  ▾") else "",
                        Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Text(dayAmount?.let { Money.format(it, sp.currency) } ?: "—", Modifier.width(84.dp),
                        fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End)
                    Text(sp.month.byCategory[c]?.let { Money.format(it, sp.currency) } ?: "—", Modifier.width(84.dp),
                        color = muted, textAlign = TextAlign.End)
                }
                if (open == c) sp.lines.filter { it.first == c }.forEach { (_, name, at) ->
                    Row(Modifier.padding(start = 18.dp, bottom = 4.dp)) {
                        Text("${timeOfDay(at.first)}  $name", Modifier.weight(1f), fontSize = 13.sp, color = muted,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(Money.format(at.second, sp.currency), fontSize = 13.sp, color = muted)
                    }
                }
            }
        Text("Tap a purchase's category in its stay to change it — for that shop from then on.",
            fontSize = 11.sp, color = muted, modifier = Modifier.padding(top = 4.dp))
    }
}
