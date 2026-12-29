package io.github.mayueanyou.lifetracker.money

import android.content.Context
import io.github.mayueanyou.lifetracker.data.LifeDb
import io.github.mayueanyou.lifetracker.data.PaymentRow

/**
 * Each charge read into a [Reading.Transaction]. The shop is, in order: the
 * name read when it came in; read again with today's rules
 * ([Categories.shop]); or learned from the sender's other messages
 * ([Reading.merchantByTemplate]). The other fields are read from its words.
 */
object Shops {
    suspend fun of(context: Context, payments: List<PaymentRow>): Map<Long, Reading.Transaction> {
        val dao = LifeDb.get(context).money()
        val siblings = HashMap<Pair<String, String>, List<String>>()
        val home = MoneyApps.homeCurrency()
        return payments.associate { p ->
            val shop = Categories.shop(p) ?: Reading.merchantByTemplate(p.text,
                siblings.getOrPut(p.pkg to p.title) { dao.textsFrom(p.pkg, p.title) })
            p.id to Reading.transaction(MoneyApps.name(p.pkg, p.app), p.title, p.text, shop, home,
                appIsBank = KnownApps.role(p.pkg) == Role.BANK)
        }
    }
}
