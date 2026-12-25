package com.fernandomguez.nootas.data.remote

import java.io.File

/**
 * Strategy de procesamiento de audio. La UI y el ViewModel solo conocen esta interfaz,
 * nunca la implementación concreta (Gemini u otra).
 */
interface AudioProcessor {
    /** [markersMs]: momentos que el usuario marcó como importantes, en milisegundos desde el inicio. */
    suspend fun processAudio(
        audioFile: File,
        template: NoteTemplate,
        apiKey: String,
        markersMs: List<Long> = emptyList(),
    ): Result<String>
}
