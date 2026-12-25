package io.github.mayueanyou.lifetracker.engine

import android.content.Context
import io.github.mayueanyou.lifetracker.data.LifeDb
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * Each day's stays and journeys, for adding up a month. Working a day out
 * replays its positions, so a past day is kept against a fingerprint of what
 * it is made from -- its positions, your places, the names looked up -- and
 * worked out again only when one of those changes. Today never is.
 */
object TimeDays {
    private val kept = HashMap<LocalDate, Pair<String, List<Entry>>>()

    suspend fun month(context: Context, month: YearMonth, zone: ZoneId = ZoneId.systemDefault()): Map<LocalDate, List<Entry>> {
        val db = LifeDb.get(context)
        val today = LocalDate.now(zone)
        val first = db.fixes().firstTime() ?: return emptyMap()
        val firstDay = java.time.Instant.ofEpochMilli(first).atZone(zone).toLocalDate()
        val places = db.places().places().joinToString("|") { "${it.id}:${it.name}:${it.radius}" }.hashCode()
        val names = db.places().lookups().count { it.name != null }
        val out = LinkedHashMap<LocalDate, List<Entry>>()
        for (d in 1..month.lengthOfMonth()) {
            val day = month.atDay(d)
            if (day > today) break
            if (day < firstDay) continue
            val from = day.atStartOfDay(zone).toInstant().toEpochMilli()
            val until = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val print = "${db.fixes().countBetween(from, until)}|$places|$names"
            val entries = synchronized(kept) { kept[day]?.takeIf { it.first == print && day != today }?.second }
                ?: DayBuilder.build(context, day, zone, withScreen = false).entries
                    .also { e -> if (day != today) synchronized(kept) { kept[day] = print to e } }
            out[day] = entries
        }
        return out
    }

    /** A month added up: every place over all its visits, every way of travelling, from the first day recorded until now. */
    fun summary(days: Map<LocalDate, List<Entry>>, month: YearMonth, zone: ZoneId = ZoneId.systemDefault()): DaySummary? {
        val first = days.keys.minOrNull() ?: return null
        val from = maxOf(month.atDay(1), first).atStartOfDay(zone).toInstant().toEpochMilli()
        val until = minOf(month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli(), System.currentTimeMillis())
        return DaySummary.of(days.values.flatten(), from, until)
    }

    /** How long a day was spent travelling. */
    fun journeyMs(entries: List<Entry>): Long = entries.filterIsInstance<Entry.JourneyEntry>().sumOf { it.end - it.start }
}
