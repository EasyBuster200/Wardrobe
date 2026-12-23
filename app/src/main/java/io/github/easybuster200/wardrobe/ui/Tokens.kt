// Generated from design/tokens.json.
package io.github.easybuster200.wardrobe.ui

import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.easybuster200.wardrobe.R

data class GarmentColors(val mat: Color, val halo: Color, val rim: Color)

val LightColors = lightColorScheme(
    surface = Color(0xFFFAFAFA),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF4F4F4),
    surfaceContainer = Color(0xFFEFEFEF),
    surfaceContainerHigh = Color(0xFFE9E9E9),
    surfaceContainerHighest = Color(0xFFE3E3E3),
    onSurface = Color(0xFF1B1B1B),
    onSurfaceVariant = Color(0xFF474747),
    outline = Color(0xFF737373),
    outlineVariant = Color(0xFFC8C8C8),
    inverseSurface = Color(0xFF2F2F2F),
    inverseOnSurface = Color(0xFFF2F2F2),
    primary = Color(0xFF2A4C8F),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD9E3F8),
    onPrimaryContainer = Color(0xFF0E2654),
    inversePrimary = Color(0xFFAFC6F5),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    scrim = Color(0xFF000000),
    background = Color(0xFFFAFAFA),
    onBackground = Color(0xFF1B1B1B),
    secondary = Color(0xFF2A4C8F),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD9E3F8),
    onSecondaryContainer = Color(0xFF0E2654),
    tertiary = Color(0xFF2A4C8F),
    onTertiary = Color(0xFFFFFFFF),
)
val LightGarment = GarmentColors(Color(0xFFD8D8D8), Color(0x59000000), Color(0x24000000))

val DarkColors = darkColorScheme(
    surface = Color(0xFF121212),
    surfaceContainerLowest = Color(0xFF0D0D0D),
    surfaceContainerLow = Color(0xFF1A1A1A),
    surfaceContainer = Color(0xFF1F1F1F),
    surfaceContainerHigh = Color(0xFF292929),
    surfaceContainerHighest = Color(0xFF343434),
    onSurface = Color(0xFFE7E7E7),
    onSurfaceVariant = Color(0xFFC4C4C4),
    outline = Color(0xFF909090),
    outlineVariant = Color(0xFF474747),
    inverseSurface = Color(0xFFE7E7E7),
    inverseOnSurface = Color(0xFF2F2F2F),
    primary = Color(0xFFAFC6F5),
    onPrimary = Color(0xFF0E2654),
    primaryContainer = Color(0xFF28416F),
    onPrimaryContainer = Color(0xFFD9E3F8),
    inversePrimary = Color(0xFF2A4C8F),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
    scrim = Color(0xFF000000),
    background = Color(0xFF121212),
    onBackground = Color(0xFFE7E7E7),
    secondary = Color(0xFFAFC6F5),
    onSecondary = Color(0xFF0E2654),
    secondaryContainer = Color(0xFF28416F),
    onSecondaryContainer = Color(0xFFD9E3F8),
    tertiary = Color(0xFFAFC6F5),
    onTertiary = Color(0xFF0E2654),
)
val DarkGarment = GarmentColors(Color(0xFF505050), Color(0x80000000), Color(0x4DFFFFFF))

@OptIn(ExperimentalTextApi::class)
private fun family(res: Int) = FontFamily(
    listOf(400, 600, 700).map {
        Font(res, weight = FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
    }
)

private val Bricolage = family(R.font.bricolage_grotesque)
private val Instrument = family(R.font.instrument_sans)

private fun style(f: FontFamily, size: Int, line: Int, weight: Int, tracking: Double) = TextStyle(
    fontFamily = f, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight(weight), letterSpacing = tracking.sp,
)

val WardrobeType = Typography(
    displaySmall = style(Bricolage, 36, 40, 700, -0.5),
    headlineMedium = style(Bricolage, 28, 34, 700, -0.25),
    headlineSmall = style(Bricolage, 24, 30, 600, 0.0),
    titleLarge = style(Bricolage, 20, 26, 600, 0.0),
    titleMedium = style(Instrument, 16, 22, 600, 0.0),
    titleSmall = style(Instrument, 14, 20, 600, 0.0),
    bodyLarge = style(Instrument, 16, 24, 400, 0.0),
    bodyMedium = style(Instrument, 14, 20, 400, 0.0),
    bodySmall = style(Instrument, 12, 16, 400, 0.1),
    labelLarge = style(Instrument, 14, 20, 600, 0.1),
    labelMedium = style(Instrument, 12, 16, 600, 0.2),
    labelSmall = style(Instrument, 11, 16, 600, 0.2),
)

val WardrobeShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(28.dp),
)
