package com.nikhil914.cashback.capture

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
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
        ).forEach { (id, name) -> nm.createNotificationChannel(NotificationChannel(id, name, NotificationManager.IMPORTANCE_DEFAULT)) }
    }

    fun alreadySent(key: String): Boolean = sent.contains(key)

    /** Shows the alert once per key. */
    fun show(alert: Alert) {
        if (alreadySent(alert.key)) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val pi = launch?.let { PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE) }
        val n = NotificationCompat.Builder(context, alert.channel)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(alert.title)
            .setContentText(alert.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(alert.text))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(alert.key.hashCode(), n) }
        val keys = sent.all.keys
        val editor = sent.edit()
        if (keys.size > 400) keys.take(200).forEach { editor.remove(it) }
        editor.putLong(alert.key, System.currentTimeMillis()).apply()
    }
}
