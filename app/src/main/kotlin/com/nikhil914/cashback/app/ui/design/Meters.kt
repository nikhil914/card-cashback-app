package com.nikhil914.cashback.app.ui.design

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.nikhil914.cashback.app.R
import com.nikhil914.cashback.engine.MonthTracker
import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun ratio(part: BigDecimal, whole: BigDecimal): Float =
    if (whole.signum() <= 0) 0f else part.divide(whole, 4, java.math.RoundingMode.HALF_UP).toFloat().coerceIn(0f, 1f)

private fun DrawScope.bar(x: Float, w: Float, h: Float, color: Color, rtl: Boolean) {
    if (w <= 0f) return
    val left = if (rtl) size.width - x - w else x
    drawRoundRect(color, Offset(left, 0f), Size(w, h), CornerRadius(h / 2))
}

/**
 * One track per card. Left part: spend toward the minimum, notch at the minimum. Right part:
 * earned against the cap. Unverified rules get a dashed outline and a "Confirm rules" link.
 */
@Composable
fun CardMeter(tracker: MonthTracker?, verified: Boolean, modifier: Modifier = Modifier, onConfirmRules: (() -> Unit)? = null) {
    val c = Cb.colors
    if (tracker == null || !verified) {
        Column(modifier.fillMaxWidth()) {
            Canvas(Modifier.fillMaxWidth().height(8.dp).padding(vertical = 0.dp).dashedBorder(c.unlock, 4.dp).clearAndSetSemantics { }) {}
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.rules_not_confirmed), style = CbType.caption, color = c.textSecondary, modifier = Modifier.weight(1f))
                if (onConfirmRules != null) TextLink(stringResource(R.string.confirm_rules), onConfirmRules, color = c.unlock)
            }
        }
        return
    }
    val min = tracker.minimumRequired?.takeIf { it.signum() > 0 && !tracker.minimumMeasuredLastPeriod }
    val minMet = min == null || tracker.moreToUnlock.signum() == 0
    val cap = tracker.capLeftAed?.let { tracker.earnedAed + it }
    val capped = tracker.capLeftAed?.signum() == 0
    val minFrac by animateFloatAsState(if (min == null) 1f else ratio(tracker.spendTowardMinimum, min), valueSpec(), label = "min")
    val capFrac by animateFloatAsState(
        when {
            cap != null -> ratio(tracker.earnedAed, cap)
            tracker.earnedAed.signum() > 0 -> 1f
            else -> 0f
        },
        valueSpec(),
        label = "cap",
    )
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == LayoutDirection.Rtl
    val track = c.surface3
    val minColor = if (minMet) c.earned else c.unlock
    val capColor = if (capped) c.capped else c.earned
    val notch = c.textPrimary

    val leftLabel: @Composable () -> Unit = {
        when {
            !minMet -> Row(verticalAlignment = Alignment.CenterVertically) {
                MoneyText(tracker.moreToUnlock, style = CbType.caption, mode = MoneyMode.WHOLE, meaning = Meaning.UNLOCK)
                Text(" " + stringResource(R.string.more_to_unlock), style = CbType.caption, color = c.unlock)
            }
            capped -> Text(stringResource(R.string.cap_reached), style = CbType.caption, color = c.capped)
            tracker.capLeftAed != null -> Row(verticalAlignment = Alignment.CenterVertically) {
                MoneyText(tracker.capLeftAed!!, style = CbType.caption, mode = MoneyMode.WHOLE, meaning = Meaning.SECONDARY)
                Text(" " + stringResource(R.string.cap_left), style = CbType.caption, color = c.textSecondary)
            }
            else -> Text(stringResource(R.string.no_monthly_cap), style = CbType.caption, color = c.textSecondary)
        }
    }
    val summary = buildString {
        if (!minMet) append(moneyString(tracker.moreToUnlock, MoneyMode.WHOLE)).append(" more to unlock. ")
        if (capped) append("Cap reached. ") else tracker.capLeftAed?.let { append(moneyString(it, MoneyMode.WHOLE)).append(" cap left. ") }
        append(moneyString(tracker.earnedAed)).append(" earned.")
    }
    Column(modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = summary }) {
        Canvas(Modifier.fillMaxWidth().height(8.dp)) {
            val h = size.height
            val gap = 3.dp.toPx()
            val w = size.width
            if (min != null) {
                val seg1 = w * 0.4f
                val seg2 = w - seg1 - gap
                bar(0f, seg1, h, track, rtl)
                bar(0f, seg1 * minFrac, h, minColor, rtl)
                bar(seg1 + gap, seg2, h, track, rtl)
                bar(seg1 + gap, seg2 * capFrac, h, capColor, rtl)
                val nx = if (rtl) w - seg1 - gap / 2 else seg1 + gap / 2
                drawLine(notch, Offset(nx, -2.dp.toPx()), Offset(nx, h + 2.dp.toPx()), strokeWidth = 2.dp.toPx())
            } else {
                bar(0f, w, h, track, rtl)
                bar(0f, w * capFrac, h, capColor, rtl)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            leftLabel()
            Row(verticalAlignment = Alignment.CenterVertically) {
                MoneyText(tracker.earnedAed, style = CbType.caption, mode = MoneyMode.WHOLE, meaning = Meaning.EARNED, animate = true)
                Text(" " + stringResource(R.string.earned), style = CbType.caption, color = c.textSecondary)
            }
        }
    }
}

