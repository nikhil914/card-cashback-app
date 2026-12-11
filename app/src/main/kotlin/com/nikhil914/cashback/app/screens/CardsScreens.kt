package com.nikhil914.cashback.app.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.nikhil914.cashback.app.R
import com.nikhil914.cashback.app.Routes
import com.nikhil914.cashback.app.ui.AmountField
import com.nikhil914.cashback.app.ui.KeyValue
import com.nikhil914.cashback.app.ui.NumberField
import com.nikhil914.cashback.app.ui.SwitchRow
import com.nikhil914.cashback.app.ui.TextInput
import com.nikhil914.cashback.app.ui.fmt
import com.nikhil914.cashback.app.ui.label
import com.nikhil914.cashback.app.ui.design.ButtonRow
import com.nikhil914.cashback.app.ui.design.CARD_COLOURS
import com.nikhil914.cashback.app.ui.design.Cb
import com.nikhil914.cashback.app.ui.design.CbCard
import com.nikhil914.cashback.app.ui.design.CbFilterChip
import com.nikhil914.cashback.app.ui.design.CbType
import com.nikhil914.cashback.app.ui.design.CardChip
import com.nikhil914.cashback.app.ui.design.CardMeter
import com.nikhil914.cashback.app.ui.design.ChipSize
import com.nikhil914.cashback.app.ui.design.EmptyState
import com.nikhil914.cashback.app.ui.design.Meaning
import com.nikhil914.cashback.app.ui.design.MoneyMode
import com.nikhil914.cashback.app.ui.design.MoneyText
import com.nikhil914.cashback.app.ui.design.Pill
import com.nikhil914.cashback.app.ui.design.PrimaryButton
import com.nikhil914.cashback.app.ui.design.ScreenTitle
import com.nikhil914.cashback.app.ui.design.SecondaryButton
import com.nikhil914.cashback.app.ui.design.SectionHeader
import com.nikhil914.cashback.app.ui.design.SelectField
import com.nikhil914.cashback.app.ui.design.Shapes
import com.nikhil914.cashback.app.ui.design.SkeletonRow
import com.nikhil914.cashback.app.ui.design.Space
import com.nikhil914.cashback.app.ui.design.StatusPill
import com.nikhil914.cashback.app.ui.design.TextLink
import com.nikhil914.cashback.app.ui.design.chip
import com.nikhil914.cashback.app.ui.design.moneyString
import com.nikhil914.cashback.app.ui.design.presetColour
import com.nikhil914.cashback.data.db.UserCardEntity
import com.nikhil914.cashback.engine.Advisor
import com.nikhil914.cashback.engine.CardContext
import com.nikhil914.cashback.engine.CashbackEngine
import com.nikhil914.cashback.engine.Money
import com.nikhil914.cashback.engine.Periods
import com.nikhil914.cashback.engine.Spend
import com.nikhil914.cashback.engine.model.CardStatus
import com.nikhil914.cashback.engine.model.CatalogCard
import com.nikhil914.cashback.engine.model.Category
import com.nikhil914.cashback.engine.model.RewardType
import com.nikhil914.cashback.engine.model.RuleVersion
import com.nikhil914.cashback.parser.Amounts
import java.math.BigDecimal
import java.time.LocalDate
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.nikhil914.cashback.app.ui.design.CardPhotos
import com.nikhil914.cashback.app.scan.CardScanner
import com.nikhil914.cashback.parser.ScanCandidate
import android.graphics.Bitmap
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch

fun statusLabel(status: String): String = when (status) {
    CardStatus.VERIFIED -> "Verified"
    CardStatus.USER_VERIFIED -> "Confirmed by you"
    CardStatus.PARTIAL -> "Partly verified"
    CardStatus.CONFLICT -> "Conflicting sources"
    else -> "Unverified"
}

@Composable
fun CardsScreen(nav: NavHostController, vm: AppViewModel = hiltViewModel()) {
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.screen)) {
        ScreenTitle(stringResource(R.string.tab_cards)) {
            TextLink(stringResource(R.string.add_card), { nav.navigate(Routes.cardEdit(0)) })
        }
        val s = snap
        when {
            s == null -> repeat(3) { SkeletonRow() }
            s.cards.isEmpty() -> EmptyState(
                Icons.Filled.CreditCard,
                stringResource(R.string.empty_cards_title),
                stringResource(R.string.empty_cards_body),
                action = stringResource(R.string.add_card),
                onAction = { nav.navigate(Routes.cardEdit(0)) },
            )
            else -> {
                val (active, inactive) = s.cards.partition { it.entity.isActive }
                var showInactive by rememberSaveable { mutableStateOf(false) }
                if (active.isNotEmpty()) Wallet(active) { nav.navigate(Routes.cardDetail(it.entity.id)) }
                if (inactive.isNotEmpty()) {
                    TextLink(
                        stringResource(if (showInactive) R.string.hide_inactive_cards else R.string.show_inactive_cards, inactive.size),
                        { showInactive = !showInactive },
                    )
                    if (showInactive) Wallet(inactive) { nav.navigate(Routes.cardDetail(it.entity.id)) }
                }
            }
        }
        SectionHeader(stringResource(R.string.more_word))
        Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
            LinkRow(Icons.Filled.Timeline, stringResource(R.string.monthly_plan)) { nav.navigate(Routes.PLAN) }
            LinkRow(Icons.Filled.LocalOffer, stringResource(R.string.offers)) { nav.navigate(Routes.OFFERS) }
            LinkRow(Icons.Filled.Search, stringResource(R.string.card_catalog)) { nav.navigate(Routes.CATALOG) }
        }
        Spacer(Modifier.height(Space.xl))
    }
}

