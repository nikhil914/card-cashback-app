package com.nikhil914.cashback.app.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.nikhil914.cashback.app.Routes
import com.nikhil914.cashback.app.ui.AmountField
import com.nikhil914.cashback.app.ui.DATE_FMT
import com.nikhil914.cashback.app.ui.InfoCard
import com.nikhil914.cashback.app.ui.Picker
import com.nikhil914.cashback.app.ui.SectionTitle
import com.nikhil914.cashback.app.ui.SwitchRow
import com.nikhil914.cashback.app.ui.TextInput
import com.nikhil914.cashback.app.ui.aed
import com.nikhil914.cashback.app.ui.fmt
import com.nikhil914.cashback.app.ui.label
import com.nikhil914.cashback.engine.DUBAI
import com.nikhil914.cashback.engine.Money
import com.nikhil914.cashback.engine.MonthlyPlan
import com.nikhil914.cashback.engine.Optimizer
import com.nikhil914.cashback.engine.model.Category
import com.nikhil914.cashback.parser.Amounts
import com.nikhil914.cashback.parser.GenericExtractor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun MoreScreen(nav: NavHostController) {
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        listOf(
            "Cards" to Routes.CARDS,
            "Offers" to Routes.OFFERS,
            "Monthly plan" to Routes.PLAN,
            "Messages to review" to Routes.REVIEW,
            "Settings" to Routes.SETTINGS,
        ).forEach { (label, route) ->
            Text(
                label,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { nav.navigate(route) }.padding(vertical = 16.dp),
            )
            HorizontalDivider()
        }
    }
}

@Composable
fun OffersScreen(nav: NavHostController, vm: AppViewModel = hiltViewModel()) {
    val offers by vm.offers.collectAsStateWithLifecycle(emptyList())
    val cards by vm.cards.collectAsStateWithLifecycle(emptyList())
    var mineOnly by rememberSaveable { mutableStateOf(true) }
    val banks = cards.map { it.bank.lowercase() }.toSet()
    val context = LocalContext.current
    val shown = offers.filter { o -> !mineOnly || o.linkedUserCardId != null || o.cardOrBank == null || o.cardOrBank?.lowercase() in banks }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item {
            Text("Offers", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 16.dp))
            SwitchRow("Only offers for my cards (or any card)", mineOnly) { mineOnly = it }
            if (shown.isEmpty()) Text("No active offers found in your messages.")
        }
        items(shown, key = { it.id }) { o ->
            InfoCard {
                Text(o.merchant ?: o.sender, fontWeight = FontWeight.SemiBold)
                val what = when (o.offerType) {
                    "PERCENT_OFF" -> "${o.value}% off"
                    "CASHBACK" -> "${o.value}% cashback"
                    "FIXED" -> "AED ${o.value} off"
                    "BOGO" -> "Buy 1 get 1"
                    else -> "Offer"
                }
                Text(what + (o.cardOrBank?.let { " with $it cards" } ?: ""))
                o.minSpendFils?.let { Text("Minimum spend ${Money.fromFils(it).aed()}", style = MaterialTheme.typography.bodySmall) }
                o.endDate?.let { Text("Ends ${LocalDate.ofEpochDay(it).fmt()}", style = MaterialTheme.typography.bodySmall) }
                Text(o.rawText, style = MaterialTheme.typography.bodySmall, maxLines = 3)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    o.promoCode?.let { code ->
                        TextButton(onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("code", code))
                        }) { Text("Copy code $code") }
                    }
                    TextButton(onClick = { vm.dismissOffer(o) }) { Text("Dismiss") }
                }
            }
        }
    }
}

