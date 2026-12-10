package com.nikhil914.cashback.app.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.nikhil914.cashback.app.Routes
import com.nikhil914.cashback.app.ui.AmountField
import com.nikhil914.cashback.app.ui.InfoCard
import com.nikhil914.cashback.app.ui.SectionTitle
import com.nikhil914.cashback.app.ui.aed
import com.nikhil914.cashback.app.ui.aedShort
import com.nikhil914.cashback.app.ui.fmt
import com.nikhil914.cashback.data.repo.CardView
import com.nikhil914.cashback.engine.BillState
import com.nikhil914.cashback.engine.Bills
import com.nikhil914.cashback.engine.Money
import com.nikhil914.cashback.parser.Amounts
import java.time.temporal.ChronoUnit

@Composable
fun BillsScreen(nav: NavHostController, vm: AppViewModel = hiltViewModel()) {
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val payments by vm.payments.collectAsStateWithLifecycle(emptyList())
    val s = snap ?: return
    var payFor by remember { mutableStateOf<CardView?>(null) }
    val cards = s.cards.filter { it.entity.isActive }.sortedWith(compareBy<CardView> { it.bill.dueDate == null }.thenBy { it.bill.dueDate?.toEpochDay() })
    val monthTotal = cards.filter { it.bill.dueDate?.let { d -> d.month == s.today.month || d.isBefore(s.today) } ?: false }
        .fold(Money.ZERO) { acc, c -> acc + c.bill.remaining }
    val pending = payments.filter { !it.confirmed }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("Bills", style = MaterialTheme.typography.headlineSmall)
        Text("To pay this month: ${monthTotal.aed()}", fontWeight = FontWeight.SemiBold)

        if (pending.isNotEmpty()) {
            SectionTitle("Payment detected?")
            pending.forEach { p ->
                val name = s.cards.firstOrNull { it.entity.id == p.userCardId }?.name ?: "Card"
                InfoCard {
                    Text("$name: available limit rose by ${Money.fromFils(p.amountFils).aed()} with no purchase or refund to explain it.")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { vm.confirmPayment(p, true) }) { Text("Confirm payment") }
                        TextButton(onClick = { vm.confirmPayment(p, false) }) { Text("Not a payment") }
                    }
                }
            }
        }

        cards.forEach { c -> BillCard(c, s.today, settings.creditTargetPct, { payFor = c }, { nav.navigate(Routes.cardEdit(c.entity.id)) }) }
    }

    payFor?.let { c ->
        var amount by remember(c.entity.id) { mutableStateOf(c.bill.remaining.takeIf { it.signum() > 0 }?.toPlainString().orEmpty()) }
        AlertDialog(
            onDismissRequest = { payFor = null },
            title = { Text("Add payment to ${c.name}") },
            text = { AmountField("Amount (AED)", amount, { amount = it }) },
            confirmButton = {
                TextButton(onClick = {
                    Amounts.parse(amount)?.let { vm.addPayment(c.entity.id, it) }
                    payFor = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { payFor = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun BillCard(c: CardView, today: java.time.LocalDate, targetPct: Int, onPay: () -> Unit, onEdit: () -> Unit) {
    val b = c.bill
    InfoCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(c.name, fontWeight = FontWeight.SemiBold)
            b.dueDate?.let { d ->
                val days = ChronoUnit.DAYS.between(today, d)
                Text(if (days >= 0) "due in $days days" else "overdue", style = MaterialTheme.typography.bodySmall)
            }
        }
        when (b.state) {
            BillState.NO_STATEMENT -> Text("No statement yet. Enter the amount to pay on the card page.", style = MaterialTheme.typography.bodySmall)
            BillState.DUE -> Text("Pay ${b.remaining.aed()}" + (b.dueDate?.let { " by ${it.fmt()}" } ?: ""), fontWeight = FontWeight.SemiBold)
            BillState.PARTLY_PAID -> Text("${b.remaining.aed()} left" + (b.dueDate?.let { " by ${it.fmt()}" } ?: ""), fontWeight = FontWeight.SemiBold)
            BillState.PAID_IN_FULL -> Text("Paid in full", color = Color(0xFF2E7D32), fontWeight = FontWeight.SemiBold)
            BillState.CREDIT -> Text("${b.credit.aed()} credit", color = Color(0xFF2E7D32), fontWeight = FontWeight.SemiBold)
        }
        if (b.state == BillState.DUE || b.state == BillState.PARTLY_PAID) {
            if (b.minimumRemaining.signum() > 0) Text("Minimum due ${b.minimumRemaining.aedShort()}", style = MaterialTheme.typography.bodySmall)
            b.interestIfMinimumOnly?.takeIf { it.signum() > 0 }?.let {
                Text("Paying only the minimum costs about ${it.aedShort()} interest next month.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            b.lateFeeAed?.let { Text("Late fee ${it.aedShort()}", style = MaterialTheme.typography.bodySmall) }
        }
        if (b.nextBillSoFar.signum() > 0) Text("Next bill so far: ${b.nextBillSoFar.aedShort()}", style = MaterialTheme.typography.bodySmall)
        val limit = c.entity.creditLimitFils?.let(Money::fromFils)
        val balance = c.balance
        val stmt = c.nextStatementDate
        if (stmt != null && limit != null && balance != null) {
            val pct = Bills.utilisationPct(balance, limit)
            val pay = Bills.payBeforeStatement(balance, limit, targetPct)
            Text(
                "Statement on ${stmt.fmt()}: balance ${balance.aedShort()} ($pct% of limit)." +
                    if (pay.signum() > 0) " Pay ${pay.aedShort()} before then to report under $targetPct%." else "",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        c.latestStatement?.let {
            Text("Last statement: ${Money.fromFils(it.totalDueFils).aedShort()}" + (it.statementDate?.let { d -> " on ${java.time.LocalDate.ofEpochDay(d).fmt()}" } ?: ""), style = MaterialTheme.typography.bodySmall)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onPay) { Text("Add payment") }
            TextButton(onClick = onEdit) { Text("Edit amounts") }
        }
    }
}