private val PEEK = 64.dp

/** Large card chips stacked with a slight overlap; each shows its top band. */
@Composable
private fun Wallet(cards: List<com.nikhil914.cashback.data.repo.CardView>, onOpen: (com.nikhil914.cashback.data.repo.CardView) -> Unit) {
    val openLabel = stringResource(R.string.open_card)
    Column {
        cards.forEachIndexed { i, c ->
            val last = i == cards.lastIndex
            Box(
                Modifier
                    .fillMaxWidth()
                    .then(if (last) Modifier else Modifier.height(PEEK))
                    .clip(Shapes.card)
                    .clickable(role = Role.Button, onClickLabel = openLabel) { onOpen(c) },
            ) {
                CardChip(c.chip(), ChipSize.LARGE, Modifier.fillMaxWidth().wrapContentHeight(Alignment.Top, unbounded = true))
                Row(Modifier.align(Alignment.TopEnd).padding(Space.m)) {
                    if (!c.entity.isActive) Pill(stringResource(if (c.entity.autoStatus == "CLOSED") R.string.closed else R.string.inactive), Meaning.SECONDARY)
                    else StatusPill(c.pill())
                }
            }
            if (!last) Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
fun LinkRow(icon: ImageVector, text: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(Shapes.button).background(Cb.colors.surface1)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = Space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = Cb.colors.textSecondary)
        Spacer(Modifier.width(Space.m))
        Text(text, style = CbType.body, color = Cb.colors.textPrimary, modifier = Modifier.weight(1f))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Cb.colors.textSecondary)
    }
}

@Composable
fun CardDetailScreen(nav: NavHostController, id: Long, vm: AppViewModel = hiltViewModel()) {
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val c = snap?.cards?.firstOrNull { it.entity.id == id }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.screen)) {
        if (c == null) {
            Spacer(Modifier.height(Space.l)); repeat(3) { SkeletonRow() }
            return@Column
        }
        Spacer(Modifier.height(Space.l))
        CardChip(c.chip(), ChipSize.LARGE, Modifier.fillMaxWidth())
        Spacer(Modifier.height(Space.l))
        val cat = c.catalogCard
        val rule = cat?.ruleFor(LocalDate.now().toString())
        InactiveNote(c.entity)
        RuleBanner(cat, onConfirm = { cat?.let { nav.navigate(Routes.confirmRules(it.id)) } }, onLink = { nav.navigate(Routes.cardEdit(id)) })
        Spacer(Modifier.height(Space.m))
        CbCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.this_month), style = CbType.label, color = Cb.colors.textSecondary, modifier = Modifier.weight(1f))
                StatusPill(c.pill())
            }
            Spacer(Modifier.height(Space.s))
            CardMeter(c.tracker, c.usable, onConfirmRules = cat?.let { { nav.navigate(Routes.confirmRules(it.id)) } })
            KeyValue(stringResource(R.string.spent_this_period)) { MoneyText(c.spendThisPeriod, style = CbType.bodyStrong, mode = MoneyMode.WHOLE) }
            c.tracker?.availableLimitAed?.let { KeyValue(stringResource(R.string.available_limit)) { MoneyText(it, style = CbType.bodyStrong, mode = MoneyMode.WHOLE) } }
        }
        if (rule != null) {
            SectionHeader(stringResource(R.string.rates))
            CbCard {
                RatesTable(rule, c.tracker?.categoryCaps.orEmpty())
            }
        }
        SectionHeader(stringResource(R.string.details))
        CbCard {
            c.entity.creditLimitFils?.let { KeyValue(stringResource(R.string.credit_limit)) { MoneyText(Money.fromFils(it), style = CbType.bodyStrong, mode = MoneyMode.WHOLE) } }
            KeyValue(stringResource(R.string.statement_day), c.entity.statementDay?.toString() ?: "-")
            KeyValue(stringResource(R.string.due_day), c.entity.dueDay?.toString() ?: "-")
            c.entity.last4?.let { KeyValue(stringResource(R.string.last4), it) }
            ButtonRow { SecondaryButton(stringResource(R.string.edit_details), { nav.navigate(Routes.cardEdit(id)) }) }
        }
        if (cat != null && cat.gotchas.isNotEmpty()) {
            SectionHeader(stringResource(R.string.watch_out))
            CbCard { cat.gotchas.forEach { Text("• $it", style = CbType.body, color = Cb.colors.textPrimary, modifier = Modifier.padding(vertical = 2.dp)) } }
        }
        if (cat != null) {
            SectionHeader(stringResource(R.string.sources))
            Row {
                TextLink(stringResource(R.string.catalog_source), { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(cat.sourceUrl))) })
                cat.bankUrl?.let { url -> TextLink(stringResource(R.string.bank_page), { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }) }
                TextLink(stringResource(R.string.all_rules), { nav.navigate(Routes.catalogCard(cat.id)) })
            }
        }
        Spacer(Modifier.height(Space.xl))
    }
}

@Composable
private fun InactiveNote(card: UserCardEntity) {
    if (card.isActive) return
    val text = when (card.autoStatus) {
        "CLOSED" -> card.closedAt?.let { stringResource(R.string.card_closed_on, Periods.localDate(java.time.Instant.ofEpochMilli(it)).fmt()) }
            ?: stringResource(R.string.card_closed)
        "STALE" -> stringResource(R.string.card_stale)
        else -> stringResource(R.string.card_inactive_note)
    }
    Text(text, style = CbType.caption, color = Cb.colors.textSecondary, modifier = Modifier.padding(bottom = Space.s))
}

