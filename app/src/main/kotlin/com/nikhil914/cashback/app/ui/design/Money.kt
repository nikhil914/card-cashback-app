package com.nikhil914.cashback.app.ui.design

import androidx.compose.animation.core.animateIntAsState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import com.nikhil914.cashback.app.R
import com.nikhil914.cashback.engine.Money
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

enum class MoneyMode { WHOLE, FILS }

/** One meaning per colour, everywhere in the app. */
enum class Meaning { NEUTRAL, SECONDARY, EARNED, UNLOCK, CAPPED, RISK, ACTION, OFFER }

@Composable
fun Meaning.color(): Color = when (this) {
    Meaning.NEUTRAL -> Cb.colors.textPrimary
    Meaning.SECONDARY -> Cb.colors.textSecondary
    Meaning.EARNED -> Cb.colors.earned
    Meaning.UNLOCK -> Cb.colors.unlock
    Meaning.CAPPED -> Cb.colors.capped
    Meaning.RISK -> Cb.colors.risk
    Meaning.ACTION -> Cb.colors.action
    Meaning.OFFER -> Cb.colors.offer
}

private val symbols = DecimalFormatSymbols(Locale.US)

/** Grouped number without the currency, e.g. "1,234.50" or "1,235". Sign is dropped. */
fun formatAmount(amount: BigDecimal, mode: MoneyMode): String = when (mode) {
    MoneyMode.WHOLE -> DecimalFormat("#,##0", symbols).format(amount.abs().setScale(0, RoundingMode.HALF_UP))
    MoneyMode.FILS -> DecimalFormat("#,##0.00", symbols).format(amount.abs().setScale(2, RoundingMode.HALF_UP))
}

/** "AED 1,234.50" for text that is not a MoneyText, such as sentences and notifications. */
fun moneyString(amount: BigDecimal, mode: MoneyMode = MoneyMode.FILS, signed: Boolean = false): String {
    val sign = when {
        amount.signum() < 0 -> "-"
        signed && amount.signum() > 0 -> "+"
        else -> ""
    }
    return "${sign}AED ${formatAmount(amount, mode)}"
}

/**
 * Every amount on screen goes through here: small "AED" prefix, tabular figures, optional sign,
 * colour by meaning and an "est." badge for estimates.
 */
@Composable
fun MoneyText(
    amount: BigDecimal,
    modifier: Modifier = Modifier,
    style: TextStyle = CbType.body,
    mode: MoneyMode = MoneyMode.FILS,
    meaning: Meaning = Meaning.NEUTRAL,
    estimated: Boolean = false,
    signed: Boolean = false,
    animate: Boolean = false,
    fontWeight: FontWeight? = null,
) {
    val fils = Money.toFils(amount)
    val shownFils = if (animate && fils in Int.MIN_VALUE..Int.MAX_VALUE) {
        val v by animateIntAsState(fils.toInt(), animationSpec = valueSpec(), label = "money")
        v.toLong()
    } else {
        fils
    }
    val shown = Money.fromFils(shownFils)
    val size: TextUnit = if (style.fontSize.isSpecified) style.fontSize else 15.sp
    val color = meaning.color()
    val sign = when {
        shown.signum() < 0 -> "−"
        signed && shown.signum() > 0 -> "+"
        else -> ""
    }
    val text = buildAnnotatedString {
        if (sign.isNotEmpty()) withStyle(SpanStyle(color = color)) { append(sign) }
        withStyle(SpanStyle(fontSize = size * 0.6f, color = if (meaning == Meaning.NEUTRAL) Cb.colors.textSecondary else color, fontWeight = FontWeight.Medium)) {
            append("AED ")
        }
        withStyle(SpanStyle(color = color)) { append(formatAmount(shown, mode)) }
    }
    val estLabel = stringResource(R.string.estimated)
    val spoken = moneyString(amount, mode, signed) + if (estimated) ", $estLabel" else ""
    Row(modifier.clearAndSetSemantics { contentDescription = spoken }, verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = style.copy(fontFeatureSettings = TABULAR), fontWeight = fontWeight, maxLines = 1)
        if (estimated) EstimateBadge(Modifier.padding(start = 6.dp))
    }
}

@Composable
fun EstimateBadge(modifier: Modifier = Modifier) {
    Text(
        stringResource(R.string.est),
        style = CbType.caption,
        color = Cb.colors.textSecondary,
        modifier = modifier.dashedBorder(Cb.colors.textSecondary, 6.dp).padding(horizontal = 5.dp, vertical = 1.dp),
    )
}
