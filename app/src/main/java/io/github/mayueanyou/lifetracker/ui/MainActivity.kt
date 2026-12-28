package io.github.mayueanyou.lifetracker.ui

import android.content.Intent
import android.os.Bundle
import io.github.mayueanyou.lifetracker.location.LocationService
import io.github.mayueanyou.lifetracker.location.Recording
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SegmentedButton
import io.github.mayueanyou.lifetracker.screentime.MonthScreenTime
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.mayueanyou.lifetracker.screentime.AppTime
import io.github.mayueanyou.lifetracker.screentime.DayScreenTime
import io.github.mayueanyou.lifetracker.screentime.ScreenTimeStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class MainActivity : ComponentActivity() {
    override fun onResume() {
        super.onResume()
        // Android may refuse to restart a stopped recorder from the background,
        // but never while the app is open -- so opening it always resumes recording.
        if (Recording.wanted(this) && Recording.hasForeground(this) && !LocationService.running) {
            Recording.start(this)
        }
        // Location just allowed, and recording never turned off by you: it starts by itself.
        if (!Recording.wanted(this) && !Recording.turnedOffByYou(this) && Recording.hasForeground(this)) {
            Recording.start(this)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val scheme = if (isSystemInDarkTheme()) darkColorScheme(primary = Accent) else lightColorScheme(primary = Accent)
            MaterialTheme(colorScheme = scheme) { Home() }
        }
    }
}

private val Accent = Color(0xFF4F46E5)

private const val OTHER_APPS = "\u0000other"

/** Away longer than this, and the app comes back on today. */
private const val AWAY_MS = 30 * 60_000L

