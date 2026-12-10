package com.nikhil914.cashback.app.ui.design

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nikhil914.cashback.app.R

@Immutable
data class CbColors(
    val isDark: Boolean,
    val background: Color,
    val surface1: Color,
    val surface2: Color,
    val surface3: Color,
    val topBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val earned: Color,
    val unlock: Color,
    val capped: Color,
    val risk: Color,
    val action: Color,
    val onAction: Color,
    val offer: Color,
    val outline: Color,
)

val DarkCbColors = CbColors(
    isDark = true,
    background = Color(0xFF0B1220),
    surface1 = Color(0xFF121A2B),
    surface2 = Color(0xFF1A2438),
    surface3 = Color(0xFF23304A),
    topBorder = Color(0x0FFFFFFF),
    textPrimary = Color(0xFFE6EAF2),
    textSecondary = Color(0xFF9AA6BD),
    earned = Color(0xFF34D399),
    unlock = Color(0xFFF5B544),
    capped = Color(0xFF7C8BA5),
    risk = Color(0xFFF87171),
    action = Color(0xFF60A5FA),
    onAction = Color(0xFF0B1220),
    offer = Color(0xFFA78BFA),
    outline = Color(0xFF3A4763),
)

/** Semantic colours are darkened so text keeps 4.5:1 on white and #EEF2F7. */
val LightCbColors = CbColors(
    isDark = false,
    background = Color(0xFFF6F8FB),
    surface1 = Color(0xFFFFFFFF),
    surface2 = Color(0xFFEEF2F7),
    surface3 = Color(0xFFE3E9F1),
    topBorder = Color(0x0F0B1220),
    textPrimary = Color(0xFF0B1220),
    textSecondary = Color(0xFF4A5568),
    earned = Color(0xFF047857),
    unlock = Color(0xFF92400E),
    capped = Color(0xFF475569),
    risk = Color(0xFFB91C1C),
    action = Color(0xFF1D4ED8),
    onAction = Color(0xFFFFFFFF),
    offer = Color(0xFF6D28D9),
    outline = Color(0xFFC5CFDD),
)

val LocalCbColors = staticCompositionLocalOf { DarkCbColors }

object Cb {
    val colors: CbColors
        @Composable @ReadOnlyComposable get() = LocalCbColors.current
}

object Space {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
    val screen = 16.dp
    val betweenCards = 12.dp
}

object Shapes {
    val card = RoundedCornerShape(20.dp)
    val button = RoundedCornerShape(12.dp)
    val pill = RoundedCornerShape(percent = 50)
    val cardChip = RoundedCornerShape(6.dp)
    val sheet = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
}

val Inter = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold),
    Font(R.font.inter, FontWeight.Bold),
)

const val TABULAR = "tnum"

object CbType {
    val display = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 40.sp, lineHeight = 46.sp, fontFeatureSettings = TABULAR)
    val headline = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 30.sp)
    val title = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp)
    val body = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp)
    val bodyStrong = body.copy(fontWeight = FontWeight.Medium)
    val label = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp)
    val caption = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp)
}
