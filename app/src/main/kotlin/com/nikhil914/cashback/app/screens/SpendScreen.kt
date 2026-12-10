package com.nikhil914.cashback.app.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.nikhil914.cashback.app.LocalAppActions
import com.nikhil914.cashback.app.R
import com.nikhil914.cashback.app.Routes
import com.nikhil914.cashback.app.ui.AmountField
import com.nikhil914.cashback.app.ui.DAY_FMT
import com.nikhil914.cashback.app.ui.SwitchRow
import com.nikhil914.cashback.app.ui.TextInput
import com.nikhil914.cashback.app.ui.label
import com.nikhil914.cashback.app.ui.design.AmountInput
import com.nikhil914.cashback.app.ui.design.ButtonRow
import com.nikhil914.cashback.app.ui.design.Cb
import com.nikhil914.cashback.app.ui.design.CbCard
import com.nikhil914.cashback.app.ui.design.CbFilterChip
import com.nikhil914.cashback.app.ui.design.CbSheet
import com.nikhil914.cashback.app.ui.design.CbType
import com.nikhil914.cashback.app.ui.design.CardChip
import com.nikhil914.cashback.app.ui.design.ChipCard
import com.nikhil914.cashback.app.ui.design.ChipSize
import com.nikhil914.cashback.app.ui.design.EmptyState
import com.nikhil914.cashback.app.ui.design.LocalConfirm
import com.nikhil914.cashback.app.ui.design.Meaning
import com.nikhil914.cashback.app.ui.design.MoneyMode
import com.nikhil914.cashback.app.ui.design.MoneyText
import com.nikhil914.cashback.app.ui.design.Pill
import com.nikhil914.cashback.app.ui.design.PrimaryButton
import com.nikhil914.cashback.app.ui.design.ScreenTitle
import com.nikhil914.cashback.app.ui.design.SecondaryButton
import com.nikhil914.cashback.app.ui.design.SelectField
import com.nikhil914.cashback.app.ui.design.SkeletonRow
import com.nikhil914.cashback.app.ui.design.Space
import com.nikhil914.cashback.app.ui.design.StatusPill
import com.nikhil914.cashback.app.ui.design.PillStatus
import com.nikhil914.cashback.app.ui.design.TextLink
import com.nikhil914.cashback.app.ui.design.chip
import com.nikhil914.cashback.app.ui.design.icon
import com.nikhil914.cashback.app.ui.design.moneyString
import com.nikhil914.cashback.app.ui.design.typedAmount
import com.nikhil914.cashback.data.db.TransactionEntity
import com.nikhil914.cashback.engine.Advisor
import com.nikhil914.cashback.engine.Money
import com.nikhil914.cashback.engine.model.Category
import com.nikhil914.cashback.engine.model.Region
import com.nikhil914.cashback.parser.Amounts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