@Composable
private fun RuleBanner(cat: CatalogCard?, onConfirm: () -> Unit, onLink: () -> Unit) {
    when {
        cat == null -> CbCard(onClick = onLink) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Warning, contentDescription = null, tint = Cb.colors.unlock)
                Spacer(Modifier.width(Space.m))
                Text(stringResource(R.string.not_linked), style = CbType.body, color = Cb.colors.textPrimary, modifier = Modifier.weight(1f))
            }
        }
        cat.usableForAdvice -> Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Verified, contentDescription = null, tint = Cb.colors.earned, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(Space.s))
            Text(
                statusLabel(cat.status) + (cat.verifiedOn?.let { " " + runCatching { LocalDate.parse(it).fmt() }.getOrDefault(it) } ?: ""),
                style = CbType.label,
                color = Cb.colors.earned,
            )
        }
        else -> CbCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Warning, contentDescription = null, tint = Cb.colors.unlock)
                Spacer(Modifier.width(Space.m))
                Text(stringResource(R.string.rules_unverified_body), style = CbType.body, color = Cb.colors.textPrimary, modifier = Modifier.weight(1f))
            }
            ButtonRow {
                PrimaryButton(stringResource(R.string.confirm_rules), onConfirm)
            }
        }
    }
}

@Composable
private fun RatesTable(rule: RuleVersion, caps: List<com.nikhil914.cashback.engine.CategoryCapLeft>) {
    val unit = if (rule.rateUnit.name == "POINTS_PER_100_AED") " pts" else ""
    Row(Modifier.fillMaxWidth().padding(bottom = Space.xs)) {
        Text(stringResource(R.string.category), style = CbType.caption, color = Cb.colors.textSecondary, modifier = Modifier.weight(1f))
        Text(stringResource(R.string.rate), style = CbType.caption, color = Cb.colors.textSecondary, modifier = Modifier.width(64.dp))
        Text(stringResource(R.string.cap_left_col), style = CbType.caption, color = Cb.colors.textSecondary, modifier = Modifier.width(88.dp))
    }
    val rows = rule.rates.ifEmpty { rule.tiers.lastOrNull()?.rates.orEmpty() }
    rows.forEach { r ->
        val region = when (r.region.name) {
            "INTERNATIONAL" -> " (abroad)"
            "EU" -> " (EU)"
            else -> ""
        }
        val label = r.category.label() + region
        val left = caps.firstOrNull { it.label.equals(label, true) || it.label.startsWith(r.category.label(), true) }?.capLeft
        Row(Modifier.fillMaxWidth().heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = CbType.body, color = Cb.colors.textPrimary, modifier = Modifier.weight(1f))
            Text(Advisor.pct(r.ratePct) + unit, style = CbType.bodyStrong.copy(fontFeatureSettings = com.nikhil914.cashback.app.ui.design.TABULAR), color = Cb.colors.earned, modifier = Modifier.width(64.dp))
            Box(Modifier.width(88.dp)) {
                when {
                    left != null -> MoneyText(left, style = CbType.label, mode = MoneyMode.WHOLE, meaning = if (left.signum() == 0) Meaning.CAPPED else Meaning.SECONDARY)
                    r.capAed != null -> MoneyText(Money.of(r.capAed!!), style = CbType.label, mode = MoneyMode.WHOLE, meaning = Meaning.SECONDARY)
                    else -> Text("-", style = CbType.label, color = Cb.colors.textSecondary)
                }
            }
        }
    }
    describeRule(rule).filter { line -> rows.none { line.startsWith(it.category.label()) } }.forEach {
        Text("• $it", style = CbType.caption, color = Cb.colors.textSecondary, modifier = Modifier.padding(top = 2.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CatalogBrowserScreen(nav: NavHostController, vm: AppViewModel = hiltViewModel()) {
    val catalog by vm.catalog.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var bank by rememberSaveable { mutableStateOf<String?>(null) }
    var type by rememberSaveable { mutableStateOf<RewardType?>(null) }
    var islamicOnly by rememberSaveable { mutableStateOf(false) }
    var noFee by rememberSaveable { mutableStateOf(false) }
    var maxSalary by rememberSaveable { mutableStateOf("") }
    val banks = catalog.cards.map { it.bank }.distinct().sorted()
    val salaryCap = maxSalary.toDoubleOrNull()
    val shown = catalog.cards.filter { c ->
        (query.isBlank() || c.name.contains(query, true) || c.bank.contains(query, true)) &&
            (bank == null || c.bank == bank) && (type == null || c.rewardType == type) && (!islamicOnly || c.islamic) &&
            (salaryCap == null || (c.minSalaryAed ?: 0.0) <= salaryCap) && (!noFee || (c.annualFeeAed ?: 0.0) == 0.0)
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = Space.screen)) {
        item {
            ScreenTitle(stringResource(R.string.card_catalog))
            TextInput(stringResource(R.string.search), query, { query = it })
            LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.s), modifier = Modifier.padding(vertical = Space.s)) {
                item { CbFilterChip(type == RewardType.CASHBACK, stringResource(R.string.cashback_word), { type = if (type == RewardType.CASHBACK) null else RewardType.CASHBACK }) }
                item { CbFilterChip(type == RewardType.MILES, stringResource(R.string.miles_word), { type = if (type == RewardType.MILES) null else RewardType.MILES }) }
                item { CbFilterChip(type == RewardType.POINTS, stringResource(R.string.points_word), { type = if (type == RewardType.POINTS) null else RewardType.POINTS }) }
                item { CbFilterChip(noFee, stringResource(R.string.no_annual_fee), { noFee = !noFee }) }
                item { CbFilterChip(islamicOnly, stringResource(R.string.islamic), { islamicOnly = !islamicOnly }) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                SelectField(stringResource(R.string.bank), listOf<Pair<String?, String>>(null to stringResource(R.string.all)) + banks.map { it to it }, bank, { bank = it }, Modifier.weight(1f))
                NumberField(stringResource(R.string.max_salary), maxSalary, { maxSalary = it.take(6) }, Modifier.weight(1f))
            }
            if (catalog.cards.isEmpty()) {
                EmptyState(Icons.Filled.Search, stringResource(R.string.no_catalog_title), stringResource(R.string.no_catalog_body))
            } else {
                Text(stringResource(R.string.n_cards, shown.size), style = CbType.caption, color = Cb.colors.textSecondary, modifier = Modifier.padding(vertical = Space.s))
            }
        }
        items(shown, key = { it.id }) { c ->
            CbCard(Modifier.padding(bottom = Space.s), onClick = { nav.navigate(Routes.catalogCard(c.id)) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(c.name, style = CbType.bodyStrong, color = Cb.colors.textPrimary)
                        Text("${c.bank} · ${c.rewardType.name.lowercase()}", style = CbType.caption, color = Cb.colors.textSecondary)
                    }
                    if (c.usableForAdvice) Pill(statusLabel(c.status), Meaning.EARNED, icon = Icons.Filled.Verified)
                    else Pill(statusLabel(c.status), Meaning.SECONDARY, dashed = true)
                }
                c.annualFeeAed?.let {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                        Text(stringResource(R.string.annual_fee) + " ", style = CbType.caption, color = Cb.colors.textSecondary)
                        MoneyText(Money.of(it), style = CbType.caption, mode = MoneyMode.WHOLE, meaning = Meaning.SECONDARY)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(Space.xl)) }
    }
}

fun describeRule(rule: RuleVersion): List<String> {
    val lines = ArrayList<String>()
    rule.minSpend?.let {
        val where = if (it.measuredIn.name == "PREVIOUS_PERIOD") " in the previous month" else ""
        lines += "Minimum ${moneyString(Money.of(it.amountAed), MoneyMode.WHOLE)} ${it.basis.name.lowercase()} spend$where, else ${Advisor.pct(it.belowRatePct)}"
    }
    rule.overallCapAed?.let { lines += "Monthly cap ${moneyString(Money.of(it), MoneyMode.WHOLE)}" }
    rule.capPctOfCreditLimit?.let { lines += "Cap ${Advisor.pct(it)} of credit limit" }
    if (rule.onlyWithinCreditLimit) lines += "Only spend within the credit limit earns"
    rule.chosenCategories?.let { cr ->
        lines += "Choose ${cr.count}: ${cr.options.joinToString { it.label() }}" +
            (rule.chosenCategoryCapAed?.let { ", cap ${moneyString(Money.of(it), MoneyMode.WHOLE)} each" } ?: "")
    }
    rule.tiers.forEach { t ->
        val chosen = t.chosenRatePct?.let { " chosen ${Advisor.pct(it)}" } ?: ""
        lines += "From ${moneyString(Money.of(t.minTotalSpendAed), MoneyMode.WHOLE)}:$chosen " + t.rates.joinToString { "${it.category.label()} ${Advisor.pct(it.ratePct)}" }
    }
    val unit = if (rule.rateUnit.name == "POINTS_PER_100_AED") " pts/100" else ""
    rule.rates.forEach { r ->
        val region = if (r.region.name == "LOCAL") "" else " (${r.region.name.lowercase()})"
        val cap = r.capAed?.let { ", cap ${moneyString(Money.of(it), MoneyMode.WHOLE)}" } ?: ""
        val m = r.matchers.mapNotNull { it.merchantRegex }.joinToString().let { if (it.isBlank()) "" else " [$it]" }
        lines += "${r.category.label()}$region: ${Advisor.pct(r.ratePct)}$unit$cap$m"
    }
    if (rule.exclusions.isNotEmpty()) lines += "Excluded: " + rule.exclusions.mapNotNull { it.merchantRegex }.joinToString()
    return lines
}

data class Comparison(val months: Int, val total: BigDecimal, val yearly: BigDecimal, val net: BigDecimal, val fee: BigDecimal)

@Composable
fun CatalogCardScreen(nav: NavHostController, id: String, vm: AppViewModel = hiltViewModel()) {
    val catalog by vm.catalog.collectAsStateWithLifecycle()
    val card = catalog.cards.firstOrNull { it.id == id }
    val context = LocalContext.current
    var compare by remember { mutableStateOf<Comparison?>(null) }
    var noSpend by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.screen)) {
        if (card == null) { Spacer(Modifier.height(Space.l)); SkeletonRow(); return@Column }
        val rule = card.ruleFor(LocalDate.now().toString())
        ScreenTitle(card.name)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(card.bank + "  ", style = CbType.body, color = Cb.colors.textSecondary)
            if (card.usableForAdvice) Pill(statusLabel(card.status) + (card.verifiedOn?.let { " $it" } ?: ""), Meaning.EARNED, icon = Icons.Filled.Verified)
            else Pill(statusLabel(card.status), Meaning.SECONDARY, dashed = true)
        }
        SectionHeader(stringResource(R.string.rewards))
        CbCard { rule?.let { describeRule(it).forEach { line -> Text("• $line", style = CbType.body, color = Cb.colors.textPrimary, modifier = Modifier.padding(vertical = 2.dp)) } } }
        SectionHeader(stringResource(R.string.fees))
        CbCard {
            card.annualFeeAed?.let { KeyValue(stringResource(R.string.annual_fee)) { MoneyText(Money.of(it), style = CbType.bodyStrong) } }
            card.annualFeeWaiver?.let { KeyValue(stringResource(R.string.fee_waiver), it) }
            card.fxFeePct?.let { KeyValue(stringResource(R.string.fx_fee), Advisor.pct(it)) }
            card.monthlyInterestPct?.let { KeyValue(stringResource(R.string.interest_month), Advisor.pct(it)) }
            card.lateFeeAed?.let { KeyValue(stringResource(R.string.late_fee)) { MoneyText(Money.of(it), style = CbType.bodyStrong) } }
            card.minSalaryAed?.let { KeyValue(stringResource(R.string.min_salary)) { MoneyText(Money.of(it), style = CbType.bodyStrong, mode = MoneyMode.WHOLE) } }
        }
        if (card.gotchas.isNotEmpty()) {
            SectionHeader(stringResource(R.string.watch_out))
            CbCard { card.gotchas.forEach { Text("• $it", style = CbType.body, color = Cb.colors.textPrimary) } }
        }
        SectionHeader(stringResource(R.string.compare_with_spend))
        val cmp = compare
        CbCard {
            when {
                cmp != null -> {
                    Text(stringResource(R.string.yearly_gain_after_fee), style = CbType.label, color = Cb.colors.textSecondary)
                    MoneyText(cmp.net, style = CbType.headline, mode = MoneyMode.WHOLE, meaning = if (cmp.net.signum() > 0) Meaning.EARNED else Meaning.RISK)
                    Text(
                        stringResource(R.string.compare_detail, cmp.months, moneyString(cmp.total, MoneyMode.WHOLE), moneyString(cmp.yearly, MoneyMode.WHOLE), moneyString(cmp.fee, MoneyMode.WHOLE)),
                        style = CbType.caption,
                        color = Cb.colors.textSecondary,
                    )
                }
                noSpend -> Text(stringResource(R.string.no_recent_spend), style = CbType.body, color = Cb.colors.textSecondary)
                else -> Text(stringResource(R.string.compare_hint), style = CbType.body, color = Cb.colors.textSecondary)
            }
            ButtonRow {
                SecondaryButton(stringResource(R.string.compare_with_spend), {
                    vm.launch {
                        val spends = vm.recentSpends()
                        val r = compareWithSpend(card, spends)
                        compare = r
                        noSpend = r == null
                    }
                })
            }
        }
        SectionHeader(stringResource(R.string.sources))
        Row {
            TextLink(stringResource(R.string.catalog_source), { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(card.sourceUrl))) })
            card.bankUrl?.let { url -> TextLink(stringResource(R.string.bank_page), { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }) }
        }
        ButtonRow(Modifier.padding(bottom = Space.xl)) {
            SecondaryButton(stringResource(if (card.usableForAdvice) R.string.edit_rules else R.string.confirm_rules), { nav.navigate(Routes.confirmRules(card.id)) })
            if (card.status == CardStatus.USER_VERIFIED) SecondaryButton(stringResource(R.string.reset), { vm.resetRules(card.id) })
        }
    }
}

