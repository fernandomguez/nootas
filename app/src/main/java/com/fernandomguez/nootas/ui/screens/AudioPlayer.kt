package com.fernandomguez.nootas.ui.screens

import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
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

/** Reproducción del `.m4a` de una nota: la comparten el panel, las horas del texto y la barra. */
@Stable
class NoteAudioState internal constructor() {
    internal var player by mutableStateOf<MediaPlayer?>(null)
    var failed by mutableStateOf(false)
        internal set
    var isPlaying by mutableStateOf(false)
        internal set
    var durationMs by mutableIntStateOf(0)
        internal set
    var positionMs by mutableIntStateOf(0)
        internal set
    internal var speed by mutableFloatStateOf(1f)

    private fun applySpeed(mp: MediaPlayer) {
        // En un reproductor en pausa, cambiar la velocidad lo arranca: solo se aplica mientras suena.
        runCatching { mp.playbackParams = mp.playbackParams.setSpeed(speed) }
    }

    fun togglePlay() {
        val mp = player ?: return
        if (mp.isPlaying) {
            pause()
        } else {
            mp.start()
            applySpeed(mp)
            isPlaying = true
        }
    }

    fun pause() {
        player?.let { if (it.isPlaying) it.pause() }
        isPlaying = false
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

    internal fun seekTo(target: Int) {
        player?.seekTo(target)
        positionMs = target
    }

    internal fun nextSpeed() {
        speed = speeds[(speeds.indexOf(speed) + 1) % speeds.size]
        player?.let { if (it.isPlaying) applySpeed(it) }
    }
}

/** Prepara el audio de [filePath] (null si no hay que reproducir nada). Se pausa al salir de la app. */
@Composable
internal fun rememberNoteAudio(filePath: String?): NoteAudioState {
    val state = remember(filePath) { NoteAudioState() }

    DisposableEffect(state) {
        if (filePath != null && File(filePath).let { it.isFile && it.length() > 0 }) {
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
                    state.isPlaying = false
                    state.positionMs = 0
                    it.seekTo(0)
                }
                mp.prepare() // archivo local: es rápido
                state.durationMs = mp.duration.coerceAtLeast(0)
                state.player = mp
            } catch (e: Exception) {
                mp.release()
                state.failed = true
            }
        }
        onDispose {
            state.player?.release()
            state.player = null
            state.isPlaying = false
        }
    }

    // Avanza la barra mientras suena.
    LaunchedEffect(state, state.isPlaying) {
        val mp = state.player ?: return@LaunchedEffect
        while (state.isPlaying) {
            state.positionMs = runCatching { mp.currentPosition }.getOrDefault(state.positionMs)
            delay(200)
        }
    }

    // Al salir de la app (o bloquear la pantalla) se pausa.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { state.pause() }
    return state
}

/**
 * Reproductor del `.m4a` guardado en el dispositivo: reproducir/pausar, barra para saltar
 * y velocidad (1×, 1,5×, 2×) para repasar clases largas.
 * Si la nota tiene momentos marcados ([markers], en ms), cada uno se puede escuchar con un toque.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AudioPlayerPanel(
    audio: NoteAudioState,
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

    var dragFraction by remember { mutableStateOf<Float?>(null) }

    if (audio.failed) {
        GlassPanel(modifier.fillMaxWidth(), contentPadding = 16.dp) {
            Text(
                "No se puede reproducir este audio. Puede que la grabación se cortara.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    val fraction = dragFraction ?: if (audio.durationMs > 0) audio.positionMs.toFloat() / audio.durationMs else 0f
    val shownPosition = dragFraction?.let { (it * audio.durationMs).toLong() } ?: audio.positionMs.toLong()

    GlassPanel(modifier.fillMaxWidth(), contentPadding = 0.dp) {
      // Menos hueco abajo: el botón de texto ya trae su propio margen.
      Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FilledIconButton(
                onClick = audio::togglePlay,
                enabled = audio.player != null,
                shape = CircleShape,
                modifier = Modifier
                    .size(52.dp)
                    .semantics { contentDescription = if (audio.isPlaying) "Pausar audio" else "Reproducir audio" },
            ) {
                Icon(
                    if (audio.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(30.dp),
                )
            }
            Column(Modifier.weight(1f)) {
                Slider(
                    value = fraction.coerceIn(0f, 1f),
                    onValueChange = { dragFraction = it },
                    onValueChangeFinished = {
                        audio.seekTo(((dragFraction ?: 0f) * audio.durationMs).toInt())
                        dragFraction = null
                    },
                    enabled = audio.player != null && audio.durationMs > 0,
                    // Raya fina y tirador redondo.
                    thumb = {
                        Box(Modifier.size(16.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
                    },
                    track = { slider ->
                        SliderDefaults.Track(
                            sliderState = slider,
                            modifier = Modifier.height(4.dp),
                            colors = SliderDefaults.colors(
                                inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                            ),
                            thumbTrackGapSize = 0.dp,
                            drawStopIndicator = null,
                        )
                    },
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
                        formatElapsed(if (recordedDurationMs > 0) recordedDurationMs else audio.durationMs.toLong()),
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            TextButton(
                onClick = audio::nextSpeed,
                modifier = Modifier.semantics { contentDescription = "Velocidad ${speedLabel(audio.speed)}" },
            ) {
                Text(speedLabel(audio.speed), style = MaterialTheme.typography.labelLarge)
            }
        }
        if (markers.isNotEmpty()) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                markerButtons(markers).forEach { marker ->
                    val time = formatElapsed(marker)
                    AssistChip(
                        onClick = { audio.playFrom(marker) },
                        enabled = audio.player != null,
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
                audio.pause()
                onShare()
            },
            modifier = Modifier.align(Alignment.End),
            contentPadding = PaddingValues(horizontal = 0.dp, vertical = 8.dp),
        ) {
            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Compartir audio")
        }
      }
    }
}
