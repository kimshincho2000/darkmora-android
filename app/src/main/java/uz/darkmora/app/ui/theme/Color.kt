package uz.darkmora.app.ui.theme

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import uz.darkmora.app.data.AppSettings

// Global reactive theme & language state (persisted via UserSessionManager)
object AppThemeState {
    var isDark by mutableStateOf(true)
    var language by mutableStateOf("O'zbekcha")
}

fun tr(uz: String, en: String, ru: String): String {
    return when (AppThemeState.language) {
        "English" -> en
        "Русский" -> ru
        else -> uz
    }
}

data class DarkMoraColors(
    val isDark: Boolean,
    val bgPrimary: Color,
    val bgSurface: Color,
    val bgCard: Color,
    val cardBorder: Color,
    val dividerColor: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val iconTint: Color,
    val navBarBg: Color,
    val navOrbBg: Color,
    val navOrbIcon: Color,
    val navInactiveIcon: Color,
    val pillBg: Color,
    val pillActiveBg: Color,
    val pillActiveText: Color
)

val DarkPalette = DarkMoraColors(
    isDark = true,
    bgPrimary = Color(0xFF0A0B10),
    bgSurface = Color(0xFF12141E),
    bgCard = Color(0xFF171A26),
    cardBorder = Color(0x16FFFFFF),
    dividerColor = Color(0x14FFFFFF),
    textPrimary = Color(0xFFF8FAFC),
    textSecondary = Color(0xFF94A3B8),
    textMuted = Color(0xFF64748B),
    iconTint = Color(0xFFE2E8F0),
    navBarBg = Color(0xFF151824),
    navOrbBg = Color(0xFFFFFFFF),
    navOrbIcon = Color(0xFF0A0B10),
    navInactiveIcon = Color(0xFF737C94),
    pillBg = Color(0xFF171A26),
    pillActiveBg = Color(0xFFFFFFFF),
    pillActiveText = Color(0xFF0A0B10)
)

val LightPalette = DarkMoraColors(
    isDark = false,
    bgPrimary = Color(0xFFF6F7F9),
    bgSurface = Color(0xFFFFFFFF),
    bgCard = Color(0xFFFFFFFF),
    cardBorder = Color(0x14000000),
    dividerColor = Color(0x12000000),
    textPrimary = Color(0xFF111827),
    textSecondary = Color(0xFF6B7280),
    textMuted = Color(0xFF9CA3AF),
    iconTint = Color(0xFF1F2937),
    navBarBg = Color(0xFFFFFFFF),
    navOrbBg = Color(0xFF111827),
    navOrbIcon = Color(0xFFFFFFFF),
    navInactiveIcon = Color(0xFF9CA3AF),
    pillBg = Color(0xFFEEF0F4),
    pillActiveBg = Color(0xFF111827),
    pillActiveText = Color(0xFFFFFFFF)
)

val LocalAppColors = compositionLocalOf { DarkPalette }

// True black for OLED screens: the pixels stay off behind the content.
val PureBlackPalette = DarkPalette.copy(
    bgPrimary = Color(0xFF000000),
    bgSurface = Color(0xFF0B0C11),
    bgCard = Color(0xFF101219),
    navBarBg = Color(0xFF0B0C11),
    pillBg = Color(0xFF101219)
)

val CurrentPalette: DarkMoraColors
    get() = when {
        !AppThemeState.isDark -> LightPalette
        AppSettings.pureBlack -> PureBlackPalette
        else -> DarkPalette
    }

// Dynamic getters so all existing screens automatically adapt to the chosen theme
val BgDark: Color get() = CurrentPalette.bgPrimary
val BgSurface: Color get() = CurrentPalette.bgSurface
val BgCard: Color get() = CurrentPalette.bgCard
val CardBorder: Color get() = CurrentPalette.cardBorder
val DividerTone: Color get() = CurrentPalette.dividerColor

val TextPrimary: Color get() = CurrentPalette.textPrimary
val TextMuted: Color get() = CurrentPalette.textSecondary
val TextDim: Color get() = CurrentPalette.textMuted

val NavSurface: Color get() = CurrentPalette.navBarBg
val NavActiveOrb: Color get() = CurrentPalette.navOrbBg
val NavActiveIcon: Color get() = CurrentPalette.navOrbIcon
val NavInactiveIcon: Color get() = CurrentPalette.navInactiveIcon

/** Accent colours offered in Settings: main tone and its lighter glow. */
data class AccentPreset(val main: Color, val glow: Color)

val AccentPresets = listOf(
    AccentPreset(Color(0xFF3B82F6), Color(0xFF60A5FA)),
    AccentPreset(Color(0xFF8B5CF6), Color(0xFFA78BFA)),
    AccentPreset(Color(0xFFE11D48), Color(0xFFFB7185)),
    AccentPreset(Color(0xFFEA580C), Color(0xFFFB923C)),
    AccentPreset(Color(0xFF059669), Color(0xFF34D399)),
    AccentPreset(Color(0xFF0891B2), Color(0xFF22D3EE)),
    AccentPreset(Color(0xFFDB2777), Color(0xFFF472B6))
)

private val CurrentAccent: AccentPreset
    get() = AccentPresets.getOrElse(AppSettings.accentIndex) { AccentPresets[0] }

val PrimaryBlue: Color get() = CurrentAccent.main
val PrimaryGlow: Color get() = CurrentAccent.glow
val AccentViolet = Color(0xFF8B5CF6)
val RatingGold = Color(0xFFFBBF24)
val GreenOnline = Color(0xFF10B981)
val RedBadge = Color(0xFFEF4444)
