package com.nikhil914.cashback.app.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.nikhil914.cashback.app.LocalAppActions
import com.nikhil914.cashback.app.R
import com.nikhil914.cashback.app.Routes
import com.nikhil914.cashback.app.navigateTab
import com.nikhil914.cashback.app.ui.label
import com.nikhil914.cashback.app.ui.short
import com.nikhil914.cashback.app.ui.tileLabel
import com.nikhil914.cashback.app.ui.design.AttentionRow
import com.nikhil914.cashback.app.ui.design.Cb
import com.nikhil914.cashback.app.ui.design.CbCard
import com.nikhil914.cashback.app.ui.design.CbSheet
import com.nikhil914.cashback.app.ui.design.CbType
import com.nikhil914.cashback.app.ui.design.CardChip
import com.nikhil914.cashback.app.ui.design.CardMeter
import com.nikhil914.cashback.app.ui.design.CategoryTile
import com.nikhil914.cashback.app.ui.design.ChipSize
import com.nikhil914.cashback.app.ui.design.EmptyState
import com.nikhil914.cashback.app.ui.design.InitialAvatar
import com.nikhil914.cashback.app.ui.design.LocalConfirm
import com.nikhil914.cashback.app.ui.design.Meaning
import com.nikhil914.cashback.app.ui.design.MoneyMode
import com.nikhil914.cashback.app.ui.design.MoneyText
import com.nikhil914.cashback.app.ui.design.Pill
import com.nikhil914.cashback.app.ui.design.SecondaryButton
import com.nikhil914.cashback.app.ui.design.SectionHeader
import com.nikhil914.cashback.app.ui.design.SkeletonRow
import com.nikhil914.cashback.app.ui.design.Space
import com.nikhil914.cashback.app.ui.design.StackedBar
import com.nikhil914.cashback.app.ui.design.StatusPill
import com.nikhil914.cashback.app.ui.design.TextLink
import com.nikhil914.cashback.app.ui.design.confirm
import com.nikhil914.cashback.app.ui.design.icon
import com.nikhil914.cashback.app.ui.design.moneyString
import com.nikhil914.cashback.data.db.OfferEntity
import com.nikhil914.cashback.data.db.TransactionEntity
import com.nikhil914.cashback.data.repo.CardView
import com.nikhil914.cashback.data.repo.PortfolioSnapshot
import com.nikhil914.cashback.engine.Optimizer
import com.nikhil914.cashback.engine.model.Category
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

