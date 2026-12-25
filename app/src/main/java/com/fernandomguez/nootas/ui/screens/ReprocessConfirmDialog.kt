package com.fernandomguez.nootas.ui.screens

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable

/** Aviso antes de procesar de nuevo una nota con cambios hechos a mano. */
@Composable
fun ReprocessConfirmDialog(noteTitle: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Volver a procesar") },
        text = { Text("La nota «$noteTitle» tiene cambios hechos a mano. Se perderán al crear la nota nueva.") },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("Procesar", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
