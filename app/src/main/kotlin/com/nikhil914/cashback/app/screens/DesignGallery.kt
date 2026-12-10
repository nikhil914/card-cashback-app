package com.nikhil914.cashback.app.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.nikhil914.cashback.app.ui.CashbackTheme
import com.nikhil914.cashback.app.ui.ThemeMode
import com.nikhil914.cashback.app.ui.design.AmountInput
import com.nikhil914.cashback.app.ui.design.AttentionRow
import com.nikhil914.cashback.app.ui.design.BillCard
import com.nikhil914.cashback.app.ui.design.BillUi
import com.nikhil914.cashback.app.ui.design.Cb
import com.nikhil914.cashback.app.ui.design.CbCard
import com.nikhil914.cashback.app.ui.design.CbType
import com.nikhil914.cashback.app.ui.design.CardChip
import com.nikhil914.cashback.app.ui.design.CardMeter
import com.nikhil914.cashback.app.ui.design.CategoryTile
import com.nikhil914.cashback.app.ui.design.ChipCard
import com.nikhil914.cashback.app.ui.design.ChipSize
import com.nikhil914.cashback.app.ui.design.ConfirmBar
import com.nikhil914.cashback.app.ui.design.EmptyState
import com.nikhil914.cashback.app.ui.design.Meaning
import com.nikhil914.cashback.app.ui.design.MoneyMode
import com.nikhil914.cashback.app.ui.design.MoneyText
import com.nikhil914.cashback.app.ui.design.PillStatus
import com.nikhil914.cashback.app.ui.design.PrimaryButton
import com.nikhil914.cashback.app.ui.design.SecondaryButton
import com.nikhil914.cashback.app.ui.design.SectionHeader
import com.nikhil914.cashback.app.ui.design.SkeletonRow
import com.nikhil914.cashback.app.ui.design.Space
import com.nikhil914.cashback.app.ui.design.StatusPill
import com.nikhil914.cashback.app.ui.design.UtilisationGauge
import com.nikhil914.cashback.engine.BillState
import com.nikhil914.cashback.engine.CategoryCapLeft
import com.nikhil914.cashback.engine.Money
import com.nikhil914.cashback.engine.MonthTracker
import com.nikhil914.cashback.engine.model.Category
import java.time.LocalDate

object Samples {
    val fab = ChipCard(1, "FAB Cashback", "FAB CB", "4321", Color(0xFF1E3A8A))
    val adcb = ChipCard(2, "ADCB 365", "365", "1098", Color(0xFFB91C1C))
    val noon = ChipCard(3, "ENBD noon One", "noon", "7766", Color(0xFFCA8A04))

    fun tracker(spend: Long, min: Long?, earned: String, capLeft: String?) = MonthTracker(
        spendTowardMinimum = Money.of(spend),
        minimumRequired = min?.let { Money.of(it) },
        moreToUnlock = min?.let { Money.of((it - spend).coerceAtLeast(0)) } ?: Money.ZERO,
        minimumMeasuredLastPeriod = false,
        earnedAed = Money.of(earned),
        capLeftAed = capLeft?.let { Money.of(it) },
        categoryCaps = listOf(CategoryCapLeft("Dining", 6.0, Money.of("40"))),
        spendLeftAtBestRate = null,
        bestOpenRatePct = 5.0,
        availableLimitAed = Money.of(12000L),
        daysLeft = 21,
        postedAed = null,
    )

    fun bill(days: Long, state: BillState = BillState.PARTLY_PAID) = BillUi(
        card = adcb, state = state, owed = Money.of("6840"), remaining = Money.of("3200"), credit = Money.ZERO,
        dueDate = LocalDate.now().plusDays(days), daysToDue = days, minimumRemaining = Money.of("342"),
        lateFee = Money.of("241.50"), nextBillSoFar = Money.of("1120"),
    )
}