/** Runs the last 3 months of real spend through a catalog card; yearly value net of the annual fee. */
fun compareWithSpend(card: CatalogCard, spends: List<Spend>): Comparison? {
    if (spends.isEmpty()) return null
    val byMonth = spends.groupBy { Periods.calendarMonth(Periods.localDate(it.timestamp)).start }
    var total = Money.ZERO
    for ((start, list) in byMonth) {
        val rule = card.ruleFor(start.toString()) ?: continue
        val chosen = rule.chosenCategories?.let { cr -> cr.options.take(cr.count).toSet() } ?: emptySet()
        val r = CashbackEngine.earn(CardContext(card, rule, null, chosen), list)
        total += CashbackEngine.toAed(CardContext(card, rule), r.earnedUnits)
    }
    val months = byMonth.size.coerceAtLeast(1)
    val yearly = total.multiply(BigDecimal(12)).divide(BigDecimal(months), 2, java.math.RoundingMode.HALF_UP)
    val fee = card.annualFeeAed?.let { Money.of(it) } ?: Money.ZERO
    return Comparison(months, total, yearly, yearly - fee, fee)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CardEditScreen(nav: NavHostController, id: Long, vm: AppViewModel = hiltViewModel()) {
    val catalog by vm.catalog.collectAsStateWithLifecycle()
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    var loaded by remember { mutableStateOf(id == 0L) }
    var entity by remember { mutableStateOf(UserCardEntity(bank = "", nickname = "")) }
    var nickname by remember { mutableStateOf("") }
    var bank by remember { mutableStateOf("") }
    var last4 by remember { mutableStateOf("") }
    var catalogId by remember { mutableStateOf<String?>(null) }
    var limit by remember { mutableStateOf("") }
    var statementDay by remember { mutableStateOf("") }
    var dueDay by remember { mutableStateOf("") }
    var active by remember { mutableStateOf(true) }
    var colour by remember { mutableStateOf(0) }
    val chosen = remember { mutableStateListOf<Category>() }
    var balance by remember { mutableStateOf("") }
    var toPay by remember { mutableStateOf("") }
    var minDue by remember { mutableStateOf("") }
    var posted by remember { mutableStateOf("") }
    var scanPhoto by remember { mutableStateOf<Bitmap?>(null) }

    fun fill(c: UserCardEntity) {
        entity = c
        nickname = c.nickname; bank = c.bank; last4 = c.last4.orEmpty(); catalogId = c.catalogCardId
        limit = c.creditLimitFils?.let { Money.fromFils(it).toPlainString() }.orEmpty()
        statementDay = c.statementDay?.toString().orEmpty(); dueDay = c.dueDay?.toString().orEmpty()
        active = c.isActive
        colour = c.colour
        chosen.clear(); chosen.addAll(c.chosenCategories.split(',').mapNotNull { s -> runCatching { Category.valueOf(s.trim()) }.getOrNull() })
        balance = c.manualBalanceFils?.let { Money.fromFils(it).toPlainString() }.orEmpty()
        toPay = c.manualAmountToPayFils?.let { Money.fromFils(it).toPlainString() }.orEmpty()
        minDue = c.manualMinDueFils?.let { Money.fromFils(it).toPlainString() }.orEmpty()
    }

    LaunchedEffect(id) {
        if (id != 0L) {
            vm.card(id)?.let(::fill)
            loaded = true
        }
    }
    if (!loaded) { Column(Modifier.padding(Space.screen)) { repeat(4) { SkeletonRow() } }; return }
    val view = snap?.cards?.firstOrNull { it.entity.id == id }
    val selectedCatalog = catalog.cards.firstOrNull { it.id == catalogId }
    val rule = selectedCatalog?.ruleFor(LocalDate.now().toString())
    val shownColour = if (colour != 0) colour else presetColour(catalogId, id)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.screen)) {
        ScreenTitle(stringResource(if (id == 0L) R.string.add_card else R.string.edit_card))
        CardChip(entity.copy(nickname = nickname.ifBlank { bank }, last4 = last4.ifBlank { null }, catalogCardId = catalogId, colour = shownColour).chip(), ChipSize.LARGE, Modifier.fillMaxWidth())
        CardScanSection(
            catalog = catalog.cards,
            onScanned = { out ->
                val r = out.result
                // A scan of a card already in the list (found from messages, say) updates that card.
                val existing = if (entity.id == 0L && r.last4 != null) {
                    snap?.cards?.map { it.entity }?.firstOrNull { e ->
                        e.last4 == r.last4 && (r.bank == null || e.bank.equals(r.bank, ignoreCase = true))
                    }
                } else null
                existing?.let(::fill)
                val card = r.best
                if (card != null) {
                    catalogId = card.id
                    bank = card.bank
                    if (nickname.isBlank() || existing?.detectedFromSms == true) nickname = card.name.removeSuffix(" Credit Card")
                } else if (r.bank != null && bank.isBlank()) {
                    bank = r.bank!!
                }
                r.last4?.let { last4 = it }
                if (entity.id != 0L) scope.launch { CardPhotos.saveBitmap(context, entity.id, out.photo) } else scanPhoto = out.photo
                existing
            },
            onPick = { picked ->
                catalogId = picked.id
                bank = picked.bank
                nickname = picked.name.removeSuffix(" Credit Card")
            },
            selectedId = catalogId,
        )
        CardPhotoSection(entity.id, hasPending = scanPhoto != null)
        SectionHeader(stringResource(R.string.colour))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
            CARD_COLOURS.forEach { argb ->
                val v = argb.toInt()
                val selected = v == shownColour
                Box(
                    Modifier.size(48.dp).clip(CircleShape).background(Color(v))
                        .then(if (selected) Modifier.border(3.dp, Cb.colors.textPrimary, CircleShape) else Modifier)
                        .clickable(role = Role.RadioButton) { colour = v }
                        .semantics { this.selected = selected; contentDescription = "Colour ${String.format("#%06X", v and 0xFFFFFF)}" },
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = com.nikhil914.cashback.app.ui.design.contentOn(Color(v)))
                }
            }
        }
        SectionHeader(stringResource(R.string.card_section))
        val options = catalog.cards.filter { bank.isBlank() || it.bank.equals(bank, true) || id == 0L }
            .map { it.id to "${it.name} (${statusLabel(it.status)})" }
        SelectField(stringResource(R.string.catalog_card), listOf<Pair<String?, String>>(null to stringResource(R.string.none)) + options, catalogId, { v ->
            catalogId = v
            catalog.cards.firstOrNull { it.id == v }?.let { c ->
                if (bank.isBlank()) bank = c.bank
                if (nickname.isBlank()) nickname = c.name.removeSuffix(" Credit Card")
            }
        })
        TextInput(stringResource(R.string.nickname), nickname, { nickname = it })
        TextInput(stringResource(R.string.bank), bank, { bank = it })
        NumberField(stringResource(R.string.last4), last4, { last4 = it })
        AmountField(stringResource(R.string.credit_limit), limit, { limit = it })
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            NumberField(stringResource(R.string.statement_day), statementDay, { statementDay = it.take(2) }, Modifier.weight(1f))
            NumberField(stringResource(R.string.due_day), dueDay, { dueDay = it.take(2) }, Modifier.weight(1f))
        }
        SwitchRow(stringResource(R.string.active), active, { active = it })
        rule?.chosenCategories?.let { cr ->
            SectionHeader(stringResource(R.string.chosen_categories, cr.count))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                cr.options.forEach { c ->
                    CbFilterChip(c in chosen, c.label(), {
                        if (c in chosen) chosen.remove(c) else if (chosen.size < cr.count) chosen.add(c)
                    })
                }
            }
        }
        if (selectedCatalog != null && !selectedCatalog.usableForAdvice) {
            Text(stringResource(R.string.rules_unverified_body), style = CbType.caption, color = Cb.colors.unlock, modifier = Modifier.padding(top = Space.s))
            TextLink(stringResource(R.string.confirm_rules), { nav.navigate(Routes.confirmRules(selectedCatalog.id)) }, color = Cb.colors.unlock)
        }
        SectionHeader(stringResource(R.string.manual_values))
        Text(stringResource(R.string.manual_values_hint), style = CbType.caption, color = Cb.colors.textSecondary)
        AmountField(stringResource(R.string.current_balance), balance, { balance = it })
        AmountField(stringResource(R.string.amount_to_pay), toPay, { toPay = it })
        AmountField(stringResource(R.string.minimum_due), minDue, { minDue = it })
        if (view?.tracker != null) {
            AmountField(stringResource(R.string.cashback_posted, view.period.start.fmt()), posted, { posted = it })
        }
        ButtonRow(Modifier.padding(bottom = Space.xl)) {
            PrimaryButton(stringResource(R.string.save), {
                val manualChanged = balance.isNotBlank() || toPay.isNotBlank() || minDue.isNotBlank()
                val updated = entity.copy(
                    catalogCardId = catalogId,
                    bank = bank.trim(),
                    nickname = nickname.trim().ifBlank { bank.trim() },
                    last4 = last4.takeIf { it.length == 4 },
                    creditLimitFils = Amounts.parse(limit)?.let(Money::toFils),
                    statementDay = statementDay.toIntOrNull()?.coerceIn(1, 31),
                    dueDay = dueDay.toIntOrNull()?.coerceIn(1, 31),
                    isActive = active,
                    autoStatus = if (active != entity.isActive) "MANUAL" else entity.autoStatus,
                    colour = shownColour,
                    chosenCategories = chosen.joinToString(",") { it.name },
                    manualBalanceFils = Amounts.parse(balance)?.let(Money::toFils),
                    manualAmountToPayFils = Amounts.parse(toPay)?.let(Money::toFils),
                    manualMinDueFils = Amounts.parse(minDue)?.let(Money::toFils),
                    manualSetAt = if (manualChanged) System.currentTimeMillis() else entity.manualSetAt,
                )
                if (posted.isNotBlank() && view != null) vm.setPosted(id, view.period.start, Amounts.parse(posted))
                val photo = scanPhoto
                vm.saveCard(updated) { newId ->
                    if (photo != null) scope.launch { CardPhotos.saveBitmap(context, newId, photo); nav.popBackStack() } else nav.popBackStack()
                }
            })
            if (entity.id != 0L) SecondaryButton(stringResource(R.string.delete), {
                vm.deleteCard(entity)
                CardPhotos.delete(context, entity.id)
                nav.popBackStack(Routes.CARDS, inclusive = false)
            })
        }
    }
}

