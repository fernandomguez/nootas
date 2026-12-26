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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import com.fernandomguez.nootas.ui.theme.LocalGlass
import androidx.compose.foundation.layout.Arrangement
import com.fernandomguez.nootas.ui.theme.glass
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

/** Tiempo de grabación durante el que «Parar» no responde. */
private const val STOP_GUARD_MS = 1000L

private val MARK_BUTTON_HEIGHT = 56.dp
private val MARKER_ROW_GAP = 16.dp
private val TICK_HEIGHT = 18.dp

/** Alto de la fila de la línea: la raya va en el centro y la hora cabe debajo con cualquier letra. */
@Composable
private fun markerRowHeight(): Dp =
    maxOf(48.dp, TICK_HEIGHT + with(LocalDensity.current) { 16.sp.toDp() } * 2 + 2.dp)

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

    val selected = state.selectedTemplate

    Column(modifier = Modifier.fillMaxSize()) {
        LargeTitle(title = "Nootas")

        // Modos, panel y momentos, siempre en el mismo sitio: al empezar a grabar no se mueve nada.
        // Se centran en el alto libre entre el título y la barra flotante.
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
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // Grabando no se puede cambiar de modo, pero siguen a la vista para que el botón no salte.
            TemplatePicker(
                selected = selected,
                enabled = !state.isRecording,
                onSelect = onSelectTemplate,
            )

            GlassPanel(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                contentPadding = 16.dp,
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
                Spacer(Modifier.height(8.dp))
                VoiceWaveform(
                    levelFlow = micLevel,
                    active = state.isRecording,
                    activeColor = MaterialTheme.colorScheme.primary,
                    idleColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
                Spacer(Modifier.height(4.dp))
                RecordOrb(
                    isRecording = state.isRecording,
                    // Sin tipo de grabación elegido no se puede grabar (salvo parar, que siempre se puede).
                    enabled = state.isRecording || selected != null,
                    onClick = {
                        when {
                            !state.isRecording -> requestAndStart()
                            // «Parar» sale donde estaba «Grabar»: un doble toque al empezar no debe parar.
                            state.elapsedMs >= STOP_GUARD_MS -> onStopRecording()
                        }
                    },
                    orbSize = 140.dp,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
                // Iguala el hueco bajo la lente con el que hay entre la línea de puntos y la lente.
                Spacer(Modifier.height(8.dp))
            }

            // Debajo del panel, al alcance del pulgar: es lo que más se toca mientras se graba.
            when {
                state.isRecording -> ImportantMarker(
                    markers = state.markers,
                    elapsedMs = state.elapsedMs,
                    onMark = onMarkImportant,
                    onUndo = onUndoMark,
                )
                !state.hasApiKey -> ApiKeyBanner(onOpenSettings = onOpenSettings)
                // Hueco de los momentos, reservado ya antes de grabar.
                else -> Spacer(Modifier.height(markerRowHeight() + MARKER_ROW_GAP + MARK_BUTTON_HEIGHT))
            }
        }
        }
    }
}

/**
 * Línea de tiempo con «Deshacer» y «Ver las N» y, debajo, el botón «Importante» con el contador:
 * el botón va lo más abajo posible y separado de «Parar». Ocupa lo mismo con cualquier número de marcas.
 */