@Composable
fun NowScreen(nav: NavHostController, vm: AppViewModel = hiltViewModel()) {
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle()
    val txns by vm.recentTransactions.collectAsStateWithLifecycle(emptyList())
    val offers by vm.offers.collectAsStateWithLifecycle(emptyList())
    val actions = LocalAppActions.current
    var editSlot by rememberSaveable { mutableStateOf<Int?>(null) }

    val s = snap
    // Keyed on the cards and their spend only: bills, payments and offers do not change the plan.
    val plan by produceState<List<String>?>(null, s?.usableHeld) {
        val p = s ?: return@produceState
        if (p.usableHeld.isEmpty()) { value = emptyList(); return@produceState }
        val left = runCatching { vm.forecast().remaining }.getOrDefault(emptyMap())
        value = withContext(Dispatchers.Default) {
            runCatching {
                val plan = Optimizer.plan(left.ifEmpty { DEFAULT_EXPECTED }, p.usableHeld)
                vm.routes(plan, p.usableHeld).map { it.sentence() }.ifEmpty { plan.sentences }
            }.getOrDefault(emptyList())
        }
    }

    val attention = if (s != null) attentionItems(s, txns, nav) else emptyList()
    val banks = s?.cards.orEmpty().map { it.entity.bank.lowercase() }.toSet()
    val ending = offers.filter { o -> o.linkedUserCardId != null || o.cardOrBank?.lowercase() in banks }
        .sortedBy { it.endDate ?: Long.MAX_VALUE }.take(2)

    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = Space.screen, vertical = Space.s)) {
        item(key = "top") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.app_name), style = CbType.label, color = Cb.colors.textSecondary, modifier = Modifier.weight(1f))
                IconButton(onClick = { nav.navigate(Routes.ASK) }) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = stringResource(R.string.ask), tint = Cb.colors.textSecondary)
                }
                IconButton(onClick = { nav.navigate(Routes.SETTINGS) }) {
                    Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.settings), tint = Cb.colors.textSecondary)
                }
            }
        }
        if (s == null) {
            item(key = "loading") { repeat(4) { SkeletonRow() } }
            return@LazyColumn
        }
        item(key = "header") { MonthHeader(s, txns) }

        if (s.cards.isEmpty()) {
            item(key = "empty") {
                EmptyState(
                    Icons.Filled.CreditCard,
                    stringResource(R.string.empty_cards_title),
                    stringResource(R.string.empty_cards_body),
                    action = stringResource(R.string.add_card),
                    onAction = { nav.navigate(Routes.cardEdit(0)) },
                )
            }
            return@LazyColumn
        }

        item(key = "paywith") {
            SectionHeader(stringResource(R.string.pay_with))
            PayWithGrid(s, ui.payWith, ui.seenBest, onOpen = { c -> actions.openWhich(c) }, onEdit = { editSlot = it })
        }

        if (attention.isNotEmpty()) {
            item(key = "attention") {
                SectionHeader(stringResource(R.string.needs_attention))
                Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                    attention.take(3).forEach { a -> AttentionRow(a.meaning, a.icon, a.text, a.onClick) }
                }
            }
        }

        item(key = "mycards") { SectionHeader(stringResource(R.string.my_cards), action = stringResource(R.string.all_cards), onAction = { nav.navigateTab(Routes.CARDS) }) }
        items(s.cards.filter { it.entity.isActive }, key = { "c" + it.entity.id }) { c ->
            CardRow(c, onClick = { nav.navigate(Routes.cardDetail(c.entity.id)) }, onConfirm = { c.catalogCard?.let { nav.navigate(Routes.confirmRules(it.id)) } })
            Spacer(Modifier.height(Space.betweenCards))
        }

        if (ending.isNotEmpty()) {
            item(key = "offers") {
                SectionHeader(stringResource(R.string.offers_ending), action = stringResource(R.string.all_offers), onAction = { nav.navigate(Routes.OFFERS) })
                Column(verticalArrangement = Arrangement.spacedBy(Space.s)) { ending.forEach { OfferRow(it, s) } }
            }
        }

        item(key = "plan") {
            SectionHeader(stringResource(R.string.this_months_plan), action = stringResource(R.string.see_plan), onAction = { nav.navigate(Routes.PLAN) })
            CbCard {
                val p = plan
                when {
                    p == null -> SkeletonRow()
                    p.isEmpty() -> Text(stringResource(R.string.plan_empty), style = CbType.body, color = Cb.colors.textSecondary)
                    else -> p.take(3).forEach { Text(it, style = CbType.body, color = Cb.colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(vertical = 2.dp)) }
                }
            }
            Spacer(Modifier.height(Space.xl))
        }
    }

    editSlot?.let { slot ->
        PayWithEditSheet(slot, ui.payWith, onChange = { list -> vm.setUi { setPayWith(list) } }, onDismiss = { editSlot = null })
    }
}

val DEFAULT_EXPECTED = mapOf(
    Category.DINING to com.nikhil914.cashback.engine.Money.of(1500L),
    Category.GROCERY to com.nikhil914.cashback.engine.Money.of(2000L),
    Category.FUEL to com.nikhil914.cashback.engine.Money.of(500L),
    Category.OTHER to com.nikhil914.cashback.engine.Money.of(2000L),
)

@Composable
private fun MonthHeader(s: PortfolioSnapshot, txns: List<TransactionEntity>) {
    val days = s.period.daysLeft(s.today)
    val estimated = txns.any { it.amountAedSource == "ESTIMATE" && it.localDate() in s.period }
    Column(Modifier.padding(top = Space.s)) {
        Text(stringResource(R.string.month_days_left, monthName(s.period.start), days.toInt()), style = CbType.label, color = Cb.colors.textSecondary)
        MoneyText(s.totalEarned, style = CbType.display, mode = MoneyMode.WHOLE, meaning = Meaning.EARNED, estimated = estimated, animate = true)
        Row(verticalAlignment = Alignment.CenterVertically) {
            MoneyText(s.totalCapLeft, style = CbType.caption, mode = MoneyMode.WHOLE, meaning = Meaning.SECONDARY)
            Text(" " + stringResource(R.string.still_available), style = CbType.caption, color = Cb.colors.textSecondary)
        }
        Spacer(Modifier.height(Space.m))
        StackedBar(s.cards.mapNotNull { c -> c.tracker?.let { c.chip().colour to it.earnedAed } })
    }
}

