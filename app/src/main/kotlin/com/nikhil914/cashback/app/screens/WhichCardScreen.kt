package com.nikhil914.cashback.app.screens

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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.nikhil914.cashback.app.ui.AmountField
import com.nikhil914.cashback.app.ui.InfoCard
import com.nikhil914.cashback.app.ui.SectionTitle
import com.nikhil914.cashback.app.ui.TextInput
import com.nikhil914.cashback.app.ui.aed
import com.nikhil914.cashback.app.ui.label
import com.nikhil914.cashback.engine.Advisor
import com.nikhil914.cashback.engine.Money
import com.nikhil914.cashback.engine.Purchase
import com.nikhil914.cashback.engine.model.Category
import com.nikhil914.cashback.engine.model.Region
import com.nikhil914.cashback.parser.Amounts

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WhichCardScreen(vm: AppViewModel = hiltViewModel()) {
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    var category by rememberSaveable { mutableStateOf(Category.DINING) }
    var region by rememberSaveable { mutableStateOf(Region.LOCAL) }
    var amount by rememberSaveable { mutableStateOf("100") }
    var merchant by rememberSaveable { mutableStateOf("") }
    var categoryTouched by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("Which card?", style = MaterialTheme.typography.headlineSmall)
        AmountField("Amount (AED)", amount, { amount = it })
        TextInput("Merchant (optional)", merchant, {
            merchant = it
            if (!categoryTouched && it.length >= 3) {
                val guess = vm.guessCategory(it)
                if (guess != Category.OTHER) category = guess
            }
        })
        SectionTitle("Category")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Category.entries.filter { it != Category.INTERNATIONAL }.forEach { c ->
                FilterChip(selected = c == category, onClick = { category = c; categoryTouched = true }, label = { Text(c.label()) })
            }
        }
        SectionTitle("Where")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Region.LOCAL to "UAE", Region.INTERNATIONAL to "Abroad", Region.EU to "EU").forEach { (r, text) ->
                FilterChip(selected = region == r, onClick = { region = r }, label = { Text(text) })
            }
        }
        val s = snap ?: return@Column
        val value = Amounts.parse(amount) ?: Money.ZERO
        if (value.signum() <= 0) return@Column
        val purchase = Purchase(value, category, region, merchant.takeIf { it.isNotBlank() }?.let(vm::normaliseMerchant))
        val ranked = Advisor.rank(purchase, s.usableHeld, s.offers)
        SectionTitle("Best cards")
        if (ranked.isEmpty()) Text("No cards with confirmed rules yet. Add cards and confirm their rules in Cards.")
        ranked.filter { it.usable }.take(3).forEachIndexed { i, a ->
            InfoCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${i + 1}. ${a.cardName}", fontWeight = FontWeight.SemiBold)
                    Text("+${a.deltaAed.aed()}", fontWeight = FontWeight.SemiBold)
                }
                Text(a.reason, style = MaterialTheme.typography.bodySmall)
            }
        }
        ranked.filterNot { it.usable }.forEach { a ->
            Text("${a.cardName}: ${a.reason}", style = MaterialTheme.typography.bodySmall)
        }
        Text(
            "Advice only. The app cannot change your phone's default payment card.",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 16.dp),
        )
    }
}
