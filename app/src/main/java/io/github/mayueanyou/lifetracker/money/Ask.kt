package io.github.mayueanyou.lifetracker.money

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import io.github.mayueanyou.lifetracker.R
import io.github.mayueanyou.lifetracker.location.Recording
import io.github.mayueanyou.lifetracker.ui.MainActivity

/**
 * The once-per-app question: "Found $12.40 at Starbucks from Chase -- count
 * purchases from Chase?" Answered from the notification itself, or later in
 * Settings, where an unanswered app waits at the top of Money.
 */
object Ask {
    private const val CHANNEL = "money"
    const val ACTION = "io.github.mayueanyou.lifetracker.MONEY_ANSWER"
    const val EXTRA_PKG = "pkg"
    const val EXTRA_COUNT = "count"

    fun about(context: Context, pkg: String, app: String, found: String) {
        if (!Recording.hasNotifications(context)) return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Money", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Asks once whether purchases from a new app should count."
            })
        }
        val name = MoneyApps.name(pkg, app)
        val role = KnownApps.role(pkg)
        val text = "Found $found from $name. Count purchases from $name?" +
            if (role != Role.OTHER) " ${role.hint}" else ""
        fun answer(count: Boolean, code: Int) = PendingIntent.getBroadcast(
            context, code, Intent(context, AnswerReceiver::class.java).setAction(ACTION)
                .putExtra(EXTRA_PKG, pkg).putExtra(EXTRA_COUNT, count),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val id = id(pkg)
        manager.notify(id, NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_recording)
            .setContentTitle("A purchase from $name")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .addAction(0, "Count", answer(true, id))
            .addAction(0, "Don't count", answer(false, id + 1))
            .setAutoCancel(true)
            .build())
    }

    /** Android hid a notification that likely held a purchase: from a known sender, or a bank's own app. */
    fun hidden(context: Context, app: String, sender: String) {
        if (!Recording.hasNotifications(context)) return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Money", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Asks once whether purchases from a new app should count."
            })
        }
        val text = "Android hid it because it looked like it held a code, so a purchase in it could not be read. " +
            "Open it in $app, or swipe it away, so the next ones can be read — and add anything missed to its stay."
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        manager.notify(HIDDEN_ID, NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_recording)
            .setContentTitle(if (sender.isNotEmpty()) "A message from $sender was hidden" else "A notification from $app was hidden")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build())
    }

    private const val HIDDEN_ID = 999

    fun id(pkg: String) = 1000 + (pkg.hashCode() and 0x3fffffff) % 100_000 * 2
}

class AnswerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Ask.ACTION) return
        val pkg = intent.getStringExtra(Ask.EXTRA_PKG) ?: return
        MoneyApps.set(context, pkg, intent.getBooleanExtra(Ask.EXTRA_COUNT, false))
        context.getSystemService(NotificationManager::class.java).cancel(Ask.id(pkg))
    }
}
