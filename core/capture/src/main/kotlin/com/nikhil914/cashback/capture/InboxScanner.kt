package com.nikhil914.cashback.capture

import android.content.Context
import android.content.pm.PackageManager
import android.provider.Telephony
import androidx.core.content.ContextCompat
import com.nikhil914.cashback.data.repo.ChangeBus
import com.nikhil914.cashback.data.repo.Ingest
import com.nikhil914.cashback.data.repo.IngestResult
import com.nikhil914.cashback.data.repo.SettingsRepository
import com.nikhil914.cashback.data.repo.WakeLog
import com.nikhil914.cashback.parser.Banks
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

data class ScanProgress(
    val running: Boolean = false,
    val done: Int = 0,
    val total: Int = 0,
    val found: Int = 0,
)

/**
 * Reads the SMS inbox with a cursor, filtered in SQL to bank and AD- senders, plus messages from any
 * sender that mention a card (checked again in code before they are parsed).
 * Full scan (last year) at onboarding or on "Rescan"; otherwise only messages newer than the last scan.
 */
@Singleton
class InboxScanner @Inject constructor(
    @ApplicationContext private val context: Context,
    private val ingest: Ingest,
    private val settings: SettingsRepository,
    private val wakeLog: WakeLog,
    private val bus: ChangeBus,
) {
    private val mutex = Mutex()
    private val _progress = MutableStateFlow(ScanProgress())
    val progress: StateFlow<ScanProgress> = _progress.asStateFlow()

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED

    /** Reads the last year only: older messages add no cards, so reading them costs battery for nothing. */
    suspend fun fullScan(): Int = scan(since = System.currentTimeMillis() - Ingest.YEAR_MS, kind = "SCAN_FULL")

    suspend fun catchUp(kind: String = "SCAN_CATCHUP"): Int {
        val since = settings.current().lastScanAt
        return scan(since = if (since == 0L) System.currentTimeMillis() - 7L * 86_400_000 else since - 60_000, kind = kind)
    }

    private suspend fun scan(since: Long, kind: String): Int = mutex.withLock {
        if (!hasPermission()) return 0
        val started = System.currentTimeMillis()
        val senders = ingest.senderAllowlist().filter { it.isNotBlank() }
        val likes = senders.map { "%$it%" } + Banks.KNOWN_SENDERS.map { "$it%" } + "AD-%"
        val selection = buildString {
            append(Telephony.Sms.DATE).append(" > ? AND (")
            append(likes.joinToString(" OR ") { "${Telephony.Sms.ADDRESS} LIKE ?" })
            append(" OR ${Telephony.Sms.BODY} LIKE ?")
            append(")")
        }
        val args = arrayOf(since.toString()) + likes.toTypedArray() + "%card%"
        var processed = 0
        var found = 0
        var newest = since
        withContext(Dispatchers.IO) {
            context.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                arrayOf(Telephony.Sms._ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE),
                selection,
                args,
                "${Telephony.Sms.DATE} ASC",
            )?.use { c ->
                val total = c.count
                _progress.value = ScanProgress(true, 0, total, 0)
                val iAddr = c.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
                val iBody = c.getColumnIndexOrThrow(Telephony.Sms.BODY)
                val iDate = c.getColumnIndexOrThrow(Telephony.Sms.DATE)
                while (c.moveToNext()) {
                    val addr = c.getString(iAddr) ?: continue
                    val body = c.getString(iBody) ?: continue
                    val date = c.getLong(iDate)
                    if (SenderFilter.shouldRead(addr, body, senders)) {
                        val r = ingest.ingest(addr, body, date, fromNotification = false, notify = false)
                        if (r != IngestResult.DUPLICATE && r != IngestResult.IGNORED) found++
                    }
                    if (date > newest) newest = date
                    processed++
                    if (processed % 50 == 0) _progress.value = ScanProgress(true, processed, total, found)
                }
            }
        }
        _progress.value = ScanProgress(false, processed, processed, found)
        runCatching { ingest.setAsideStaleCards() }
        settings.setLastScan(maxOf(newest, settings.current().lastScanAt))
        wakeLog.record(kind, "$processed read, $found new", started)
        if (found > 0) bus.notify("SCAN")
        found
    }
}
