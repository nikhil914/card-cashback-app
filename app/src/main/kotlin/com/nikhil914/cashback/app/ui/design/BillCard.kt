package com.nikhil914.cashback.app.ui.design

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.nikhil914.cashback.app.R
import com.nikhil914.cashback.engine.BillState
import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** What a bill card shows. [owed] is the statement amount to avoid interest. */
data class BillUi(
    val card: ChipCard,
    val state: BillState,
    val owed: BigDecimal?,
    val remaining: BigDecimal,
    val credit: BigDecimal,
    val dueDate: LocalDate?,
    val daysToDue: Long?,
    val minimumRemaining: BigDecimal,
    val lateFee: BigDecimal?,
    val nextBillSoFar: BigDecimal,
)

private val DUE_FMT = DateTimeFormatter.ofPattern("dd MMM", Locale.ENGLISH)

fun BillUi.urgency(): Meaning = when {
    state == BillState.PAID_IN_FULL || state == BillState.CREDIT -> Meaning.EARNED
    state == BillState.NO_STATEMENT -> Meaning.SECONDARY
    daysToDue != null && daysToDue <= 2 -> Meaning.RISK
    daysToDue != null && daysToDue <= 5 -> Meaning.UNLOCK
    else -> Meaning.NEUTRAL
}

@Composable
fun BillCard(bill: BillUi, onMarkPaid: () -> Unit, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val c = Cb.colors
    if (bill.state == BillState.PAID_IN_FULL || bill.state == BillState.CREDIT) {
        Row(
            modifier.fillMaxWidth().heightIn(min = 56.dp).clip(Shapes.button).background(c.surface1)
                .clickable(role = Role.Button, onClick = onOpen).padding(horizontal = Space.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = c.earned)
            Spacer(Modifier.width(Space.m))
            Text(bill.card.name, style = CbType.bodyStrong, color = c.textPrimary, modifier = Modifier.weight(1f))
            if (bill.state == BillState.CREDIT) {
                MoneyText(bill.credit, style = CbType.label, mode = MoneyMode.WHOLE, meaning = Meaning.EARNED)
                Text(" " + stringResource(R.string.credit), style = CbType.label, color = c.earned)
            } else {
                StatusPill(PillStatus.PAID)
            }
        }
        return
    }
    val meaning = bill.urgency()
    val color = meaning.color()
    CbCard(modifier, onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CardChip(bill.card, ChipSize.SMALL)
            Spacer(Modifier.width(Space.m))
            Text(bill.card.name, style = CbType.bodyStrong, color = c.textPrimary, modifier = Modifier.weight(1f))
            bill.daysToDue?.let { d ->
                val text = when {
                    d < 0 -> stringResource(R.string.overdue)
                    d == 0L -> stringResource(R.string.due_today)
                    else -> stringResource(R.string.due_in_days, d.toInt())
                }
                if (meaning == Meaning.RISK || meaning == Meaning.UNLOCK) StatusPill(PillStatus.DUE, text = text) else Text(text, style = CbType.caption, color = c.textSecondary)
            }
        }
        Spacer(Modifier.height(Space.m))
        if (bill.state == BillState.NO_STATEMENT) {
            Text(stringResource(R.string.no_statement_yet), style = CbType.body, color = c.textSecondary)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.pay) + " ", style = CbType.title, color = c.textPrimary)
                MoneyText(bill.remaining, style = CbType.title, mode = MoneyMode.FILS, meaning = if (meaning == Meaning.RISK) Meaning.RISK else Meaning.NEUTRAL, animate = true)
                bill.dueDate?.let { Text(" " + stringResource(R.string.by_date, it.format(DUE_FMT)), style = CbType.title, color = c.textPrimary) }
            }
            val owed = bill.owed
            if (owed != null && owed.signum() > 0) {
                val paid = (owed - bill.remaining).max(BigDecimal.ZERO)
                val frac by animateFloatAsState(paid.divide(owed, 4, java.math.RoundingMode.HALF_UP).toFloat().coerceIn(0f, 1f), valueSpec(), label = "paid")
                val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
                val track = c.surface3
                val fill = c.earned
                Spacer(Modifier.height(Space.s))
                Canvas(Modifier.fillMaxWidth().height(6.dp)) {
                    val h = size.height
                    drawRoundRect(track, size = size, cornerRadius = CornerRadius(h / 2))
                    val w = size.width * frac
                    if (w > 0f) drawRoundRect(fill, Offset(if (rtl) size.width - w else 0f, 0f), Size(w, h), CornerRadius(h / 2))
                }
                if (paid.signum() > 0) {
                    Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        MoneyText(paid, style = CbType.caption, mode = MoneyMode.WHOLE, meaning = Meaning.EARNED)
                        Text(" " + stringResource(R.string.paid_of) + " ", style = CbType.caption, color = c.textSecondary)
                        MoneyText(owed, style = CbType.caption, mode = MoneyMode.WHOLE, meaning = Meaning.SECONDARY)
                    }
                }
            }
            if (bill.minimumRemaining.signum() > 0) {
                Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.minimum_due) + " ", style = CbType.caption, color = c.textSecondary)
                    MoneyText(bill.minimumRemaining, style = CbType.caption, meaning = Meaning.SECONDARY)
                }
            }
            val fee = bill.lateFee
            if (fee != null && bill.daysToDue != null && bill.daysToDue <= 5) {
                Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.late_fee) + " ", style = CbType.caption, color = color)
                    MoneyText(fee, style = CbType.caption, mode = MoneyMode.WHOLE, meaning = meaning)
                }
            }
            ButtonRow {
                PrimaryButton(stringResource(R.string.mark_paid), onMarkPaid)
            }
        }
        if (bill.nextBillSoFar.signum() > 0) {
            Row(Modifier.padding(top = Space.s), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.next_bill_so_far) + " ", style = CbType.caption, color = c.textSecondary)
                MoneyText(bill.nextBillSoFar, style = CbType.caption, mode = MoneyMode.WHOLE, meaning = Meaning.SECONDARY)
            }
        }
    }
}
