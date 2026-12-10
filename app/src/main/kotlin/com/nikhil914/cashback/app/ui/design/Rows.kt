package com.nikhil914.cashback.app.ui.design

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Hotel
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.LocalGroceryStore
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nikhil914.cashback.app.R
import com.nikhil914.cashback.app.ui.tileLabel
import com.nikhil914.cashback.engine.model.Category

fun Category.icon(): ImageVector = when (this) {
    Category.DINING -> Icons.Filled.Restaurant
    Category.GROCERY -> Icons.Filled.LocalGroceryStore
    Category.FUEL -> Icons.Filled.LocalGasStation
    Category.ONLINE -> Icons.Filled.ShoppingBag
    Category.INTERNATIONAL -> Icons.Filled.Public
    Category.SALIK_TRANSPORT -> Icons.Filled.DirectionsCar
    Category.STREAMING_AI -> Icons.Filled.Subscriptions
    Category.EWALLET -> Icons.Filled.AccountBalanceWallet
    Category.FASHION -> Icons.Filled.Checkroom
    Category.ELECTRONICS -> Icons.Filled.Devices
    Category.ENTERTAINMENT -> Icons.Filled.Movie
    Category.TRAVEL_AIR -> Icons.Filled.Flight
    Category.TRAVEL_HOTEL -> Icons.Filled.Hotel
    Category.EDUCATION -> Icons.Filled.School
    Category.UTILITIES -> Icons.Filled.Bolt
    Category.TELECOM -> Icons.Filled.PhoneAndroid
    Category.GOVERNMENT -> Icons.Filled.AccountBalance
    Category.INSURANCE -> Icons.Filled.Shield
    Category.RENT -> Icons.Filled.Home
    Category.CHARITY -> Icons.Filled.Favorite
    Category.AUTO -> Icons.Filled.Build
    Category.OTHER -> Icons.Filled.Category
}

enum class PillStatus(val label: Int, val meaning: Meaning, val icon: ImageVector) {
    UNLOCK(R.string.pill_unlock, Meaning.UNLOCK, Icons.Filled.Lock),
    EARNING(R.string.pill_earning, Meaning.EARNED, Icons.AutoMirrored.Filled.TrendingUp),
    CAPPED(R.string.pill_capped, Meaning.CAPPED, Icons.Filled.Block),
    CONFIRM_RULES(R.string.pill_confirm_rules, Meaning.UNLOCK, Icons.Filled.Info),
    DUE(R.string.pill_due, Meaning.RISK, Icons.Filled.Schedule),
    PAID(R.string.pill_paid, Meaning.EARNED, Icons.Filled.CheckCircle),
    OFFER(R.string.pill_offer, Meaning.OFFER, Icons.Filled.LocalOffer),
    REVIEW(R.string.pill_review, Meaning.ACTION, Icons.Filled.Edit),
}

/** Icon, word and colour together, so the status reads without colour. */
@Composable
fun StatusPill(status: PillStatus, modifier: Modifier = Modifier, text: String? = null) {
    Pill(text ?: stringResource(status.label), status.meaning, modifier, status.icon)
}

@Composable
fun Pill(text: String, meaning: Meaning, modifier: Modifier = Modifier, icon: ImageVector? = null, dashed: Boolean = false) {
    val color = meaning.color()
    val bg = if (dashed) Modifier.dashedBorder(color, 12.dp) else Modifier.clip(Shapes.pill).background(color.copy(alpha = 0.14f))
    Row(
        modifier.then(bg).padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(12.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(text, style = CbType.caption, color = color, maxLines = 1)
    }
}

/** One line that needs the user: leading icon in the role colour, sentence, chevron. */
@Composable
fun AttentionRow(meaning: Meaning, icon: ImageVector, text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val color = meaning.color()
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(Shapes.button)
            .background(Cb.colors.surface1)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Space.m, vertical = Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
        }
        Text(text, style = CbType.body, color = Cb.colors.textPrimary, modifier = Modifier.weight(1f).padding(horizontal = Space.m))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Cb.colors.textSecondary)
    }
}

/** A Pay with tile: category, best card chip, rate and a dot when the best card changed. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CategoryTile(
    category: Category,
    bestCard: ChipCard?,
    rate: String?,
    changed: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val label = category.tileLabel()
    val noCard = stringResource(R.string.no_card)
    val changedText = stringResource(R.string.best_card_changed)
    val desc = buildString {
        append(label).append(": ")
        append(bestCard?.name ?: noCard)
        rate?.let { append(", ").append(it) }
        if (changed) append(", ").append(changedText)
    }
    Column(
        modifier
            .pressScale(interaction)
            .cbSurface(1)
            .combinedClickable(
                interactionSource = interaction,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick,
                onLongClick = onLongClick,
                onLongClickLabel = stringResource(R.string.change_category),
            )
            .clearAndSetSemantics { contentDescription = desc }
            .padding(Space.m)
            .heightIn(min = 96.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(category.icon(), contentDescription = null, tint = Cb.colors.textSecondary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, style = CbType.label, color = Cb.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (changed) Box(Modifier.size(8.dp).clip(CircleShape).background(Cb.colors.action))
        }
        Spacer(Modifier.height(Space.s))
        if (bestCard != null) {
            CardChip(bestCard, ChipSize.MEDIUM)
            Spacer(Modifier.height(6.dp))
            Text(rate ?: "", style = CbType.title.copy(fontFeatureSettings = TABULAR), color = Cb.colors.earned)
        } else {
            Text(noCard, style = CbType.caption, color = Cb.colors.textSecondary)
        }
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, body: String, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null) {
    Column(
        modifier.fillMaxWidth().padding(vertical = Space.xl, horizontal = Space.l),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(56.dp).clip(CircleShape).background(Cb.colors.surface2), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = Cb.colors.textSecondary)
        }
        Spacer(Modifier.height(Space.m))
        Text(title, style = CbType.title, color = Cb.colors.textPrimary)
        Spacer(Modifier.height(Space.xs))
        Text(body, style = CbType.body, color = Cb.colors.textSecondary, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (action != null && onAction != null) {
            Spacer(Modifier.height(Space.m))
            PrimaryButton(action, onAction)
        }
    }
}

/** Static placeholder row; no shimmer so a loading screen draws no extra frames. */
@Composable
fun SkeletonRow(modifier: Modifier = Modifier) {
    val c = Cb.colors.surface2
    Row(modifier.fillMaxWidth().padding(vertical = Space.s).semantics { contentDescription = "Loading" }, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(c))
        Column(Modifier.weight(1f).padding(horizontal = Space.m), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.fillMaxWidth(0.6f).height(12.dp).clip(Shapes.pill).background(c))
            Box(Modifier.fillMaxWidth(0.35f).height(10.dp).clip(Shapes.pill).background(c))
        }
        Box(Modifier.width(64.dp).height(14.dp).clip(Shapes.pill).background(c))
    }
}

/** Round avatar with the first letter, for merchants. */
@Composable
fun InitialAvatar(name: String, color: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(40.dp).clip(CircleShape).background(color.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
        Text(name.trim().take(1).uppercase(), style = CbType.bodyStrong, color = color)
    }
}
