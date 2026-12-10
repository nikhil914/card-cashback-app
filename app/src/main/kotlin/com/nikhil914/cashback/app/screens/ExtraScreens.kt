package com.nikhil914.cashback.app.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.nikhil914.cashback.app.R
import com.nikhil914.cashback.app.ui.AmountField
import com.nikhil914.cashback.app.ui.DATE_FMT
import com.nikhil914.cashback.app.ui.SwitchRow
import com.nikhil914.cashback.app.ui.TextInput
import com.nikhil914.cashback.app.ui.label
import com.nikhil914.cashback.app.ui.design.ButtonRow
import com.nikhil914.cashback.app.ui.design.Cb
import com.nikhil914.cashback.app.ui.design.CbCard
import com.nikhil914.cashback.app.ui.design.CbType
import com.nikhil914.cashback.app.ui.design.CardChip
import com.nikhil914.cashback.app.ui.design.ChipSize
import com.nikhil914.cashback.app.ui.design.EmptyState
import com.nikhil914.cashback.app.ui.design.Meaning
import com.nikhil914.cashback.app.ui.design.MoneyMode
import com.nikhil914.cashback.app.ui.design.MoneyText
import com.nikhil914.cashback.app.ui.design.PrimaryButton
import com.nikhil914.cashback.app.ui.design.ScreenTitle
import com.nikhil914.cashback.app.ui.design.SecondaryButton
import com.nikhil914.cashback.app.ui.design.SectionHeader
import com.nikhil914.cashback.app.ui.design.SelectField
import com.nikhil914.cashback.app.ui.design.Space
import com.nikhil914.cashback.app.ui.design.StackedBar
import com.nikhil914.cashback.app.ui.design.moneyString
import com.nikhil914.cashback.engine.DUBAI
import com.nikhil914.cashback.engine.Money
import com.nikhil914.cashback.engine.MonthlyPlan
import com.nikhil914.cashback.engine.MonthForecast
import com.nikhil914.cashback.engine.CategoryRoute
import com.nikhil914.cashback.engine.Optimizer
import com.nikhil914.cashback.engine.model.Category
import com.nikhil914.cashback.parser.Amounts
import com.nikhil914.cashback.parser.GenericExtractor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.time.Instant
import java.time.format.DateTimeFormatter

@Composable
fun OffersScreen(nav: NavHostController, vm: AppViewModel = hiltViewModel()) {
    val offers by vm.offers.collectAsStateWithLifecycle(null)
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    var mineOnly by rememberSaveable { mutableStateOf(true) }
    val banks = snap?.cards.orEmpty().map { it.entity.bank.lowercase() }.toSet()
    val shown = offers.orEmpty()
        .filter { o -> !mineOnly || o.linkedUserCardId != null || o.cardOrBank == null || o.cardOrBank?.lowercase() in banks }
        .sortedBy { it.endDate ?: Long.MAX_VALUE }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = Space.screen)) {
        item {
            ScreenTitle(stringResource(R.string.offers))
            SwitchRow(stringResource(R.string.only_my_cards), mineOnly, { mineOnly = it })
            if (offers != null && shown.isEmpty()) {
                EmptyState(Icons.Filled.LocalOffer, stringResource(R.string.empty_offers_title), stringResource(R.string.empty_offers_body))
            }
        }
        items(shown, key = { it.id }) { o ->
            Column(Modifier.padding(bottom = Space.s)) {
                OfferRow(o, snap)
                Row {
                    SecondaryButton(stringResource(R.string.dismiss), { vm.dismissOffer(o) })
                }
            }
        }
        item { Spacer(Modifier.height(Space.xl)) }
    }
}

private val PLAN_DEFAULT_CATS = listOf(Category.DINING, Category.GROCERY, Category.FUEL, Category.ONLINE, Category.OTHER)