private val TYPES = listOf("PURCHASE", "REFUND", "AUTH_HOLD", "FEE")
private val SOURCES = listOf("SMS", "NOTIFICATION", "MANUAL", "STATEMENT")

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SpendScreen(nav: NavHostController, vm: AppViewModel = hiltViewModel()) {
    val txns by vm.recentTransactions.collectAsStateWithLifecycle(null)
    val cards by vm.cards.collectAsStateWithLifecycle(emptyList())
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    val reviewMessages by vm.reviewMessages.collectAsStateWithLifecycle(emptyList())
    val actions = LocalAppActions.current
    var cardFilter by rememberSaveable { mutableStateOf<Long?>(null) }
    var catFilter by rememberSaveable { mutableStateOf<Category?>(null) }
    var sourceFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var reviewOnly by rememberSaveable { mutableStateOf(false) }
    var sheet by rememberSaveable { mutableStateOf<String?>(null) }

    val all = txns
    val chips = cards.associate { it.id to it.chip() }
    val cashback by produceState(emptyMap<Long, RowCashback>(), snap, all) {
        val s = snap ?: return@produceState
        val list = all ?: return@produceState
        value = withContext(Dispatchers.Default) { rowCashback(s, list) }
    }
    val review = all.orEmpty().filter { it.needsAttention() }
    val shown = all.orEmpty().filter {
        (cardFilter == null || it.userCardId == cardFilter) &&
            (catFilter == null || it.categoryOrOther() == catFilter) &&
            (sourceFilter == null || it.source == sourceFilter) &&
            (!reviewOnly || it.needsAttention())
    }
    val grouped = shown.groupBy { it.localDate() }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = Space.screen, end = Space.screen, bottom = 96.dp)) {
            item(key = "title") { ScreenTitle(stringResource(R.string.tab_spend)) }
            if (all == null) {
                item(key = "loading") { repeat(6) { SkeletonRow() } }
                return@LazyColumn
            }
            if (review.isNotEmpty()) {
                item(key = "review") { ReviewQueue(review, chips, onConfirm = { vm.confirmTransaction(it) }, onEdit = { nav.navigate(Routes.txn(it.id)) }) }
            }
            if (reviewMessages.isNotEmpty()) {
                item(key = "unread") {
                    TextLink(pluralStringResource(R.plurals.unread_messages, reviewMessages.size, reviewMessages.size), { nav.navigate(Routes.REVIEW) })
                }
            }
            item(key = "filters") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.s), modifier = Modifier.padding(vertical = Space.s)) {
                    item { CbFilterChip(reviewOnly, stringResource(R.string.needs_review), { reviewOnly = !reviewOnly }) }
                    item { CbFilterChip(cardFilter != null, cardFilter?.let { chips[it]?.name } ?: stringResource(R.string.filter_card), { sheet = "card" }) }
                    item { CbFilterChip(catFilter != null, catFilter?.label() ?: stringResource(R.string.filter_category), { sheet = "category" }) }
                    item { CbFilterChip(sourceFilter != null, sourceFilter?.lowercase()?.replaceFirstChar { it.uppercase() } ?: stringResource(R.string.filter_source), { sheet = "source" }) }
                }
            }
            if (shown.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        Icons.Filled.Receipt,
                        stringResource(if (all.isEmpty()) R.string.empty_spend_title else R.string.empty_filter_title),
                        stringResource(if (all.isEmpty()) R.string.empty_spend_body else R.string.empty_filter_body),
                        action = if (all.isEmpty()) stringResource(R.string.add_spend) else null,
                        onAction = { actions.quickAdd = true },
                    )
                }
            }
            grouped.forEach { (day, list) ->
                stickyHeader(key = "d$day") { DayHeader(day, list) }
                items(list, key = { it.id }) { t -> TxnRow(t, chips[t.userCardId], cashback[t.id]) { nav.navigate(Routes.txn(t.id)) } }
            }
        }
        FloatingActionButton(
            onClick = { actions.quickAdd = true },
            containerColor = Cb.colors.action,
            contentColor = Cb.colors.onAction,
            modifier = Modifier.align(Alignment.BottomEnd).padding(Space.l),
        ) { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.add_spend)) }
    }

    when (sheet) {
        "card" -> FilterSheet(stringResource(R.string.filter_card), listOf<Pair<Long?, String>>(null to stringResource(R.string.all)) + cards.map { it.id to it.nickname }, cardFilter, { cardFilter = it }) { sheet = null }
        "category" -> FilterSheet(stringResource(R.string.filter_category), listOf<Pair<Category?, String>>(null to stringResource(R.string.all)) + Category.entries.map { it to it.label() }, catFilter, { catFilter = it }) { sheet = null }
        "source" -> FilterSheet(stringResource(R.string.filter_source), listOf<Pair<String?, String>>(null to stringResource(R.string.all)) + SOURCES.map { it to it.lowercase().replaceFirstChar { c -> c.uppercase() } }, sourceFilter, { sourceFilter = it }) { sheet = null }
    }
    if (actions.quickAdd) QuickAddSheet(vm) { actions.quickAdd = false }
}

@Composable
private fun <T> FilterSheet(title: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, onDismiss: () -> Unit) {
    CbSheet(title = title, onDismiss = onDismiss) {
        options.forEach { (v, text) ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { onSelect(v); onDismiss() }.padding(horizontal = Space.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text, style = CbType.body, color = Cb.colors.textPrimary, modifier = Modifier.weight(1f))
                if (v == selected) Icon(Icons.Filled.Check, contentDescription = stringResource(R.string.selected), tint = Cb.colors.action)
            }
        }
    }
}

