package com.nikhil914.cashback.data.repo

import com.nikhil914.cashback.data.db.AppDatabase
import com.nikhil914.cashback.data.db.WakeEventEntity
import javax.inject.Inject
import javax.inject.Singleton

/** Keeps the last 50 background wake-ups so battery use can be checked from the debug screen. */
@Singleton
class WakeLog @Inject constructor(private val db: AppDatabase) {
    suspend fun record(kind: String, detail: String, startedAt: Long) {
        val now = System.currentTimeMillis()
        db.misc().insertWake(WakeEventEntity(kind = kind, at = startedAt, detail = detail, durationMs = now - startedAt))
        db.misc().pruneWakes()
    }

    fun observe() = db.misc().observeWakes()
}
