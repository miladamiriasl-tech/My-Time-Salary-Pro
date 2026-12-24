package com.example.core.design

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.example.R

/**
 * Spatial UI & Glassmorphism palette matching the My Time & Salary Pro 16-screen showcase.
 */
object ClayPalette {
    // Core accents (luminous cyan/teal + electric spatial blue)
    val CyanGlow = Color(0xFF22D3EE)
    val DeepBlue = Color(0xFF2563EB)
    val ElectricBlue = Color(0xFF3B82F6)
    val RoyalBlue = Color(0xFF1D4ED8)
    val LightBlue = Color(0xFF93C5FD)

    // Spatial Dark canvas & translucent frosted-glass surfaces (matte glass finish)
    val DarkBackground = Color(0xFF050A13)
    val DarkBackgroundEnd = Color(0xFF0D1A2C)
    val DarkSurface = Color(0xD1192C45)           // matte frosted glass fill (~82% opacity)
    val DarkSurfaceSolid = Color(0xFF0E1B2F)
    val DarkSecondarySurface = Color(0xB3203854)
    val DarkPrimary = Color(0xFF2563EB)
    val DarkBorderGlow = Color(0x4093C5FD)        // crisp frosted rim highlight (~25% opacity)

    // Light Spatial Frost variant (for users who switch to Light mode)
    val LightBackground = Color(0xFFEAF2FA)
    val LightBackgroundEnd = Color(0xFFD9E7F5)
    val LightSurface = Color(0xE8FFFFFF)
    val LightSecondarySurface = Color(0xC4DEEBF8)
    val LightBorderGlow = Color(0xD9FFFFFF)

    // Semantic accents
    val Teal = Color(0xFF14B8A6)
    val Green = Color(0xFF22C55E)
    val Mint = Color(0xFF34D399)
    val Orange = Color(0xFFF59E0B)
    val Red = Color(0xFFF43F5E)
    val Purple = Color(0xFF8B5CF6)
    val Indigo = Color(0xFF6366F1)

    // Text
    val SlateText = Color(0xFF0B1626)
    val SlateMuted = Color(0xFF52667E)
    val DarkText = Color(0xFFF1F7FF)
    val DarkMuted = Color(0xFF8BA4BE)
}

@Immutable
data class ClayColors(
    val isDark: Boolean,
    val primary: Color,
    val primaryStrong: Color,
    val primarySoft: Color,
    val cyan: Color,
    val background: Color,
    val backgroundEnd: Color,
    val surface: Color,
    val secondarySurface: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val innerHighlight: Color,
    val glassBorder: Color,
    val outerShadowDark: Color,
    val ambientGlowTeal: Color,
    val ambientGlowBlue: Color,
    val teal: Color,
    val green: Color,
    val orange: Color,
    val red: Color,
    val purple: Color,
    val neutralGray: Color
)

val LightClayColors = ClayColors(
    isDark = false,
    primary = ClayPalette.DeepBlue,
    primaryStrong = ClayPalette.RoyalBlue,
    primarySoft = ClayPalette.LightBlue,
    cyan = Color(0xFF0891B2),
    background = ClayPalette.LightBackground,
    backgroundEnd = ClayPalette.LightBackgroundEnd,
    surface = ClayPalette.LightSurface,
    secondarySurface = ClayPalette.LightSecondarySurface,
    textPrimary = ClayPalette.SlateText,
    textSecondary = ClayPalette.SlateMuted,
    innerHighlight = Color.White.copy(alpha = 0.92f),
    glassBorder = ClayPalette.LightBorderGlow,
    outerShadowDark = Color(0xFF1E3A5F).copy(alpha = 0.16f),
    ambientGlowTeal = ClayPalette.Teal.copy(alpha = 0.13f),
    ambientGlowBlue = ClayPalette.ElectricBlue.copy(alpha = 0.12f),
    teal = Color(0xFF0D9488),
    green = Color(0xFF16A34A),
    orange = Color(0xFFD97706),
    red = ClayPalette.Red,
    purple = ClayPalette.Purple,
    neutralGray = Color(0xFF64748B)
)

