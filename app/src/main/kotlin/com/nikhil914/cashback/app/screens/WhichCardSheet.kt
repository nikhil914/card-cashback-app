package com.nikhil914.cashback.app.screens

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.nikhil914.cashback.app.R
import com.nikhil914.cashback.app.Routes
import com.nikhil914.cashback.app.WhichRequest
import com.nikhil914.cashback.app.navigateTab
import com.nikhil914.cashback.app.tile.TileOffer
import com.nikhil914.cashback.app.ui.TextInput
import com.nikhil914.cashback.app.ui.tileLabel
import com.nikhil914.cashback.app.ui.design.AmountInput
import com.nikhil914.cashback.app.ui.design.Cb
import com.nikhil914.cashback.app.ui.design.CbCard
import com.nikhil914.cashback.app.ui.design.CbFilterChip
import com.nikhil914.cashback.app.ui.design.CbSheet
import com.nikhil914.cashback.app.ui.design.CbType
import com.nikhil914.cashback.app.ui.design.CardChip
import com.nikhil914.cashback.app.ui.design.ChipSize
import com.nikhil914.cashback.app.ui.design.EmptyState
import com.nikhil914.cashback.app.ui.design.Meaning
import com.nikhil914.cashback.app.ui.design.MoneyText
import com.nikhil914.cashback.app.ui.design.Segmented
import com.nikhil914.cashback.app.ui.design.Space
import com.nikhil914.cashback.app.ui.design.TextLink
import com.nikhil914.cashback.app.ui.design.groupTyped
import com.nikhil914.cashback.app.ui.design.typedAmount
import com.nikhil914.cashback.engine.Advice
import com.nikhil914.cashback.engine.Advisor
import com.nikhil914.cashback.engine.model.Category
import com.nikhil914.cashback.engine.model.Region
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.math.RoundingMode

