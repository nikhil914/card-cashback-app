package com.nikhil914.cashback.app.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.nikhil914.cashback.app.MainActivity
import com.nikhil914.cashback.app.R
import com.nikhil914.cashback.app.screens.sumMoney
import com.nikhil914.cashback.app.ui.design.MoneyMode
import com.nikhil914.cashback.app.ui.design.moneyString
import com.nikhil914.cashback.app.ui.short
import com.nikhil914.cashback.engine.BillState
import dagger.hilt.android.EntryPointAccessors

data class BillsWidgetData(val next: String, val left: String)

/** 4x1: next bill due and what is left to pay this month. */
class BillsDueWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val ep = EntryPointAccessors.fromApplication(context, WidgetEntryPoint::class.java)
        val snap = runCatching { ep.portfolio().snapshot() }.getOrNull()
        val open = snap?.cards.orEmpty().filter { it.entity.isActive && it.bill.remaining.signum() > 0 && it.bill.dueDate != null }
            .filter { it.bill.state == BillState.DUE || it.bill.state == BillState.PARTLY_PAID }
            .sortedBy { it.bill.dueDate }
        val next = open.firstOrNull()?.let { "${it.name}: ${moneyString(it.bill.remaining, MoneyMode.WHOLE)} by ${it.bill.dueDate!!.short()}" }
            ?: context.getString(R.string.widget_no_bills)
        val today = snap?.today
        val left = sumMoney(open.filter { today != null && (it.bill.dueDate!!.month == today.month || it.bill.dueDate!!.isBefore(today)) }.map { it.bill.remaining })
        val data = BillsWidgetData(next, context.getString(R.string.widget_left_month, moneyString(left, MoneyMode.WHOLE)))
        provideContent { GlanceTheme { Content(context, data) } }
    }

    @Composable
    private fun Content(context: Context, data: BillsWidgetData) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("cashback://bills"), context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        Row(
            GlanceModifier.fillMaxSize().appWidgetBackground().widgetCorners().background(GlanceTheme.colors.widgetBackground)
                .padding(horizontal = 14.dp, vertical = 8.dp).clickable(actionStartActivity(intent)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(data.next, style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = GlanceTheme.colors.onSurface), maxLines = 1)
                Text(data.left, style = TextStyle(fontSize = 12.sp, color = GlanceTheme.colors.onSurfaceVariant), maxLines = 1)
            }
        }
    }
}

class BillsDueWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BillsDueWidget()
}