@Composable
private fun ImportantMarker(
    markers: List<Long>,
    elapsedMs: Long,
    onMark: () -> Unit,
    onUndo: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val count = markers.size
    var showAll by rememberSaveable { mutableStateOf(false) }
    val description = when (count) {
        0 -> "Marcar momento importante"
        1 -> "Marcar momento importante. 1 marcado"
        else -> "Marcar momento importante. $count marcados"
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(MARKER_ROW_GAP),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(markerRowHeight()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            if (count == 0) {
                Text(
                    "Toca cuando oigas algo importante",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            } else {
                val undoDescription = "Deshacer la marca de ${formatElapsed(markers.last())}"
                MarkerTimeline(markers, elapsedMs, Modifier.weight(1f).padding(start = 4.dp))
                MarkerPill(onClick = onUndo, description = undoDescription) {
                    // Con letra grande el texto dejaría sin sitio a la línea.
                    if (LocalDensity.current.fontScale >= 1.3f) {
                        Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, modifier = Modifier.size(20.dp))
                    } else {
                        Text("Deshacer", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
                MarkerPill(onClick = { showAll = true }) {
                    Text(
                        if (count == 1) "Ver 1" else "Ver las $count",
                        style = MaterialTheme.typography.labelLarge,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        // Ancho fijo hasta 99: «Deshacer» no se corre al aumentar el número.
                        modifier = Modifier.widthIn(min = with(LocalDensity.current) { 14.sp.toDp() } * 4.8f),
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = MARK_BUTTON_HEIGHT)
                .glass(CircleShape, fill = LocalGlass.current.selected)
                .border(1.5.dp, scheme.primary, CircleShape)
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
    }
    if (showAll) {
        MarkersSheet(markers = markers, onDismiss = { showAll = false })
    }
}

@Composable
private fun MarkerPill(onClick: () -> Unit, description: String? = null, content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    // Surface ya amplía la zona táctil a 48 dp aunque la píldora sea más baja.
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = LocalGlass.current.control,
        contentColor = scheme.primary,
        border = BorderStroke(1.dp, scheme.outlineVariant),
        modifier = if (description == null) Modifier else Modifier.semantics { contentDescription = description },
    ) {
        Box(Modifier.heightIn(min = 36.dp).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
            content()
        }
    }
}

/** Posición de una marca en la línea de tiempo: 0 es el inicio de la grabación y 1, ahora. */
internal fun markerFraction(markerMs: Long, elapsedMs: Long): Float =
    if (elapsedMs <= 0) 1f else (markerMs.toFloat() / elapsedMs).coerceIn(0f, 1f)

/** Una raya por marca, situada según cuándo ocurrió; la última, resaltada y con su hora debajo. */
@Composable
private fun MarkerTimeline(markers: List<Long>, elapsedMs: Long, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val last = formatElapsed(markers.last())
    val description = if (markers.size == 1) {
        "1 momento marcado, en $last"
    } else {
        "${markers.size} momentos marcados. El último, en $last"
    }
    // La raya, en el centro de la fila: a la altura del texto de las píldoras.
    Box(
        modifier = modifier.fillMaxHeight().clearAndSetSemantics {
            contentDescription = description
            liveRegion = LiveRegionMode.Polite
        },
    ) {
        Canvas(Modifier.fillMaxWidth().height(TICK_HEIGHT).align(Alignment.Center)) {
            val tick = 3.dp.toPx()
            val y = size.height / 2
            drawLine(
                scheme.onSurfaceVariant.copy(alpha = 0.4f),
                Offset(tick / 2, y),
                Offset(size.width - tick / 2, y),
                strokeWidth = 4.dp.toPx(),
                cap = StrokeCap.Round,
            )
            markers.forEachIndexed { index, marker ->
                val isLast = index == markers.lastIndex
                val x = tick / 2 + (size.width - tick) * markerFraction(marker, elapsedMs)
                val half = if (isLast) y else y * 0.7f
                drawLine(
                    if (isLast) scheme.primary else scheme.primary.copy(alpha = 0.6f),
                    Offset(x, y - half + tick / 2),
                    Offset(x, y + half - tick / 2),
                    strokeWidth = tick,
                    cap = StrokeCap.Round,
                )
            }
        }
        Text(
            "Última $last",
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter),
        )
    }
}

/** Todas las horas marcadas, en orden. Solo informa: se escuchan después, desde la nota. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MarkersSheet(markers: List<Long>, onDismiss: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Text(
            if (markers.size == 1) "1 momento importante" else "${markers.size} momentos importantes",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 24.dp).semantics { heading() },
        )
        LazyVerticalGrid(
            columns = GridCells.Adaptive(with(LocalDensity.current) { 76.sp.toDp() }),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp),
            // Alto acotado: con muchas marcas la lista se desplaza y no llena la pantalla.
            modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
        ) {
            itemsIndexed(markers) { index, marker ->
                val isLast = index == markers.lastIndex
                Text(
                    formatElapsed(marker),
                    style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
                    color = if (isLast) scheme.primary else scheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.padding(vertical = 10.dp),
                )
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
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        NoteTemplate.entries.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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
            .height(48.dp)
            .glass(shape, fill = if (isSelected) LocalGlass.current.selected else null)
            .then(if (isSelected) Modifier.border(1.5.dp, scheme.primary, shape) else Modifier)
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

/** Colores de la tecla: cara con degradado de arriba abajo y el canto que le da volumen. */
private class KeyColors(val top: Color, val bottom: Color, val edge: Color, val content: Color)

private val KEY_DEPTH = 5.dp

/**
 * Botón principal con un relieve suave: canto inferior, brillo arriba y sombra. Al pulsarlo baja
 * hasta el canto, como una tecla. Tres estados: desactivado (pide elegir un tipo de grabación),
 * listo (negro; blanco en el tema oscuro) y grabando (rojo, con un halo que "respira").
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
    val colors = when {
        isRecording -> KeyColors(Color(0xFFEF4A4A), Color(0xFFD11F1F), Color(0xFF8F1414), Color.White)
        enabled && dark -> KeyColors(Color.White, Color(0xFFDCDCE6), Color(0xFF8E8E9C), Color(0xFF131318))
        enabled -> KeyColors(Color(0xFF3A3A45), Color(0xFF131318), Color.Black, Color.White)
        dark -> KeyColors(Color(0xFF34343F), Color(0xFF212129), Color(0xFF08080B), scheme.onSurfaceVariant)
        else -> KeyColors(Color.White, Color(0xFFE6E7F1), Color(0xFFC3C5D6), scheme.onSurfaceVariant)
    }
    val top by animateColorAsState(colors.top, tween(300), label = "keyTop")
    val bottom by animateColorAsState(colors.bottom, tween(300), label = "keyBottom")
    val edge by animateColorAsState(colors.edge, tween(300), label = "keyEdge")
    val content by animateColorAsState(colors.content, tween(300), label = "keyContent")

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val sink by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 600f),
        label = "keyPress",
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

    // Margen alrededor de la tecla para la sombra y el halo.
    Box(modifier.size(orbSize * 1.2f), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = orbSize.toPx() / 2f
            val shadowCenter = center + Offset(0f, 14.dp.toPx())
            drawCircle(
                Brush.radialGradient(
                    0.70f to (if (isRecording) Color(0xFFDC2626) else Color.Black).copy(alpha = if (dark) 0.45f else 0.24f),
                    1f to Color.Transparent,
                    center = shadowCenter,
                    radius = r * 1.2f,
                ),
                radius = r * 1.2f,
                center = shadowCenter,
            )
            if (isRecording) {
                val halo = (4.dp + 6.dp * breath).toPx()
                drawCircle(Color(0xFFDC2626).copy(alpha = 0.18f), radius = r + halo / 2, style = Stroke(halo))
            }
            // Canto: un círculo igual, desplazado hacia abajo.
            drawCircle(edge, radius = r, center = center + Offset(0f, KEY_DEPTH.toPx()))
        }

        Surface(
            onClick = onClick,
            enabled = enabled,
            shape = CircleShape,
            color = Color.Transparent,
            contentColor = content,
            interactionSource = interaction,
            modifier = Modifier
                .size(orbSize)
                .graphicsLayer { translationY = sink * (KEY_DEPTH.toPx() - 1.dp.toPx()) }
                .drawBehind {
                    drawCircle(Brush.verticalGradient(listOf(top, bottom)))
                    // Brillo en el borde de arriba y sombra interior en el de abajo.
                    drawCircle(
                        Brush.verticalGradient(
                            0f to Color.White.copy(alpha = if (top.luminance() > 0.5f) 0.9f else 0.35f),
                            0.35f to Color.Transparent,
                            0.7f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.25f),
                        ),
                        radius = size.minDimension / 2f - 1.dp.toPx(),
                        style = Stroke(2.dp.toPx()),
                    )
                }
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
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
