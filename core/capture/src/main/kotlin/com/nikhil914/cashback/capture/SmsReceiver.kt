package com.nikhil914.cashback.capture

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.nikhil914.cashback.data.repo.Ingest
import com.nikhil914.cashback.data.repo.WakeLog
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/** Parses new bank SMS as they arrive. No service is started; work finishes inside goAsync(). */
@AndroidEntryPoint
class SmsReceiver : BroadcastReceiver() {
    @Inject lateinit var ingest: Ingest
    @Inject lateinit var wakeLog: WakeLog

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val started = System.currentTimeMillis()
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        if (messages.isEmpty()) return
        val sender = messages[0].displayOriginatingAddress ?: messages[0].originatingAddress ?: return
        val body = messages.joinToString("") { it.displayMessageBody ?: it.messageBody ?: "" }
        val receivedAt = messages[0].timestampMillis.takeIf { it > 0 } ?: started
        val pending = goAsync()
        scope.launch {
            try {
                val allowed = SenderFilter.shouldRead(sender, body, ingest)
                val result = if (allowed) withTimeoutOrNull(8_000) { ingest.ingest(sender, body, receivedAt, fromNotification = false) } else null
                wakeLog.record("SMS", "${if (allowed) result ?: "TIMEOUT" else "SKIPPED"}", started)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
