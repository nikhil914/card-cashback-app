package com.nikhil914.cashback.app.ui.design

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** A 1 dp dashed outline, used for estimates and unverified rules. */
fun Modifier.dashedBorder(color: Color, radius: Dp, width: Dp = 1.dp): Modifier = drawBehind {
    val stroke = width.toPx()
    drawRoundRect(
        color = color,
        topLeft = Offset(stroke / 2, stroke / 2),
        size = size.copy(width = size.width - stroke, height = size.height - stroke),
        cornerRadius = CornerRadius(radius.toPx()),
        style = Stroke(width = stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
    )
}

/** Surface step plus a 1 dp lighter top edge. No shadow. */
@Composable
fun Modifier.cbSurface(level: Int = 1): Modifier {
    val c = Cb.colors
    val bg = when (level) {
        2 -> c.surface2
        3 -> c.surface3
        else -> c.surface1
    }
    val edge = c.topBorder
    return this.clip(Shapes.card).background(bg).drawWithContent {
        drawContent()
        drawLine(edge, Offset(0f, 0.5f), Offset(size.width, 0.5f), strokeWidth = 1.dp.toPx())
    }
}

@Composable
fun CbCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    level: Int = 1,
    padding: PaddingValues = PaddingValues(Space.l),
    content: @Composable ColumnScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    var m = modifier.fillMaxWidth()
    if (onClick != null) m = m.pressScale(interaction)
    m = m.cbSurface(level)
    if (onClick != null) m = m.clickable(interaction, indication = androidx.compose.material3.ripple(), onClickLabel = onClickLabel, onClick = onClick)
    Column(m.padding(padding), content = content)
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().padding(top = Space.xl, bottom = Space.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text, style = CbType.label, color = Cb.colors.textSecondary, modifier = Modifier.weight(1f).semantics { heading() })
        if (action != null && onAction != null) TextLink(action, onAction)
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val interaction = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = Shapes.button,
        interactionSource = interaction,
        colors = ButtonDefaults.buttonColors(containerColor = Cb.colors.action, contentColor = Cb.colors.onAction),
        modifier = modifier.heightIn(min = 48.dp).pressScale(interaction),
    ) { Text(text, style = CbType.bodyStrong) }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = Shapes.button,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Cb.colors.action),
        border = androidx.compose.foundation.BorderStroke(1.dp, Cb.colors.outline),
        modifier = modifier.heightIn(min = 48.dp),
    ) { Text(text, style = CbType.bodyStrong) }
}

@Composable
fun TextLink(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Cb.colors.action) {
    TextButton(onClick = onClick, modifier = modifier.heightIn(min = 48.dp), shape = Shapes.button) {
        Text(text, style = CbType.label, color = color)
    }
}

@Composable
fun ButtonRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(modifier.padding(top = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.s), verticalAlignment = Alignment.CenterVertically, content = content)
}

/** Screen title row with optional trailing actions. */
@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().padding(top = Space.l, bottom = Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = CbType.headline, color = Cb.colors.textPrimary, modifier = Modifier.weight(1f).semantics { heading() })
        actions()
    }
}
