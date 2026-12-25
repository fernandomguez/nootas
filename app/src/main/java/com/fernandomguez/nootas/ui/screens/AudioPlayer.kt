package com.fernandomguez.nootas.ui.screens

import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.fernandomguez.nootas.ui.theme.GlassPanel
import kotlinx.coroutines.delay
import java.io.File

private val speeds = listOf(1f, 1.5f, 2f)

private fun speedLabel(speed: Float): String = if (speed == 1f) "1×" else "${speed.toString().removeSuffix(".0")}×"

/** Cuánto antes de la marca empieza a sonar: el toque suele llegar tarde. */
private const val MARKER_LEAD_MS = 5_000L

/**
 * Posición a la que saltar para escuchar la marca [markerMs]: 5 s antes y nunca por debajo de 0.
 * Si la marca queda después del final del audio, suenan sus últimos 5 s. Con [durationMs] a 0 (desconocida) no se recorta.
 */
internal fun markerStartMs(markerMs: Long, durationMs: Long): Long {
    val marker = if (durationMs > 0) minOf(markerMs, durationMs) else markerMs
    return (marker - MARKER_LEAD_MS).coerceAtLeast(0)
}

/** Una sola marca por segundo, para no pintar dos botones con el mismo minuto. */
internal fun markerButtons(markers: List<Long>): List<Long> = markers.distinctBy { it / 1000 }

/**
 * Reproductor del `.m4a` guardado en el dispositivo: reproducir/pausar, barra para saltar
 * y velocidad (1×, 1,5×, 2×) para repasar clases largas. Se pausa al salir de la app.
 * Si la nota tiene momentos marcados ([markers], en ms), cada uno se puede escuchar con un toque.
 */
@Composable
fun AudioPlayerPanel(
    filePath: String,
    recordedDurationMs: Long,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
    markers: List<Long> = emptyList(),
) {
    val available = remember(filePath) { File(filePath).let { it.isFile && it.length() > 0 } }
    if (!available) {
        GlassPanel(modifier.fillMaxWidth(), contentPadding = 16.dp) {
            Text(
                "El audio de esta nota no está en el dispositivo.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var failed by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var durationMs by remember { mutableIntStateOf(0) }
    var positionMs by remember { mutableIntStateOf(0) }
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    var speed by remember { mutableFloatStateOf(1f) }

    DisposableEffect(filePath) {
        val mp = MediaPlayer()
        try {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            mp.setDataSource(filePath)
            mp.setOnCompletionListener {
                isPlaying = false
                positionMs = 0
                it.seekTo(0)
            }
            mp.prepare() // archivo local: es rápido
            durationMs = mp.duration.coerceAtLeast(0)
            player = mp
        } catch (e: Exception) {
            mp.release()
            failed = true
        }
        onDispose {
            player?.release()
            player = null
            isPlaying = false
        }
    }

    // Avanza la barra mientras suena.
    LaunchedEffect(isPlaying, player) {
        val mp = player ?: return@LaunchedEffect
        while (isPlaying) {
            positionMs = runCatching { mp.currentPosition }.getOrDefault(positionMs)
            delay(200)
        }
    }

    // Al salir de la app (o bloquear la pantalla) se pausa.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        player?.let { if (it.isPlaying) it.pause() }
        isPlaying = false
    }

    fun applySpeed(mp: MediaPlayer) {
        // En un reproductor en pausa, cambiar la velocidad lo arranca: solo se aplica mientras suena.
        runCatching { mp.playbackParams = mp.playbackParams.setSpeed(speed) }
    }

    fun togglePlay() {
        val mp = player ?: return
        if (mp.isPlaying) {
            mp.pause()
            isPlaying = false
        } else {
            mp.start()
            applySpeed(mp)
            isPlaying = true
        }
    }

    fun playFrom(markerMs: Long) {
        val mp = player ?: return
        val target = markerStartMs(markerMs, durationMs.toLong()).toInt()
        mp.seekTo(target) // también vale cuando el audio ya había terminado
        positionMs = target
        if (!mp.isPlaying) mp.start()
        applySpeed(mp)
        isPlaying = true
    }

    if (failed) {
        GlassPanel(modifier.fillMaxWidth(), contentPadding = 16.dp) {
            Text(
                "No se puede reproducir este audio. Puede que la grabación se cortara.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    val fraction = dragFraction ?: if (durationMs > 0) positionMs.toFloat() / durationMs else 0f
    val shownPosition = dragFraction?.let { (it * durationMs).toLong() } ?: positionMs.toLong()

    GlassPanel(modifier.fillMaxWidth(), contentPadding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FilledIconButton(
                onClick = ::togglePlay,
                enabled = player != null,
                shape = CircleShape,
                modifier = Modifier
                    .size(52.dp)
                    .semantics { contentDescription = if (isPlaying) "Pausar audio" else "Reproducir audio" },
            ) {
                Icon(
                    if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(30.dp),
                )
            }
            Column(Modifier.weight(1f)) {
                Slider(
                    value = fraction.coerceIn(0f, 1f),
                    onValueChange = { dragFraction = it },
                    onValueChangeFinished = {
                        val target = ((dragFraction ?: 0f) * durationMs).toInt()
                        player?.seekTo(target)
                        positionMs = target
                        dragFraction = null
                    },
                    enabled = player != null && durationMs > 0,
                    colors = SliderDefaults.colors(
                        inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f),
                    ),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        formatElapsed(shownPosition),
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        // Misma duración que se ve en Notas (la que guardó la app al grabar),
                        // para no mostrar 00:25 en la lista y 00:24 aquí.
                        formatElapsed(if (recordedDurationMs > 0) recordedDurationMs else durationMs.toLong()),
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            TextButton(
                onClick = {
                    speed = speeds[(speeds.indexOf(speed) + 1) % speeds.size]
                    player?.let { if (it.isPlaying) applySpeed(it) }
                },
                modifier = Modifier.semantics { contentDescription = "Velocidad ${speedLabel(speed)}" },
            ) {
                Text(speedLabel(speed), style = MaterialTheme.typography.labelLarge)
            }
        }
        if (markers.isNotEmpty()) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                markerButtons(markers).forEach { marker ->
                    val time = formatElapsed(marker)
                    AssistChip(
                        onClick = { playFrom(marker) },
                        enabled = player != null,
                        label = { Text(time, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum")) },
                        leadingIcon = {
                            Icon(Icons.Rounded.Star, contentDescription = null, modifier = Modifier.size(AssistChipDefaults.IconSize))
                        },
                        colors = AssistChipDefaults.assistChipColors(leadingIconContentColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier.semantics { contentDescription = "Escuchar el momento marcado en $time" },
                    )
                }
            }
        }
        // Compartir el audio (WhatsApp, Drive, correo...): tras pausar, para no seguir sonando de fondo.
        TextButton(
            onClick = {
                player?.let { if (it.isPlaying) it.pause() }
                isPlaying = false
                onShare()
            },
            contentPadding = PaddingValues(horizontal = 0.dp, vertical = 8.dp),
        ) {
            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Compartir audio")
        }
    }
}
