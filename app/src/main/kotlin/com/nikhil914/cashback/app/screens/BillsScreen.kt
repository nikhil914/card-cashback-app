package com.nikhil914.cashback.app.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.nikhil914.cashback.app.R
import com.nikhil914.cashback.app.Routes
import com.nikhil914.cashback.app.ui.design.AmountInput
import com.nikhil914.cashback.app.ui.design.AttentionRow
import com.nikhil914.cashback.app.ui.design.BillCard
import com.nikhil914.cashback.app.ui.design.ButtonRow
import com.nikhil914.cashback.app.ui.design.Cb
import com.nikhil914.cashback.app.ui.design.CbCard
import com.nikhil914.cashback.app.ui.design.CbSheet
import com.nikhil914.cashback.app.ui.design.CbType
import com.nikhil914.cashback.app.ui.design.EmptyState
import com.nikhil914.cashback.app.ui.design.LocalConfirm
import com.nikhil914.cashback.app.ui.design.Meaning
import com.nikhil914.cashback.app.ui.design.MoneyMode
import com.nikhil914.cashback.app.ui.design.MoneyText
import com.nikhil914.cashback.app.ui.design.PrimaryButton
import com.nikhil914.cashback.app.ui.design.ScreenTitle
import com.nikhil914.cashback.app.ui.design.SecondaryButton
import com.nikhil914.cashback.app.ui.design.SectionHeader
import com.nikhil914.cashback.app.ui.design.SkeletonRow
import com.nikhil914.cashback.app.ui.design.Space
import com.nikhil914.cashback.app.ui.design.UtilisationGauge
import com.nikhil914.cashback.app.ui.design.moneyString
import com.nikhil914.cashback.app.ui.design.typedAmount
import com.nikhil914.cashback.data.repo.CardView
import com.nikhil914.cashback.engine.BillState
import com.nikhil914.cashback.engine.Bills
import com.nikhil914.cashback.engine.Money
import java.math.RoundingMode
import java.time.temporal.ChronoUnit

