package com.fernandomguez.nootas.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {

    @Query("SELECT * FROM notes ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE id = :id")
    fun observeById(id: Long): Flow<NoteEntity?>

    @Query("SELECT * FROM notes WHERE id = :id")
    suspend fun getById(id: Long): NoteEntity?

    @Insert
    suspend fun insert(note: NoteEntity): Long

    @Update
    suspend fun update(note: NoteEntity)

    @Delete
    suspend fun delete(note: NoteEntity)

    /** Solo las marcas, para no pisar lo que se esté guardando a la vez en otras columnas. */
    @Query("UPDATE notes SET markersMs = :markersMs WHERE id = :id")
    suspend fun updateMarkers(id: Long, markersMs: String)

    /** Lo que sabe el servicio al cerrar la grabación; el estado lo cambia quien la finaliza. */
    @Query("UPDATE notes SET durationMs = :durationMs, audioMayBeDamaged = :audioMayBeDamaged WHERE id = :id")
    suspend fun updateRecordingResult(id: Long, durationMs: Long, audioMayBeDamaged: Boolean)

    /** Solo el estado y el error, para no pisar título ni texto con una copia antigua de la fila. */
    @Query("UPDATE notes SET status = :status, errorMessage = :errorMessage WHERE id = :id")
    suspend fun updateStatus(id: Long, status: NoteStatus, errorMessage: String?)

    /**
     * Cambios hechos a mano. No actúa si la nota se está grabando o procesando, ni si el texto ya no es
     * [previousMarkdown] (ha llegado otro entretanto). Devuelve las filas cambiadas (0 o 1).
     */
    @Query(
        "UPDATE notes SET title = :title, markdownContent = :markdownContent, editedByUser = :editedByUser " +
            "WHERE id = :id AND status NOT IN ('PROCESSING','RECORDING') AND markdownContent IS :previousMarkdown"
    )
    suspend fun updateContent(
        id: Long,
        title: String,
        markdownContent: String?,
        editedByUser: Boolean,
        previousMarkdown: String?,
    ): Int

    /** Borra la fila de una grabación descartada, solo si nadie la ha finalizado ya. */
    @Query("DELETE FROM notes WHERE id = :id AND status = 'RECORDING'")
    suspend fun deleteIfRecording(id: Long)

    /** Deja en PENDING la grabación terminada sin pisar las marcas ni quitar un aviso de daño ya guardado. */
    @Query(
        "UPDATE notes SET status = 'PENDING', durationMs = :durationMs, " +
            "audioMayBeDamaged = MAX(audioMayBeDamaged, :audioMayBeDamaged) WHERE id = :id"
    )
    suspend fun finishRecording(id: Long, durationMs: Long, audioMayBeDamaged: Boolean)

    /** Devuelve a PENDING las notas que quedaron a medias si se mató el proceso, para poder reintentarlas. */
    @Query("UPDATE notes SET status = 'PENDING' WHERE status IN ('PROCESSING','RECORDING')")
    suspend fun resetInterrupted()
}