@Composable
fun ConfirmRulesScreen(nav: NavHostController, id: String, vm: AppViewModel = hiltViewModel()) {
    val catalog by vm.catalog.collectAsStateWithLifecycle()
    val card = catalog.cards.firstOrNull { it.id == id } ?: return
    val rule = card.ruleFor(LocalDate.now().toString()) ?: return
    var minSpend by remember { mutableStateOf(rule.minSpend?.amountAed?.toString().orEmpty()) }
    var cap by remember { mutableStateOf(rule.overallCapAed?.toString().orEmpty()) }
    var chosenCap by remember { mutableStateOf(rule.chosenCategoryCapAed?.toString().orEmpty()) }
    val rates = remember { mutableStateListOf(*rule.rates.map { it.ratePct.toString() to (it.capAed?.toString() ?: "") }.toTypedArray()) }
    val tierRates = remember {
        mutableStateListOf(*rule.tiers.flatMapIndexed { ti, t -> t.rates.mapIndexed { ri, r -> Triple(ti, ri, r.ratePct.toString()) } }.toTypedArray())
    }
    val tierChosen = remember { mutableStateListOf(*rule.tiers.map { it.chosenRatePct?.toString().orEmpty() }.toTypedArray()) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val confirm = com.nikhil914.cashback.app.ui.design.LocalConfirm.current
    val doneText = stringResource(R.string.rules_confirmed)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.screen)) {
        ScreenTitle(stringResource(R.string.confirm_rules))
        Text(card.name, style = CbType.bodyStrong, color = Cb.colors.textPrimary)
        Text(stringResource(R.string.confirm_rules_hint), style = CbType.caption, color = Cb.colors.textSecondary, modifier = Modifier.padding(vertical = Space.s))
        AmountField(stringResource(R.string.min_monthly_spend), minSpend, { minSpend = it })
        AmountField(stringResource(R.string.monthly_cap), cap, { cap = it })
        if (rule.chosenCategories != null) AmountField(stringResource(R.string.cap_per_chosen), chosenCap, { chosenCap = it })
        if (rule.rates.isNotEmpty()) SectionHeader(stringResource(R.string.rates_hint))
        rule.rates.forEachIndexed { i, r ->
            val region = if (r.region.name == "LOCAL") "" else " ${r.region.name.lowercase()}"
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                TextInput("${r.category.label()}$region %", rates[i].first, { v -> rates[i] = v to rates[i].second }, Modifier.weight(1f))
                AmountField(stringResource(R.string.cap_word), rates[i].second, { v -> rates[i] = rates[i].first to v }, Modifier.weight(1f))
            }
        }
        rule.tiers.forEachIndexed { ti, t ->
            SectionHeader(stringResource(R.string.tier_from, moneyString(Money.of(t.minTotalSpendAed), MoneyMode.WHOLE)))
            if (t.chosenRatePct != null) TextInput(stringResource(R.string.chosen_rate), tierChosen[ti], { tierChosen[ti] = it })
            t.rates.forEachIndexed { ri, r ->
                val idx = tierRates.indexOfFirst { it.first == ti && it.second == ri }
                TextInput("${r.category.label()} %", tierRates[idx].third, { v -> tierRates[idx] = Triple(ti, ri, v) })
            }
        }
        ButtonRow(Modifier.padding(bottom = Space.xl)) {
            PrimaryButton(stringResource(R.string.confirm), {
                val newRule = rule.copy(
                    minSpend = minSpend.toDoubleOrNull()?.let { amt -> (rule.minSpend ?: com.nikhil914.cashback.engine.model.MinSpend(amt)).copy(amountAed = amt) },
                    overallCapAed = cap.toDoubleOrNull(),
                    chosenCategoryCapAed = chosenCap.toDoubleOrNull() ?: rule.chosenCategoryCapAed,
                    rates = rule.rates.mapIndexed { i, r ->
                        r.copy(ratePct = rates[i].first.toDoubleOrNull() ?: r.ratePct, capAed = rates[i].second.toDoubleOrNull())
                    },
                    tiers = rule.tiers.mapIndexed { ti, t ->
                        t.copy(
                            chosenRatePct = tierChosen[ti].toDoubleOrNull() ?: t.chosenRatePct,
                            rates = t.rates.mapIndexed { ri, r ->
                                val v = tierRates.firstOrNull { it.first == ti && it.second == ri }?.third?.toDoubleOrNull()
                                r.copy(ratePct = v ?: r.ratePct)
                            },
                        )
                    },
                )
                vm.confirmRules(card.id, newRule) {
                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.Confirm)
                    confirm.show(doneText)
                    nav.popBackStack()
                }
            })
        }
    }
}

