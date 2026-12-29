package io.github.mayueanyou.lifetracker.money

import android.content.Context
import io.github.mayueanyou.lifetracker.data.LifeDb
import io.github.mayueanyou.lifetracker.engine.DayBuilder
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.Currency
import java.util.Locale

/** Money for the screen: amounts written out, and a month's days added up. */
object Money {
    fun format(amount: Double, currency: String?): String {
        val symbol = currency?.let { code ->
            runCatching { Currency.getInstance(code).getSymbol(Locale.getDefault()) }.getOrNull()
        }
        val figure = String.format(Locale.getDefault(), "%,.2f", amount)
        return when {
            symbol == null -> figure
            symbol.length == 1 || symbol.endsWith("$") -> "$symbol$figure"
            else -> "$symbol $figure"
        }
    }

    data class Month(val byDay: Map<LocalDate, Double>, val total: Double?, val currency: String?,
                     val byCategory: Map<Category, Double> = emptyMap(), val spent: List<Spent> = emptyList())

    /**
     * One amount counted in a day's total: what it was, when, its category and
     * why, what a choice for it is kept by, and -- for a bank's charge -- the
     * notification's own words.
     */
    data class Spent(val category: Category, val name: String, val time: Long, val amount: Double,
                     val key: String, val why: String, val quote: String?,
                     /** A bank's charge whose shop could not be read: its wording, digits masked, for a report. */
                     val unread: String? = null,
                     /** For a bank's charge: each field read from it. */
                     val details: Reading.Transaction? = null)

    /** What was counted, the way the day's total counts it -- a "No cost" stay's charges and a typed twin's are not. */
    fun spent(money: DayMoney): List<Spent> = buildList {
        fun charge(c: Charge) {
            val p = c.payment
            val id = "p${p.id}"
            val shop = money.shops[id] ?: Categories.shop(p)
            add(Spent(money.categories[id] ?: Category.OTHER, shop ?: p.app, p.time, p.amount,
                Categories.keyFor(p, shop), money.why[id].orEmpty(),
                listOf(p.title, p.text).filter { it.isNotBlank() }.joinToString(" — ") + " · " + MoneyApps.name(p.pkg, p.app),
                if (shop == null) MoneyApps.name(p.pkg, p.app) + "\n" + p.text.replace(Regex("\\d"), "9") else null,
                money.details[id]))
        }
        money.perEntry.values.forEach { m ->
            m.charges.filter { !m.cleared && !it.sameAsItem }.forEach { charge(it) }
            m.items.forEach { i ->
                add(Spent(money.categories["i${i.id}"] ?: Category.OTHER, i.what ?: "Typed cost", i.at, i.amount,
                    Categories.keyFor(i), money.why["i${i.id}"].orEmpty(), null))
            }
        }
        money.unplaced.filter { !it.sameAsItem }.forEach { charge(it) }
    }.sortedBy { it.time }

    private class DayTotal(val total: Double?, val currency: String?, val byCategory: Map<Category, Double>, val spent: List<Spent>)

    // A past day's total does not change unless its money or its positions
    // do, so it is kept against a fingerprint of those and reused.
    private val totals = HashMap<LocalDate, Pair<String, DayTotal>>()

    suspend fun month(context: Context, month: YearMonth, zone: ZoneId = ZoneId.systemDefault()): Month {
        val db = LifeDb.get(context)
        val today = LocalDate.now(zone)
        val byDay = LinkedHashMap<LocalDate, Double>()
        val byCategory = HashMap<Category, Double>()
        val spent = ArrayList<Spent>()
        val currencies = HashSet<String>()
        val judge = Judge.load(context)
        val version = MoneyApps.version(context)
        for (d in 1..month.lengthOfMonth()) {
            val day = month.atDay(d)
            if (day > today) break
            val from = day.atStartOfDay(zone).toInstant().toEpochMilli()
            val until = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val payments = Purchases.between(context, from, until, judge).payments
            val items = db.money().items(from, until)
            if (payments.isEmpty() && items.isEmpty()) continue     // nothing to add up: skip the day's replay
            val print = "$version|${payments.map { it.id }}|${items.map { it.id }}|${db.fixes().countBetween(from, until)}"
            val result = synchronized(totals) { totals[day]?.takeIf { it.first == print && day != today }?.second }
                ?: DayBuilder.build(context, day, zone, withScreen = false).money.let { DayTotal(it.total, it.currency, it.byCategory, spent(it)) }
                    .also { r -> synchronized(totals) { totals[day] = print to r } }
            result.total?.let { byDay[day] = it }
            result.currency?.let { currencies += it }
            result.byCategory.forEach { (c, v) -> byCategory[c] = (byCategory[c] ?: 0.0) + v }
            spent += result.spent
        }
        return Month(byDay, if (byDay.isEmpty()) null else Math.round(byDay.values.sum() * 100) / 100.0,
            currencies.singleOrNull(), byCategory.mapValues { Math.round(it.value * 100) / 100.0 }, spent)
    }
}