@Composable
fun PlanScreen(nav: NavHostController, vm: AppViewModel = hiltViewModel()) {
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    val expected = remember { mutableStateMapOf<Category, String>() }
    var plan by remember { mutableStateOf<MonthlyPlan?>(null) }
    var single by remember { mutableStateOf<Pair<String, BigDecimal>?>(null) }
    var running by remember { mutableStateOf(false) }
    var addCat by remember { mutableStateOf<Category?>(null) }
    val scope = rememberCoroutineScope()
    var forecast by remember { mutableStateOf<MonthForecast?>(null) }
    var routes by remember { mutableStateOf<List<CategoryRoute>>(emptyList()) }
    LaunchedEffect(Unit) {
        if (expected.isEmpty()) {
            val f = runCatching { vm.forecast() }.getOrNull()
            forecast = f
            val left = f?.remaining.orEmpty()
            left.ifEmpty { DEFAULT_EXPECTED }.forEach { (k, v) -> expected[k] = v.setScale(0, java.math.RoundingMode.HALF_UP).toPlainString() }
        }
    }
    val run: () -> Unit = run@{
        val s = snap ?: return@run
        running = true
        scope.launch {
            val input = expected.mapNotNull { (k, v) -> Amounts.parse(v)?.let { k to it } }.toMap()
            val (p, best) = withContext(Dispatchers.Default) {
                val p = Optimizer.plan(input, s.usableHeld)
                val best = s.usableHeld.map { it.name to Optimizer.plan(input, listOf(it)).totalAed }.maxByOrNull { it.second }
                p to best
            }
            plan = p
            routes = vm.routes(p, s.usableHeld)
            single = best
            running = false
        }
        Unit
    }
    LaunchedEffect(snap != null, expected.size) { if (snap != null && expected.isNotEmpty() && plan == null) run() }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.screen)) {
        ScreenTitle(stringResource(R.string.monthly_plan))
        val p = plan
        if (p != null) {
            CbCard {
                Text(stringResource(R.string.plan_this_month), style = CbType.label, color = Cb.colors.textSecondary)
                MoneyText(p.totalAed, style = CbType.display, mode = MoneyMode.WHOLE, meaning = Meaning.EARNED, animate = true)
                single?.let { (name, v) ->
                    Text(stringResource(R.string.vs_single_card, moneyString(v, MoneyMode.WHOLE), name), style = CbType.caption, color = Cb.colors.textSecondary)
                }
                Spacer(Modifier.height(Space.s))
                if (p.sentences.isEmpty()) Text(stringResource(R.string.plan_empty), style = CbType.body, color = Cb.colors.textSecondary)
                p.sentences.forEach { Text("• $it", style = CbType.body, color = Cb.colors.textPrimary, modifier = Modifier.padding(vertical = 2.dp)) }
            }
            if (routes.isNotEmpty()) {
                SectionHeader(stringResource(R.string.plan_routes))
                CbCard {
                    routes.forEach { r -> Text("• ${r.sentence()}", style = CbType.body, color = Cb.colors.textPrimary, modifier = Modifier.padding(vertical = 2.dp)) }
                }
            }
            val chips = snap?.cards.orEmpty().associate { it.entity.id to it.chip() }
            p.cards.filter { it.allocation.isNotEmpty() }.forEach { cp ->
                Spacer(Modifier.height(Space.betweenCards))
                CbCard {
                    val chip = chips[cp.userCardId]
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        chip?.let { CardChip(it, ChipSize.SMALL); Spacer(Modifier.width(Space.s)) }
                        Text(cp.cardName, style = CbType.bodyStrong, color = Cb.colors.textPrimary, modifier = Modifier.weight(1f))
                        MoneyText(cp.earnedAed, style = CbType.bodyStrong, mode = MoneyMode.WHOLE, meaning = if (cp.capReached) Meaning.CAPPED else Meaning.EARNED)
                    }
                    Spacer(Modifier.height(Space.s))
                    val entries = cp.allocation.entries.sortedByDescending { it.value }
                    val base = chip?.colour ?: Cb.colors.action
                    StackedBar(entries.mapIndexed { i, e -> base.copy(alpha = (1f - i * 0.18f).coerceAtLeast(0.3f)) to e.value }, height = 10.dp)
                    Text(
                        entries.joinToString(" · ") { "${it.key.label()} ${moneyString(it.value, MoneyMode.WHOLE)}" },
                        style = CbType.caption,
                        color = Cb.colors.textSecondary,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
        forecast?.let { f -> ForecastCard(f) }
        SectionHeader(stringResource(R.string.expected_rest_of_month))
        Text(stringResource(R.string.expected_spend_hint), style = CbType.caption, color = Cb.colors.textSecondary)
        val cats = (expected.keys + PLAN_DEFAULT_CATS).distinct()
        cats.forEach { c -> AmountField(c.label(), expected[c].orEmpty(), { expected[c] = it }) }
        SelectField(stringResource(R.string.add_category), Category.entries.filter { it !in cats }.map { it to it.label() }, addCat, { expected[it] = ""; addCat = null })
        ButtonRow(Modifier.padding(bottom = Space.xl)) {
            PrimaryButton(stringResource(if (running) R.string.working else R.string.make_plan), { run() }, enabled = !running && snap != null)
        }
    }
}

@Composable
private fun ForecastCard(f: MonthForecast) {
    SectionHeader(stringResource(R.string.forecast_title))
    CbCard {
        Text(
            stringResource(R.string.forecast_line, moneyString(f.expectedTotal, MoneyMode.WHOLE), moneyString(f.spentSoFar, MoneyMode.WHOLE)),
            style = CbType.bodyStrong, color = Cb.colors.textPrimary,
        )
        Text(
            if (f.historyMonths == 0) stringResource(R.string.forecast_basis_none) else stringResource(R.string.forecast_basis, f.historyMonths),
            style = CbType.caption, color = Cb.colors.textSecondary,
        )
        f.categories.take(6).forEach { c ->
            Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                Text(c.category.label(), style = CbType.body, color = Cb.colors.textPrimary, modifier = Modifier.weight(1f))
                Text("${moneyString(c.spentSoFar, MoneyMode.WHOLE)} / ${moneyString(c.expectedTotal, MoneyMode.WHOLE)}", style = CbType.body, color = Cb.colors.textSecondary)
            }
        }
        val due = f.dueBills
        if (due.isNotEmpty()) {
            Spacer(Modifier.height(Space.s))
            Text(stringResource(R.string.forecast_bills_due), style = CbType.label, color = Cb.colors.textSecondary)
            due.forEach { b ->
                Text(stringResource(R.string.forecast_bill, b.merchant, moneyString(b.typicalAed, MoneyMode.WHOLE), ordinal(b.dayOfMonth)), style = CbType.caption, color = Cb.colors.textSecondary)
            }
        }
    }
}

private fun ordinal(d: Int): String = d.toString() + when {
    d in 11..13 -> "th"
    d % 10 == 1 -> "st"
    d % 10 == 2 -> "nd"
    d % 10 == 3 -> "rd"
    else -> "th"
}

@Composable
fun WakeLogScreen(nav: NavHostController, vm: AppViewModel = hiltViewModel()) {
    val wakes by vm.wakes.collectAsStateWithLifecycle(emptyList())
    val fmt = DateTimeFormatter.ofPattern("dd MMM HH:mm:ss")
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = Space.screen)) {
        item {
            ScreenTitle(stringResource(R.string.wake_log))
            Text(stringResource(R.string.wake_log_hint), style = CbType.caption, color = Cb.colors.textSecondary)
        }
        items(wakes, key = { it.id }) { w ->
            Row(Modifier.fillMaxWidth().padding(top = Space.s), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(Instant.ofEpochMilli(w.at).atZone(DUBAI).format(fmt), style = CbType.caption, color = Cb.colors.textSecondary)
                Text(w.kind, style = CbType.label, color = Cb.colors.textPrimary)
                Text("${w.durationMs} ms", style = CbType.caption.copy(fontFeatureSettings = com.nikhil914.cashback.app.ui.design.TABULAR), color = Cb.colors.textSecondary)
            }
            Text(w.detail, style = CbType.caption, color = Cb.colors.textSecondary, modifier = Modifier.padding(bottom = Space.s))
            HorizontalDivider(color = Cb.colors.surface3)
        }
    }
}

