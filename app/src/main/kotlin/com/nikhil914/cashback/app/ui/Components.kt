package com.nikhil914.cashback.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.selection.toggleable
import com.nikhil914.cashback.app.ui.design.Cb
import com.nikhil914.cashback.app.ui.design.CbType
import com.nikhil914.cashback.app.ui.design.SectionHeader
import com.nikhil914.cashback.app.ui.design.Shapes
import com.nikhil914.cashback.app.ui.design.Space
import com.nikhil914.cashback.engine.model.Category
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

val DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH)
val SHORT_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
val DAY_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)

fun LocalDate.fmt(): String = format(DATE_FMT)
fun LocalDate.short(): String = format(SHORT_DATE)

fun Category.label(): String = when (this) {
    Category.INTERNATIONAL -> "International"
    Category.SALIK_TRANSPORT -> "Salik and transport"
    Category.STREAMING_AI -> "Streaming and AI"
    Category.EWALLET -> "E-wallet"
    Category.TRAVEL_AIR -> "Flights"
    Category.TRAVEL_HOTEL -> "Hotels"
    else -> name.lowercase().replaceFirstChar { it.uppercase() }
}

/** Short label for tiles and chips. */
fun Category.tileLabel(): String = when (this) {
    Category.INTERNATIONAL -> "Abroad"
    Category.SALIK_TRANSPORT -> "Transport"
    Category.STREAMING_AI -> "Streaming"
    else -> label()
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) = SectionHeader(text, modifier)

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Cb.colors.action,
    unfocusedBorderColor = Cb.colors.outline,
    focusedLabelColor = Cb.colors.action,
    unfocusedLabelColor = Cb.colors.textSecondary,
    focusedContainerColor = Cb.colors.surface1,
    unfocusedContainerColor = Cb.colors.surface1,
    cursorColor = Cb.colors.action,
)

@Composable
fun AmountField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onChange(v.filter { it.isDigit() || it == '.' || it == ',' }) },
        label = { Text(label) },
        prefix = { Text("AED ", style = CbType.label, color = Cb.colors.textSecondary) },
        singleLine = true,
        shape = Shapes.button,
        colors = fieldColors(),
        textStyle = CbType.body.copy(fontFeatureSettings = com.nikhil914.cashback.app.ui.design.TABULAR, color = Cb.colors.textPrimary),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier.fillMaxWidth().padding(vertical = Space.xs),
    )
}

@Composable
fun NumberField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onChange(v.filter { it.isDigit() }.take(4)) },
        label = { Text(label) },
        singleLine = true,
        shape = Shapes.button,
        colors = fieldColors(),
        textStyle = CbType.body.copy(color = Cb.colors.textPrimary),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier.fillMaxWidth().padding(vertical = Space.xs),
    )
}

@Composable
fun TextInput(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, singleLine: Boolean = true) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = singleLine,
        shape = Shapes.button,
        colors = fieldColors(),
        textStyle = CbType.body.copy(color = Cb.colors.textPrimary),
        modifier = modifier.fillMaxWidth().padding(vertical = Space.xs),
    )
}

@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, caption: String? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        androidx.compose.foundation.layout.Column(Modifier.weight(1f).padding(end = Space.m)) {
            Text(label, style = CbType.body, color = Cb.colors.textPrimary)
            caption?.let { Text(it, style = CbType.caption, color = Cb.colors.textSecondary) }
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedTrackColor = Cb.colors.action,
                checkedThumbColor = Cb.colors.onAction,
                uncheckedTrackColor = Cb.colors.surface3,
                uncheckedThumbColor = Cb.colors.textSecondary,
                uncheckedBorderColor = Cb.colors.outline,
            ),
        )
    }
}

@Composable
fun KeyValue(key: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(key, style = CbType.body, color = Cb.colors.textSecondary, modifier = Modifier.weight(1f))
        Text(value, style = CbType.bodyStrong, color = Cb.colors.textPrimary)
    }
}

@Composable
fun KeyValue(key: String, value: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(key, style = CbType.body, color = Cb.colors.textSecondary, modifier = Modifier.weight(1f))
        value()
    }
}
