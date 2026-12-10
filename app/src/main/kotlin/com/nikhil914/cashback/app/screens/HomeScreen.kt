package com.nikhil914.cashback.app.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.nikhil914.cashback.app.Routes
import com.nikhil914.cashback.app.navigateTab
import com.nikhil914.cashback.app.ui.InfoCard
import com.nikhil914.cashback.app.ui.LabeledProgress
import com.nikhil914.cashback.app.ui.SHORT_DATE
import com.nikhil914.cashback.app.ui.SectionTitle
import com.nikhil914.cashback.app.ui.aed
import com.nikhil914.cashback.app.ui.aedShort
import com.nikhil914.cashback.app.ui.label
import com.nikhil914.cashback.data.repo.CardView
import com.nikhil914.cashback.data.repo.PortfolioSnapshot
import com.nikhil914.cashback.engine.Advisor
import com.nikhil914.cashback.engine.BillState
import com.nikhil914.cashback.engine.Money
import com.nikhil914.cashback.engine.Purchase
import com.nikhil914.cashback.engine.model.Category

val USE_NOW = listOf(Category.DINING, Category.GROCERY, Category.FUEL, Category.ONLINE, Category.OTHER)

fun bestFor(s: PortfolioSnapshot, category: Category): String? =
    Advisor.top(Purchase(Money.of(100L), category), s.usableHeld, s.offers, 1).firstOrNull()?.cardName

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(nav: NavHostController, vm: AppViewModel = hiltViewModel()) {
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    val s = snap ?: return
    val unmapped = s.cards.filter { it.entity.isActive && (it.catalogCard == null || !it.usable) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("This month", style = MaterialTheme.typography.labelLarge)
        Text(s.totalEarned.aed(), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("estimated cashback, ${s.totalCapLeft.aedShort()} left to earn under caps", style = MaterialTheme.typography.bodyMedium)
        Text("${s.period.daysLeft(s.today)} days left in ${s.period.start.month.name.lowercase().replaceFirstChar { it.uppercase() }}", style = MaterialTheme.typography.bodySmall)

        SectionTitle("Use now")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            USE_NOW.forEach { c ->
                AssistChip(
                    onClick = { nav.navigateTab(Routes.WHICH) },
                    label = { Text("${c.label()}: ${bestFor(s, c) ?: "no card"}") },
                )
            }
        }

        if (unmapped.isNotEmpty()) {
            SectionTitle("Needs your input")
            unmapped.forEach { c ->
                InfoCard(Modifier.clickable { nav.navigate(Routes.cardEdit(c.entity.id)) }) {
                    Text(c.name, fontWeight = FontWeight.SemiBold)
                    Text(
                        when {
                            c.catalogCard == null -> "Pick which card this is to track cashback."
                            else -> "Rules not confirmed. Tracked for spend and bills, not used for advice."
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        SectionTitle("Cards")
        s.cards.filter { it.usable }.forEach { CardProgress(it, s) { nav.navigate(Routes.cardEdit(it.entity.id)) } }

        val due = s.cards.filter { it.bill.remaining.signum() > 0 && it.bill.dueDate != null }.sortedBy { it.bill.dueDate }
        if (due.isNotEmpty()) {
            SectionTitle("Bills due soon")
            due.take(4).forEach { c ->
                InfoCard(Modifier.clickable { nav.navigateTab(Routes.BILLS) }) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(c.name)
                        Text("${c.bill.remaining.aedShort()} by ${c.bill.dueDate!!.format(SHORT_DATE)}", fontWeight = FontWeight.SemiBold)
                    }
                    if (c.bill.state == BillState.PARTLY_PAID) Text("Partly paid", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        TextButton(onClick = { nav.navigate(Routes.PLAN) }) { Text("Monthly plan") }
    }
}

@Composable
fun CardProgress(c: CardView, s: PortfolioSnapshot, onClick: () -> Unit) {
    val t = c.tracker ?: return
    InfoCard(Modifier.clickable(onClick = onClick)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(c.name, fontWeight = FontWeight.SemiBold)
            Text(t.earnedAed.aed(), fontWeight = FontWeight.SemiBold)
        }
        val min = t.minimumRequired
        if (min != null && min.signum() > 0) {
            val label = when {
                t.minimumMeasuredLastPeriod && t.moreToUnlock.signum() > 0 -> "Minimum not met last month"
                t.minimumMeasuredLastPeriod -> "Minimum met last month"
                t.moreToUnlock.signum() > 0 -> "${t.moreToUnlock.aedShort()} more to unlock"
                else -> "Minimum reached"
            }
            LabeledProgress(label, (t.spendTowardMinimum.toFloat() / min.toFloat()), "${t.spendTowardMinimum.aedShort()} / ${min.aedShort()}")
        }
        val capLeft = t.capLeftAed
        if (capLeft != null) {
            val cap = t.earnedAed + capLeft
            LabeledProgress("Cap", if (cap.signum() > 0) t.earnedAed.toFloat() / cap.toFloat() else 0f, "${capLeft.aedShort()} left")
        }
        t.categoryCaps.filter { it.capLeft.signum() == 0 }.forEach {
            Text("${it.label} cap reached", style = MaterialTheme.typography.bodySmall)
        }
        Text("${t.daysLeft} days left" + (t.availableLimitAed?.let { ", ${it.aedShort()} available" } ?: ""), style = MaterialTheme.typography.bodySmall)
    }
}
