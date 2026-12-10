package com.nikhil914.cashback.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.nikhil914.cashback.app.MainActivity
import com.nikhil914.cashback.app.screens.USE_NOW
import com.nikhil914.cashback.app.screens.bestFor
import com.nikhil914.cashback.app.ui.aedShort
import com.nikhil914.cashback.app.ui.label
import com.nikhil914.cashback.data.repo.ChangeBus
import com.nikhil914.cashback.data.repo.Portfolio
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import javax.inject.Inject
import javax.inject.Singleton
import dagger.hilt.android.qualifiers.ApplicationContext

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun portfolio(): Portfolio
}

class BestCardWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val portfolio = EntryPointAccessors.fromApplication(context, WidgetEntryPoint::class.java).portfolio()
        val snap = runCatching { portfolio.snapshot() }.getOrNull()
        val rows = USE_NOW.map { c -> c.label() to (snap?.let { bestFor(it, c) } ?: "-") }
        val left = snap?.totalCapLeft?.aedShort() ?: "-"
        provideContent {
            GlanceTheme { Content(rows, left) }
        }
    }

    @Composable
    private fun Content(rows: List<Pair<String, String>>, left: String) {
        Column(
            GlanceModifier.fillMaxSize().background(GlanceTheme.colors.background).padding(12.dp)
                .clickable(actionStartActivity<MainActivity>()),
        ) {
            Text("Best card now", style = TextStyle(fontWeight = FontWeight.Bold, fontSize = 14.sp, color = GlanceTheme.colors.onBackground))
            rows.forEach { (cat, card) ->
                Text("$cat: $card", style = TextStyle(fontSize = 12.sp, color = GlanceTheme.colors.onBackground))
            }
            Text("$left left to earn", style = TextStyle(fontSize = 12.sp, color = GlanceTheme.colors.primary))
        }
    }
}

class BestCardWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BestCardWidget()
}

/** Refreshes the widget only when data changes; it never updates on a timer. */
@Singleton
class WidgetUpdater @Inject constructor(
    @ApplicationContext private val context: Context,
    private val bus: ChangeBus,
) {
    @OptIn(FlowPreview::class)
    fun start(scope: CoroutineScope) {
        bus.changes.debounce(2_000).onEach { runCatching { BestCardWidget().updateAll(context) } }.launchIn(scope)
    }
}
