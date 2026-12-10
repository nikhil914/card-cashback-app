package com.nikhil914.cashback.app.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.nikhil914.cashback.app.Routes
import com.nikhil914.cashback.app.ui.AmountField
import com.nikhil914.cashback.app.ui.DATE_FMT
import com.nikhil914.cashback.app.ui.Picker
import com.nikhil914.cashback.app.ui.SwitchRow
import com.nikhil914.cashback.app.ui.TextInput
import com.nikhil914.cashback.app.ui.aed
import com.nikhil914.cashback.app.ui.label
import com.nikhil914.cashback.data.db.TransactionEntity
import com.nikhil914.cashback.engine.Advisor
import com.nikhil914.cashback.engine.DUBAI
import com.nikhil914.cashback.engine.Money
import com.nikhil914.cashback.engine.Purchase
import com.nikhil914.cashback.engine.model.Category
import com.nikhil914.cashback.engine.model.Region
import com.nikhil914.cashback.parser.Amounts
import java.time.Instant
import java.time.LocalDate

private val TYPES = listOf("PURCHASE", "REFUND", "AUTH_HOLD", "FEE")

@Composable
fun TransactionsScreen(nav: NavHostController, vm: AppViewModel = hiltViewModel()) {
    val txns by vm.recentTransactions.collectAsStateWithLifecycle(emptyList())
    val cards by vm.cards.collectAsStateWithLifecycle(emptyList())
    var filter by rememberSaveable { mutableStateOf("all") }
    val names = cards.associate { it.id to it.nickname }
    val shown = txns.filter {
        when (filter) {
            "all" -> true
            "review" -> it.needsReview || !it.confirmed
            else -> it.userCardId?.toString() == filter
        }
    }
    val grouped = shown.groupBy { Instant.ofEpochMilli(it.timestamp).atZone(DUBAI).toLocalDate() }
    Scaffold(floatingActionButton = {
        FloatingActionButton(onClick = { nav.navigate(Routes.txn(0)) }) { Icon(Icons.Filled.Add, contentDescription = "Add transaction") }
    }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp)) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                    item { FilterChip(filter == "all", { filter = "all" }, { Text("All") }) }
                    item { FilterChip(filter == "review", { filter = "review" }, { Text("To confirm") }) }
                    items(cards) { c -> FilterChip(filter == c.id.toString(), { filter = c.id.toString() }, { Text(c.nickname) }) }
                }
                if (shown.isEmpty()) Text("No transactions yet.")
            }
            grouped.forEach { (day, list) ->
                item(key = "d$day") {
                    Text(day.format(DATE_FMT), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                }
                items(list, key = { it.id }) { t -> TxnRow(t, names[t.userCardId]) { nav.navigate(Routes.txn(t.id)) } }
            }
        }
    }
}

