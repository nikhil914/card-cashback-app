package com.nikhil914.cashback.app.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.nikhil914.cashback.app.Routes
import com.nikhil914.cashback.app.ui.AmountField
import com.nikhil914.cashback.app.ui.InfoCard
import com.nikhil914.cashback.app.ui.KeyValue
import com.nikhil914.cashback.app.ui.NumberField
import com.nikhil914.cashback.app.ui.Picker
import com.nikhil914.cashback.app.ui.SectionTitle
import com.nikhil914.cashback.app.ui.SwitchRow
import com.nikhil914.cashback.app.ui.TextInput
import com.nikhil914.cashback.app.ui.aed
import com.nikhil914.cashback.app.ui.aedShort
import com.nikhil914.cashback.app.ui.fmt
import com.nikhil914.cashback.app.ui.label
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

fun statusLabel(status: String): String = when (status) {
    CardStatus.VERIFIED -> "Verified"
    CardStatus.USER_VERIFIED -> "Confirmed by you"
    CardStatus.PARTIAL -> "Partly verified"
    CardStatus.CONFLICT -> "Conflicting sources"
    else -> "Unverified"
}

@Composable
fun CardsScreen(nav: NavHostController, vm: AppViewModel = hiltViewModel()) {
    var tab by rememberSaveable { mutableStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("My cards") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Card catalog") })
        }
        if (tab == 0) MyCards(nav, vm) else CatalogBrowser(nav, vm)
    }
}

