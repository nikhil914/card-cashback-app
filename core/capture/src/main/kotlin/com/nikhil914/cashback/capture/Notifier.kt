package com.nikhil914.cashback.capture

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class Notifier @Inject constructor(@ApplicationContext private val context: Context) {
    private val sent = context.getSharedPreferences("alerts_sent", Context.MODE_PRIVATE)

    fun createChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java)
        listOf(
            "bills" to "Bill reminders",
            "statement" to "Statement date",
            "spend" to "Minimum spend and caps",
            "offers" to "Offers",
            "catalog" to "Card rules",
            "updates" to "App updates",
        ).forEach { (id, name) -> nm.createNotificationChannel(NotificationChannel(id, name, NotificationManager.IMPORTANCE_DEFAULT)) }
    }

    fun alreadySent(key: String): Boolean = sent.contains(key)

    private data class Style(val colour: Int, val action: Int, val link: String)

    /** Small icon tint by meaning and one specific action per kind of alert. */
    private fun styleFor(channel: String): Style = when (channel) {
        "bills" -> Style(0xFFB91C1C.toInt(), R.string.action_mark_paid, "cashback://bills")
        "statement" -> Style(0xFF92400E.toInt(), R.string.action_open_bills, "cashback://bills")
        "spend" -> Style(0xFF92400E.toInt(), R.string.action_open_plan, "cashback://plan")
        "offers" -> Style(0xFF6D28D9.toInt(), R.string.action_see_offer, "cashback://offers")
        "updates" -> Style(0xFF15803D.toInt(), R.string.action_update, "cashback://update")
        else -> Style(0xFF1D4ED8.toInt(), R.string.action_open_cards, "cashback://cards")
    }

    /** Shows the alert once per key. */
    fun show(alert: Alert) {
        if (alreadySent(alert.key)) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val style = styleFor(alert.channel)
        val open = Intent(Intent.ACTION_VIEW, Uri.parse(style.link)).setPackage(context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pi = PendingIntent.getActivity(context, alert.key.hashCode(), open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(context, alert.channel)
            .setSmallIcon(R.drawable.ic_stat_alert)
            .setColor(style.colour)
            .setContentTitle(alert.title)
            .setContentText(alert.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(alert.text))
            .setContentIntent(pi)
            .addAction(0, context.getString(style.action), pi)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(alert.key.hashCode(), n) }
        val keys = sent.all.keys
        val editor = sent.edit()
        if (keys.size > 400) keys.take(200).forEach { editor.remove(it) }
        editor.putLong(alert.key, System.currentTimeMillis()).apply()
    }
}
