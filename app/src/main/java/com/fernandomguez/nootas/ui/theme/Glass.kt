package com.fernandomguez.nootas.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Colores del vidrio para el tema actual (claro u oscuro). */
@Immutable
data class GlassColors(
    val isDark: Boolean,
    /** Relleno de los paneles: deja pasar el fondo aurora. */
    val fill: Color,
    /** Relleno de los paneles flotantes con blur (barra inferior), algo más opaco. */
    val floatingTint: Color,
    /** Contorno brillante (Contour Glow): más intenso arriba a la izquierda. */
    val edgeHighlight: Color,
    val edgeShade: Color,
    val shadow: Color,
)

val LocalGlass = staticCompositionLocalOf {
    GlassColors(true, Color.Transparent, Color.Transparent, Color.Transparent, Color.Transparent, Color.Transparent)
}

/** Espacio que ocupa la barra flotante inferior; el contenido lo deja libre al final. */
val LocalFloatingBarInset = compositionLocalOf { 0.dp }

@Composable
fun GlassProvider(darkTheme: Boolean, content: @Composable () -> Unit) {
    val colors = if (darkTheme) {
        GlassColors(
            isDark = true,
            fill = Color.White.copy(alpha = 0.07f),
            floatingTint = Color(0xFF15171C).copy(alpha = 0.55f),
            edgeHighlight = Color.White.copy(alpha = 0.26f),
            edgeShade = Color.White.copy(alpha = 0.05f),
            shadow = Color.Black.copy(alpha = 0.35f),
        )
    } else {
        GlassColors(
            isDark = false,
            fill = Color.White.copy(alpha = 0.58f),
            floatingTint = Color.White.copy(alpha = 0.62f),
            edgeHighlight = Color.White.copy(alpha = 0.95f),
            edgeShade = Color.White.copy(alpha = 0.35f),
            shadow = Color(0xFF1B2A4A).copy(alpha = 0.12f),
        )
    }
    CompositionLocalProvider(LocalGlass provides colors, content = content)
}

/** Borde de 1 dp con degradado diagonal: el "Contour Glow" de ColorOS 17. */
@Composable
fun Modifier.contourGlow(shape: Shape, width: Dp = 1.dp, glow: Color? = null): Modifier {
    val g = LocalGlass.current
    val top = glow ?: g.edgeHighlight
    return this.border(
        width = width,
        brush = Brush.linearGradient(
            0f to top,
            0.45f to g.edgeShade,
            1f to g.edgeHighlight.copy(alpha = g.edgeHighlight.alpha * 0.5f),
            start = Offset.Zero,
            end = Offset.Infinite,
        ),
        shape = shape,
    )
}

/** Superficie de vidrio: relleno translúcido + sombra suave + contorno brillante. */
@Composable
fun Modifier.glass(
    shape: Shape = MaterialTheme.shapes.large,
    fill: Color? = null,
    // Sin sombra por defecto: con un relleno translúcido la sombra se transparenta como un rectángulo oscuro.
    elevation: Dp = 0.dp,
): Modifier {
    val g = LocalGlass.current
    val shadowed = if (elevation > 0.dp) {
        this.shadow(elevation, shape, clip = false, ambientColor = g.shadow, spotColor = g.shadow)
    } else {
        this
    }
    return shadowed
        .clip(shape)
        .background(fill ?: g.fill)
        .contourGlow(shape)
}

@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.large,
    fill: Color? = null,
    contentPadding: Dp = 20.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Column(
            modifier = modifier
                .glass(shape, fill)
                .padding(contentPadding),
            content = content,
        )
    }
}

/**
 * Fondo "aurora": campos de color suaves tomados del esquema dinámico (fondo de pantalla).
 * Es lo que se ve a través de los paneles de vidrio.
 */
@Composable
fun AuroraBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val dark = LocalGlass.current.isDark
    // En oscuro, los roles "container" tienen más croma que primary/tertiary (que son pastel),
    // así el vidrio oscuro tiene color que esmerilar en vez de verse gris.
    val c1 = if (dark) scheme.primaryContainer.copy(alpha = 0.70f) else scheme.primary.copy(alpha = 0.55f)
    val c2 = if (dark) scheme.tertiaryContainer.copy(alpha = 0.60f) else scheme.tertiary.copy(alpha = 0.40f)
    val c3 = if (dark) scheme.secondaryContainer.copy(alpha = 0.60f) else scheme.secondary.copy(alpha = 0.40f)
    val mid = if (dark) scheme.primaryContainer.copy(alpha = 0.45f) else scheme.primary.copy(alpha = 0.18f)
    Box(modifier.fillMaxSize().background(scheme.background)) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            fun field(color: Color, x: Float, y: Float, r: Float) = drawRect(
                Brush.radialGradient(listOf(color, Color.Transparent), center = Offset(w * x, h * y), radius = w * r)
            )
            field(c1, 0.05f, 0.06f, 0.95f)
            field(c2, 1.05f, 0.42f, 0.90f)
            // Campo central: la franja donde están los paneles.
            field(mid, 0.30f, 0.55f, 0.80f)
            field(c3, 0.15f, 0.95f, 1.00f)
        }
        CompositionLocalProvider(LocalContentColor provides scheme.onBackground) { content() }
    }
}

/** Título grande alineado a la izquierda, con una línea de contexto opcional y acciones a la derecha. */
@Composable
fun LargeTitle(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actions: @Composable () -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(start = 24.dp, end = 12.dp, top = 20.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        actions()
    }
}
