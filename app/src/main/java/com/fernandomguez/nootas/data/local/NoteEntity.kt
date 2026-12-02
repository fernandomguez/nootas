package com.fernandomguez.nootas.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class NoteStatus { RECORDING, PENDING, PROCESSING, COMPLETED, ERROR }

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    /** Ruta absoluta del archivo `.m4a` en almacenamiento interno privado. */
    val filePath: String,
    /** Nombre del enum `NoteTemplate` (bloque gemini); se guarda como String para no acoplar capas. */
    val templateType: String,
    val status: NoteStatus,
    val markdownContent: String? = null,
    val errorMessage: String? = null,
    /** Epoch en milisegundos. */
    val createdAt: Long,
    val durationMs: Long = 0,
)