@Composable
private fun TxnRow(t: TransactionEntity, card: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f)) {
            Text(t.merchantName ?: t.merchantRaw ?: "Unknown", fontWeight = FontWeight.Medium)
            val cat = runCatching { Category.valueOf(t.category).label() }.getOrDefault(t.category)
            val flags = listOfNotNull(
                card ?: "no card",
                cat,
                t.type.takeIf { it != "PURCHASE" }?.lowercase()?.replace('_', ' '),
                "confirm".takeIf { t.needsReview || !t.confirmed },
                "estimate".takeIf { t.amountAedSource == "ESTIMATE" },
            )
            Text(flags.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
        }
        Column {
            Text(Money.fromFils(t.amountFils).aed(), fontWeight = FontWeight.SemiBold)
            if (t.currency != "AED") Text("${t.currency} ${t.originalAmount}", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun TransactionEditScreen(nav: NavHostController, id: Long, vm: AppViewModel = hiltViewModel()) {
    val cards by vm.cards.collectAsStateWithLifecycle(emptyList())
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    var loaded by remember { mutableStateOf(id == 0L) }
    var entity by remember { mutableStateOf<TransactionEntity?>(null) }
    var amount by remember { mutableStateOf("") }
    var merchant by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(Category.OTHER) }
    var region by remember { mutableStateOf(Region.LOCAL) }
    var cardId by remember { mutableStateOf<Long?>(null) }
    var type by remember { mutableStateOf("PURCHASE") }
    var excluded by remember { mutableStateOf(false) }
    var applyToMerchant by remember { mutableStateOf(true) }

    LaunchedEffect(id) {
        if (id != 0L) {
            vm.transaction(id)?.let { t ->
                entity = t
                amount = Money.fromFils(t.amountFils).abs().toPlainString()
                merchant = t.merchantName ?: t.merchantRaw.orEmpty()
                category = runCatching { Category.valueOf(t.category) }.getOrDefault(Category.OTHER)
                region = runCatching { Region.valueOf(t.region) }.getOrDefault(Region.LOCAL)
                cardId = t.userCardId
                type = t.type
                excluded = t.excluded
            }
            loaded = true
        }
    }
    if (!loaded) return
    // New manual entries default to the best card for the category.
    LaunchedEffect(category, snap, amount) {
        if (id == 0L && cardId == null) {
            val s = snap ?: return@LaunchedEffect
            val value = Amounts.parse(amount) ?: Money.of(100L)
            cardId = Advisor.top(Purchase(value, category), s.usableHeld, s.offers, 1).firstOrNull()?.userCardId
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text(if (id == 0L) "Add transaction" else "Transaction", style = MaterialTheme.typography.headlineSmall)
        entity?.merchantRaw?.let { Text("From message: $it", style = MaterialTheme.typography.bodySmall) }
        AmountField("Amount (AED)", amount, { amount = it })
        TextInput("Merchant", merchant, {
            merchant = it
            if (id == 0L && it.length >= 3) vm.guessCategory(it).takeIf { c -> c != Category.OTHER }?.let { c -> category = c }
        })
        Picker("Card", cards.map { it.id to it.nickname }, cardId, { cardId = it })
        Picker("Category", Category.entries.map { it to it.label() }, category, { category = it })
        Picker("Where", listOf(Region.LOCAL to "UAE", Region.INTERNATIONAL to "Abroad", Region.EU to "EU"), region, { region = it })
        Picker("Type", TYPES.map { it to it.lowercase().replace('_', ' ') }, type, { type = it })
        SwitchRow("Exclude from cashback", excluded) { excluded = it }
        if (id != 0L) SwitchRow("Use this category for all ${merchant.ifBlank { "this merchant" }}", applyToMerchant) { applyToMerchant = it }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 16.dp)) {
            Button(onClick = save@{
                val value = Amounts.parse(amount) ?: return@save
                val signed = if (type == "REFUND") value.negate() else value
                val name = merchant.takeIf { it.isNotBlank() }?.let(vm::normaliseMerchant)
                val base = entity ?: TransactionEntity(
                    amountFils = 0, timestamp = System.currentTimeMillis(), source = "MANUAL", amountAedSource = "MANUAL",
                )
                val updated = base.copy(
                    amountFils = Money.toFils(signed),
                    amountAedSource = if (entity != null && Money.toFils(signed) != entity!!.amountFils) "MANUAL" else base.amountAedSource,
                    merchantRaw = base.merchantRaw ?: merchant.ifBlank { null },
                    merchantName = name,
                    category = category.name,
                    region = region.name,
                    userCardId = cardId,
                    type = type,
                    excluded = excluded,
                    confirmed = true,
                    needsReview = false,
                )
                vm.saveTransaction(updated)
                if (id != 0L && applyToMerchant && name != null && entity?.category != category.name) vm.fixCategory(name, category)
                nav.popBackStack()
            }) { Text(if (entity?.needsReview == true || entity?.confirmed == false) "Confirm" else "Save") }
            if (entity != null) OutlinedButton(onClick = { vm.deleteTransaction(entity!!); nav.popBackStack() }) { Text("Delete") }
            TextButton(onClick = { nav.popBackStack() }) { Text("Cancel") }
        }
        Text("Date: " + (entity?.timestamp?.let { Instant.ofEpochMilli(it).atZone(DUBAI).toLocalDate() } ?: LocalDate.now(DUBAI)).format(DATE_FMT), style = MaterialTheme.typography.bodySmall)
    }
}