private val GAUGE_DATE = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

/** Balance against the limit with a line at the reporting target. */
@Composable
fun UtilisationGauge(
    cardName: String,
    balance: BigDecimal,
    limit: BigDecimal,
    targetPct: Int,
    statementDate: LocalDate,
    payBefore: BigDecimal,
    modifier: Modifier = Modifier,
) {
    val c = Cb.colors
    val frac by animateFloatAsState(ratio(balance, limit), valueSpec(), label = "util")
    val pct = (ratio(balance, limit) * 100).toInt()
    val over = pct > targetPct
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == LayoutDirection.Rtl
    val date = statementDate.format(GAUGE_DATE)
    val text = if (payBefore.signum() > 0) {
        stringResource(R.string.pay_to_report_under, moneyString(payBefore, MoneyMode.WHOLE), date, targetPct)
    } else {
        stringResource(R.string.under_target, targetPct, date)
    }
    Column(modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "$cardName: $pct% of limit used. $text" }) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(cardName, style = CbType.bodyStrong, color = c.textPrimary)
            Text("$pct%", style = CbType.label.copy(fontFeatureSettings = TABULAR), color = if (over) c.risk else c.textSecondary)
        }
        Canvas(Modifier.fillMaxWidth().height(10.dp).padding(vertical = 1.dp)) {
            val h = size.height
            bar(0f, size.width, h, c.surface3, rtl)
            bar(0f, size.width * frac, h, if (over) c.risk else c.earned, rtl)
            val tx = size.width * targetPct / 100f
            val x = if (rtl) size.width - tx else tx
            drawLine(c.textPrimary, Offset(x, -3.dp.toPx()), Offset(x, h + 3.dp.toPx()), strokeWidth = 2.dp.toPx())
        }
        Text(text, style = CbType.caption, color = if (over) c.risk else c.textSecondary, modifier = Modifier.padding(top = 4.dp))
    }
}

/** Thin stacked bar, one segment per entry, in the entry's colour. */
@Composable
fun StackedBar(parts: List<Pair<Color, BigDecimal>>, modifier: Modifier = Modifier, height: androidx.compose.ui.unit.Dp = 6.dp) {
    val total = parts.fold(BigDecimal.ZERO) { a, p -> a + p.second.max(BigDecimal.ZERO) }
    val track = Cb.colors.surface3
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(modifier.fillMaxWidth().height(height).clearAndSetSemantics { }) {
        bar(0f, size.width, size.height, track, rtl)
        if (total.signum() <= 0) return@Canvas
        var x = 0f
        val gap = 2.dp.toPx()
        parts.filter { it.second.signum() > 0 }.forEach { (color, v) ->
            val w = size.width * ratio(v, total)
            val left = if (rtl) size.width - x - w else x
            drawRect(color, Offset(left, 0f), Size((w - gap).coerceAtLeast(1f), size.height))
            x += w
        }
    }
}
