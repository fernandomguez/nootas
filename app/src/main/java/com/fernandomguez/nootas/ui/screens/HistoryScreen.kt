package com.fernandomguez.nootas.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.Checkbox
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import java.io.File
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.automirrored.rounded.Subject
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fernandomguez.nootas.data.local.NoteEntity
import com.fernandomguez.nootas.data.local.NoteStatus
import com.fernandomguez.nootas.ui.theme.GlassPanel
import com.fernandomguez.nootas.ui.theme.LargeTitle
import com.fernandomguez.nootas.ui.theme.LocalFloatingBarInset
import com.fernandomguez.nootas.ui.theme.glass

@Composable
fun HistoryScreen(
    notes: List<NoteEntity>,
    processingIds: Set<Long>,
    onOpenNote: (Long) -> Unit,
    onStartRecording: () -> Unit,
    onRetry: (Long) -> Unit,
    onDelete: (Long) -> Unit,
) {
    var pendingDelete by remember { mutableStateOf<NoteEntity?>(null) }
    var selecting by remember { mutableStateOf(false) }
    var confirmBulk by remember { mutableStateOf(false) }
    val selected = remember { mutableStateListOf<Long>() }
    fun isSelectable(n: NoteEntity) = n.status != NoteStatus.RECORDING && n.id !in processingIds
    // Si una nota desaparece o empieza a procesarse, sale de la selección.
    LaunchedEffect(notes, processingIds) {
        val valid = notes.filter { isSelectable(it) }.map { it.id }.toSet()
        selected.retainAll(valid)
        if (notes.isEmpty()) selecting = false
    }
    val bottomInset = LocalFloatingBarInset.current

    Column(Modifier.fillMaxSize()) {
        LargeTitle(
            title = "Notas",
            subtitle = when (notes.size) {
                0 -> null
                1 -> "1 grabación"
                else -> "${notes.size} grabaciones"
            },
        )

        if (notes.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                if (selecting) {
                    TextButton(onClick = { selecting = false; selected.clear() }) { Text("Cancelar") }
                    Text("${selected.size} seleccionadas", style = MaterialTheme.typography.labelLarge)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val all = notes.filter { isSelectable(it) }.map { it.id }
                        TextButton(onClick = {
                            if (selected.size == all.size) selected.clear()
                            else { selected.clear(); selected.addAll(all) }
                        }) { Text(if (selected.size == all.size && all.isNotEmpty()) "Ninguna" else "Todas") }
                        IconButton(onClick = { confirmBulk = true }, enabled = selected.isNotEmpty()) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Borrar seleccionadas",
                                tint = if (selected.isNotEmpty()) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.size(1.dp))
                    TextButton(onClick = { selecting = true }) { Text("Seleccionar") }
                }
            }
        }

        if (notes.isEmpty()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = bottomInset),
                contentAlignment = Alignment.Center,
            ) {
                GlassPanel(Modifier.fillMaxWidth(), contentPadding = 28.dp) {
                    Box(
                        Modifier
                            .size(64.dp)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f), CircleShape)
                            .align(Alignment.CenterHorizontally),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Mic, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "Aún no hay grabaciones",
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "Graba una clase y aquí aparecerá su nota.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(20.dp))
                    Button(onClick = onStartRecording, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                        Text("Grabar")
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = bottomInset),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(notes, key = { it.id }) { note ->
                    NoteRow(
                        note = note,
                        isProcessing = note.id in processingIds,
                        selecting = selecting,
                        selectable = isSelectable(note),
                        checked = note.id in selected,
                        onToggle = {
                            if (note.id in selected) selected.remove(note.id) else selected.add(note.id)
                        },
                        onLongPress = {
                            if (isSelectable(note)) {
                                selecting = true
                                if (note.id !in selected) selected.add(note.id)
                            }
                        },
                        onClick = { onOpenNote(note.id) },
                        onRetry = { onRetry(note.id) },
                        onDelete = { pendingDelete = note },
                    )
                }
            }
        }
    }

    if (confirmBulk) {
        AlertDialog(
            onDismissRequest = { confirmBulk = false },
            title = { Text("Borrar ${selected.size} notas") },
            text = { Text("Se borrarán las notas seleccionadas y sus audios. Esta acción no se puede deshacer.") },
            confirmButton = {
                TextButton(onClick = {
                    selected.toList().forEach(onDelete)
                    selected.clear()
                    selecting = false
                    confirmBulk = false
                }) { Text("Borrar", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmBulk = false }) { Text("Cancelar") } },
        )
    }

    pendingDelete?.let { note ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Borrar nota") },
            text = { Text("Se borrarán la nota «${note.title}» y su audio. Esta acción no se puede deshacer.") },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(note.id)
                    pendingDelete = null
                }) { Text("Borrar", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancelar") } },
        )
    }
}

internal fun templateIcon(templateType: String): ImageVector = when (templateType) {
    "MEETING" -> Icons.Rounded.Groups
    "CONVERSATION" -> Icons.Rounded.Forum
    "TRANSCRIPT" -> Icons.AutoMirrored.Rounded.Subject
    else -> Icons.Rounded.School
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NoteRow(
    note: NoteEntity,
    isProcessing: Boolean,
    selecting: Boolean,
    selectable: Boolean,
    checked: Boolean,
    onToggle: () -> Unit,
    onLongPress: () -> Unit,
    onClick: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit,
) {
    val status = if (isProcessing) NoteStatus.PROCESSING else note.status
    val tint = statusColor(status)
    val sizeText = remember(note.filePath, note.status) { formatSize(File(note.filePath).length()) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .glass(MaterialTheme.shapes.large)
            .combinedClickable(
                onClick = { if (selecting) { if (selectable) onToggle() } else onClick() },
                onLongClick = onLongPress,
            )
            .padding(start = 16.dp, top = 14.dp, bottom = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (selecting) {
            Checkbox(checked = checked, onCheckedChange = { onToggle() }, enabled = selectable)
        }
        Box(
            Modifier
                .size(44.dp)
                .background(tint.copy(alpha = 0.16f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(templateIcon(note.templateType), contentDescription = null, tint = tint)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(note.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            // El título ya no lleva la fecha (lo pone la IA), así que va aquí junto a la duración.
            Text(
                "${formatDate(note.createdAt)} · ${formatElapsed(note.durationMs)} · $sizeText",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            StatusPill(status)
        }
        if (!selecting) {
        val canRetry = (note.status == NoteStatus.PENDING || note.status == NoteStatus.ERROR) && !isProcessing
        when {
            isProcessing -> Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
            }
            canRetry -> IconButton(onClick = onRetry) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Reintentar", tint = MaterialTheme.colorScheme.primary)
            }
        }
        if (note.status != NoteStatus.RECORDING && !isProcessing) {
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Borrar", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        }
    }
}