private val FIELDS = listOf("amount", "currency", "last4", "merchant", "available")

/** Messages that looked like transactions but matched no template; the user can build a template from one. */
@Composable
fun ReviewScreen(nav: NavHostController, vm: AppViewModel = hiltViewModel()) {
    val messages by vm.reviewMessages.collectAsStateWithLifecycle(emptyList())
    var selected by remember { mutableStateOf<Long?>(null) }
    val marks = remember { mutableStateMapOf<String, String>() }
    var bank by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("purchase") }
    var result by remember { mutableStateOf<String?>(null) }
    val notFound = stringResource(R.string.template_values_not_found)
    val saved = stringResource(R.string.template_saved)
    val failed = stringResource(R.string.template_failed)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = Space.screen)) {
        item {
            ScreenTitle(stringResource(R.string.unread_title))
            Text(stringResource(R.string.unread_hint), style = CbType.caption, color = Cb.colors.textSecondary)
            if (messages.isEmpty()) EmptyState(Icons.Filled.MarkEmailRead, stringResource(R.string.nothing_to_review), stringResource(R.string.nothing_to_review_body))
        }
        items(messages, key = { it.id }) { m ->
            CbCard(Modifier.padding(top = Space.s), onClick = { selected = m.id; marks.clear(); bank = m.sender; result = null }) {
                Text(m.sender, style = CbType.bodyStrong, color = Cb.colors.textPrimary)
                Text(Instant.ofEpochMilli(m.receivedAt).atZone(DUBAI).toLocalDate().format(DATE_FMT), style = CbType.caption, color = Cb.colors.textSecondary)
                Text(m.body.orEmpty(), style = CbType.caption, color = Cb.colors.textPrimary, modifier = Modifier.padding(top = 4.dp))
                if (selected == m.id) {
                    SectionHeader(stringResource(R.string.save_template))
                    Text(stringResource(R.string.template_hint), style = CbType.caption, color = Cb.colors.textSecondary)
                    TextInput(stringResource(R.string.bank), bank, { bank = it })
                    SelectField(stringResource(R.string.type), listOf("purchase", "payment", "statement").map { it to it.replaceFirstChar { c -> c.uppercase() } }, type, { type = it })
                    FIELDS.forEach { f -> TextInput(f.replaceFirstChar { it.uppercase() }, marks[f].orEmpty(), { marks[f] = it }) }
                    ButtonRow {
                        PrimaryButton(stringResource(R.string.save_template), {
                            val pattern = GenericExtractor.buildPattern(m.body.orEmpty(), marks.filterValues { it.isNotBlank() })
                            if (pattern == null) {
                                result = notFound
                            } else {
                                vm.saveTemplate(m.sender, bank.ifBlank { m.sender }, type, pattern) { ok -> result = if (ok) saved.format(m.sender) else failed }
                            }
                        })
                    }
                    result?.let { Text(it, style = CbType.body, color = Cb.colors.textPrimary, modifier = Modifier.padding(top = Space.s)) }
                }
            }
        }
        item { Spacer(Modifier.height(Space.xl)) }
    }
}