/** Every design component with sample data. Debug builds only (Settings > Debug). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesignGalleryScreen() {
    var amount by remember { mutableStateOf("1234.5") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.screen)) {
        Text("Design gallery", style = CbType.headline, color = Cb.colors.textPrimary, modifier = Modifier.padding(top = Space.l))
        SectionHeader("MoneyText")
        MoneyText(Money.of("1088"), style = CbType.display, mode = MoneyMode.WHOLE, meaning = Meaning.EARNED, estimated = true)
        MoneyText(Money.of("6.00"), style = CbType.headline, meaning = Meaning.EARNED, signed = true)
        MoneyText(Money.of("1234.50"), style = CbType.body)
        MoneyText(Money.of("-45.10"), style = CbType.body, meaning = Meaning.RISK)
        SectionHeader("Card chips")
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            CardChip(Samples.fab, ChipSize.SMALL); CardChip(Samples.adcb, ChipSize.MEDIUM); CardChip(Samples.noon, ChipSize.MEDIUM)
        }
        Spacer(Modifier.height(Space.s))
        CardChip(Samples.fab, ChipSize.LARGE, Modifier.fillMaxWidth())
        SectionHeader("Card meter")
        CbCard {
            CardMeter(Samples.tracker(760, 2000, "12.40", "187.60"), verified = true)
            Spacer(Modifier.height(Space.l))
            CardMeter(Samples.tracker(3100, 2000, "88.20", "111.80"), verified = true)
            Spacer(Modifier.height(Space.l))
            CardMeter(Samples.tracker(5400, null, "200", "0"), verified = true)
            Spacer(Modifier.height(Space.l))
            CardMeter(null, verified = false, onConfirmRules = {})
        }
        SectionHeader("Status pills")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
            PillStatus.entries.forEach { StatusPill(it) }
        }
        SectionHeader("Category tiles")
        Row(horizontalArrangement = Arrangement.spacedBy(Space.betweenCards)) {
            CategoryTile(Category.DINING, Samples.adcb, "6%", changed = true, onClick = {}, onLongClick = {}, modifier = Modifier.weight(1f))
            CategoryTile(Category.GROCERY, Samples.fab, "5%", changed = false, onClick = {}, onLongClick = {}, modifier = Modifier.weight(1f))
            CategoryTile(Category.FUEL, null, null, changed = false, onClick = {}, onLongClick = {}, modifier = Modifier.weight(1f))
        }
        SectionHeader("Attention rows")
        Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
            AttentionRow(Meaning.RISK, Icons.Filled.Schedule, "Pay AED 3,200 to ADCB 365 by 12 Dec", {})
            AttentionRow(Meaning.ACTION, Icons.Filled.Edit, "3 transactions to review", {})
            AttentionRow(Meaning.UNLOCK, Icons.Filled.Lock, "AED 1,240 more on FAB Cashback to unlock cashback, 6 days left", {})
        }
        SectionHeader("Bill cards")
        Column(verticalArrangement = Arrangement.spacedBy(Space.betweenCards)) {
            BillCard(Samples.bill(2), {}, {})
            BillCard(Samples.bill(5, BillState.DUE), {}, {})
            BillCard(Samples.bill(9, BillState.PAID_IN_FULL), {}, {})
        }
        SectionHeader("Utilisation gauge")
        CbCard {
            UtilisationGauge("FAB Cashback", Money.of("9200"), Money.of("20000"), 30, LocalDate.now().plusDays(4), Money.of("3200"))
        }
        SectionHeader("Amount input")
        AmountInput(amount, { amount = it })
        SectionHeader("Buttons")
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            PrimaryButton("Mark paid", {}); SecondaryButton("Edit", {})
        }
        SectionHeader("Confirm moment")
        ConfirmBar("AED 3,200.00 paid to ADCB 365")
        SectionHeader("Empty and loading")
        EmptyState(Icons.Filled.Receipt, "No spend yet", "Bank SMS show up here as they arrive.", action = "Add spend", onAction = {})
        SkeletonRow(); SkeletonRow()
        Spacer(Modifier.height(Space.xl))
    }
}

@PreviewLightDark
@Composable
private fun GalleryPreview() {
    PreviewTheme { DesignGalleryScreen() }
}

@Composable
fun PreviewTheme(content: @Composable () -> Unit) {
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    CashbackTheme(mode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
        Surface(color = Cb.colors.background) { content() }
    }
}
