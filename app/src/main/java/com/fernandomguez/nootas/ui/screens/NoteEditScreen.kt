package com.fernandomguez.nootas.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.fernandomguez.nootas.ui.theme.AuroraBackground
import com.fernandomguez.nootas.ui.theme.LocalGlass
import com.fernandomguez.nootas.ui.viewmodel.NoteEditorState

/**
 * Editar el título y el Markdown tal cual. Los botones van arriba y el texto ocupa el resto con su
 * propio scroll, así el teclado no tapa ni los botones ni el cursor.
 */
@Composable
fun NoteEditScreen(
    /** null mientras se cargan las notas, o si la nota ya no existe. */
    editor: NoteEditorState?,
    onSave: () -> Unit,
    onClose: () -> Unit,
) {
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    var textFocused by remember { mutableStateOf(false) }
    // En horizontal con el teclado abierto apenas queda alto: se cede todo al texto.
    val compact = textFocused &&
        WindowInsets.ime.getBottom(LocalDensity.current) > 0 &&
        LocalWindowInfo.current.containerDpSize.height < 480.dp
    val close = {
        focusManager.clearFocus()
        onClose()
    }
    val cancel = {
        when {
            editor?.saving == true -> Unit // se está guardando: se cerrará solo
            editor?.hasChanges() == true -> confirmDiscard = true
            else -> close()
        }
    }
    BackHandler(onBack = cancel)
    LaunchedEffect(editor?.saved) { if (editor?.saved == true) close() }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Descartar cambios") },
            text = { Text("Los cambios sin guardar se perderán.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    close()
                }) { Text("Descartar", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Seguir editando") } },
        )
    }

    AuroraBackground {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = if (compact) 0.dp else 8.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 0.dp else 8.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = cancel) { Text("Cancelar") }
                Spacer(Modifier.weight(1f))
                Button(onClick = onSave, enabled = editor != null && !editor.saving) { Text("Guardar") }
            }
            if (editor == null) {
                Text("La nota no existe", style = MaterialTheme.typography.bodyLarge)
                return@Column
            }
            val colors = OutlinedTextFieldDefaults.colors(
                unfocusedContainerColor = LocalGlass.current.control,
                focusedContainerColor = LocalGlass.current.control,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
            )
            if (!compact) {
                OutlinedTextField(
                    state = editor.title,
                    label = { Text("Título") },
                    lineLimits = TextFieldLineLimits.SingleLine,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done,
                    ),
                    onKeyboardAction = { focusManager.clearFocus() },
                    shape = MaterialTheme.shapes.medium,
                    colors = colors,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (editor.hasText) {
                OutlinedTextField(
                    state = editor.text,
                    label = if (compact) null else ({ Text("Texto") }),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    scrollState = rememberScrollState(),
                    shape = MaterialTheme.shapes.medium,
                    colors = colors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .onFocusChanged { textFocused = it.isFocused },
                )
            }
        }
    }
}
