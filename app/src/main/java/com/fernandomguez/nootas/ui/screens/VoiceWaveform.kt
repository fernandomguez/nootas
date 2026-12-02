package com.fernandomguez.nootas.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow

private const val BAR_COUNT = 36
private const val SAMPLE_MS = 90L

/**
 * Ondas de voz en directo: barras que avanzan de derecha a izquierda con el nivel del micrófono.
 * En reposo es una línea de puntos tenue, para que el hueco no cambie al empezar a grabar.
 * Solo se suscribe al nivel mientras la pantalla está visible (el servicio deja de medir si nadie mira).
 */
@Composable
fun VoiceWaveform(
    levelFlow: StateFlow<Float>,
    active: Boolean,
    activeColor: Color,
    idleColor: Color,
    modifier: Modifier = Modifier,
) {
    val level by levelFlow.collectAsStateWithLifecycle()
    val currentLevel by rememberUpdatedState(level)
    val history = remember { mutableStateListOf<Float>().apply { repeat(BAR_COUNT) { add(0f) } } }

    LaunchedEffect(active) {
        if (!active) {
            for (i in history.indices) history[i] = 0f
            return@LaunchedEffect
        }
        while (true) {
            // Suavizado ligero para que no parpadee, sin perder la reacción a la voz.
            val smoothed = 0.65f * currentLevel + 0.35f * history.last()
            history.removeAt(0)
            history.add(smoothed)
            delay(SAMPLE_MS)
        }
    }

    Canvas(
        modifier
            .fillMaxWidth()
            .height(56.dp)
            .semantics { contentDescription = if (active) "Captando voz" else "Micrófono en reposo" },
    ) {
        val slot = size.width / BAR_COUNT
        val barWidth = slot * 0.5f
        val centerY = size.height / 2f
        val minH = barWidth
        val maxH = size.height
        history.forEachIndexed { i, value ->
            val x = slot * i + slot / 2f
            if (active) {
                val h = minH + (maxH - minH) * value
                // Las barras más antiguas (izquierda) se desvanecen.
                val age = i / (BAR_COUNT - 1f)
                drawLine(
                    color = activeColor.copy(alpha = 0.35f + 0.65f * age),
                    start = Offset(x, centerY - h / 2f),
                    end = Offset(x, centerY + h / 2f),
                    strokeWidth = barWidth,
                    cap = StrokeCap.Round,
                )
            } else {
                drawCircle(idleColor, radius = barWidth / 2.6f, center = Offset(x, centerY))
            }
        }
    }
}