/** Record, Time, Money, Screen time, and Settings -- where everything that needs setting up lives. */
@Composable
private fun Home() {
    val context = LocalContext.current
    // Kept when Android rebuilds the screen -- dark mode switched, the phone turned.
    var tab by rememberSaveable { mutableStateOf(0) }
    // One day for Record, Time, Money and Screen time: picked on one, shown on all. The app
    // opens on today -- and comes back to it after half an hour away, as if opened anew,
    // or at midnight when today was the day being looked at.
    var day by rememberSaveable { mutableStateOf(LocalDate.now()) }
    var leftAt by rememberSaveable { mutableStateOf(0L) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { leftAt = System.currentTimeMillis() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        val away = leftAt > 0 && System.currentTimeMillis() - leftAt > AWAY_MS
        if (away) day = LocalDate.now()
    }
    // Looking at today when midnight passes: the new today.
    LaunchedEffect(day) {
        if (day != LocalDate.now()) return@LaunchedEffect
        while (true) {
            delay(60_000)
            if (LocalDate.now() != day) { day = LocalDate.now(); break }
        }
    }
    // The tour, once, on the first open -- and from Settings whenever asked for.
    var tour by remember { mutableStateOf(!Intro.seen(context)) }
    // The setup guide, until everything the app needs is allowed -- and again if any of it is taken away.
    var setup by remember { mutableStateOf(Setup.needed(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (Setup.needed(context)) setup = true }
    if (tour) {
        IntroVideo(last = if (setup) "Get started" else "Close") { Intro.markSeen(context); tour = false }
        return
    }
    if (setup) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            SetupGuide(onDone = { setup = false; tab = 0 })
        }
        return
    }
    // A Surface, so text with no colour of its own takes the theme's -- white on dark, not black.
    androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            when (tab) {
                0 -> RecordScreen(day, { day = it }, onOpenSettings = { if (Setup.needed(context)) setup = true else tab = 4 })
                1 -> TimeScreen(day, { day = it })
                2 -> MoneyScreen(day, { day = it })
                3 -> ScreenTimeScreen(day, { day = it })
                else -> SettingsScreen(onTour = { tour = true })
            }
        }
        NavigationBar {
            NavigationBarItem(selected = tab == 0, onClick = { tab = 0 },
                icon = { Text("🗺", fontSize = 20.sp) }, label = { Text("Record") })
            NavigationBarItem(selected = tab == 1, onClick = { tab = 1 },
                icon = { Text("🕒", fontSize = 20.sp) }, label = { Text("Time") })
            NavigationBarItem(selected = tab == 2, onClick = { tab = 2 },
                icon = { Text("💰", fontSize = 20.sp) }, label = { Text("Money") })
            NavigationBarItem(selected = tab == 3, onClick = { tab = 3 },
                icon = { Text("📱", fontSize = 20.sp) }, label = { Text("Screen", maxLines = 1) })
            NavigationBarItem(selected = tab == 4, onClick = { tab = 4 },
                icon = { Text("⚙", fontSize = 20.sp) }, label = { Text("Settings", maxLines = 1) })
        }
    }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScreenTimeScreen(day: LocalDate, onDay: (LocalDate) -> Unit) {
    val context = LocalContext.current
    val store = remember { ScreenTimeStore(context) }
    var hasAccess by remember { mutableStateOf(store.hasAccess()) }
    var refresh by remember { mutableStateOf(0) }

    // Coming back from Settings, or back to the app later: look again.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasAccess = store.hasAccess()
        refresh++
    }

    // The day, or the month it is in -- as on Money.
    var month by rememberSaveable { mutableStateOf(false) }
    val data by produceState<DayScreenTime?>(null, day, hasAccess, refresh) {
        value = withContext(Dispatchers.IO) { store.day(day) }
    }
    val monthData by produceState<MonthScreenTime?>(null, java.time.YearMonth.from(day), hasAccess, refresh, month) {
        if (month) value = withContext(Dispatchers.IO) { store.month(java.time.YearMonth.from(day)) }
    }

    // No title bar: the day sits where it does on Time and Money.
    run {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp)) {
            if (!hasAccess) {
                AccessCard()
                return@Column
            }
            DayBar(day, onDay = onDay, figures = ::screenFigures)
            DayOrMonth(month) { month = it }
            val shown = if (month) monthData else null
            if (month) MonthSummary(shown) else Summary(data)
            Spacer(Modifier.height(8.dp))
            val apps = if (month) shown?.apps.orEmpty() else data?.apps.orEmpty()
            if ((if (month) shown != null else data != null) && apps.isEmpty()) {
                Text(if (month) "No screen time recorded this month." else "No screen time recorded for this day.",
                    Modifier.padding(top = 24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val longest = apps.maxOfOrNull { it.millis } ?: 1L
            val total = apps.sumOf { it.millis }.coerceAtLeast(1)
            // The four apps used most, then the rest -- the colours in the ring order they were checked in.
            val dark = androidx.compose.foundation.isSystemInDarkTheme()
            val steps = listOf(0xFF2A78D6 to 0xFF3987E5, 0xFF1BAF7A to 0xFF199E70, 0xFF4A3AA7 to 0xFF9085E9, 0xFFEB6834 to 0xFFD95926)
                .map { Color(if (dark) it.second else it.first) }
            val rest = Color(if (dark) 0xFF6B7079 else 0xFF8B8F97)
            val colorOf = apps.mapIndexed { i, a -> a.packageName to (steps.getOrNull(i) ?: rest) }.toMap()
            var picked by remember(day, month) { mutableStateOf<String?>(null) }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (apps.isNotEmpty()) item {
                    val slices = apps.take(4).map { Slice(it.packageName, colorOf.getValue(it.packageName), it.millis.toDouble()) } +
                        listOfNotNull(apps.drop(4).takeIf { it.isNotEmpty() }?.let { r -> Slice(OTHER_APPS, rest, r.sumOf { it.millis }.toDouble()) })
                    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                        RingChart(slices, picked, onPick = { picked = if (picked == it) null else it })
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            val p = picked
                            val ms = when (p) { null -> total; OTHER_APPS -> apps.drop(4).sumOf { it.millis }; else -> apps.first { it.packageName == p }.millis }
                            Text(spell(ms), fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                            Text(when (p) { null -> if (month) "on screen this month" else "on screen this day"; OTHER_APPS -> "${apps.size - 4} other apps"; else -> apps.first { it.packageName == p }.label },
                                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, maxLines = 1,
                                overflow = TextOverflow.Ellipsis, modifier = Modifier.width(140.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                    }
                }
                // The list is the ring's legend: each app's colour, share and time.
                items(apps, key = { it.packageName }) { a ->
                    val on = picked == null || picked == a.packageName || (picked == OTHER_APPS && apps.indexOf(a) >= 4)
                    Box(Modifier.alpha(if (on) 1f else 0.4f).clickable {
                        val k = if (apps.indexOf(a) >= 4) OTHER_APPS else a.packageName
                        picked = if (picked == k) null else k
                    }) { AppRow(a, longest, colorOf.getValue(a.packageName), share = a.millis * 100.0 / total) }
                }
            }
        }
    }
}

/** Screen time is asked for here, where it is used: explained, then straight to Life Tracker's switch. */
@Composable
private fun AccessCard() {
    val context = LocalContext.current
    val disclose = rememberDisclosure()
    Card(Modifier.fillMaxWidth().padding(top = 24.dp)) {
        Column(Modifier.padding(20.dp)) {
            Text("See your screen time", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            Text("How long you use each app, each day and during each place you stayed. It stays on this phone.")
            Spacer(Modifier.height(8.dp))
            Text("Android opens its Usage access page at Life Tracker's switch — turn it on, then come back.",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(16.dp))
            Button(onClick = { disclose(Disclosure.USAGE) { Access.openUsage(context) } }) { Text("Turn on") }
        }
    }
}

@Composable
internal fun DayBar(day: LocalDate, onDay: (LocalDate) -> Unit,
                    figures: (suspend (android.content.Context, java.time.YearMonth) -> CalendarFigures)? = null) {
    val today = LocalDate.now()
    // Tapping the day's name opens the month, each day with this tab's figure -- as on Record.
    var picking by remember { mutableStateOf(false) }
    if (picking && figures != null) MonthCalendar(day, onPick = { picking = false; onDay(it) }, onDismiss = { picking = false }, figures = figures)
    val name = when (day) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> day.format(DateTimeFormatter.ofPattern("EEE, MMM d"))
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { onDay(day.minusDays(1)) }) { Text("‹", fontSize = 24.sp) }
        Text(name + if (figures != null) " ▾" else "",
            Modifier.weight(1f).then(if (figures != null) Modifier.clickable { picking = true } else Modifier),
            style = MaterialTheme.typography.titleMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        TextButton(onClick = { onDay(day.plusDays(1)) }, enabled = day < today) { Text("›", fontSize = 24.sp) }
    }
}

@Composable
private fun Summary(data: DayScreenTime?) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        // The total sits in the ring's middle; here, what goes with it.
        Text(
            if (data == null) "" else "${data.unlocks} unlock${if (data.unlocks == 1) "" else "s"} · ${data.apps.size} app${if (data.apps.size == 1) "" else "s"}",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** A month: its total, the average over the days recorded, unlocks and apps. */
@Composable
private fun MonthSummary(data: MonthScreenTime?) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (data != null && data.daysRecorded > 0) {
            Text("about ${spell(data.totalMillis / data.daysRecorded)} a day, over ${data.daysRecorded} day" +
                if (data.daysRecorded == 1) "" else "s", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("${data.unlocks} unlock${if (data.unlocks == 1) "" else "s"} · ${data.apps.size} app${if (data.apps.size == 1) "" else "s"}",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun AppRow(app: AppTime, longest: Long, color: Color, share: Double) {
    val context = LocalContext.current
    val icon by produceState<ImageBitmap?>(null, app.packageName) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.packageManager.getApplicationIcon(app.packageName).toBitmap(96, 96).asImageBitmap()
            }.getOrNull()
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(9.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
            icon?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize()) }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row {
                Text(app.label, Modifier.weight(1f), maxLines = 1, style = MaterialTheme.typography.bodyLarge)
                Text("${Math.round(share)}%  ·  " + spell(app.millis), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(4.dp))
            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)) {
                Box(Modifier.fillMaxWidth((app.millis.toFloat() / longest).coerceIn(0.02f, 1f)).fillMaxSize()
                    .background(color))
            }
        }
    }
}

private fun spell(millis: Long): String {
    val minutes = millis / 60_000
    if (minutes < 1) return "${millis / 1000}s"
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h == 0L -> "${m}m"
        m == 0L -> "${h}h"
        else -> "${h}h ${m}m"
    }
}

/** Each day's screen time, for the calendar on the Screen tab. */
private suspend fun screenFigures(context: android.content.Context, month: java.time.YearMonth): CalendarFigures {
    val store = ScreenTimeStore(context)
    val today = LocalDate.now()
    val byDay = (1..month.lengthOfMonth()).map { month.atDay(it) }.filter { it <= today }
        .mapNotNull { d -> store.day(d)?.takeIf { it.totalMillis >= 60_000 }?.let { d to it.totalMillis } }.toMap()
    return CalendarFigures(byDay.mapValues { spell(it.value) }, byDay.values.sum().takeIf { it > 0 }?.let { spell(it) },
        Color(0xFF6366F1))
}
