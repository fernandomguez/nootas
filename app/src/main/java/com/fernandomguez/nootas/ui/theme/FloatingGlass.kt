package com.fernandomguez.nootas.ui.theme

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur

/** Altura de las cápsulas flotantes (barra de navegación y barra de acciones). */
val FloatingCapsuleHeight = 68.dp

/**
 * Cápsula flotante de vidrio esmerilado: difumina de verdad el contenido que pasa por detrás
 * (el que se marca con `hazeSource(hazeState)`).
 */
@Composable
fun FloatingGlassCapsule(
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    height: Dp = FloatingCapsuleHeight,
    content: @Composable RowScope.() -> Unit,
) {
    val g = LocalGlass.current
    val background = MaterialTheme.colorScheme.background
    val style = remember(g, background) {
        HazeBlurStyle {
            blurRadius(28.dp)
            noiseFactor(0.06f)
            backgroundColor(background)
            colorEffects(listOf(HazeColorEffect.tint(g.floatingTint)))
            fallbackColorEffect(HazeColorEffect.tint(background.copy(alpha = 0.92f)))
        }
    }
    Row(
        modifier = modifier
            .height(height)
            .shadow(18.dp, CircleShape, clip = false, ambientColor = g.shadow, spotColor = g.shadow)
            .clip(CircleShape)
            .hazeBlur(input = HazeInput.Sources(hazeState), style = style)
            .contourGlow(CircleShape)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
        content = content,
    )
}
