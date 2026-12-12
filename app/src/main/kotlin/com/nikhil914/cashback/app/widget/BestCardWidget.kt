package com.nikhil914.cashback.app.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.nikhil914.cashback.app.MainActivity
import com.nikhil914.cashback.app.R
import com.nikhil914.cashback.app.prefs.UiPrefs
import com.nikhil914.cashback.app.prefs.UiPrefsState
import com.nikhil914.cashback.app.screens.bestAdvice
import com.nikhil914.cashback.app.screens.chip
import com.nikhil914.cashback.app.screens.rateText
import com.nikhil914.cashback.app.ui.design.MoneyMode
import com.nikhil914.cashback.app.ui.design.contentOn
import com.nikhil914.cashback.app.ui.design.moneyString
import com.nikhil914.cashback.app.ui.tileLabel
import com.nikhil914.cashback.data.repo.ChangeBus
import com.nikhil914.cashback.data.repo.Portfolio
import com.nikhil914.cashback.engine.model.Category
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import javax.inject.Inject
import javax.inject.Singleton

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun portfolio(): Portfolio
    fun uiPrefs(): UiPrefs
}

/** One Pay with tile in a widget. */
data class WidgetTileData(val category: Category, val label: String, val card: String?, val colour: Color?, val rate: String?)

data class BestCardData(val earned: String, val left: String, val earnedDesc: String, val tiles: List<WidgetTileData>)

fun whichIntent(context: Context, category: Category?): Intent =
    Intent(Intent.ACTION_VIEW, Uri.parse("cashback://which" + (category?.let { "?category=${it.name}" } ?: "")), context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

fun GlanceModifier.widgetCorners(): GlanceModifier =
    if (Build.VERSION.SDK_INT >= 31) cornerRadius(android.R.dimen.system_app_widget_background_radius) else cornerRadius(16.dp)

class BestCardWidget : GlanceAppWidget() {
    companion object {
        private val SMALL = DpSize(110.dp, 48.dp)
        private val MEDIUM = DpSize(110.dp, 110.dp)
        private val LARGE = DpSize(250.dp, 110.dp)
    }

    override val sizeMode = SizeMode.Responsive(setOf(SMALL, MEDIUM, LARGE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val ep = EntryPointAccessors.fromApplication(context, WidgetEntryPoint::class.java)
        val snap = runCatching { ep.portfolio().snapshot() }.getOrNull()
        val cats = runCatching { ep.uiPrefs().current().payWith }.getOrDefault(UiPrefsState.DEFAULT_PAY_WITH)
        val chips = snap?.cards.orEmpty().associate { it.entity.id to it.chip() }
        val tiles = cats.map { c ->
            val best = snap?.let { bestAdvice(it, c) }
            val chip = best?.let { chips[it.userCardId] }
            WidgetTileData(c, c.tileLabel(), chip?.shortName ?: best?.cardName, chip?.colour, best?.let { rateText(it.deltaAed) })
        }
        val earned = snap?.totalEarned?.let { moneyString(it, MoneyMode.WHOLE) } ?: "-"
        val data = BestCardData(
            earned = earned,
            left = context.getString(R.string.widget_left_to_earn, snap?.totalCapLeft?.let { moneyString(it, MoneyMode.WHOLE) } ?: "-"),
            earnedDesc = context.getString(R.string.widget_earned_desc, earned),
            tiles = tiles,
        )
        provideContent { GlanceTheme { Content(context, data) } }
    }

    @Composable
    private fun Content(context: Context, data: BestCardData) {
        val size = LocalSize.current
        val base = GlanceModifier.fillMaxSize().appWidgetBackground().widgetCorners()
            .background(GlanceTheme.colors.widgetBackground).padding(12.dp)
        when {
            size.height < 100.dp -> Column(base.clickable(actionStartActivity(whichIntent(context, null)))) { Header(data) }
            size.width < 240.dp -> Column(base) { TileGrid(context, data.tiles.take(4), 2) }
            else -> Column(base) {
                Header(data)
                Spacer(GlanceModifier.height(8.dp))
                TileGrid(context, data.tiles.take(6), 3)
            }
        }
    }

    @Composable
    private fun Header(data: BestCardData) {
        Text(
            data.earned,
            style = TextStyle(fontWeight = FontWeight.Bold, fontSize = 20.sp, color = GlanceTheme.colors.onSurface),
            modifier = GlanceModifier.semantics { contentDescription = data.earnedDesc },
        )
        Text(data.left, style = TextStyle(fontSize = 12.sp, color = GlanceTheme.colors.onSurfaceVariant))
    }

    @Composable
    private fun TileGrid(context: Context, tiles: List<WidgetTileData>, columns: Int) {
        tiles.chunked(columns).forEachIndexed { r, row ->
            if (r > 0) Spacer(GlanceModifier.height(6.dp))
            Row(GlanceModifier.fillMaxWidth()) {
                row.forEachIndexed { i, t ->
                    if (i > 0) Spacer(GlanceModifier.width(6.dp))
                    WidgetTile(context, t, GlanceModifier.defaultWeight())
                }
            }
        }
    }

    @Composable
    private fun WidgetTile(context: Context, t: WidgetTileData, modifier: GlanceModifier) {
        val desc = "${t.label}: ${t.card ?: "-"}" + (t.rate?.let { ", $it" } ?: "")
        Column(
            modifier.background(GlanceTheme.colors.secondaryContainer).cornerRadius(12.dp).padding(8.dp)
                .clickable(actionStartActivity(whichIntent(context, t.category)))
                .semantics { contentDescription = desc },
        ) {
            Text(t.label, style = TextStyle(fontSize = 11.sp, color = GlanceTheme.colors.onSecondaryContainer), maxLines = 1)
            Row(verticalAlignment = Alignment.CenterVertically) {
                val colour = t.colour
                if (colour != null) {
                    Box(
                        GlanceModifier.size(width = 30.dp, height = 19.dp).background(ColorProvider(colour)).cornerRadius(4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text((t.card ?: "").take(6), style = TextStyle(fontSize = 8.sp, fontWeight = FontWeight.Bold, color = ColorProvider(contentOn(colour))), maxLines = 1)
                    }
                    Spacer(GlanceModifier.width(4.dp))
                }
                Text(t.rate ?: "-", style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = GlanceTheme.colors.onSecondaryContainer), maxLines = 1)
            }
        }
    }
}

class BestCardWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BestCardWidget()
}

/** Refreshes widgets when data changes, the daily job runs or the Dubai date rolls over. */
@Singleton
class WidgetUpdater @Inject constructor(
    @ApplicationContext private val context: Context,
    private val bus: ChangeBus,
) {
    @OptIn(FlowPreview::class)
    fun start(scope: CoroutineScope) {
        bus.changes.debounce(2_000).onEach { updateAll() }.launchIn(scope)
        MidnightRefresh.schedule(context)
    }

    suspend fun updateAll() {
        runCatching { BestCardWidget().updateAll(context) }
        runCatching { BillsDueWidget().updateAll(context) }
    }
}
