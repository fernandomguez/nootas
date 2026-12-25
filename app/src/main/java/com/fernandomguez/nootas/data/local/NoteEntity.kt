package com.fernandomguez.nootas.data.local

import androidx.room.ColumnInfo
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
    /** El cierre de la grabación falló: el `.m4a` podría no reproducirse. */
    @ColumnInfo(defaultValue = "0")
    val audioMayBeDamaged: Boolean = false,
    /** Momentos importantes: ms desde el inicio de la grabación, separados por comas. Ver `parseMarkers`. */
    @ColumnInfo(defaultValue = "")
    val markersMs: String = "",
    /** El título o el texto se han cambiado a mano desde la última respuesta de la IA. */
    @ColumnInfo(defaultValue = "0")
    val editedByUser: Boolean = false,
)