@Composable
private fun DayHeader(day: LocalDate, list: List<TransactionEntity>) {
    val total = sumMoney(list.filter { it.type == "PURCHASE" || it.type == "REFUND" }.map { Money.fromFils(it.amountFils) })
    Row(
        Modifier.fillMaxWidth().background(Cb.colors.background).padding(top = Space.m, bottom = Space.xs).semantics(mergeDescendants = true) { heading() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(day.format(DAY_FMT), style = CbType.label, color = Cb.colors.textSecondary, modifier = Modifier.weight(1f))
        MoneyText(total, style = CbType.label, mode = MoneyMode.WHOLE, meaning = Meaning.SECONDARY)
    }
}

@Composable
private fun TxnRow(t: TransactionEntity, card: ChipCard?, cb: RowCashback?, onClick: () -> Unit) {
    val hold = t.type == "AUTH_HOLD"
    val cat = t.categoryOrOther()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(onClickLabel = stringResource(R.string.edit), onClick = onClick)
            .padding(vertical = Space.s).alpha(if (hold) 0.6f else 1f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(Cb.colors.surface2), contentAlignment = Alignment.Center) {
            Icon(cat.icon(), contentDescription = cat.label(), tint = Cb.colors.textSecondary, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(Space.m))
        Column(Modifier.weight(1f)) {
            Text(t.merchantName ?: t.merchantRaw ?: stringResource(R.string.unknown_merchant), style = CbType.bodyStrong, color = Cb.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                if (card != null) CardChip(card, ChipSize.SMALL) else Text(stringResource(R.string.no_card), style = CbType.caption, color = Cb.colors.unlock)
                if (hold) { Spacer(Modifier.width(6.dp)); Pill(stringResource(R.string.hold), Meaning.SECONDARY) }
                if (t.needsAttention()) { Spacer(Modifier.width(6.dp)); StatusPill(PillStatus.REVIEW) }
                if (t.type == "REFUND") { Spacer(Modifier.width(6.dp)); Pill(stringResource(R.string.refund), Meaning.EARNED) }
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            MoneyText(Money.fromFils(t.amountFils), style = CbType.bodyStrong, estimated = t.amountAedSource == "ESTIMATE")
            if (t.currency != "AED" && t.originalAmount != null) Text("${t.currency} ${t.originalAmount}", style = CbType.caption, color = Cb.colors.textSecondary)
            when (cb?.kind) {
                RowKind.EARNED -> MoneyText(cb.amount, style = CbType.caption, meaning = Meaning.EARNED, signed = true, estimated = cb.estimated)
                RowKind.CAPPED -> Text(stringResource(R.string.capped_word), style = CbType.caption, color = Cb.colors.capped)
                RowKind.EXCLUDED -> Text(stringResource(R.string.excluded_word), style = CbType.caption, color = Cb.colors.textSecondary)
                RowKind.BELOW_MIN -> Text(stringResource(R.string.below_minimum), style = CbType.caption, color = Cb.colors.unlock)
                else -> {}
            }
        }
    }
}

@Composable
private fun ReviewQueue(items: List<TransactionEntity>, chips: Map<Long, ChipCard>, onConfirm: (TransactionEntity) -> Unit, onEdit: (TransactionEntity) -> Unit) {
    val confirm = LocalConfirm.current
    val confirmedText = stringResource(R.string.transaction_confirmed)
    CbCard(level = 1, modifier = Modifier.padding(bottom = Space.m)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(pluralStringResource(R.plurals.to_review, items.size, items.size), style = CbType.title, color = Cb.colors.textPrimary, modifier = Modifier.weight(1f))
            StatusPill(PillStatus.REVIEW)
        }
        Text(stringResource(R.string.swipe_to_confirm), style = CbType.caption, color = Cb.colors.textSecondary, modifier = Modifier.padding(bottom = Space.s))
        val t = items.first()
        key(t.id) {
            val canConfirm = t.userCardId != null
            val doConfirm = {
                onConfirm(t)
                confirm.show("$confirmedText: ${moneyString(Money.fromFils(t.amountFils))}")
            }
            val state = rememberSwipeToDismissBoxState(confirmValueChange = { v ->
                if (v == SwipeToDismissBoxValue.StartToEnd && canConfirm) { doConfirm(); true } else false
            })
            val confirmLabel = stringResource(R.string.confirm)
            SwipeToDismissBox(
                state = state,
                enableDismissFromStartToEnd = canConfirm,
                enableDismissFromEndToStart = false,
                backgroundContent = {
                    Row(Modifier.fillMaxSize().clip(com.nikhil914.cashback.app.ui.design.Shapes.button).background(Cb.colors.earned.copy(alpha = 0.2f)).padding(horizontal = Space.l), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Check, contentDescription = null, tint = Cb.colors.earned)
                    }
                },
                modifier = Modifier.semantics {
                    if (canConfirm) customActions = listOf(CustomAccessibilityAction(confirmLabel) { doConfirm(); true })
                },
            ) {
                Row(
                    Modifier.fillMaxWidth().clip(com.nikhil914.cashback.app.ui.design.Shapes.button).background(Cb.colors.surface2)
                        .clickable { onEdit(t) }.padding(Space.m),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(t.merchantName ?: t.merchantRaw ?: stringResource(R.string.unknown_merchant), style = CbType.bodyStrong, color = Cb.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            chips[t.userCardId]?.let { CardChip(it, ChipSize.SMALL); Spacer(Modifier.width(6.dp)) }
                            Text(
                                if (canConfirm) t.categoryOrOther().label() else stringResource(R.string.pick_card_first),
                                style = CbType.caption,
                                color = if (canConfirm) Cb.colors.textSecondary else Cb.colors.unlock,
                            )
                        }
                    }
                    MoneyText(Money.fromFils(t.amountFils), style = CbType.bodyStrong)
                }
            }
            ButtonRow {
                if (canConfirm) PrimaryButton(confirmLabel, { doConfirm() })
                SecondaryButton(stringResource(R.string.edit), { onEdit(t) })
                if (items.size > 1) Text(stringResource(R.string.n_more, items.size - 1), style = CbType.caption, color = Cb.colors.textSecondary)
            }
        }
    }
}

