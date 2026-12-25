package com.fernandomguez.nootas.ui.screens

import android.Manifest

import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.unit.Dp
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import com.fernandomguez.nootas.ui.theme.LocalGlass
import androidx.compose.foundation.layout.Arrangement
import com.fernandomguez.nootas.ui.theme.glass
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.fernandomguez.nootas.data.remote.NoteTemplate
import com.fernandomguez.nootas.ui.theme.GlassPanel
import com.fernandomguez.nootas.ui.theme.LargeTitle
import com.fernandomguez.nootas.ui.theme.LocalFloatingBarInset
import com.fernandomguez.nootas.ui.viewmodel.UiState
import kotlinx.coroutines.flow.StateFlow

/** Permisos a pedir antes de arrancar el servicio: RECORD_AUDIO siempre, POST_NOTIFICATIONS en API 33+. */
internal fun recordingPermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS)
    } else {
        arrayOf(Manifest.permission.RECORD_AUDIO)
    }

@Composable
fun RecorderScreen(
    state: UiState,
    micLevel: StateFlow<Float>,
    onSelectTemplate: (NoteTemplate) -> Unit,
    onStartRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onMarkImportant: () -> Unit,
    onUndoMark: () -> Unit,
    onPermissionDenied: (String) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current

    // RECORD_AUDIO es obligatorio (sin él startForeground lanza SecurityException en API 34+).
    // Denegar POST_NOTIFICATIONS no bloquea la grabación.
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val audioGranted = results[Manifest.permission.RECORD_AUDIO]
            ?: (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
        if (audioGranted) {
            onStartRecording()
        } else {
            onPermissionDenied("Sin permiso de micrófono no se puede grabar. Concédelo en los ajustes del sistema.")
        }
    }

    val requestAndStart: () -> Unit = {
        val missing = recordingPermissions().filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) onStartRecording() else permissionLauncher.launch(missing.toTypedArray())
    }

    val subtitle = when {
        state.isRecording -> "Grabando · puedes bloquear la pantalla"
        state.processingIds.isNotEmpty() -> "Procesando ${state.processingIds.size} nota(s)…"
        state.selectedTemplate == null -> "Elige qué vas a grabar"
        else -> "Pulsa el micrófono para grabar"
    }

    val selected = state.selectedTemplate

    Column(modifier = Modifier.fillMaxSize()) {
        LargeTitle(title = "Grabar", subtitle = subtitle)

        // Los modos y el panel se centran en el alto libre entre el título y la barra flotante.
        // Si no caben (pantalla baja u horizontal), el bloque hace scroll.
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(bottom = LocalFloatingBarInset.current),
            contentAlignment = Alignment.Center,
        ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (!state.hasApiKey) {
                ApiKeyBanner(onOpenSettings = onOpenSettings)
            }

            // Grabando no se puede cambiar de modo (el panel ya dice cuál es): su hueco lo ocupa
            // «Importante». Mismo alto, para que el botón de parar no se mueva.
            if (state.isRecording) {
                ImportantMarker(
                    markers = state.markers,
                    onMark = onMarkImportant,
                    onUndo = onUndoMark,
                )
            } else {
                TemplatePicker(
                    selected = selected,
                    enabled = true,
                    onSelect = onSelectTemplate,
                )
            }

            GlassPanel(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                contentPadding = 20.dp,
            ) {
                Text(
                    text = formatElapsed(state.elapsedMs),
                    style = MaterialTheme.typography.displayMedium.copy(fontFeatureSettings = "tnum"),
                    color = if (state.isRecording) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = when {
                        state.isRecording -> selected?.displayName ?: "Grabando"
                        selected != null -> "${selected.displayName} · listo para grabar"
                        else -> "" // Línea vacía: reserva el alto para que el panel no salte.
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                VoiceWaveform(
                    levelFlow = micLevel,
                    active = state.isRecording,
                    activeColor = MaterialTheme.colorScheme.error,
                    idleColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
                Spacer(Modifier.height(8.dp))
                RecordOrb(
                    isRecording = state.isRecording,
                    // Sin tipo de grabación elegido no se puede grabar (salvo parar, que siempre se puede).
                    enabled = state.isRecording || selected != null,
                    onClick = { if (state.isRecording) onStopRecording() else requestAndStart() },
                    orbSize = 168.dp,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
                // Iguala el hueco bajo la lente con el que hay entre la línea de puntos y la lente.
                Spacer(Modifier.height(16.dp))
            }
        }
        }
    }
}

/**
 * Botón «Importante» con el contador de marcas y, debajo, la última marca con «Deshacer».
 * La línea de la marca reserva su alto aunque esté vacía.
 */
@Composable
private fun ImportantMarker(
    markers: List<Long>,
    onMark: () -> Unit,
    onUndo: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val count = markers.size
    val description = when (count) {
        0 -> "Marcar momento importante"
        1 -> "Marcar momento importante. 1 marcado"
        else -> "Marcar momento importante. $count marcados"
    }
    Column(
        // El alto de la rejilla de modos.
        modifier = Modifier.fillMaxWidth().heightIn(min = 114.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .glass(CircleShape, fill = scheme.primary.copy(alpha = 0.24f))
                .border(1.5.dp, scheme.primary.copy(alpha = 0.7f), CircleShape)
                .clickable(role = Role.Button, onClick = onMark)
                .semantics { contentDescription = description }
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Rounded.Star, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(10.dp))
            Text("Importante", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
            if (count > 0) {
                Spacer(Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .background(scheme.primary, CircleShape)
                        .defaultMinSize(minWidth = 28.dp, minHeight = 28.dp)
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("$count", style = MaterialTheme.typography.labelLarge, color = scheme.onPrimary)
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            val last = markers.lastOrNull()
            if (last != null) {
                val time = formatElapsed(last)
                Text(
                    "Marcado $time ·",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                TextButton(
                    onClick = onUndo,
                    modifier = Modifier.semantics { contentDescription = "Deshacer la marca de $time" },
                ) {
                    Text("Deshacer")
                }
            }
        }
    }
}

@Composable
private fun TemplatePicker(
    selected: NoteTemplate?,
    enabled: Boolean,
    onSelect: (NoteTemplate) -> Unit,
) {
    // Rejilla 2x2: con cuatro modos un control segmentado ya no cabe en una línea.
    Column(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        NoteTemplate.entries.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { template ->
                    TemplateTile(
                        template = template,
                        isSelected = selected == template,
                        enabled = enabled,
                        onClick = { onSelect(template) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun TemplateTile(
    template: NoteTemplate,
    isSelected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = CircleShape
    val content = when {
        !enabled && !isSelected -> scheme.onSurface.copy(alpha = 0.38f)
        isSelected -> scheme.onSurface
        else -> scheme.onSurfaceVariant
    }
    Row(
        modifier = modifier
            .height(52.dp)
            .glass(shape, fill = if (isSelected) scheme.primary.copy(alpha = 0.24f) else null)
            .then(if (isSelected) Modifier.border(1.5.dp, scheme.primary.copy(alpha = 0.7f), shape) else Modifier)
            .selectable(selected = isSelected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            templateIcon(template.name),
            contentDescription = null,
            tint = if (isSelected) scheme.primary else content,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            template.displayName,
            style = MaterialTheme.typography.labelLarge,
            color = content,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * Botón principal como lente de cristal líquido: casi transparente, con un tinte suave del acento
 * (rojo al grabar), el borde que oscurece y refracta, un reflejo especular que recorre el contorno
 * y un arco de luz arriba a la izquierda. Al pulsarlo se hincha un poco, como el cristal de iOS.
 * Tres estados: desactivado (gris, pide elegir un tipo de grabación), listo (se tiñe de rojo:
 * "ahora ya puedes grabar") y grabando (rojo, con el contorno que "respira").
 */
@Composable
private fun RecordOrb(
    isRecording: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    orbSize: Dp = 200.dp,
) {
    val scheme = MaterialTheme.colorScheme
    val dark = LocalGlass.current.isDark
    val ready = enabled && !isRecording
    // En oscuro el `error` del tema es un rosa pálido: se usa un rojo más vivo para que se lea "grabar".
    val recordRed = if (dark) Color(0xFFFF5F57) else scheme.error
    val accent by animateColorAsState(
        if (enabled) recordRed else scheme.onSurfaceVariant,
        animationSpec = tween(300),
        label = "orbAccent",
    )
    // Intensidad del tinte rojo: nada si está desactivado, clara al estar listo y plena al grabar.
    val tint by animateFloatAsState(
        targetValue = when {
            isRecording -> 1f
            ready -> 0.75f
            else -> 0f
        },
        animationSpec = tween(300),
        label = "orbTint",
    )

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 1.07f else 1f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 380f),
        label = "orbPress",
    )

    val breath = if (isRecording) {
        rememberInfiniteTransition(label = "breath").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "breathProgress",
        ).value
    } else {
        0f
    }

    // Margen alrededor de la lente para la sombra y el "hinchado" al pulsar.
    Box(modifier.size(orbSize * 1.25f), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = orbSize.toPx() / 2f * scale
            val c = center
            // Sombra de contacto: desplazada hacia abajo y difusa, solo por fuera de la lente.
            drawCircle(
                Brush.radialGradient(
                    0.80f to Color.Black.copy(alpha = if (dark) 0.40f else 0.16f),
                    1f to Color.Transparent,
                    center = c + Offset(0f, 10.dp.toPx()),
                    radius = r * 1.18f,
                ),
                radius = r * 1.18f,
                center = c + Offset(0f, 10.dp.toPx()),
            )
        }

        Surface(
            onClick = onClick,
            enabled = enabled,
            shape = CircleShape,
            color = Color.Transparent,
            contentColor = scheme.onSurface,
            interactionSource = interaction,
            modifier = Modifier
                .size(orbSize)
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .drawBehind {
                    val r = size.minDimension / 2f
                    // Cuerpo: velo claro casi transparente.
                    drawCircle(Color.White.copy(alpha = if (dark) 0.07f else 0.32f))
                    // Tinte del acento, más denso hacia el borde (como el canto de una lente).
                    drawCircle(
                        Brush.radialGradient(
                            0f to accent.copy(alpha = 0.05f + 0.17f * tint),
                            1f to accent.copy(alpha = 0.14f + 0.34f * tint),
                            center = center,
                            radius = r,
                        )
                    )
                    // Banda de refracción: el borde se oscurece justo antes del canto.
                    drawCircle(
                        Brush.radialGradient(
                            0.78f to Color.Transparent,
                            0.95f to Color.Black.copy(alpha = if (dark) 0.22f else 0.08f),
                            1f to Color.Transparent,
                            center = center,
                            radius = r,
                        )
                    )
                    // Luz interior del canto.
                    drawCircle(
                        Brush.radialGradient(
                            0.88f to Color.Transparent,
                            1f to Color.White.copy(alpha = if (dark) 0.28f else 0.55f),
                            center = center,
                            radius = r,
                        )
                    )
                    // Punto especular difuso arriba a la izquierda.
                    drawCircle(
                        Brush.radialGradient(
                            listOf(Color.White.copy(alpha = if (dark) 0.30f else 0.55f), Color.Transparent),
                            center = Offset(size.width * 0.33f, size.height * 0.25f),
                            radius = r * 0.42f,
                        )
                    )
                    // Arco de luz nítido siguiendo el borde superior izquierdo.
                    val inset = 7.dp.toPx()
                    drawArc(
                        color = Color.White.copy(alpha = 0.70f),
                        startAngle = 195f,
                        sweepAngle = 62f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = Size(size.width - inset * 2, size.height - inset * 2),
                        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
                    )
                    // Reflejo secundario abajo a la derecha.
                    drawArc(
                        color = Color.White.copy(alpha = 0.28f),
                        startAngle = 25f,
                        sweepAngle = 40f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = Size(size.width - inset * 2, size.height - inset * 2),
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
                .border(
                    width = 1.2.dp,
                    brush = Brush.sweepGradient(
                        0f to Color.White.copy(alpha = 0.20f),
                        0.125f to Color.White.copy(alpha = 0.60f),
                        0.30f to Color.White.copy(alpha = 0.12f),
                        0.50f to Color.White.copy(alpha = 0.30f),
                        0.625f to Color.White.copy(alpha = 0.95f),
                        0.78f to Color.White.copy(alpha = 0.45f),
                        1f to Color.White.copy(alpha = 0.20f),
                    ),
                    shape = CircleShape,
                )
                // Listo: contorno rojo fijo. Grabando: el contorno respira en rojo.
                .then(
                    when {
                        isRecording -> Modifier.border((1.5f + 2.5f * breath).dp, accent.copy(alpha = 0.45f + 0.5f * breath), CircleShape)
                        ready -> Modifier.border(2.dp, accent.copy(alpha = 0.75f), CircleShape)
                        else -> Modifier
                    }
                )
                .semantics {
                    contentDescription = when {
                        isRecording -> "Parar grabación"
                        enabled -> "Empezar a grabar"
                        else -> "Elige un tipo de grabación para poder grabar"
                    }
                },
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 20.dp),
            ) {
                Icon(
                    if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                    contentDescription = null,
                    tint = if (enabled) accent else accent.copy(alpha = 0.6f),
                    modifier = Modifier.size(orbSize * 0.26f),
                )
                if (enabled) {
                    Text(
                        if (isRecording) "Parar" else "Grabar",
                        style = MaterialTheme.typography.titleMedium,
                    )
                } else {
                    Text(
                        "Elige un tipo\nde grabación",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
