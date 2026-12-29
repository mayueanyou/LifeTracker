package io.github.mayueanyou.lifetracker.money

import android.app.Notification
import android.content.pm.PackageManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import io.github.mayueanyou.lifetracker.Diagnostics
import io.github.mayueanyou.lifetracker.data.LifeDb
import io.github.mayueanyou.lifetracker.data.PaymentRow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Reads purchases out of notifications as they arrive. Only a notification
 * that reads as money spent is kept -- its app, words and amount -- and
 * nothing else any notification says is stored or leaves the phone.
 */
class NotificationReader : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onListenerConnected() {
        // Whatever is still in the shade was posted while we were not listening.
        val showing = runCatching { activeNotifications }.getOrNull().orEmpty()
        scope.launch { showing.forEach { read(it) } }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        scope.launch { runCatching { read(sbn) }.onFailure { Diagnostics.note(this@NotificationReader, "money: could not read -- ${Diagnostics.trace(it)}") } }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun read(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val extras = n.extras ?: return
        val title = clean(extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())
        val app = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString()
        }.getOrElse { if (it is PackageManager.NameNotFoundException) sbn.packageName else sbn.packageName }
            .split(Regex("\\s+")).joinToString(" ")   // labels carry non-breaking spaces surprisingly often

        // A conversation -- texts from one number -- holds every message still unread. Each
        // is read on its own, at its own time: joined, an earlier text's words ("your code is",
        // "balance") would decide for a purchase that came after it.
        val conversation = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)
            ?.messages?.mapNotNull { m ->
                val text = clean(m.text?.toString()).ifEmpty { return@mapNotNull null }
                Message(clean(m.person?.name?.toString()).ifEmpty { title }, text,
                    m.timestamp.takeIf { it > 0 && kotlin.math.abs(it - sbn.postTime) < WEEK_MS } ?: sbn.postTime)
            }.orEmpty()
        val messages = conversation.ifEmpty {
            val big = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
            val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.joinToString(" ")
            val text = clean(big ?: lines ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString())
            // The time it says it happened, unless that is nonsense; otherwise when it was posted.
            listOf(Message(title, text, n.`when`.takeIf { kotlin.math.abs(it - sbn.postTime) < 24 * 3600_000L } ?: sbn.postTime))
        }

        // Android 15+ hides from apps that read notifications any that seems to hold a
        // one-time code -- and a whole conversation while such a text is in it, so a
        // purchase texted after a code cannot be read either. Nothing can be read then;
        // what can be done is say so, where it may have cost a purchase.
        if (messages.any { it.text == HIDDEN } || clean(extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()) == HIDDEN) {
            // Android blanks the title and each sender too; a conversation's own title is left.
            val sender = clean(extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString())
                .ifEmpty { title }.ifEmpty { messages.map { it.title }.firstOrNull { it.isNotEmpty() && it != HIDDEN }.orEmpty() }
            hidden(sbn.packageName, app, sender)
            return
        }
        messages.forEach { readOne(sbn.packageName, app, it) }
    }

    private class Message(val title: String, val text: String, val time: Long)

    private fun clean(s: String?) = s.orEmpty().split(Regex("\\s+")).joinToString(" ").trim()

    private suspend fun readOne(pkg: String, app: String, message: Message) {
        val (title, text, time) = Triple(message.title, message.text, message.time)
        val found = Reading.read(title, text, MoneyApps.homeCurrency()) ?: return
        val amount = found.amount
        val dao = LifeDb.get(this).money()
        val maybe = found.kind == Reading.Kind.MAYBE
        // An amount with nothing saying it was spent is kept for review only
        // from an app that counts -- or one you made a rule for -- not from
        // every shop advertising a price.
        if (maybe && !MoneyApps.counts(this, pkg) &&
            dao.rules().none { it.pkg == pkg && it.pattern == Reading.pattern(title, text) }) return
        if (dao.countSame(pkg, text, time, SAME_WITHIN_MS) > 0) return
        // A wording no one taught the app: learned from this sender's earlier messages.
        val merchant = Reading.merchant(app, title, text, useTitle = KnownApps.role(pkg) !in setOf(Role.MESSAGES, Role.EMAIL))
            ?: Reading.merchantByTemplate(text, dao.textsFrom(pkg, title))
        dao.insertPayment(
            PaymentRow(
                time = time, pkg = pkg, app = app, title = title, text = text,
                amount = amount.value, currency = amount.currency, merchant = merchant,
                kind = if (maybe) PaymentRow.KIND_MAYBE else PaymentRow.KIND_PURCHASE,
            ),
        )
        dao.pruneReview(System.currentTimeMillis() - REVIEW_KEEP_MS)
        MoneyApps.changed(this)
        Diagnostics.note(this, "money: read ${if (maybe) "an amount to review" else "a purchase"} from $app" +
            if (MoneyApps.counts(this, pkg)) "" else " (not counted yet)")
        // A new app: ask once whether its purchases count.
        if (!maybe && !MoneyApps.decided(this, pkg) && MoneyApps.firstAsk(this, pkg)) {
            Ask.about(this, pkg, app,
                Money.format(amount.value, amount.currency) + (merchant?.let { " at $it" } ?: ""))
        }
    }

    /**
     * Kept, from an app that may carry purchases -- one that counts, or the
     * texts app -- to be shown in Settings › Money. You are told at once only
     * where a purchase is likely what was hidden: a sender that has sent
     * purchases before, or a bank's own app. A sign-in code from anyone else
     * is not worth a notification.
     */
    private suspend fun hidden(pkg: String, app: String, sender: String) {
        val role = KnownApps.role(pkg)
        if (!MoneyApps.counts(this, pkg) && role != Role.MESSAGES) return
        if (!MoneyApps.noteHidden(this, pkg, app, sender, System.currentTimeMillis())) return   // the same conversation again
        Diagnostics.note(this, "money: Android hid a notification from $app" + (if (sender.isNotEmpty()) " ($sender)" else "") + " as sensitive")
        val likely = role == Role.BANK || (sender.isNotEmpty() && LifeDb.get(this).money().purchasesFrom(pkg, sender) > 0)
        if (likely) Ask.hidden(this, app, sender)
    }

    companion object {
        private const val SAME_WITHIN_MS = 30 * 60 * 1000L
        private const val HIDDEN = "Sensitive notification content hidden"
        private const val REVIEW_KEEP_MS = 7 * 24 * 3600_000L
        private const val WEEK_MS = 7 * 24 * 3600_000L
    }
}
