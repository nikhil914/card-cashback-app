package com.nikhil914.cashback.capture

import android.app.Notification
import android.content.ComponentName
import android.os.Bundle
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.NotificationListenerService.RankingMap
import android.service.notification.StatusBarNotification
import com.nikhil914.cashback.data.repo.Ingest
import com.nikhil914.cashback.data.repo.SettingsRepository
import com.nikhil914.cashback.data.repo.WakeLog
import com.nikhil914.cashback.parser.GenericExtractor
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Reads card alerts from app notifications. Apps on the bank app list are always read. Any other app's
 * notification is read only when its text looks like a card spend (amount, currency and a card number or
 * spend word), which covers wallet apps and bank apps not on the list. Chat and SMS apps are skipped:
 * SMS is read directly, and chats are not bank alerts. These checks run on the posting thread, so the
 * many notifications that are not card alerts cost no coroutine or settings read.
 */
@AndroidEntryPoint
class BankNotificationListener : NotificationListenerService() {
    @Inject lateinit var ingest: Ingest
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var wakeLog: WakeLog

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** The bank app list, or null until settings have loaded once. */
    private val allowlist = MutableStateFlow<Set<String>?>(null)
    private val reposts = RepostCache()
    @Volatile private var skipped: Set<String> = SKIPPED_PACKAGES

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            settings.settings.map { it.packageAllowlist }.distinctUntilChanged().collect { allowlist.value = it }
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        // The default SMS app can change between connections; look it up here, not for every notification.
        skipped = skippedPackages()
        // Alerts posted while the listener was not running are still in the shade: read them now.
        val active = runCatching { activeNotifications }.getOrNull() ?: return
        active.forEach(::handle)
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        // The system unbinds the listener after a crash or under memory pressure. Ask to be bound again.
        runCatching { requestRebind(ComponentName(this, BankNotificationListener::class.java)) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) = handle(sbn)

    override fun onNotificationRemoved(sbn: StatusBarNotification, rankingMap: RankingMap, reason: Int) {
        // Once the user has seen an alert, the same text under the same key is a new purchase, not a re-post.
        if (reason == REASON_CLICK || reason == REASON_CANCEL || reason == REASON_CANCEL_ALL) reposts.forget(sbn.key)
    }

    private fun handle(sbn: StatusBarNotification) {
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (n.flags and Notification.FLAG_ONGOING_EVENT != 0) return
        var text: String? = null
        val verdict = NotificationGate.verdict(pkg, allowlist.value, skipped) {
            n.extras?.let(::textOf).also { text = it }
        }
        if (verdict == NotificationGate.Verdict.SKIP) return
        val body = text ?: n.extras?.let(::textOf) ?: return
        if (reposts.isRepost(sbn.key, body)) return
        val postTime = sbn.postTime
        scope.launch {
            if (verdict == NotificationGate.Verdict.CHECK_SETTINGS) {
                // Settings have not loaded yet: read them now rather than drop an alert at service start.
                val listed = pkg in settings.current().packageAllowlist
                if (!listed && (pkg in skipped || !GenericExtractor.looksLikeCardSpend(body))) return@launch
            }
            val started = System.currentTimeMillis()
            val r = ingest.ingest(pkg, body, postTime, fromNotification = true)
            wakeLog.record("NOTIFICATION", r.name, started)
        }
    }

    private fun skippedPackages(): Set<String> {
        val sms = runCatching { Telephony.Sms.getDefaultSmsPackage(this) }.getOrNull()
        return if (sms == null) SKIPPED_PACKAGES else SKIPPED_PACKAGES + sms
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        /** SMS apps (their alerts repeat SMS the app reads directly) and chat apps. */
        val SKIPPED_PACKAGES = setOf(
            "com.google.android.apps.messaging", "com.samsung.android.messaging", "com.android.mms",
            "com.android.messaging", "com.microsoft.android.smsorganizer", "com.truecaller",
            "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "org.thoughtcrime.securesms",
            "com.facebook.orca", "com.instagram.android", "com.discord", "com.slack", "com.microsoft.teams",
            "im.thebot.messenger", "com.viber.voip", "com.tencent.mm", "jp.naver.line.android", "com.snapchat.android",
        )

        /**
         * Joins every text field of a notification. Bank apps split an alert between the title and the
         * text, collapse it to one line until it is expanded, or post it as inbox or messaging style lines.
         */
        fun textOf(extras: Bundle): String? {
            val parts = ArrayList<String>()
            fun add(cs: CharSequence?) {
                val s = cs?.toString()?.trim().orEmpty()
                if (s.isEmpty()) return
                // Skip a part already contained in another, such as the short text inside the big text.
                if (parts.any { it.contains(s) }) return
                parts.removeAll { s.contains(it) }
                parts += s
            }
            // The alert body goes last: some templates expect the message to end where the alert ends.
            add(extras.getCharSequence(Notification.EXTRA_SUB_TEXT))
            add(extras.getCharSequence(Notification.EXTRA_TITLE))
            extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.forEach(::add)
            @Suppress("DEPRECATION")
            extras.getParcelableArray(Notification.EXTRA_MESSAGES)?.forEach { m -> (m as? Bundle)?.getCharSequence("text")?.let(::add) }
            add(extras.getCharSequence(Notification.EXTRA_TEXT))
            add(extras.getCharSequence(Notification.EXTRA_BIG_TEXT))
            return parts.joinToString("\n").ifBlank { null }
        }
    }
}