/** Take or choose a photo of the card; the app reads which card it is and its last four digits. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CardScanSection(
    catalog: List<CatalogCard>,
    onScanned: (CardScanner.Outcome) -> UserCardEntity?,
    onPick: (ScanCandidate) -> Unit,
    selectedId: String?,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    var others by remember { mutableStateOf<List<ScanCandidate>>(emptyList()) }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    val foundText = stringResource(R.string.scan_found)
    val notSureText = stringResource(R.string.scan_not_sure)
    val failedText = stringResource(R.string.scan_failed)
    val existingText = stringResource(R.string.scan_existing)

    fun run(uri: Uri) {
        busy = true
        note = null
        scope.launch {
            val out = CardScanner.scan(context, uri, catalog)
            busy = false
            if (out == null) { note = failedText; return@launch }
            val existing = onScanned(out)
            val r = out.result
            val parts = listOfNotNull(r.best?.name ?: r.bank, r.last4?.let { "••$it" })
            note = buildString {
                append(if (r.best != null) foundText.format(parts.joinToString(" ")) else notSureText)
                existing?.let { append(" ").append(existingText.format(it.nickname)) }
            }
            others = r.matches.map { it.card }.filter { it.id != r.best?.id }.take(3)
        }
    }

    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = cameraUri
        if (ok && uri != null) run(uri) else CardScanner.clearCameraFile(context)
    }
    val choose = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) run(uri) }

    SectionHeader(stringResource(R.string.scan_card))
    Text(stringResource(R.string.scan_card_hint), style = CbType.caption, color = Cb.colors.textSecondary)
    ButtonRow {
        PrimaryButton(stringResource(R.string.scan_take_photo), {
            val uri = CardScanner.cameraUri(context)
            cameraUri = uri
            runCatching { takePicture.launch(uri) }.onFailure { note = failedText }
        }, Modifier.weight(1f), enabled = !busy)
        SecondaryButton(stringResource(R.string.card_photo_choose), {
            choose.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }, Modifier.weight(1f), enabled = !busy)
    }
    if (busy) Text(stringResource(R.string.scan_reading), style = CbType.caption, color = Cb.colors.textSecondary, modifier = Modifier.padding(top = Space.s))
    note?.let { Text(it, style = CbType.body, color = Cb.colors.textPrimary, modifier = Modifier.padding(top = Space.s)) }
    if (others.isNotEmpty()) {
        Text(stringResource(R.string.scan_or_maybe), style = CbType.caption, color = Cb.colors.textSecondary, modifier = Modifier.padding(top = Space.s))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            others.forEach { c -> CbFilterChip(c.id == selectedId, c.name.removeSuffix(" Credit Card"), { onPick(c) }) }
        }
    }
}

@Composable
private fun CardPhotoSection(id: Long, hasPending: Boolean = false) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val version by CardPhotos.version.collectAsStateWithLifecycle()
    val hasPhoto = remember(id, version) { CardPhotos.has(context, id) }
    var failed by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { failed = !CardPhotos.save(context, id, uri) }
    }
    SectionHeader(stringResource(R.string.card_photo))
    if (id == 0L) {
        Text(stringResource(if (hasPending) R.string.card_photo_from_scan else R.string.card_photo_save_first), style = CbType.caption, color = Cb.colors.textSecondary)
        return
    }
    Text(stringResource(R.string.card_photo_hint), style = CbType.caption, color = Cb.colors.textSecondary)
    if (failed) Text(stringResource(R.string.card_photo_failed), style = CbType.caption, color = Cb.colors.risk)
    ButtonRow {
        SecondaryButton(
            stringResource(if (hasPhoto) R.string.card_photo_change else R.string.card_photo_choose),
            { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            Modifier.weight(1f),
        )
        if (hasPhoto) SecondaryButton(stringResource(R.string.card_photo_remove), { CardPhotos.delete(context, id) }, Modifier.weight(1f))
    }
}