@Composable
fun PlanScreen(nav: NavHostController, vm: AppViewModel = hiltViewModel()) {
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    val expected = remember { mutableStateMapOf<Category, String>() }
    var plan by remember { mutableStateOf<MonthlyPlan?>(null) }
    var running by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        if (expected.isEmpty()) {
            val avg = vm.averageSpend()
            val defaults = if (avg.isEmpty()) mapOf(Category.DINING to Money.of(1500L), Category.GROCERY to Money.of(2000L), Category.FUEL to Money.of(500L), Category.OTHER to Money.of(2000L)) else avg
            defaults.forEach { (k, v) -> expected[k] = v.setScale(0, java.math.RoundingMode.HALF_UP).toPlainString() }
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("Monthly plan", style = MaterialTheme.typography.headlineSmall)
        Text("Expected spend for the rest of the month (default: your 3-month average). The plan only moves spend between cards; it never adds spend.", style = MaterialTheme.typography.bodySmall)
        val cats = (expected.keys + listOf(Category.DINING, Category.GROCERY, Category.FUEL, Category.ONLINE, Category.OTHER)).distinct()
        cats.forEach { c -> AmountField(c.label(), expected[c].orEmpty(), { expected[c] = it }) }
        Button(enabled = !running && snap != null, onClick = make@{
            val s = snap ?: return@make
            running = true
            scope.launch {
                val input = expected.mapNotNull { (k, v) -> Amounts.parse(v)?.let { k to it } }.toMap()
                plan = withContext(Dispatchers.Default) { Optimizer.plan(input, s.usableHeld) }
                running = false
            }
        }) { Text(if (running) "Working…" else "Make plan") }
        plan?.let { p ->
            SectionTitle("Plan: ${p.totalAed.aed()} this month")
            p.sentences.forEach { Text("• $it", modifier = Modifier.padding(vertical = 4.dp)) }
            if (p.sentences.isEmpty()) Text("No card with confirmed rules earns on this spend.")
        }
    }
}

@Composable
fun WakeLogScreen(nav: NavHostController, vm: AppViewModel = hiltViewModel()) {
    val wakes by vm.wakes.collectAsStateWithLifecycle(emptyList())
    val fmt = DateTimeFormatter.ofPattern("dd MMM HH:mm:ss")
    LazyColumn(Modifier.fillMaxSize().padding(16.dp)) {
        item {
            Text("Last 50 wake-ups", style = MaterialTheme.typography.headlineSmall)
            Text("SMS receiver, notification listener, daily job and scans. Use this with Android's battery screen.", style = MaterialTheme.typography.bodySmall)
        }
        items(wakes, key = { it.id }) { w ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(Instant.ofEpochMilli(w.at).atZone(DUBAI).format(fmt), style = MaterialTheme.typography.bodySmall)
                Text(w.kind, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                Text("${w.durationMs} ms", style = MaterialTheme.typography.bodySmall)
            }
            Text(w.detail, style = MaterialTheme.typography.bodySmall)
            HorizontalDivider()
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
    LazyColumn(Modifier.fillMaxSize().padding(16.dp)) {
        item {
            Text("Messages to review", style = MaterialTheme.typography.headlineSmall)
            Text("Pending transactions from these are under Transactions › To confirm.", style = MaterialTheme.typography.bodySmall)
            if (messages.isEmpty()) Text("Nothing to review.", modifier = Modifier.padding(top = 8.dp))
        }
        items(messages, key = { it.id }) { m ->
            InfoCard(Modifier.clickable { selected = m.id; marks.clear(); bank = m.sender; result = null }) {
                Text(m.sender, fontWeight = FontWeight.SemiBold)
                Text(Instant.ofEpochMilli(m.receivedAt).atZone(DUBAI).toLocalDate().format(DATE_FMT), style = MaterialTheme.typography.bodySmall)
                Text(m.body.orEmpty(), style = MaterialTheme.typography.bodySmall)
                if (selected == m.id) {
                    SectionTitle("Save as template for this sender")
                    Text("Copy each value exactly as it appears in the message.", style = MaterialTheme.typography.bodySmall)
                    TextInput("Bank name", bank, { bank = it })
                    Picker("Type", listOf("purchase", "payment", "statement").map { it to it }, type, { type = it })
                    FIELDS.forEach { f -> TextInput(f, marks[f].orEmpty(), { marks[f] = it }) }
                    Button(onClick = {
                        val pattern = GenericExtractor.buildPattern(m.body.orEmpty(), marks.filterValues { it.isNotBlank() })
                        if (pattern == null) {
                            result = "Values not found in the message."
                        } else {
                            vm.saveTemplate(m.sender, bank.ifBlank { m.sender }, type, pattern) { ok ->
                                result = if (ok) "Template saved. New messages from ${m.sender} will be read with it." else "Could not build a template."
                            }
                        }
                    }) { Text("Save template") }
                    result?.let { Text(it) }
                }
            }
        }
    }
}

@Composable
fun CenterText(text: String) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) { Text(text) }
}
