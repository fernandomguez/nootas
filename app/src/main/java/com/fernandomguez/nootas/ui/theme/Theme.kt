package com.fernandomguez.nootas.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Tarjetas de 20 dp y campos de 12 dp; los controles son píldoras. */
private val GlassShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

/** «Glass negro»: cristal sobre fondo pastel con el negro como color principal. */
private val LightColors = lightColorScheme(
    primary = Color(0xFF131318),
    onPrimary = Color.White,
    primaryContainer = Color.White,
    onPrimaryContainer = Color(0xFF111116),
    secondary = Color(0xFF4A4A55),
    onSecondary = Color.White,
    secondaryContainer = Color.White,
    onSecondaryContainer = Color(0xFF111116),
    tertiary = Color(0xFF9A4600),
    onTertiary = Color.White,
    background = Color(0xFFE2E6F5),
    onBackground = Color(0xFF111116),
    surface = Color(0xFFF4F4FA),
    onSurface = Color(0xFF111116),
    surfaceVariant = Color(0xFFE6E7F1),
    onSurfaceVariant = Color(0xFF52525C),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFAFAFD),
    surfaceContainer = Color(0xFFF7F7FB),
    surfaceContainerHigh = Color(0xFFFDFDFF),
    surfaceContainerHighest = Color(0xFFEDEEF5),
    error = Color(0xFFC81E1E),
    onError = Color.White,
    outline = Color(0xFF8A8A94),
    outlineVariant = Color(0x2E141E28),
)

/** La misma idea sobre fondo casi negro: el color principal pasa a blanco. */
private val DarkColors = darkColorScheme(
    primary = Color(0xFFF4F4F8),
    onPrimary = Color(0xFF131318),
    primaryContainer = Color(0xFF34343F),
    onPrimaryContainer = Color(0xFFF4F4F8),
    secondary = Color(0xFFC6C6D2),
    onSecondary = Color(0xFF131318),
    secondaryContainer = Color(0xFF34343F),
    onSecondaryContainer = Color(0xFFF4F4F8),
    tertiary = Color(0xFFFFB066),
    onTertiary = Color(0xFF2B1500),
    background = Color(0xFF0B0B10),
    onBackground = Color(0xFFF4F4F8),
    surface = Color(0xFF15151C),
    onSurface = Color(0xFFF4F4F8),
    surfaceVariant = Color(0xFF2A2A34),
    onSurfaceVariant = Color(0xFFAEAEBC),
    surfaceContainerLowest = Color(0xFF0B0B10),
    surfaceContainerLow = Color(0xFF1A1A22),
    surfaceContainer = Color(0xFF1E1E26),
    surfaceContainerHigh = Color(0xFF1E1E26),
    surfaceContainerHighest = Color(0xFF2A2A34),
    error = Color(0xFFFF7B73),
    onError = Color(0xFF3B0000),
    outline = Color(0xFF6C6C7A),
    outlineVariant = Color(0x29FFFFFF),
)

/** Escala Material con títulos grandes y en negrita, alineados a la izquierda. */
private fun glassTypography(): Typography {
    val base = Typography()
    return base.copy(
        displayMedium = base.displayMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-1.5).sp),
        headlineLarge = base.headlineLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
        titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
}

@Composable
fun NootasTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        shapes = GlassShapes,
        typography = glassTypography(),
    ) {
        GlassProvider(darkTheme = darkTheme, content = content)
    }
}
