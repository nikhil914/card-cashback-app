package com.nikhil914.cashback.capture

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.nikhil914.cashback.data.repo.Ingest
import com.nikhil914.cashback.data.repo.SettingsRepository
import com.nikhil914.cashback.data.repo.WakeLog
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Reads alerts from bank apps that do not send SMS. Every other app's notification is ignored at once. */
@AndroidEntryPoint
class BankNotificationListener : NotificationListenerService() {
    @Inject lateinit var ingest: Ingest
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var wakeLog: WakeLog

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var allowlist: Set<String> = emptySet()

    override fun onCreate() {
        super.onCreate()
        settings.settings.onEach { allowlist = it.packageAllowlist }.launchIn(scope)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val pkg = sbn.packageName
        if (pkg !in allowlist) return
        val extras = sbn.notification?.extras ?: return
        val text = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
            ?: return
        val started = System.currentTimeMillis()
        val postTime = sbn.postTime
        scope.launch {
            val r = ingest.ingest(pkg, text, postTime, fromNotification = true)
            wakeLog.record("NOTIFICATION", r.name, started)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
