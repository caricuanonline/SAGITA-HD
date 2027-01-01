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

@Immutable
data class SagitaClinicalColors(
    val zoneGreen: Color,
    val zoneGreenContainer: Color,
    val zoneGreenOnContainer: Color,
    val zoneYellow: Color,
    val zoneYellowContainer: Color,
    val zoneYellowOnContainer: Color,
    val zoneRed: Color,
    val zoneRedContainer: Color,
    val zoneRedOnContainer: Color,
    val floorOne: Color,
    val floorTwo: Color,
    val heroDeepTeal: Color,
    val heroVibrantCyan: Color
)

private val LightClinicalExtended = SagitaClinicalColors(
    zoneGreen = FluidZoneGreen,
    zoneGreenContainer = FluidZoneGreenContainer,
    zoneGreenOnContainer = FluidZoneGreenOnContainer,
    zoneYellow = FluidZoneYellow,
    zoneYellowContainer = FluidZoneYellowContainer,
    zoneYellowOnContainer = FluidZoneYellowOnContainer,
    zoneRed = FluidZoneRed,
    zoneRedContainer = FluidZoneRedContainer,
    zoneRedOnContainer = FluidZoneRedOnContainer,
    floorOne = FloorOneAccent,
    floorTwo = FloorTwoAccent,
    heroDeepTeal = ClinicalTealDeep,
    heroVibrantCyan = ClinicalCyanVibrant
)

private val DarkClinicalExtended = SagitaClinicalColors(
    zoneGreen = Color(0xFF4ADE80),
    zoneGreenContainer = Color(0xFF14532D),
    zoneGreenOnContainer = Color(0xFFDCFCE7),
    zoneYellow = Color(0xFFFBBF24),
    zoneYellowContainer = Color(0xFF78350F),
    zoneYellowOnContainer = Color(0xFFFEF3C7),
    zoneRed = Color(0xFFF87171),
    zoneRedContainer = Color(0xFF7F1D1D),
    zoneRedOnContainer = Color(0xFFFEE2E2),
    floorOne = Color(0xFF38BDF8),
    floorTwo = Color(0xFF2DD4BF),
    heroDeepTeal = Color(0xFF003844),
    heroVibrantCyan = Color(0xFF00ACC1)
)

val LocalSagitaClinicalColors = staticCompositionLocalOf { LightClinicalExtended }

private val SagitaLightColorScheme = lightColorScheme(
    primary = ClinicalTealPrimary,
    onPrimary = ClinicalSurfacePure,
    primaryContainer = ClinicalAquaTint,
    onPrimaryContainer = ClinicalTealDeep,
    secondary = ClinicalCyanVibrant,
    onSecondary = ClinicalSurfacePure,
    secondaryContainer = Color(0xFFCFF4F9),
    onSecondaryContainer = Color(0xFF003B45),
    tertiary = FloorTwoAccent,
    onTertiary = ClinicalSurfacePure,
    tertiaryContainer = Color(0xFFCCFBF1),
    onTertiaryContainer = Color(0xFF134E4A),
    background = ClinicalIceSurface,
    onBackground = ClinicalInkPrimary,
    surface = ClinicalSurfacePure,
    onSurface = ClinicalInkPrimary,
    surfaceVariant = ClinicalSurfaceVariant,
    onSurfaceVariant = ClinicalInkSecondary,
    outline = ClinicalOutline,
    outlineVariant = Color(0xFFC4DDE2),
    error = FluidZoneRed,
    onError = ClinicalSurfacePure,
    errorContainer = FluidZoneRedContainer,
    onErrorContainer = FluidZoneRedOnContainer
)

private val SagitaDarkColorScheme = darkColorScheme(
    primary = ClinicalDarkPrimary,
    onPrimary = ClinicalDarkOnPrimary,
    primaryContainer = ClinicalDarkPrimaryContainer,
    onPrimaryContainer = ClinicalDarkOnPrimaryContainer,
    secondary = ClinicalCyanLight,
    onSecondary = ClinicalDarkOnPrimary,
    secondaryContainer = Color(0xFF0C4854),
    onSecondaryContainer = ClinicalAquaTint,
    tertiary = Color(0xFF2DD4BF),
    onTertiary = Color(0xFF042F2E),
    background = ClinicalDarkBg,
    onBackground = ClinicalDarkText,
    surface = ClinicalDarkSurface,
    onSurface = ClinicalDarkText,
    surfaceVariant = ClinicalDarkSurfaceVariant,
    onSurfaceVariant = ClinicalDarkTextMuted,
    outline = Color(0xFF3E6873),
    outlineVariant = Color(0xFF1D434F),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color(0xFFFEE2E2)
)

val SagitaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun SagitaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) SagitaDarkColorScheme else SagitaLightColorScheme
    val clinicalColors = if (darkTheme) DarkClinicalExtended else LightClinicalExtended

    CompositionLocalProvider(LocalSagitaClinicalColors provides clinicalColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SagitaTypography,
            shapes = SagitaShapes,
            content = content
        )
    }
}