@Composable
fun BillsScreen(nav: NavHostController, vm: AppViewModel = hiltViewModel()) {
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val payments by vm.payments.collectAsStateWithLifecycle(emptyList())
    var payFor by rememberSaveable { mutableStateOf<Long?>(null) }
    val confirm = LocalConfirm.current
    val paidTo = stringResource(R.string.paid_to)

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = Space.screen, vertical = Space.s)) {
        item(key = "title") { ScreenTitle(stringResource(R.string.tab_bills)) }
        val s = snap
        if (s == null) {
            item(key = "loading") { repeat(4) { SkeletonRow() } }
            return@LazyColumn
        }
        val cards = s.cards.filter { it.entity.isActive }
        val open = cards.filter { it.bill.state != BillState.PAID_IN_FULL && it.bill.state != BillState.CREDIT }
            .sortedWith(compareBy<CardView> { it.bill.dueDate == null }.thenBy { it.bill.dueDate?.toEpochDay() })
        val done = cards.filter { it.bill.state == BillState.PAID_IN_FULL || it.bill.state == BillState.CREDIT }
        val thisMonth = cards.filter { it.bill.dueDate?.let { d -> d.month == s.today.month && d.year == s.today.year || d.isBefore(s.today) } ?: false }
        val toPay = sumMoney(thisMonth.mapNotNull { it.owed() })
        val left = sumMoney(thisMonth.map { it.bill.remaining })

        item(key = "header") {
            Column(Modifier.padding(bottom = Space.m)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.month_to_pay, monthName(s.today)) + " ", style = CbType.label, color = Cb.colors.textSecondary)
                }
                MoneyText(toPay, style = CbType.display, mode = MoneyMode.WHOLE, animate = true)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MoneyText(left, style = CbType.bodyStrong, mode = MoneyMode.WHOLE, meaning = if (left.signum() > 0) Meaning.UNLOCK else Meaning.EARNED, animate = true)
                    Text(" " + stringResource(R.string.left_word), style = CbType.body, color = Cb.colors.textSecondary)
                }
            }
        }

        val pending = payments.filter { !it.confirmed }
        items(pending, key = { "p" + it.id }) { p ->
            val name = s.cards.firstOrNull { it.entity.id == p.userCardId }?.name ?: ""
            CbCard(Modifier.padding(bottom = Space.betweenCards)) {
                Text(stringResource(R.string.payment_detected, name, moneyString(Money.fromFils(p.amountFils))), style = CbType.body, color = Cb.colors.textPrimary)
                ButtonRow {
                    PrimaryButton(stringResource(R.string.confirm_payment), { vm.confirmPayment(p, true) })
                    SecondaryButton(stringResource(R.string.not_a_payment), { vm.confirmPayment(p, false) })
                }
            }
        }

        if (cards.isEmpty()) {
            item(key = "empty") {
                EmptyState(Icons.Filled.CalendarMonth, stringResource(R.string.empty_bills_title), stringResource(R.string.empty_bills_body))
            }
        }

        items(open, key = { "b" + it.entity.id }) { c ->
            Column(Modifier.padding(bottom = Space.betweenCards)) {
                BillCard(c.billUi(s.today), onMarkPaid = { payFor = c.entity.id }, onOpen = { nav.navigate(Routes.cardDetail(c.entity.id)) })
                val interest = c.bill.interestIfMinimumOnly
                if (interest != null && interest.signum() > 0 && c.bill.minimumRemaining.signum() > 0) {
                    Spacer(Modifier.height(Space.xs))
                    AttentionRow(
                        Meaning.RISK,
                        Icons.Filled.Warning,
                        stringResource(R.string.minimum_only_warning, moneyString(interest, MoneyMode.WHOLE)),
                        onClick = { payFor = c.entity.id },
                    )
                }
            }
        }
        items(done, key = { "d" + it.entity.id }) { c ->
            Column(Modifier.padding(bottom = Space.s)) {
                BillCard(c.billUi(s.today), onMarkPaid = {}, onOpen = { nav.navigate(Routes.cardDetail(c.entity.id)) })
            }
        }

        val soon = cards.filter { c ->
            val d = c.nextStatementDate ?: return@filter false
            val days = ChronoUnit.DAYS.between(s.today, d)
            days in 0..10 && c.entity.creditLimitFils != null && c.balance != null
        }
        if (soon.isNotEmpty()) {
            item(key = "score") {
                SectionHeader(stringResource(R.string.credit_score))
                Column(verticalArrangement = Arrangement.spacedBy(Space.betweenCards)) {
                    soon.forEach { c ->
                        val limit = Money.fromFils(c.entity.creditLimitFils!!)
                        val balance = c.balance!!
                        CbCard {
                            UtilisationGauge(
                                cardName = c.name,
                                balance = balance,
                                limit = limit,
                                targetPct = settings.creditTargetPct,
                                statementDate = c.nextStatementDate!!,
                                payBefore = Bills.payBeforeStatement(balance, limit, settings.creditTargetPct),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(Space.xl))
            }
        }
    }

    val card = payFor?.let { id -> snap?.cards?.firstOrNull { it.entity.id == id } }
    if (card != null) {
        var amount by remember(card.entity.id) {
            mutableStateOf(card.bill.remaining.takeIf { it.signum() > 0 }?.setScale(2, RoundingMode.HALF_UP)?.stripTrailingZeros()?.toPlainString().orEmpty())
        }
        CbSheet(
            title = stringResource(R.string.mark_paid_title, card.name),
            onDismiss = { payFor = null },
            primaryAction = stringResource(R.string.save),
            primaryEnabled = typedAmount(amount) != null,
            onPrimary = {
                typedAmount(amount)?.let {
                    vm.addPayment(card.entity.id, it)
                    confirm.show(paidTo.format(moneyString(it), card.name))
                }
                payFor = null
            },
        ) {
            AmountInput(amount, { amount = it })
        }
    }
}
