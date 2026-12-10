package com.nikhil914.cashback.app.ui.design

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nikhil914.cashback.data.db.UserCardEntity

/** What a card chip needs: name, short name, last 4 and identity colour. */
data class ChipCard(val id: Long, val name: String, val shortName: String, val last4: String?, val colour: Color)

data class CardPreset(val colour: Long, val shortName: String)

/** Defaults for the held cards; the colour can be changed on the card page. */
val CARD_PRESETS: Map<String, CardPreset> = mapOf(
    "fab-cashback-credit-card" to CardPreset(0xFF1E3A8A, "FAB CB"),
    "adcb-365-cashback-credit-card" to CardPreset(0xFFB91C1C, "365"),
    "adcb-traveller-credit-card" to CardPreset(0xFF0F766E, "TRVL"),
    "al-hilal-cashback-credit-card" to CardPreset(0xFF047857, "HLAL"),
    "enbd-duo-credit-card" to CardPreset(0xFF1F2937, "DUO"),
    "enbd-noon-one-credit-card" to CardPreset(0xFFCA8A04, "noon"),
    "rakbank-air-arabia-platinum-credit-card" to CardPreset(0xFFBE123C, "AirA"),
)

/** Choices in the card colour picker. */
val CARD_COLOURS: List<Long> = listOf(
    0xFF1E3A8A, 0xFFB91C1C, 0xFF0F766E, 0xFF047857, 0xFF1F2937, 0xFFCA8A04, 0xFFBE123C,
    0xFF7C3AED, 0xFF0369A1, 0xFF9D174D, 0xFF374151, 0xFFC2410C,
)

fun presetColour(catalogId: String?, seed: Long): Int =
    (CARD_PRESETS[catalogId]?.colour ?: CARD_COLOURS[(seed.mod(CARD_COLOURS.size.toLong())).toInt()]).toInt()

fun UserCardEntity.chip(): ChipCard {
    val preset = CARD_PRESETS[catalogCardId]
    val shown = if (this.colour != 0) Color(this.colour) else Color(presetColour(catalogCardId, id))
    val short = preset?.shortName ?: nickname.split(' ').firstOrNull { it.isNotBlank() }?.take(5) ?: bank.take(4)
    return ChipCard(id, nickname, short, last4, shown)
}

fun Color.contrastWith(other: Color): Double {
    val a = luminance() + 0.05
    val b = other.luminance() + 0.05
    return if (a > b) a / b else b / a
}

/** White or near-black, whichever reads better on [bg]. */
fun contentOn(bg: Color): Color {
    val light = Color.White
    val dark = Color(0xFF0B1220)
    return if (light.contrastWith(bg) >= dark.contrastWith(bg)) light else dark
}

enum class ChipSize(val width: androidx.compose.ui.unit.Dp) { SMALL(40.dp), MEDIUM(72.dp), LARGE(300.dp) }

@Composable
fun CardChip(card: ChipCard, size: ChipSize, modifier: Modifier = Modifier) {
    val fg = contentOn(card.colour)
    val desc = card.name + (card.last4?.let { " ending $it" } ?: "")
    Box(
        modifier
            .then(if (size == ChipSize.LARGE) Modifier else Modifier.width(size.width))
            .aspectRatio(1.586f)
            .clip(if (size == ChipSize.LARGE) Shapes.card else Shapes.cardChip)
            .background(card.colour)
            .semantics { contentDescription = desc },
    ) {
        val photo = rememberCardPhoto(card.id)
        if (photo != null) {
            Image(photo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else when (size) {
            ChipSize.SMALL -> Text(
                card.shortName,
                color = fg,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Clip,
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 2.dp),
            )
            ChipSize.MEDIUM -> Column(Modifier.fillMaxSize().padding(6.dp)) {
                Text(card.shortName, color = fg, style = CbType.caption, fontWeight = FontWeight.SemiBold, maxLines = 1)
                card.last4?.let { Text("•• $it", color = fg.copy(alpha = 0.85f), fontSize = 10.sp, maxLines = 1) }
            }
            ChipSize.LARGE -> Column(Modifier.fillMaxSize().padding(20.dp)) {
                Text(card.name, color = fg, style = CbType.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Box(Modifier.weight(1f))
                card.last4?.let { Text("•••• $it", color = fg, style = CbType.bodyStrong.copy(fontFeatureSettings = TABULAR)) }
            }
        }
    }
}

fun Color.argb(): Int = toArgb()
