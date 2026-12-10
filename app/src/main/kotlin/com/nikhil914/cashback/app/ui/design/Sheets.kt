package com.nikhil914.cashback.app.ui.design

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nikhil914.cashback.app.R
import com.nikhil914.cashback.app.ui.LocalReduceMotion
import kotlinx.coroutines.delay
import java.math.BigDecimal

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CbSheet(
    title: String,
    onDismiss: () -> Unit,
    primaryAction: String? = null,
    onPrimary: (() -> Unit)? = null,
    primaryEnabled: Boolean = true,
    skipPartiallyExpanded: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = skipPartiallyExpanded)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        shape = Shapes.sheet,
        containerColor = Cb.colors.surface1,
        contentColor = Cb.colors.textPrimary,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Space.screen).padding(bottom = Space.l).navigationBarsPadding(),
        ) {
            Text(title, style = CbType.title, color = Cb.colors.textPrimary, modifier = Modifier.padding(bottom = Space.m))
            content()
            if (primaryAction != null && onPrimary != null) {
                Spacer(Modifier.heightIn(min = Space.l))
                PrimaryButton(primaryAction, onPrimary, Modifier.fillMaxWidth(), enabled = primaryEnabled)
            }
        }
    }
}

/** Picks one option from a sheet. Replaces the old dropdown picker. */
@Composable
fun <T> SelectField(label: String, options: List<Pair<T, String>>, selected: T?, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    val current = options.firstOrNull { it.first == selected }?.second ?: stringResource(R.string.choose)
    Column(
        modifier
            .fillMaxWidth()
            .padding(vertical = Space.xs)
            .clip(Shapes.button)
            .background(Cb.colors.surface2)
            .clickable(role = Role.Button, onClickLabel = label) { open = true }
            .heightIn(min = 56.dp)
            .padding(horizontal = Space.m, vertical = Space.s),
    ) {
        Text(label, style = CbType.caption, color = Cb.colors.textSecondary)
        Text(current, style = CbType.body, color = Cb.colors.textPrimary, maxLines = 1)
    }
    if (open) {
        CbSheet(title = label, onDismiss = { open = false }) {
            options.forEach { (value, text) ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(Shapes.button)
                        .clickable(role = Role.RadioButton) { onSelect(value); open = false }
                        .padding(horizontal = Space.s),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text, style = CbType.body, color = Cb.colors.textPrimary, modifier = Modifier.weight(1f))
                    if (value == selected) Icon(Icons.Filled.Check, contentDescription = stringResource(R.string.selected), tint = Cb.colors.action)
                }
            }
        }
    }
}

@Composable
fun CbFilterChip(selected: Boolean, text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(text, style = CbType.label) },
        shape = Shapes.pill,
        modifier = modifier.heightIn(min = 48.dp),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = Cb.colors.surface2,
            labelColor = Cb.colors.textPrimary,
            selectedContainerColor = Cb.colors.action,
            selectedLabelColor = Cb.colors.onAction,
        ),
        border = null,
    )
}

/** Horizontal set of mutually exclusive chips. */
@Composable
fun <T> Segmented(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        options.forEach { (v, text) -> CbFilterChip(v == selected, text, { onSelect(v) }) }
    }
}

private val QUICK = listOf(50, 100, 250, 500, 1000)

/** "1234.5" shown as "1,234.5" while typing. */
fun groupTyped(raw: String): String {
    if (raw.isEmpty()) return "0"
    val parts = raw.split('.', limit = 2)
    val whole = parts[0].ifEmpty { "0" }.trimStart('0').ifEmpty { "0" }
    val grouped = whole.reversed().chunked(3).joinToString(",").reversed()
    return if (parts.size == 2) "$grouped.${parts[1]}" else grouped
}

/** Quick amount chips plus a decimal keypad. [value] is plain digits with an optional dot. */
@Composable
fun AmountInput(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val desc = "AED ${groupTyped(value)}"
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = Space.s).semantics { contentDescription = desc; liveRegion = LiveRegionMode.Polite },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.Bottom,
        ) {
            Text("AED ", style = CbType.title, color = Cb.colors.textSecondary)
            Text(groupTyped(value), style = CbType.display, color = Cb.colors.textPrimary, maxLines = 1)
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            items(QUICK) { q ->
                CbFilterChip(value == q.toString(), String.format(java.util.Locale.US, "%,d", q), { onChange(q.toString()) })
            }
        }
        Spacer(Modifier.size(Space.s))
        val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", ".", "0", "<")
        keys.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                row.forEach { k ->
                    val label = if (k == "<") stringResource(R.string.delete_digit) else k
                    Box(
                        Modifier.weight(1f).heightIn(min = 52.dp).padding(vertical = 3.dp).clip(Shapes.button)
                            .background(Cb.colors.surface2)
                            .clickable(role = Role.Button, onClickLabel = label) { onChange(applyKey(value, k)) }
                            .semantics { contentDescription = label },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (k == "<") {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = Cb.colors.textPrimary)
                        } else {
                            Text(k, style = CbType.title, color = Cb.colors.textPrimary, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}

fun applyKey(value: String, key: String): String = when (key) {
    "<" -> value.dropLast(1)
    "." -> if ('.' in value) value else (value.ifEmpty { "0" } + ".")
    else -> {
        val dot = value.indexOf('.')
        when {
            dot >= 0 && value.length - dot > 2 -> value
            value == "0" -> key
            value.replace(".", "").length >= 9 -> value
            else -> value + key
        }
    }
}

fun typedAmount(value: String): BigDecimal? = value.toBigDecimalOrNull()?.takeIf { it.signum() > 0 }

/** Shows one confirmation at a time at the bottom of the app. */
@Stable
class ConfirmState {
    var text by mutableStateOf<String?>(null)
        private set
    private var serial by mutableStateOf(0)
    val key: Int get() = serial

    fun show(message: String) {
        text = message
        serial++
    }

    fun clear() {
        text = null
    }
}

val LocalConfirm = staticCompositionLocalOf { ConfirmState() }

/** Snackbar-style confirmation with a tick and a light haptic. */
@Composable
fun ConfirmMoment(state: ConfirmState, modifier: Modifier = Modifier) {
    val haptic = LocalHapticFeedback.current
    val text = state.text
    LaunchedEffect(state.key) {
        if (state.text != null) {
            haptic.confirm()
            delay(2_500)
            state.clear()
        }
    }
    val reduce = LocalReduceMotion.current
    AnimatedVisibility(
        visible = text != null,
        enter = if (reduce) fadeIn(androidx.compose.animation.core.snap()) else fadeIn() + slideInVertically { it / 2 },
        exit = if (reduce) fadeOut(androidx.compose.animation.core.snap()) else fadeOut() + slideOutVertically { it / 2 },
        modifier = modifier,
    ) {
        ConfirmBar(text.orEmpty())
    }
}

@Composable
fun ConfirmBar(text: String, modifier: Modifier = Modifier) {
    Row(
        modifier
            .padding(Space.l)
            .fillMaxWidth()
            .clip(Shapes.button)
            .background(Cb.colors.surface3)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(horizontal = Space.l, vertical = Space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = Cb.colors.earned)
        Spacer(Modifier.width(Space.m))
        Text(text, style = CbType.body, color = Cb.colors.textPrimary)
    }
}
