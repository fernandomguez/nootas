package com.fernandomguez.nootas.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.fernandomguez.nootas.data.local.NoteEntity
import com.fernandomguez.nootas.data.local.NoteStatus
import com.fernandomguez.nootas.data.local.parseMarkers
import com.fernandomguez.nootas.ui.theme.AuroraBackground
import com.fernandomguez.nootas.ui.theme.FloatingGlassCapsule
import com.fernandomguez.nootas.ui.theme.GlassPanel
import com.fernandomguez.nootas.ui.theme.LocalFloatingBarInset
import com.fernandomguez.nootas.ui.theme.glass
import com.fernandomguez.nootas.ui.viewmodel.ErrorSummary
import com.fernandomguez.nootas.ui.viewmodel.needsReprocessConfirmation
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.launch
import java.io.File

private val ACTION_CAPSULE_HEIGHT = 56.dp

@Composable
fun NoteDetailScreen(
    note: NoteEntity?,
    isProcessing: Boolean,
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onRetry: (Long) -> Unit,
    onReprocess: (Long) -> Unit,
    onExport: suspend (Long) -> File?,
    onExportAudio: suspend (Long) -> File?,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // La nota se lee, copia y comparte aunque se esté reprocesando o haya fallado.
    val markdown = note?.markdownContent?.takeIf { it.isNotBlank() }
    // Estado propio: la barra de acciones difumina el texto de la nota que pasa por debajo.
    val hazeState = rememberHazeState()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var confirmReprocess by rememberSaveable { mutableStateOf(false) }
    // El audio se puede escuchar siempre, salvo mientras se está grabando.
    val audio = rememberNoteAudio(note?.takeIf { it.status != NoteStatus.RECORDING }?.filePath)
    val markers = remember(note?.markersMs) { note?.let { parseMarkers(it.markersMs) }.orEmpty() }
    val durationMs = note?.durationMs ?: 0L
    val times = remember(audio, markers, durationMs) { NoteTimeActions(markers, durationMs, audio::playFrom) }
    // Los botones de momentos solo salen si la nota no lleva las horas (solo audio o nota antigua).
    val inlineTimes = remember(markdown, markers, durationMs) {
        markdown != null && hasTimeLinks(markdown, markers, durationMs)
    }
    // «Volver a procesar» si la nota está completada; si no, es «Reintentar» o «Procesar».
    fun process(note: NoteEntity) =
        if (note.status == NoteStatus.COMPLETED) onReprocess(note.id) else onRetry(note.id)
    fun requestProcess(note: NoteEntity) {
        if (needsReprocessConfirmation(note)) confirmReprocess = true else process(note)
    }

    Box(Modifier.fillMaxSize()) {
        AuroraBackground(Modifier.hazeSource(hazeState)) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
            ) {
                DetailHeader(note = note, isProcessing = isProcessing, onBack = onBack, onEdit = onEdit)
                if (note != null && note.status != NoteStatus.RECORDING) {
                    AudioPlayerPanel(
                        audio = audio,
                        filePath = note.filePath,
                        recordedDurationMs = note.durationMs,
                        onShare = {
                            scope.launch {
                                onExportAudio(note.id)?.let { file ->
                                    shareFile(context, file, "audio/mp4", note.title, "Compartir audio", onMessage)
                                }
                            }
                        },
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                        markers = if (inlineTimes) emptyList() else markers,
                    )
                }
                Column(
                    Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    if (note == null) {
                        GlassPanel(Modifier.fillMaxWidth()) {
                            Text("La nota no existe", style = MaterialTheme.typography.bodyLarge)
                        }
                    } else {
                        // Sin texto, o con el texto anterior debajo, se enseña en qué estado está.
                        if (markdown == null || note.status != NoteStatus.COMPLETED) {
                            NoteStatusContent(
                                note = note,
                                isProcessing = isProcessing,
                                hasPreviousNote = markdown != null,
                                onRetry = { requestProcess(note) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (markdown != null) {
                            GlassPanel(Modifier.fillMaxWidth(), contentPadding = 20.dp) {
                                MarkdownContent(markdown = markdown, times = times)
                                // Si no está completada, el botón es el de «Reintentar» o «Procesar» de arriba.
                                if (note.status == NoteStatus.COMPLETED) {
                                    Spacer(Modifier.height(12.dp))
                                    TextButton(
                                        onClick = { requestProcess(note) },
                                        enabled = !isProcessing,
                                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 8.dp),
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(if (isProcessing) "Procesando…" else "Volver a procesar")
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(if (markdown != null) LocalFloatingBarInset.current else navBarBottom + 24.dp))
            }
        }

        if (note != null && markdown != null) {
            FloatingGlassCapsule(
                hazeState = hazeState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = navBarBottom + 16.dp)
                    .widthIn(max = 360.dp)
                    .padding(horizontal = 24.dp)
                    .fillMaxWidth(),
                height = ACTION_CAPSULE_HEIGHT,
            ) {
                // Sonando, la pausa queda a mano aunque el reproductor se haya ido hacia arriba.
                if (audio.isPlaying) {
                    Button(
                        onClick = audio::pause,
                        modifier = Modifier.semantics { contentDescription = "Pausar audio" },
                        contentPadding = PaddingValues(horizontal = 16.dp),
                    ) {
                        Icon(Icons.Rounded.Pause, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            formatElapsed(audio.positionMs.toLong()),
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                        )
                    }
                }
                CapsuleAction(Icons.Rounded.ContentCopy, "Copiar") {
                    copyToClipboard(context, note.title, markdown)
                    onMessage("Nota copiada al portapapeles")
                }
                CapsuleAction(Icons.Rounded.Share, if (audio.isPlaying) ".md" else "Compartir .md") {
                    // El scope y el Context son los de la pantalla: si se sale, se cancela
                    // y no queda ninguna referencia a la Activity en el ViewModel.
                    scope.launch {
                        onExport(note.id)?.let { file -> shareFile(context, file, "text/markdown", note.title, "Compartir nota", onMessage) }
                    }
                }
            }
        }
    }

    if (confirmReprocess && note != null && !isProcessing) {
        ReprocessConfirmDialog(
            noteTitle = note.title,
            onConfirm = {
                confirmReprocess = false
                process(note)
            },
            onDismiss = { confirmReprocess = false },
        )
    }
}

@Composable
private fun DetailHeader(note: NoteEntity?, isProcessing: Boolean, onBack: () -> Unit, onEdit: (Long) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(start = 12.dp, end = 20.dp, top = 8.dp, bottom = 16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.glass(CircleShape),
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Atrás")
            }
            Spacer(Modifier.weight(1f))
            if (note != null && note.status != NoteStatus.RECORDING) {
                TextButton(
                    onClick = { onEdit(note.id) },
                    enabled = !isProcessing && note.status != NoteStatus.PROCESSING,
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Editar")
                }
            }
        }
        if (note != null) {
            Spacer(Modifier.height(16.dp))
            // Título (puesto por la IA al procesar) con el icono de la plantilla; la duración la muestra el reproductor.
            Row(
                Modifier.padding(start = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    templateIcon(note.templateType),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp),
                )
                Text(
                    note.title,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun CapsuleAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun NoteStatusContent(
    note: NoteEntity,
    isProcessing: Boolean,
    hasPreviousNote: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showDetail by rememberSaveable { mutableStateOf(false) }
    GlassPanel(modifier) {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatusPill(if (isProcessing) NoteStatus.PROCESSING else note.status)
            if (note.status == NoteStatus.PROCESSING || isProcessing) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.5.dp)
            }
        }
        when (note.status) {
            NoteStatus.RECORDING -> Text("La grabación sigue en curso.")
            NoteStatus.PROCESSING -> Text("Procesando el audio. Puede tardar unos minutos en grabaciones largas.")
            NoteStatus.PENDING -> Text(
                when {
                    // Con el procesado ya encolado no hay botón «Procesar»: no se menciona.
                    !hasPreviousNote && isProcessing -> "Esperando para crear la nota. Hace falta conexión."
                    !hasPreviousNote -> "Solo está guardado el audio. Puedes crear la nota con «Procesar»."
                    isProcessing -> "Esperando para volver a procesar el audio. Hace falta conexión."
                    else -> "El audio está guardado y pendiente de volver a procesar."
                },
            )
            NoteStatus.ERROR -> {
                // Mensaje resumido; el detalle técnico solo bajo demanda (nunca stack traces).
                Text(
                    ErrorSummary.summarize(note.errorMessage),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    "El audio sigue guardado en el dispositivo.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!note.errorMessage.isNullOrBlank()) {
                    TextButton(
                        onClick = { showDetail = !showDetail },
                        // Alineado con el borde del texto del panel.
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 8.dp),
                    ) {
                        Text(if (showDetail) "Ocultar detalle técnico" else "Ver detalle técnico")
                    }
                    if (showDetail) {
                        SelectionContainer {
                            Text(
                                note.errorMessage,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            NoteStatus.COMPLETED -> Text("La nota no tiene contenido.")
        }
        if (hasPreviousNote) {
            Text("La nota de abajo es la anterior.", style = MaterialTheme.typography.bodyMedium)
        }
        if (note.audioMayBeDamaged && (note.status == NoteStatus.PENDING || note.status == NoteStatus.ERROR)) {
            Text(
                "El audio puede estar dañado: falló el cierre de la grabación.",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if ((note.status == NoteStatus.PENDING || note.status == NoteStatus.ERROR) && !isProcessing) {
            Button(onClick = onRetry) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (note.status == NoteStatus.ERROR) "Reintentar" else "Procesar")
            }
        }
      }
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}

/** Abre el selector de Android (WhatsApp, Drive, Gmail...) con un archivo de `cacheDir/exports`. */
private fun shareFile(
    context: Context,
    file: File,
    mimeType: String,
    title: String,
    chooserTitle: String,
    onMessage: (String) -> Unit,
) {
    try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            // ClipData además de EXTRA_STREAM: algunas apps solo leen el permiso desde aquí.
            clipData = ClipData.newRawUri(title, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, chooserTitle).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    } catch (e: Exception) {
        onMessage("No se pudo compartir el archivo.")
    }
}