@Composable
private fun PayWithGrid(s: PortfolioSnapshot, cats: List<Category>, seen: Map<Category, Long>, onOpen: (Category) -> Unit, onEdit: (Int) -> Unit) {
    val chips = s.cards.associate { it.entity.id to it.chip() }
    Column(verticalArrangement = Arrangement.spacedBy(Space.betweenCards)) {
        cats.chunked(3).forEachIndexed { r, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(Space.betweenCards)) {
                row.forEachIndexed { i, c ->
                    val best = remember(s, c) { bestAdvice(s, c) }
                    val changed = best != null && seen[c] != null && seen[c] != best.userCardId
                    CategoryTile(
                        category = c,
                        bestCard = best?.let { chips[it.userCardId] },
                        rate = best?.let { rateText(it.deltaAed) },
                        changed = changed,
                        onClick = { onOpen(c) },
                        onLongClick = { onEdit(r * 3 + i) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun PayWithEditSheet(slot: Int, current: List<Category>, onChange: (List<Category>) -> Unit, onDismiss: () -> Unit) {
    val cat = current.getOrNull(slot) ?: return
    CbSheet(title = stringResource(R.string.change_tile, cat.tileLabel()), onDismiss = onDismiss) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            SecondaryButton(stringResource(R.string.move_earlier), enabled = slot > 0, onClick = {
                onChange(current.toMutableList().also { java.util.Collections.swap(it, slot, slot - 1) }); onDismiss()
            })
            SecondaryButton(stringResource(R.string.move_later), enabled = slot < current.size - 1, onClick = {
                onChange(current.toMutableList().also { java.util.Collections.swap(it, slot, slot + 1) }); onDismiss()
            })
        }
        Spacer(Modifier.height(Space.m))
        Text(stringResource(R.string.replace_with), style = CbType.label, color = Cb.colors.textSecondary)
        Category.entries.filter { it != cat }.forEach { c ->
            Row(
                Modifier.fillMaxWidth().clip(com.nikhil914.cashback.app.ui.design.Shapes.button)
                    .clickable {
                        val list = current.toMutableList()
                        val other = list.indexOf(c)
                        if (other >= 0) list[other] = cat
                        list[slot] = c
                        onChange(list)
                        onDismiss()
                    }
                    .padding(vertical = Space.m, horizontal = Space.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(c.icon(), contentDescription = null, tint = Cb.colors.textSecondary)
                Spacer(Modifier.width(Space.m))
                Text(c.label(), style = CbType.body, color = Cb.colors.textPrimary, modifier = Modifier.weight(1f))
                if (c in current) Text(stringResource(R.string.on_now_screen), style = CbType.caption, color = Cb.colors.textSecondary)
            }
        }
    }
}

@Composable
fun CardRow(c: CardView, onClick: () -> Unit, onConfirm: () -> Unit) {
    val chip = c.chip()
    CbCard(onClick = onClick, onClickLabel = stringResource(R.string.open_card)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(4.dp).height(36.dp).clip(com.nikhil914.cashback.app.ui.design.Shapes.pill).background(chip.colour))
            Spacer(Modifier.width(Space.m))
            Column(Modifier.weight(1f)) {
                Text(c.name, style = CbType.bodyStrong, color = Cb.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    c.entity.last4?.let { Text("•• $it  ", style = CbType.caption, color = Cb.colors.textSecondary) }
                    StatusPill(c.pill())
                }
            }
            c.tracker?.let { MoneyText(it.earnedAed, style = CbType.bodyStrong, mode = MoneyMode.WHOLE, meaning = Meaning.EARNED, animate = true) }
        }
        Spacer(Modifier.height(Space.m))
        CardMeter(c.tracker, c.usable, onConfirmRules = if (c.catalogCard != null) onConfirm else null)
    }
}

@Composable
fun OfferRow(o: OfferEntity, s: PortfolioSnapshot?) {
    val context = LocalContext.current
    val confirm = LocalConfirm.current
    val haptic = LocalHapticFeedback.current
    val copied = stringResource(R.string.code_copied)
    val card = s?.cards?.firstOrNull { it.entity.id == o.linkedUserCardId }
        ?: s?.cards?.firstOrNull { o.cardOrBank != null && it.entity.bank.equals(o.cardOrBank, true) }
    CbCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            InitialAvatar(o.merchant ?: o.sender, Cb.colors.offer)
            Spacer(Modifier.width(Space.m))
            Column(Modifier.weight(1f)) {
                Text(o.merchant ?: o.sender, style = CbType.bodyStrong, color = Cb.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(offerValue(o), style = CbType.body, color = Cb.colors.offer)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                    if (card != null) {
                        CardChip(card.chip(), ChipSize.SMALL)
                        Spacer(Modifier.width(Space.s))
                    } else if (o.cardOrBank != null) {
                        Text(o.cardOrBank!!, style = CbType.caption, color = Cb.colors.textSecondary)
                        Spacer(Modifier.width(Space.s))
                    }
                    o.endDate?.let { Pill(stringResource(R.string.ends_on, LocalDate.ofEpochDay(it).short()), Meaning.OFFER, icon = Icons.Filled.Schedule) }
                }
            }
            o.promoCode?.let { code ->
                IconButton(onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("code", code))
                    haptic.confirm()
                    confirm.show("$copied: $code")
                }) { Icon(Icons.Filled.ContentCopy, contentDescription = stringResource(R.string.copy_code, code), tint = Cb.colors.action) }
            }
        }
        o.minSpendFils?.let {
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.min_spend) + " ", style = CbType.caption, color = Cb.colors.textSecondary)
                MoneyText(com.nikhil914.cashback.engine.Money.fromFils(it), style = CbType.caption, mode = MoneyMode.WHOLE, meaning = Meaning.SECONDARY)
            }
        }
    }
}