@Composable
fun QuickAddSheet(vm: AppViewModel, onDismiss: () -> Unit) {
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    val cards by vm.cards.collectAsStateWithLifecycle(emptyList())
    val confirm = LocalConfirm.current
    var amount by rememberSaveable { mutableStateOf("") }
    var merchant by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf(Category.OTHER) }
    var cardId by rememberSaveable { mutableStateOf<Long?>(null) }
    var cardTouched by rememberSaveable { mutableStateOf(false) }
    val addedText = stringResource(R.string.spend_added)
    LaunchedEffect(category, snap, amount) {
        if (cardTouched) return@LaunchedEffect
        val s = snap ?: return@LaunchedEffect
        val value = typedAmount(amount) ?: HUNDRED
        cardId = Advisor.top(purchaseFor(category, value), s.usableHeld, s.offers, 1).firstOrNull()?.userCardId ?: cardId
    }
    CbSheet(
        title = stringResource(R.string.add_spend),
        onDismiss = onDismiss,
        primaryAction = stringResource(R.string.save),
        primaryEnabled = typedAmount(amount) != null,
        onPrimary = save@{
            val value = typedAmount(amount) ?: return@save
            val name = merchant.takeIf { it.isNotBlank() }?.let(vm::normaliseMerchant)
            vm.saveTransaction(
                TransactionEntity(
                    amountFils = Money.toFils(value), timestamp = System.currentTimeMillis(), source = "MANUAL", amountAedSource = "MANUAL",
                    merchantRaw = merchant.ifBlank { null }, merchantName = name, category = category.name,
                    region = if (category == Category.INTERNATIONAL) Region.INTERNATIONAL.name else Region.LOCAL.name, userCardId = cardId,
                ),
            )
            val cardName = cards.firstOrNull { it.id == cardId }?.nickname
            confirm.show(listOfNotNull(addedText + ":", moneyString(value), merchant.takeIf { it.isNotBlank() }?.let { "at $it" }, cardName?.let { "on $it" }).joinToString(" "))
            onDismiss()
        },
    ) {
        AmountInput(amount, { amount = it })
        TextInput(stringResource(R.string.merchant), merchant, {
            merchant = it
            if (it.length >= 3) vm.guessCategory(it).takeIf { c -> c != Category.OTHER }?.let { c -> category = c }
        })
        CategorySuggestions(vm, merchant, category) { category = it }
        SelectField(stringResource(R.string.filter_category), Category.entries.map { it to it.label() }, category, { category = it })
        SelectField(stringResource(R.string.filter_card), cards.map { it.id to it.nickname }, cardId, { cardId = it; cardTouched = true })
    }
}

