package com.fernandomguez.nootas.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fernandomguez.nootas.service.AudioRecordingService
import com.fernandomguez.nootas.ui.viewmodel.PendingQuestion
import kotlinx.coroutines.delay

/** Margen para que el segundo toque de un doble toque no responda a un diálogo recién abierto. */
private const val TAP_GUARD_MS = 500L

/** Pregunta al parar: qué hacer con la grabación recién guardada, o confirmar que se descarta. */
@Composable
fun AfterRecordingDialog(
    question: PendingQuestion,
    onCreateNote: () -> Unit,
    onKeepAudio: () -> Unit,
    onConfirmDiscard: (Boolean) -> Unit,
    onDiscard: () -> Unit,
) {
    var acceptsTaps by remember(question.noteId, question.confirmingDiscard) { mutableStateOf(false) }
    LaunchedEffect(question.noteId, question.confirmingDiscard) {
        delay(TAP_GUARD_MS)
        acceptsTaps = true
    }
    fun guarded(action: () -> Unit): () -> Unit = { if (acceptsTaps) action() }

    if (question.confirmingDiscard) {
        AlertDialog(
            onDismissRequest = guarded { onConfirmDiscard(false) },
            title = { Text("Descartar grabación") },
            text = { Text("Se borrarán la nota y su audio. Esta acción no se puede deshacer.") },
            confirmButton = {
                TextButton(onClick = guarded(onDiscard)) {
                    Text("Descartar", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = guarded { onConfirmDiscard(false) }) { Text("Cancelar") } },
        )
    } else {
        AlertDialog(
            onDismissRequest = guarded(onKeepAudio),
            title = { Text("Grabación guardada") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Duración: ${formatElapsed(question.durationMs)}")
                    if (question.markerCount > 0) {
                        Text(AudioRecordingService.notificationText(question.markerCount))
                    }
                }
            },
            // Las tres opciones van apiladas: en fila no caben en un móvil estrecho.
            confirmButton = {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Button(onClick = guarded(onCreateNote), modifier = Modifier.fillMaxWidth()) {
                        Text("Crear nota")
                    }
                    OutlinedButton(onClick = guarded(onKeepAudio), modifier = Modifier.fillMaxWidth()) {
                        Text("Guardar solo el audio")
                    }
                    TextButton(onClick = guarded { onConfirmDiscard(true) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Descartar", color = MaterialTheme.colorScheme.error)
                    }
                }
            },
        )
    }
}
