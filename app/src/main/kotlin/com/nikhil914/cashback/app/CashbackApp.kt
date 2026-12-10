package com.nikhil914.cashback.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.nikhil914.cashback.app.notify.PostPurchaseNotifier
import com.nikhil914.cashback.app.widget.WidgetUpdater
import com.nikhil914.cashback.capture.Notifier
import com.nikhil914.cashback.capture.Scheduler
import com.nikhil914.cashback.data.repo.CatalogRepository
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class CashbackApp : Application(), Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var catalog: CatalogRepository
    @Inject lateinit var notifier: Notifier
    @Inject lateinit var widgetUpdater: WidgetUpdater
    @Inject lateinit var postPurchase: PostPurchaseNotifier

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        notifier.createChannels()
        appScope.launch { catalog.load() }
        postPurchase.createChannel()
        widgetUpdater.start(appScope)
        postPurchase.start(appScope)
        Scheduler.ensureDaily(this)
    }
}