@Composable
private fun MyCards(nav: NavHostController, vm: AppViewModel) {
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    val cards = snap?.cards.orEmpty()
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item {
            Button(onClick = { nav.navigate(Routes.cardEdit(0)) }, modifier = Modifier.padding(vertical = 8.dp)) { Text("Add card") }
        }
        items(cards, key = { it.entity.id }) { c ->
            InfoCard(Modifier.clickable { nav.navigate(Routes.cardEdit(c.entity.id)) }) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(c.name + (c.entity.last4?.let { " ••$it" } ?: ""), fontWeight = FontWeight.SemiBold)
                    Text(if (c.entity.isActive) "" else "Inactive")
                }
                Text(c.catalogCard?.name ?: "Not linked to a catalog card", style = MaterialTheme.typography.bodySmall)
                c.catalogCard?.let { Text(statusLabel(it.status), style = MaterialTheme.typography.bodySmall) }
                Text("This period: ${c.spendThisPeriod.aedShort()} spent" + (c.tracker?.let { ", ${it.earnedAed.aedShort()} earned" } ?: ""), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun CatalogBrowser(nav: NavHostController, vm: AppViewModel) {
    val catalog by vm.catalog.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var bank by rememberSaveable { mutableStateOf("All") }
    var type by rememberSaveable { mutableStateOf<RewardType?>(null) }
    var islamicOnly by rememberSaveable { mutableStateOf(false) }
    var maxSalary by rememberSaveable { mutableStateOf("") }
    var maxFee by rememberSaveable { mutableStateOf("") }
    val banks = listOf("All") + catalog.cards.map { it.bank }.distinct().sorted()
    val salaryCap = maxSalary.toDoubleOrNull()
    val feeCap = maxFee.toDoubleOrNull()
    val shown = catalog.cards.filter { c ->
        (query.isBlank() || c.name.contains(query, true) || c.bank.contains(query, true)) &&
            (bank == "All" || c.bank == bank) && (type == null || c.rewardType == type) && (!islamicOnly || c.islamic) &&
            (salaryCap == null || (c.minSalaryAed ?: 0.0) <= salaryCap) && (feeCap == null || (c.annualFeeAed ?: 0.0) <= feeCap)
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item {
            TextInput("Search", query, { query = it })
            Picker("Bank", banks.map { it to it }, bank, { bank = it })
            Picker("Reward", listOf<Pair<RewardType?, String>>(null to "Any") + RewardType.entries.map { it to it.name.lowercase() }, type, { type = it })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField("Max salary", maxSalary, { maxSalary = it.take(6) }, Modifier.weight(1f))
                NumberField("Max fee", maxFee, { maxFee = it }, Modifier.weight(1f))
            }
            SwitchRow("Islamic only", islamicOnly) { islamicOnly = it }
            if (catalog.cards.isEmpty()) {
                Text("No catalog loaded. Import catalog.json in Settings.", modifier = Modifier.padding(vertical = 8.dp))
            }
        }
        items(shown, key = { it.id }) { c ->
            InfoCard(Modifier.clickable { nav.navigate(Routes.catalogCard(c.id)) }) {
                Text(c.name, fontWeight = FontWeight.SemiBold)
                Text("${c.bank} · ${c.rewardType.name.lowercase()} · ${statusLabel(c.status)}", style = MaterialTheme.typography.bodySmall)
                c.annualFeeAed?.let { Text("Annual fee ${Money.of(it).aedShort()}", style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}

fun describeRule(rule: RuleVersion): List<String> {
    val lines = ArrayList<String>()
    rule.minSpend?.let {
        val where = if (it.measuredIn.name == "PREVIOUS_PERIOD") " in the previous month" else ""
        lines += "Minimum ${Money.of(it.amountAed).aedShort()} ${it.basis.name.lowercase()} spend$where, else ${Advisor.pct(it.belowRatePct)}"
    }
    rule.overallCapAed?.let { lines += "Monthly cap ${Money.of(it).aedShort()}" }
    rule.capPctOfCreditLimit?.let { lines += "Cap ${Advisor.pct(it)} of credit limit" }
    if (rule.onlyWithinCreditLimit) lines += "Only spend within the credit limit earns"
    rule.chosenCategories?.let { cr ->
        lines += "Choose ${cr.count}: ${cr.options.joinToString { it.label() }}" +
            (rule.chosenCategoryCapAed?.let { ", cap ${Money.of(it).aedShort()} each" } ?: "")
    }
    rule.tiers.forEach { t ->
        val chosen = t.chosenRatePct?.let { " chosen ${Advisor.pct(it)}" } ?: ""
        lines += "From ${Money.of(t.minTotalSpendAed).aedShort()}:$chosen " + t.rates.joinToString { "${it.category.label()} ${Advisor.pct(it.ratePct)}" }
    }
    val unit = if (rule.rateUnit.name == "POINTS_PER_100_AED") " pts/100" else ""
    rule.rates.forEach { r ->
        val region = if (r.region.name == "LOCAL") "" else " (${r.region.name.lowercase()})"
        val cap = r.capAed?.let { ", cap ${Money.of(it).aedShort()}" } ?: ""
        val m = r.matchers.mapNotNull { it.merchantRegex }.joinToString().let { if (it.isBlank()) "" else " [$it]" }
        lines += "${r.category.label()}$region: ${Advisor.pct(r.ratePct)}$unit$cap$m"
    }
    if (rule.exclusions.isNotEmpty()) lines += "Excluded: " + rule.exclusions.mapNotNull { it.merchantRegex }.joinToString()
    return lines
}

@Composable
fun CatalogCardScreen(nav: NavHostController, id: String, vm: AppViewModel = hiltViewModel()) {
    val catalog by vm.catalog.collectAsStateWithLifecycle()
    val card = catalog.cards.firstOrNull { it.id == id } ?: return
    val context = LocalContext.current
    var compare by remember { mutableStateOf<String?>(null) }
    val rule = card.ruleFor(LocalDate.now().toString())
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text(card.name, style = MaterialTheme.typography.headlineSmall)
        Text("${card.bank} · ${statusLabel(card.status)}" + (card.verifiedOn?.let { " on $it" } ?: ""))
        SectionTitle("Rewards")
        rule?.let { describeRule(it).forEach { line -> Text("• $line") } }
        SectionTitle("Fees")
        card.annualFeeAed?.let { KeyValue("Annual fee", Money.of(it).aed()) }
        card.annualFeeWaiver?.let { KeyValue("Fee waiver", it) }
        card.fxFeePct?.let { KeyValue("FX fee", Advisor.pct(it)) }
        card.monthlyInterestPct?.let { KeyValue("Interest per month", Advisor.pct(it)) }
        card.lateFeeAed?.let { KeyValue("Late fee", Money.of(it).aed()) }
        card.minSalaryAed?.let { KeyValue("Minimum salary", Money.of(it).aedShort()) }
        if (card.gotchas.isNotEmpty()) {
            SectionTitle("Watch out")
            card.gotchas.forEach { Text("• $it") }
        }
        SectionTitle("Sources")
        TextButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(card.sourceUrl))) }) { Text("Catalog source") }
        card.bankUrl?.let { url -> TextButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }) { Text("Bank page") } }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { nav.navigate(Routes.confirmRules(card.id)) }) {
                Text(if (card.usableForAdvice) "Edit rules" else "Confirm rules")
            }
            if (card.status == CardStatus.USER_VERIFIED) OutlinedButton(onClick = { vm.resetRules(card.id) }) { Text("Reset") }
        }
        OutlinedButton(onClick = {
            vm.launch {
                val spends = vm.recentSpends()
                compare = compareWithSpend(card, spends)
            }
        }) { Text("Compare with my spend") }
        compare?.let { Text(it, modifier = Modifier.padding(vertical = 8.dp)) }
    }
}

