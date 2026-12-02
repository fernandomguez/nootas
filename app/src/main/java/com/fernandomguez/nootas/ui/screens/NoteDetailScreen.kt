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
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCopy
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.fernandomguez.nootas.data.local.NoteEntity
import com.fernandomguez.nootas.data.local.NoteStatus
import com.fernandomguez.nootas.ui.theme.AuroraBackground
import com.fernandomguez.nootas.ui.theme.FloatingGlassCapsule
import com.fernandomguez.nootas.ui.theme.GlassPanel
import com.fernandomguez.nootas.ui.theme.LocalFloatingBarInset
import com.fernandomguez.nootas.ui.theme.glass
import com.fernandomguez.nootas.ui.viewmodel.ErrorSummary
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun NoteDetailScreen(
    note: NoteEntity?,
    isProcessing: Boolean,
    onBack: () -> Unit,
    onRetry: (Long) -> Unit,
    onReprocess: (Long) -> Unit,
    onExport: suspend (Long) -> File?,
    onExportAudio: suspend (Long) -> File?,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val markdown = note?.markdownContent?.takeIf { note.status == NoteStatus.COMPLETED && it.isNotBlank() }
    // Estado propio: la barra de acciones difumina el texto de la nota que pasa por debajo.
    val hazeState = rememberHazeState()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(Modifier.fillMaxSize()) {
        AuroraBackground(Modifier.hazeSource(hazeState)) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
            ) {
                DetailHeader(note = note, onBack = onBack)
                // El audio se puede escuchar siempre, salvo mientras se está grabando.
                if (note != null && note.status != NoteStatus.RECORDING) {
                    AudioPlayerPanel(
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
                    )
                }
                Box(Modifier.padding(horizontal = 16.dp)) {
                    when {
                        note == null -> GlassPanel(Modifier.fillMaxWidth()) {
                            Text("La nota no existe", style = MaterialTheme.typography.bodyLarge)
                        }
                        markdown != null -> GlassPanel(Modifier.fillMaxWidth(), contentPadding = 20.dp) {
                            MarkdownContent(markdown = markdown)
                            Spacer(Modifier.height(12.dp))
                            TextButton(
                                onClick = { onReprocess(note.id) },
                                enabled = !isProcessing,
                                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 8.dp),
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (isProcessing) "Procesando…" else "Volver a procesar")
                            }
                        }
                        else -> NoteStatusContent(
                            note = note,
                            isProcessing = isProcessing,
                            onRetry = { onRetry(note.id) },
                            modifier = Modifier.fillMaxWidth(),
                        )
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
                    .padding(horizontal = 24.dp),
            ) {
                CapsuleAction(Icons.Rounded.ContentCopy, "Copiar") {
                    copyToClipboard(context, note.title, markdown)
                    onMessage("Nota copiada al portapapeles")
                }
                CapsuleAction(Icons.Rounded.Share, "Compartir .md") {
                    // El scope y el Context son los de la pantalla: si se sale, se cancela
                    // y no queda ninguna referencia a la Activity en el ViewModel.
                    scope.launch {
                        onExport(note.id)?.let { file -> shareFile(context, file, "text/markdown", note.title, "Compartir nota", onMessage) }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailHeader(note: NoteEntity?, onBack: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(start = 12.dp, end = 20.dp, top = 8.dp, bottom = 16.dp),
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.glass(CircleShape),
        ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Atrás")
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
private fun RowScope.CapsuleAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.weight(1f)) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun NoteStatusContent(
    note: NoteEntity,
    isProcessing: Boolean,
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
            NoteStatus.PENDING -> Text("El audio está guardado y pendiente de procesar.")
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