@Composable
fun TransactionEditScreen(nav: NavHostController, id: Long, vm: AppViewModel = hiltViewModel()) {
    val cards by vm.cards.collectAsStateWithLifecycle(emptyList())
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    val confirm = LocalConfirm.current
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
    val confirmedText = stringResource(R.string.transaction_confirmed)

    LaunchedEffect(id) {
        if (id != 0L) {
            vm.transaction(id)?.let { t ->
                entity = t
                amount = Money.fromFils(t.amountFils).abs().toPlainString()
                merchant = t.merchantName ?: t.merchantRaw.orEmpty()
                category = t.categoryOrOther()
                region = runCatching { Region.valueOf(t.region) }.getOrDefault(Region.LOCAL)
                cardId = t.userCardId
                type = t.type
                excluded = t.excluded
            }
            loaded = true
        }
    }
    if (!loaded) {
        Column(Modifier.padding(Space.screen)) { repeat(4) { SkeletonRow() } }
        return
    }
    LaunchedEffect(category, snap, amount) {
        if (id == 0L && cardId == null) {
            val s = snap ?: return@LaunchedEffect
            val value = Amounts.parse(amount) ?: HUNDRED
            cardId = Advisor.top(purchaseFor(category, value), s.usableHeld, s.offers, 1).firstOrNull()?.userCardId
        }
    }
    val needsConfirm = entity?.needsAttention() == true

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.screen)) {
        ScreenTitle(stringResource(if (id == 0L) R.string.add_spend else R.string.transaction))
        entity?.merchantRaw?.let { Text(stringResource(R.string.from_message, it), style = CbType.caption, color = Cb.colors.textSecondary) }
        entity?.let { Text(it.localDate().format(com.nikhil914.cashback.app.ui.DATE_FMT), style = CbType.caption, color = Cb.colors.textSecondary) }
        Spacer(Modifier.height(Space.s))
        AmountField(stringResource(R.string.amount), amount, { amount = it })
        TextInput(stringResource(R.string.merchant), merchant, {
            merchant = it
            if (id == 0L && it.length >= 3) vm.guessCategory(it).takeIf { c -> c != Category.OTHER }?.let { c -> category = c }
        })
        CategorySuggestions(vm, merchant, category) { category = it }
        SelectField(stringResource(R.string.filter_card), cards.map { it.id to it.nickname }, cardId, { cardId = it })
        SelectField(stringResource(R.string.filter_category), Category.entries.map { it to it.label() }, category, { category = it })
        SelectField(stringResource(R.string.where), listOf(Region.LOCAL to stringResource(R.string.region_uae), Region.INTERNATIONAL to stringResource(R.string.region_abroad), Region.EU to stringResource(R.string.region_eu)), region, { region = it })
        SelectField(stringResource(R.string.type), TYPES.map { it to it.lowercase().replace('_', ' ').replaceFirstChar { c -> c.uppercase() } }, type, { type = it })
        SwitchRow(stringResource(R.string.exclude_from_cashback), excluded, { excluded = it })
        if (id != 0L) SwitchRow(stringResource(R.string.apply_to_merchant, merchant.ifBlank { stringResource(R.string.this_merchant) }), applyToMerchant, { applyToMerchant = it })
        ButtonRow(Modifier.padding(bottom = Space.xl)) {
            PrimaryButton(stringResource(if (needsConfirm) R.string.confirm else R.string.save), onClick = save@{
                val value = Amounts.parse(amount) ?: return@save
                val signed = if (type == "REFUND") value.negate() else value
                val name = merchant.takeIf { it.isNotBlank() }?.let(vm::normaliseMerchant)
                val base = entity ?: TransactionEntity(amountFils = 0, timestamp = System.currentTimeMillis(), source = "MANUAL", amountAedSource = "MANUAL")
                val old = entity
                val updated = base.copy(
                    amountFils = Money.toFils(signed),
                    amountAedSource = if (old != null && Money.toFils(signed) != old.amountFils) "MANUAL" else base.amountAedSource,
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
                if (id != 0L && applyToMerchant && name != null && old?.category != category.name) vm.fixCategory(name, category)
                if (needsConfirm) confirm.show("$confirmedText: ${moneyString(value)}")
                nav.popBackStack()
            })
            entity?.let { e -> SecondaryButton(stringResource(R.string.delete), { vm.deleteTransaction(e); nav.popBackStack() }) }
        }
    }
}

/** One-tap chips with the learner's three most likely categories for the merchant typed. */
@Composable
private fun CategorySuggestions(vm: AppViewModel, merchant: String, selected: Category, onPick: (Category) -> Unit) {
    if (merchant.length < 3) return
    val alts = remember(merchant) { vm.categoryGuess(merchant).alternatives.filter { it != Category.OTHER } }
    if (alts.isEmpty()) return
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(Space.s), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.suggested_categories), style = CbType.caption, color = Cb.colors.textSecondary)
        alts.forEach { c -> CbFilterChip(c == selected, c.label(), { onPick(c) }) }
    }
}