val DarkClayColors = ClayColors(
    isDark = true,
    primary = ClayPalette.DarkPrimary,
    primaryStrong = ClayPalette.RoyalBlue,
    primarySoft = ClayPalette.CyanGlow.copy(alpha = 0.22f),
    cyan = ClayPalette.CyanGlow,
    background = ClayPalette.DarkBackground,
    backgroundEnd = ClayPalette.DarkBackgroundEnd,
    surface = ClayPalette.DarkSurface,
    secondarySurface = ClayPalette.DarkSecondarySurface,
    textPrimary = ClayPalette.DarkText,
    textSecondary = ClayPalette.DarkMuted,
    innerHighlight = Color(0xFF93C5FD).copy(alpha = 0.20f),
    glassBorder = ClayPalette.DarkBorderGlow,
    outerShadowDark = Color.Black.copy(alpha = 0.50f),
    ambientGlowTeal = ClayPalette.Teal.copy(alpha = 0.16f),
    ambientGlowBlue = ClayPalette.DeepBlue.copy(alpha = 0.18f),
    teal = ClayPalette.Teal,
    green = ClayPalette.Mint,
    orange = ClayPalette.Orange,
    red = ClayPalette.Red,
    purple = ClayPalette.Purple,
    neutralGray = Color(0xFF64748B)
)

val LocalClayColors = staticCompositionLocalOf { DarkClayColors }

val VazirmatnFontFamily = FontFamily(
    Font(R.font.vazirmatn, FontWeight.Normal),
    Font(R.font.vazirmatn, FontWeight.Medium),
    Font(R.font.vazirmatn, FontWeight.SemiBold),
    Font(R.font.vazirmatn, FontWeight.Bold)
)

val InterFontFamily = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold),
    Font(R.font.inter, FontWeight.Bold)
)

fun clayTypography(isPersian: Boolean): Typography {
    val family = if (isPersian) VazirmatnFontFamily else InterFontFamily
    return Typography(
        headlineMedium = TextStyle(fontFamily = family, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 30.sp),
        titleLarge = TextStyle(fontFamily = family, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 26.sp),
        titleMedium = TextStyle(fontFamily = family, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 24.sp),
        titleSmall = TextStyle(fontFamily = family, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
        bodyLarge = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp),
        bodyMedium = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 20.sp),
        labelLarge = TextStyle(fontFamily = family, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
        labelSmall = TextStyle(fontFamily = family, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 16.sp)
    )
}

fun parseHexColorOrDefault(hex: String, fallback: Color): Color = runCatching {
    Color(android.graphics.Color.parseColor(hex))
}.getOrDefault(fallback)

@Composable
fun MyTimeSalaryTheme(
    darkTheme: Boolean = true,
    isPersian: Boolean = true,
    accentHex: String = "#2B82FF",
    fontScaleMultiplier: Float = 1.0f,
    content: @Composable () -> Unit
) {
    val base = if (darkTheme) DarkClayColors else LightClayColors
    val accent = remember(accentHex, darkTheme) {
        parseHexColorOrDefault(accentHex, base.primary)
    }
    val clay = base.copy(primary = accent)

    val m3Scheme = if (darkTheme) {
        darkColorScheme(
            primary = clay.primary,
            secondary = clay.cyan,
            tertiary = clay.purple,
            background = clay.background,
            surface = ClayPalette.DarkSurfaceSolid,
            surfaceVariant = clay.secondarySurface,
            onPrimary = Color.White,
            onBackground = clay.textPrimary,
            onSurface = clay.textPrimary,
            onSurfaceVariant = clay.textSecondary,
            error = clay.red
        )
    } else {
        lightColorScheme(
            primary = clay.primary,
            secondary = clay.teal,
            tertiary = clay.purple,
            background = clay.background,
            surface = Color.White,
            surfaceVariant = clay.secondarySurface,
            onPrimary = Color.White,
            onBackground = clay.textPrimary,
            onSurface = clay.textPrimary,
            onSurfaceVariant = clay.textSecondary,
            error = clay.red
        )
    }

    val currentDensity = LocalDensity.current
    val scaledDensity = remember(currentDensity, fontScaleMultiplier) {
        Density(
            density = currentDensity.density,
            fontScale = currentDensity.fontScale * fontScaleMultiplier.coerceIn(0.85f, 1.35f)
        )
    }
    val layoutDir = if (isPersian) LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(
        LocalClayColors provides clay,
        LocalLayoutDirection provides layoutDir,
        LocalDensity provides scaledDensity
    ) {
        MaterialTheme(
            colorScheme = m3Scheme,
            typography = clayTypography(isPersian),
            content = content
        )
    }
}
