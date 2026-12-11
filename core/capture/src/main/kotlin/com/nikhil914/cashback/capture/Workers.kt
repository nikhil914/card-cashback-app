package com.nikhil914.cashback.capture

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.nikhil914.cashback.data.db.AppDatabase
import com.nikhil914.cashback.data.repo.AppUpdates
import com.nikhil914.cashback.data.repo.CatalogRepository
import com.nikhil914.cashback.data.repo.CatalogUpdate
import com.nikhil914.cashback.data.repo.ChangeBus
import com.nikhil914.cashback.data.repo.Ingest
import com.nikhil914.cashback.data.repo.Portfolio
import com.nikhil914.cashback.data.repo.SettingsRepository
import com.nikhil914.cashback.data.repo.UpdateCheck
import com.nikhil914.cashback.data.repo.WakeLog
import com.nikhil914.cashback.engine.DUBAI
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/**
 * The only periodic job: SMS catch-up, offer expiry, setting aside quiet cards, today's reminders,
 * an app update check and a weekly catalog check on unmetered networks.
 */
@HiltWorker
class DailyWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val scanner: InboxScanner,
    private val db: AppDatabase,
    private val settings: SettingsRepository,
    private val catalog: CatalogRepository,
    private val wakeLog: WakeLog,
    private val notifier: Notifier,
    private val bus: ChangeBus,
    private val updates: AppUpdates,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val started = System.currentTimeMillis()
        val notes = ArrayList<String>()
        runCatching { notes += "sms ${scanner.catchUp("WORKER_SCAN")}" }
        val today = LocalDate.now(DUBAI)
        notes += "expired ${db.offers().expire(today.toEpochDay())}"
        db.misc().clearOldBodies(System.currentTimeMillis() - 90L * 86_400_000)
        notes += "set aside ${db.cards().setAsideStale(started - Ingest.YEAR_MS)}"

        val s = settings.current()
        if (s.catalogUrl.isNotBlank() && started - s.lastCatalogCheck > 7L * 86_400_000 && unmetered()) {
            settings.setLastCatalogCheck(started)
            val r = catalog.download(s.catalogUrl)
            notes += "catalog ${r::class.simpleName}"
            if (r is CatalogUpdate.Updated && r.changedCards.isNotEmpty() && s.alertRulesChanged) {
                val held = db.cards().all().mapNotNull { it.catalogCardId }.toSet()
                val changed = r.changedCards.filter { it in held }
                if (changed.isNotEmpty()) {
                    notifier.show(
                        Alert("rules-${r.version}", "catalog", "Card rules changed", "New rules for ${changed.size} of your cards. Check them in Cards."),
                    )
                }
            }
        }
        runCatching {
            val u = updates.check()
            notes += "update ${u::class.simpleName}"
            if (u is UpdateCheck.Available) {
                notifier.show(Alert("update-${u.update.tag}", "updates", "Update available", "Version ${u.update.version} is ready to install."))
            }
        }
        Scheduler.scheduleReminders(applicationContext)
        bus.notify("DAILY")
        wakeLog.record("WORKER", notes.joinToString(", "), started)
        return Result.success()
    }

    private fun unmetered(): Boolean {
        val cm = applicationContext.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }
}

/** Posts the day's reminders at 9:00 Dubai time. */
@HiltWorker
class ReminderWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val portfolio: Portfolio,
    private val settings: SettingsRepository,
    private val db: AppDatabase,
    private val notifier: Notifier,
    private val wakeLog: WakeLog,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val started = System.currentTimeMillis()
        val snapshot = portfolio.snapshot()
        val alerts = AlertPlanner.plan(snapshot, settings.current(), db.offers().active(snapshot.today.toEpochDay()))
        alerts.forEach(notifier::show)
        wakeLog.record("REMINDERS", "${alerts.size} alerts", started)
        return Result.success()
    }
}

object Scheduler {
    private const val DAILY = "daily"
    private const val REMINDERS = "reminders"

    fun ensureDaily(context: Context) {
        val req = PeriodicWorkRequestBuilder<DailyWorker>(24, TimeUnit.HOURS, 4, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(DAILY, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    fun scheduleReminders(context: Context) {
        val now = ZonedDateTime.now(DUBAI)
        var at = now.toLocalDate().atTime(9, 0).atZone(DUBAI)
        if (at.isBefore(now)) at = now.plusMinutes(1)
        val req = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(Duration.between(now, at).toMillis(), TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(REMINDERS, ExistingWorkPolicy.REPLACE, req)
    }
}
