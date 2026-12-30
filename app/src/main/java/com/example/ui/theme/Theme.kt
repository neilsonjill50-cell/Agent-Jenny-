package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = SoftWhite,
    onPrimary = InkBlack,
    primaryContainer = Graphite,
    onPrimaryContainer = SoftWhite,
    secondary = SignalEmerald,
    onSecondary = InkBlack,
    secondaryContainer = SignalEmeraldSoftDark,
    onSecondaryContainer = SignalEmerald,
    tertiary = RiskAmber,
    onTertiary = InkBlack,
    tertiaryContainer = RiskAmberSoftDark,
    onTertiaryContainer = RiskAmber,
    error = GuardCrimson,
    onError = PureWhite,
    errorContainer = GuardCrimsonSoftDark,
    onErrorContainer = GuardCrimson,
    background = Obsidian,
    onBackground = SoftWhite,
    surface = Obsidian,
    onSurface = SoftWhite,
    surfaceVariant = Charcoal,
    onSurfaceVariant = MutedTextDark,
    surfaceContainerLowest = InkBlack,
    surfaceContainerLow = Color(0xFF141418),
    surfaceContainer = Charcoal,
    surfaceContainerHigh = Color(0xFF1F1F25),
    surfaceContainerHighest = Graphite,
    outline = SlateBorderDark,
    outlineVariant = Color(0xFF202027)
)

private val LightColorScheme = lightColorScheme(
    primary = InkBlack,
    onPrimary = PureWhite,
    primaryContainer = MistSurface,
    onPrimaryContainer = InkBlack,
    secondary = Color(0xFF059669),
    onSecondary = PureWhite,
    secondaryContainer = SignalEmeraldSoftLight,
    onSecondaryContainer = Color(0xFF065F46),
    tertiary = Color(0xFFD97706),
    onTertiary = PureWhite,
    tertiaryContainer = RiskAmberSoftLight,
    onTertiaryContainer = Color(0xFF92400E),
    error = Color(0xFFDC2626),
    onError = PureWhite,
    errorContainer = GuardCrimsonSoftLight,
    onErrorContainer = Color(0xFF991B1B),
    background = PaperWhite,
    onBackground = InkBlack,
    surface = PaperWhite,
    onSurface = InkBlack,
    surfaceVariant = MistSurface,
    onSurfaceVariant = MutedTextLight,
    surfaceContainerLowest = PureWhite,
    surfaceContainerLow = PureWhite,
    surfaceContainer = Color(0xFFF4F4F7),
    surfaceContainerHigh = Color(0xFFECECF1),
    surfaceContainerHighest = Color(0xFFE4E4EB),
    outline = HairlineLight,
    outlineVariant = Color(0xFFECECF2)
)

@Immutable
data class SemanticColors(
    val connected: Color,
    val connectedContainer: Color,
    val risk: Color,
    val riskContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val info: Color,
    val infoContainer: Color,
    val codeSurface: Color
)

private val DarkSemanticColors = SemanticColors(
    connected = SignalEmerald,
    connectedContainer = SignalEmeraldSoftDark,
    risk = RiskAmber,
    riskContainer = RiskAmberSoftDark,
    danger = GuardCrimson,
    dangerContainer = GuardCrimsonSoftDark,
    info = Color(0xFF818CF8),
    infoContainer = InfoSlateSoftDark,
    codeSurface = Color(0xFF09090C)
)

private val LightSemanticColors = SemanticColors(
    connected = Color(0xFF059669),
    connectedContainer = SignalEmeraldSoftLight,
    risk = Color(0xFFD97706),
    riskContainer = RiskAmberSoftLight,
    danger = Color(0xFFDC2626),
    dangerContainer = GuardCrimsonSoftLight,
    info = InfoSlate,
    infoContainer = InfoSlateSoftLight,
    codeSurface = Color(0xFFF2F2F6)
)

val LocalSemanticColors = staticCompositionLocalOf { LightSemanticColors }

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

enum class ThemeMode { SYSTEM, LIGHT, DARK }

@Composable
fun PhoneAgentTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(LocalSemanticColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