@Composable
fun WhichCardSheet(req: WhichRequest, nav: NavHostController, onDismiss: () -> Unit, vm: AppViewModel = hiltViewModel()) {
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle()
    val txns by vm.recentTransactions.collectAsStateWithLifecycle(emptyList())
    val context = LocalContext.current

    var category by rememberSaveable { mutableStateOf(req.category ?: Category.DINING) }
    var amount by rememberSaveable { mutableStateOf("100") }
    var amountTouched by rememberSaveable { mutableStateOf(false) }
    var region by rememberSaveable { mutableStateOf(Region.LOCAL) }
    var merchant by rememberSaveable { mutableStateOf("") }
    var categoryTouched by rememberSaveable { mutableStateOf(req.category != null) }
    var allCats by rememberSaveable { mutableStateOf(false) }
    var keypad by rememberSaveable { mutableStateOf(false) }
    var whyNot by rememberSaveable { mutableStateOf(false) }
    var ranked by remember { mutableStateOf<List<Advice>?>(null) }

    LaunchedEffect(category, txns.size) {
        if (!amountTouched) {
            val today = snap?.today ?: java.time.LocalDate.now()
            amount = defaultAmount(txns, category, today).setScale(0, RoundingMode.HALF_UP).toPlainString()
        }
    }
    LaunchedEffect(Unit) {
        if (req.fromApp && !ui.tileOffered && Build.VERSION.SDK_INT >= 33) {
            vm.setUi { setTileOffered() }
            TileOffer.request(context)
        }
    }
    val s = snap
    LaunchedEffect(s, amount, category, region, merchant) {
        val p = s ?: return@LaunchedEffect
        delay(150)
        val value = typedAmount(amount) ?: return@LaunchedEffect
        val name = merchant.takeIf { it.isNotBlank() }?.let(vm::normaliseMerchant)
        ranked = withContext(Dispatchers.Default) { Advisor.rank(purchaseFor(category, value, region, name), p.usableHeld, p.offers) }
        bestAdvice(p, category)?.let { best -> vm.setUi { markSeen(category, best.userCardId) } }
    }

    val used = remember(txns) {
        txns.groupingBy { it.categoryOrOther() }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
    }
    val quickCats = (listOf(category) + used + com.nikhil914.cashback.app.prefs.UiPrefsState.DEFAULT_PAY_WITH).distinct().take(6)

    CbSheet(title = stringResource(R.string.which_card_title), onDismiss = onDismiss, skipPartiallyExpanded = false) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            items(if (allCats) Category.entries.toList() else quickCats) { c ->
                CbFilterChip(c == category, c.tileLabel(), { category = c; categoryTouched = true })
            }
            if (!allCats) item { CbFilterChip(false, stringResource(R.string.more), { allCats = true }) }
        }
        Spacer(Modifier.height(Space.m))

        val chips = s?.cards.orEmpty().associate { it.entity.id to it.chip() }
        val usable = ranked?.filter { it.usable }.orEmpty()
        if (s != null && s.usableHeld.isEmpty()) {
            EmptyState(
                Icons.Filled.Info,
                stringResource(R.string.no_confirmed_title),
                stringResource(R.string.no_confirmed_body),
                action = stringResource(R.string.go_to_cards),
                onAction = { onDismiss(); nav.navigateTab(Routes.CARDS) },
            )
        } else {
            val winner = usable.firstOrNull()
            CbCard(level = 2, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                if (winner == null) {
                    Text(stringResource(R.string.working_it_out), style = CbType.body, color = Cb.colors.textSecondary)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        chips[winner.userCardId]?.let { CardChip(it, ChipSize.MEDIUM) }
                        Spacer(Modifier.width(Space.m))
                        Column(Modifier.weight(1f)) {
                            Text(winner.cardName, style = CbType.title, color = Cb.colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            MoneyText(winner.deltaAed, style = CbType.headline, meaning = Meaning.EARNED, signed = true, animate = true)
                        }
                    }
                    Text(winner.reason.replaceFirstChar { it.uppercase() }, style = CbType.body, color = Cb.colors.textSecondary, modifier = Modifier.padding(top = Space.s))
                }
            }
            usable.drop(1).take(2).forEachIndexed { i, a ->
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = Space.xs), verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 2}", style = CbType.label, color = Cb.colors.textSecondary, modifier = Modifier.width(20.dp))
                    chips[a.userCardId]?.let { CardChip(it, ChipSize.SMALL) }
                    Spacer(Modifier.width(Space.s))
                    Column(Modifier.weight(1f)) {
                        Text(a.cardName, style = CbType.bodyStrong, color = Cb.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(a.reason, style = CbType.caption, color = Cb.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    MoneyText(a.deltaAed, style = CbType.label, meaning = if (a.deltaAed.signum() > 0) Meaning.EARNED else Meaning.SECONDARY, signed = true)
                }
            }
        }

        Spacer(Modifier.height(Space.m))
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClickLabel = stringResource(R.string.change_amount)) { keypad = !keypad },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.amount), style = CbType.label, color = Cb.colors.textSecondary, modifier = Modifier.weight(1f))
            Text("AED " + groupTyped(amount), style = CbType.title.copy(fontFeatureSettings = com.nikhil914.cashback.app.ui.design.TABULAR), color = Cb.colors.action)
        }
        if (keypad) {
            AmountInput(amount, { amount = it; amountTouched = true })
        }
        TextInput(stringResource(R.string.merchant_optional), merchant, {
            merchant = it
            if (!categoryTouched && it.length >= 3) {
                val guess = vm.guessCategory(it)
                if (guess != Category.OTHER) category = guess
            }
        })
        if (merchant.length >= 1) {
            val recent = remember(txns, merchant) {
                txns.mapNotNull { it.merchantName }.distinct().filter { it.contains(merchant, ignoreCase = true) && !it.equals(merchant, true) }.take(4)
            }
            recent.forEach { m ->
                Text(
                    m,
                    style = CbType.body,
                    color = Cb.colors.action,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable {
                        merchant = m
                        if (!categoryTouched) vm.guessCategory(m).takeIf { it != Category.OTHER }?.let { category = it }
                    }.padding(vertical = Space.s),
                )
            }
        } else {
            val recent = remember(txns) { txns.mapNotNull { it.merchantName }.distinct().take(5) }
            if (recent.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    items(recent) { m -> CbFilterChip(false, m, { merchant = m; if (!categoryTouched) vm.guessCategory(m).takeIf { it != Category.OTHER }?.let { category = it } }) }
                }
            }
        }
        Spacer(Modifier.height(Space.s))
        Segmented(
            listOf(Region.LOCAL to stringResource(R.string.region_uae), Region.INTERNATIONAL to stringResource(R.string.region_abroad), Region.EU to stringResource(R.string.region_eu)),
            region,
            { region = it },
        )

        val excluded = ranked.orEmpty().filter { !it.usable } + usable.drop(3)
        val unconfirmed = s?.cards.orEmpty().filter { it.entity.isActive && !it.usable }
        if (excluded.isNotEmpty() || unconfirmed.isNotEmpty()) {
            TextLink(stringResource(if (whyNot) R.string.hide_why_not else R.string.why_not_others), { whyNot = !whyNot })
            if (whyNot) {
                excluded.forEach { a -> WhyNotRow(a.cardName, a.reason) }
                unconfirmed.forEach { c -> WhyNotRow(c.name, stringResource(R.string.rules_not_confirmed)) }
            }
        }
        Text(stringResource(R.string.advice_only), style = CbType.caption, color = Cb.colors.textSecondary, modifier = Modifier.padding(top = Space.m))
    }
}

@Composable
private fun WhyNotRow(name: String, reason: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = Space.xs)) {
        Text(name, style = CbType.label, color = Cb.colors.textPrimary, modifier = Modifier.weight(0.4f))
        Text(reason, style = CbType.caption, color = Cb.colors.textSecondary, modifier = Modifier.weight(0.6f))
    }
}
