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
import androidx.compose.ui.graphics.drawscope.scale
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
    /** Relleno de lo elegido (modo, pestaña, filtro) y de las píldoras. */
    val selected: Color = Color.Transparent,
    val control: Color = Color.Transparent,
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
            floatingTint = Color(0xFF1C1C24).copy(alpha = 0.68f),
            edgeHighlight = Color.White.copy(alpha = 0.16f),
            edgeShade = Color.White.copy(alpha = 0.09f),
            shadow = Color.Black.copy(alpha = 0.35f),
            selected = Color.White.copy(alpha = 0.17f),
            control = Color.White.copy(alpha = 0.09f),
        )
    } else {
        GlassColors(
            isDark = false,
            fill = Color.White.copy(alpha = 0.46f),
            floatingTint = Color.White.copy(alpha = 0.62f),
            edgeHighlight = Color.White.copy(alpha = 0.90f),
            edgeShade = Color.White.copy(alpha = 0.60f),
            shadow = Color(0xFF282846).copy(alpha = 0.12f),
            selected = Color.White,
            control = Color.White.copy(alpha = 0.66f),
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

/** Mancha de color elíptica: centro y radios en fracciones del ancho y del alto. */
private data class Blob(val color: Color, val x: Float, val y: Float, val rx: Float, val ry: Float)

private val LightBlobs = listOf(
    Blob(Color(0xFFCDB9EA), 0f, 1f, 0.70f, 0.45f),
    Blob(Color(0xFFB9D8FB), 1f, 1f, 0.80f, 0.45f),
    Blob(Color(0xFFF9C3EA), 0.72f, 0.78f, 0.75f, 0.34f),
    Blob(Color(0xFFF8BDB2), 0.78f, 0.44f, 0.60f, 0.28f),
    Blob(Color(0xFFFDD9A4), 0.50f, 0.12f, 0.70f, 0.32f),
)

private val DarkBlobs = listOf(
    Blob(Color(0x4D6446AA), 0f, 1f, 0.70f, 0.45f),
    Blob(Color(0x473264B4), 1f, 1f, 0.80f, 0.45f),
    Blob(Color(0x42963C8C), 0.72f, 0.78f, 0.75f, 0.34f),
    Blob(Color(0x3DA04646), 0.78f, 0.44f, 0.60f, 0.28f),
    Blob(Color(0x4DB07028), 0.50f, 0.12f, 0.70f, 0.32f),
)

/**
 * Fondo "aurora": manchas pastel (muy apagadas en oscuro). Es lo que se ve a través de los paneles
 * de vidrio.
 */
@Composable
fun AuroraBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val dark = LocalGlass.current.isDark
    Box(modifier.fillMaxSize().background(scheme.background)) {
        Canvas(Modifier.matchParentSize()) {
            if (!dark) {
                drawRect(Brush.linearGradient(listOf(Color(0xFFDBE7FA), Color(0xFFE4E6F7), Color(0xFFDCDCF6))))
            }
            (if (dark) DarkBlobs else LightBlobs).forEach { blob ->
                val center = Offset(size.width * blob.x, size.height * blob.y)
                val radiusX = size.width * blob.rx
                val radiusY = size.height * blob.ry
                // Un degradado circular achatado en vertical da la elipse.
                scale(scaleX = 1f, scaleY = radiusY / radiusX, pivot = center) {
                    drawCircle(
                        Brush.radialGradient(listOf(blob.color, blob.color.copy(alpha = 0f)), center = center, radius = radiusX),
                        radius = radiusX,
                        center = center,
                    )
                }
            }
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