fun offerValue(o: OfferEntity): String = when (o.offerType) {
    "PERCENT_OFF" -> "${o.value}% off"
    "CASHBACK" -> "${o.value}% cashback"
    "FIXED" -> (o.value?.toBigDecimalOrNull()?.let { moneyString(it, MoneyMode.WHOLE) } ?: "AED ${o.value}") + " off"
    "BOGO" -> "Buy 1 get 1"
    else -> "Offer"
}

data class Attention(val meaning: Meaning, val icon: androidx.compose.ui.graphics.vector.ImageVector, val text: String, val onClick: () -> Unit)

@Composable
private fun attentionItems(s: PortfolioSnapshot, txns: List<TransactionEntity>, nav: NavHostController): List<Attention> {
    val out = ArrayList<Attention>()
    val actions = LocalAppActions.current
    s.cards.filter { it.entity.isActive && it.bill.remaining.signum() > 0 }.forEach { c ->
        val days = c.bill.daysToDue(s.today) ?: return@forEach
        if (days <= 2) {
            val date = c.bill.dueDate!!.short()
            out += Attention(Meaning.RISK, Icons.Filled.Schedule, stringResource(R.string.att_bill_due, moneyString(c.bill.remaining), c.name, date)) { nav.navigateTab(Routes.BILLS) }
        }
    }
    val review = txns.count { it.needsAttention() }
    if (review > 0) {
        out += Attention(Meaning.ACTION, Icons.Filled.Edit, androidx.compose.ui.res.pluralStringResource(R.plurals.att_review, review, review)) { nav.navigateTab(Routes.TXNS) }
    }
    s.cards.filter { it.usable }.forEach { c ->
        val t = c.tracker ?: return@forEach
        if (t.moreToUnlock.signum() > 0 && !t.minimumMeasuredLastPeriod && t.daysLeft <= 7) {
            out += Attention(Meaning.UNLOCK, Icons.Filled.Lock, stringResource(R.string.att_unlock, moneyString(t.moreToUnlock, MoneyMode.WHOLE), c.name, t.daysLeft.toInt())) { nav.navigate(Routes.cardDetail(c.entity.id)) }
        }
    }
    val period = txns.filter { it.localDate() in s.period && it.type == "PURCHASE" && it.userCardId != null }
    val habitual = period.groupBy { it.categoryOrOther() }.mapValues { (_, l) -> l.groupingBy { it.userCardId!! }.eachCount().maxByOrNull { it.value }?.key }
    habitual.forEach { (cat, cardId) ->
        val c = s.cards.firstOrNull { it.entity.id == cardId } ?: return@forEach
        if (c.tracker?.capLeftAed?.signum() == 0) {
            val best = bestAdvice(s, cat)
            if (best != null && best.userCardId != c.entity.id) {
                out += Attention(Meaning.CAPPED, Icons.Filled.Block, stringResource(R.string.att_capped, c.name, cat.label().lowercase(), best.cardName)) { actions.openWhich(cat) }
            }
        }
    }
    s.cards.filter { it.entity.isActive && !it.usable }.forEach { c ->
        val cat = c.catalogCard
        out += if (cat == null) {
            Attention(Meaning.UNLOCK, Icons.Filled.Info, stringResource(R.string.att_link_card, c.name)) { nav.navigate(Routes.cardEdit(c.entity.id)) }
        } else {
            Attention(Meaning.UNLOCK, Icons.Filled.Info, stringResource(R.string.att_confirm_rules, c.name)) { nav.navigate(Routes.confirmRules(cat.id)) }
        }
    }
    return out
}
