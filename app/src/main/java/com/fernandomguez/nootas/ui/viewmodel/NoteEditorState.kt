package com.fernandomguez.nootas.ui.viewmodel

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import com.fernandomguez.nootas.data.local.NoteEntity

/**
 * Borrador de una edición. Vive en el ViewModel, no en el estado guardado de la pantalla: una
 * transcripción larga puede superar su límite de tamaño.
 */
class NoteEditorState(note: NoteEntity) {
    val noteId = note.id
    private val originalTitle = note.title
    val originalMarkdown = note.markdownContent

    /** Una nota solo audio no tiene texto: únicamente se le cambia el título. */
    val hasText = !originalMarkdown.isNullOrBlank()

    val title = TextFieldState(originalTitle)

    // Cursor al principio: al final, el primer foco saltaría al fondo de un texto largo.
    val text = TextFieldState(originalMarkdown.orEmpty(), initialSelection = TextRange.Zero)

    var saving by mutableStateOf(false)
    var saved by mutableStateOf(false)

    fun hasChanges(): Boolean =
        !title.text.contentEquals(originalTitle) || (hasText && !text.text.contentEquals(originalMarkdown))
}