/** Runs the last 3 months of real spend through a catalog card; yearly value net of the annual fee. */
fun compareWithSpend(card: CatalogCard, spends: List<Spend>): String {
    if (spends.isEmpty()) return "No spend recorded in the last 3 months."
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
    return "Over $months month(s) this card would have earned ${total.aedShort()}. About ${yearly.aedShort()} a year, ${(yearly - fee).aedShort()} after the annual fee."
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
    val chosen = remember { mutableStateListOf<Category>() }
    var balance by remember { mutableStateOf("") }
    var toPay by remember { mutableStateOf("") }
    var minDue by remember { mutableStateOf("") }
    var posted by remember { mutableStateOf("") }

    LaunchedEffect(id) {
        if (id != 0L) {
            vm.card(id)?.let { c ->
                entity = c
                nickname = c.nickname; bank = c.bank; last4 = c.last4.orEmpty(); catalogId = c.catalogCardId
                limit = c.creditLimitFils?.let { Money.fromFils(it).toPlainString() }.orEmpty()
                statementDay = c.statementDay?.toString().orEmpty(); dueDay = c.dueDay?.toString().orEmpty()
                active = c.isActive
                chosen.clear(); chosen.addAll(c.chosenCategories.split(',').mapNotNull { s -> runCatching { Category.valueOf(s.trim()) }.getOrNull() })
                balance = c.manualBalanceFils?.let { Money.fromFils(it).toPlainString() }.orEmpty()
                toPay = c.manualAmountToPayFils?.let { Money.fromFils(it).toPlainString() }.orEmpty()
                minDue = c.manualMinDueFils?.let { Money.fromFils(it).toPlainString() }.orEmpty()
            }
            loaded = true
        }
    }
    if (!loaded) return
    val view = snap?.cards?.firstOrNull { it.entity.id == id }
    val selectedCatalog = catalog.cards.firstOrNull { it.id == catalogId }
    val rule = selectedCatalog?.ruleFor(LocalDate.now().toString())

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text(if (id == 0L) "Add card" else "Edit card", style = MaterialTheme.typography.headlineSmall)
        val options = catalog.cards.filter { bank.isBlank() || it.bank.equals(bank, true) || id == 0L }
            .map { it.id to "${it.name} (${statusLabel(it.status)})" }
        Picker("Catalog card", listOf<Pair<String?, String>>(null to "None") + options, catalogId, { v ->
            catalogId = v
            catalog.cards.firstOrNull { it.id == v }?.let { c ->
                if (bank.isBlank()) bank = c.bank
                if (nickname.isBlank()) nickname = c.name.removeSuffix(" Credit Card")
            }
        })
        TextInput("Nickname", nickname, { nickname = it })
        TextInput("Bank", bank, { bank = it })
        NumberField("Last 4 digits", last4, { last4 = it })
        AmountField("Credit limit (AED)", limit, { limit = it })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField("Statement day", statementDay, { statementDay = it.take(2) }, Modifier.weight(1f))
            NumberField("Due day", dueDay, { dueDay = it.take(2) }, Modifier.weight(1f))
        }
        SwitchRow("Active", active) { active = it }
        rule?.chosenCategories?.let { cr ->
            SectionTitle("Chosen categories (pick ${cr.count})")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                cr.options.forEach { c ->
                    FilterChip(selected = c in chosen, onClick = {
                        if (c in chosen) chosen.remove(c) else if (chosen.size < cr.count) chosen.add(c)
                    }, label = { Text(c.label()) })
                }
            }
        }
        if (selectedCatalog != null) {
            TextButton(onClick = { nav.navigate(Routes.catalogCard(selectedCatalog.id)) }) { Text("View rules: ${statusLabel(selectedCatalog.status)}") }
            if (!selectedCatalog.usableForAdvice) {
                Text("Rules are not verified. Spend and bills are tracked, but this card is left out of advice until you confirm its rules.", style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = { nav.navigate(Routes.confirmRules(selectedCatalog.id)) }) { Text("Confirm rules") }
            }
        }
        SectionTitle("Manual values")
        Text("These win until the next statement message for this card.", style = MaterialTheme.typography.bodySmall)
        AmountField("Current balance", balance, { balance = it })
        AmountField("Amount to pay to avoid interest", toPay, { toPay = it })
        AmountField("Minimum due", minDue, { minDue = it })
        if (view?.tracker != null) {
            AmountField("Cashback posted for ${view.period.start.fmt()} period", posted, { posted = it })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 16.dp)) {
            Button(onClick = {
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
                    chosenCategories = chosen.joinToString(",") { it.name },
                    manualBalanceFils = Amounts.parse(balance)?.let(Money::toFils),
                    manualAmountToPayFils = Amounts.parse(toPay)?.let(Money::toFils),
                    manualMinDueFils = Amounts.parse(minDue)?.let(Money::toFils),
                    manualSetAt = if (manualChanged) System.currentTimeMillis() else entity.manualSetAt,
                )
                if (posted.isNotBlank() && view != null) vm.setPosted(id, view.period.start, Amounts.parse(posted))
                vm.saveCard(updated) { nav.popBackStack() }
            }) { Text("Save") }
            if (id != 0L) OutlinedButton(onClick = { vm.deleteCard(entity); nav.popBackStack() }) { Text("Delete") }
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

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("Confirm rules", style = MaterialTheme.typography.headlineSmall)
        Text(card.name)
        Text(
            "Check each rate and cap against the bank's key facts statement, fix anything wrong, then tap Confirm.",
            style = MaterialTheme.typography.bodySmall,
        )
        AmountField("Minimum monthly spend (blank for none)", minSpend, { minSpend = it })
        AmountField("Monthly cap (blank for none)", cap, { cap = it })
        if (rule.chosenCategories != null) AmountField("Cap per chosen category", chosenCap, { chosenCap = it })
        if (rule.rates.isNotEmpty()) SectionTitle("Rates (% or points per AED 100)")
        rule.rates.forEachIndexed { i, r ->
            val region = if (r.region.name == "LOCAL") "" else " ${r.region.name.lowercase()}"
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AmountField("${r.category.label()}$region rate", rates[i].first, { v -> rates[i] = v to rates[i].second }, Modifier.weight(1f))
                AmountField("cap", rates[i].second, { v -> rates[i] = rates[i].first to v }, Modifier.weight(1f))
            }
        }
        rule.tiers.forEachIndexed { ti, t ->
            SectionTitle("Tier from ${Money.of(t.minTotalSpendAed).aedShort()}")
            if (t.chosenRatePct != null) AmountField("Chosen category rate", tierChosen[ti], { tierChosen[ti] = it })
            t.rates.forEachIndexed { ri, r ->
                val idx = tierRates.indexOfFirst { it.first == ti && it.second == ri }
                AmountField("${r.category.label()} rate", tierRates[idx].third, { v -> tierRates[idx] = Triple(ti, ri, v) })
            }
        }
        Button(modifier = Modifier.padding(top = 16.dp), onClick = {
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
            vm.confirmRules(card.id, newRule) { nav.popBackStack() }
        }) { Text("Confirm") }
    }
}
