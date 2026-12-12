package com.nikhil914.cashback.app.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.nikhil914.cashback.engine.DUBAI
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/** Redraws the widgets just after Dubai midnight so the day, month and offers roll over. */
class MidnightRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        runCatching { BestCardWidget().updateAll(applicationContext) }
        runCatching { BillsDueWidget().updateAll(applicationContext) }
        MidnightRefresh.schedule(applicationContext, ExistingWorkPolicy.APPEND_OR_REPLACE)
        return Result.success()
    }
}

object MidnightRefresh {
    private const val NAME = "widget-midnight"

    fun schedule(context: Context, policy: ExistingWorkPolicy = ExistingWorkPolicy.KEEP) {
        val now = ZonedDateTime.now(DUBAI)
        val next = now.toLocalDate().plusDays(1).atStartOfDay(DUBAI).plusMinutes(1)
        val req = OneTimeWorkRequestBuilder<MidnightRefreshWorker>()
            .setInitialDelay(Duration.between(now, next).toMillis(), TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(NAME, policy, req)
    }
}
