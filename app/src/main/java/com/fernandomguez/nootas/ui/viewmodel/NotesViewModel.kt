package com.fernandomguez.nootas.ui.viewmodel

import android.app.Application
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fernandomguez.nootas.data.local.AppDatabase
import com.fernandomguez.nootas.data.local.NoteDao
import com.fernandomguez.nootas.data.local.NoteEntity
import com.fernandomguez.nootas.data.local.NoteStatus
import com.fernandomguez.nootas.data.local.RecordingStorage
import com.fernandomguez.nootas.data.local.SecurePreferences
import com.fernandomguez.nootas.data.local.ThemeMode
import com.fernandomguez.nootas.data.local.ThemePreferences
import com.fernandomguez.nootas.data.remote.NoteTemplate
import com.fernandomguez.nootas.data.remote.PromptTemplates
import com.fernandomguez.nootas.service.AudioRecordingService
import com.fernandomguez.nootas.work.ProcessNoteWorker
import androidx.work.WorkManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Acción tras parar una grabación válida (ya en PENDING). */
internal enum class AfterStop { ASK, KEEP_PENDING_UNCLOSED, KEEP_PENDING_DAMAGED }

/** Si procesar de nuevo la nota borraría texto cambiado a mano: entonces se pregunta antes. */
internal fun needsReprocessConfirmation(note: NoteEntity): Boolean =
    note.editedByUser && !note.markdownContent.isNullOrBlank()

/** Qué hacer al guardar una edición a mano. */
internal sealed interface NoteEdit {
    data class Save(val title: String, val markdownContent: String?, val editedByUser: Boolean) : NoteEdit
    data object Unchanged : NoteEdit
    data class Rejected(val reason: String) : NoteEdit
}

/** Grabación recién guardada sobre la que el usuario aún no ha decidido qué hacer. */
data class PendingQuestion(
    val noteId: Long,
    val durationMs: Long,
    val markerCount: Int,
    /** Se ha pulsado «Descartar» y falta confirmarlo. */
    val confirmingDiscard: Boolean = false,
)

data class UiState(
    val notes: List<NoteEntity> = emptyList(),
    /** null hasta que el usuario elige modo: el botón de grabar está desactivado sin modo. */
    val selectedTemplate: NoteTemplate? = null,
    val isRecording: Boolean = false,
    val elapsedMs: Long = 0,
    /** Momentos importantes (ms desde el inicio) de la grabación en curso o de la última. */
    val markers: List<Long> = emptyList(),
    val themeMode: ThemeMode = ThemeMode.AUTO,
    val hasApiKey: Boolean = false,
    /** API key enmascarada (`AIza…xyz1`) para Settings; nunca la key completa. */
    val maskedApiKey: String? = null,
    /** Ids de las notas que se están procesando en este momento. */
    val processingIds: Set<Long> = emptySet(),
    /** Pregunta al parar. Solo vive en memoria: si la app se cierra, la nota queda pendiente. */
    val pendingQuestion: PendingQuestion? = null,
    /** Borrador de la última edición abierta. */
    val editor: NoteEditorState? = null,
    /** Modo elegido en el filtro de Notas (nombre de `NoteTemplate`); null es «Todas». */
    val modeFilter: String? = null,
    /** Último resultado del buscador de Notas; puede ir por detrás de lo que se está escribiendo. */
    val searchResult: SearchResult = SearchResult(),
    /** Errores y avisos de un solo uso. */
    val message: String? = null,
)

/**
 * Única fuente de verdad de la UI. No llama a la IA directamente: encola [ProcessNoteWorker], que
 * solo conoce la interfaz `AudioProcessor` (la implementación concreta está en `ProcessorProvider`).
 */
class NotesViewModel(
    app: Application,
    private val dao: NoteDao,
    private val prefs: SecurePreferences,
    private val themePrefs: ThemePreferences,
) : AndroidViewModel(app) {

    // El tema se lee ya al crear el estado: si llegara después, la app parpadearía al abrirse.
    private val _uiState = MutableStateFlow(UiState(themeMode = themePrefs.get()))
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    /**
     * Nivel del micrófono (0..1) para las ondas de voz. Va aparte de [uiState] para no recomponer
     * todas las pantallas 10 veces por segundo: solo lo recoge el dibujo de las ondas.
     */
    val micLevel: StateFlow<Float> = AudioRecordingService.micLevel

    /** Texto del buscador de Notas. Solo en memoria: al abrir la app de nuevo empieza vacío. */
    val searchQuery = TextFieldState()

    /** Nota en curso de grabación (o arrancando / finalizando). Solo se toca desde el main thread. */
    private var currentNoteId: Long? = null
    private var currentFile: File? = null
    private var recordingStartedAt: Long = 0
    private var timerJob: Job? = null
    /** Espera de arranque del servicio; se cancela en cuanto empieza la finalización. */
    private var startWaitJob: Job? = null
    private var finalizing = false
    /** .m4a de una nota que quedó en PENDING sin confirmación de cierre (KEEP_PENDING_UNCLOSED). */
    private var unclosedFilePath: String? = null

    init {
        viewModelScope.launch { observeSearch() }
        viewModelScope.launch {
            val adoptedId = recoverOrResetInterrupted()
            launch { dao.observeAll().collect { notes -> _uiState.update { it.copy(notes = notes) } } }
            launch { observeRecordingState() }
            launch { AudioRecordingService.markers.collect { marks -> _uiState.update { it.copy(markers = marks) } } }
            launch { observeProcessingWork() }
            // Si se adoptó una grabación pero el servicio paró entre la recuperación y el arranque del
            // colector (no hubo transición true→false que observar), se finaliza aquí para que la nota
            // no quede atascada en RECORDING. `finalizing` evita la doble finalización.
            if (adoptedId != null && currentNoteId == adoptedId && !AudioRecordingService.isRecording.value && !finalizing) {
                launch { finalizeRecording() }
            }
        }
        refreshApiKeyState()
    }

    // region Grabación

    fun selectTheme(mode: ThemeMode) {
        themePrefs.set(mode)
        _uiState.update { it.copy(themeMode = mode) }
    }

    fun startRecording() {
        if (currentNoteId != null || AudioRecordingService.isRecording.value) return
        val context = getApplication<Application>()
        val template = _uiState.value.selectedTemplate ?: return
        val now = System.currentTimeMillis()
        // Reserva el slot antes de cualquier suspensión para ignorar dobles pulsaciones.
        currentNoteId = PLACEHOLDER_ID
        // Una pregunta sin responder equivale a «Guardar solo el audio».
        _uiState.update { it.copy(pendingQuestion = null) }
        startWaitJob = viewModelScope.launch {
            try {
                val file = withContext(Dispatchers.IO) { RecordingStorage.newRecordingFile(context) }
                val id = dao.insert(
                    NoteEntity(
                        title = "${template.displayName} · ${TITLE_FORMAT.get()!!.format(Date(now))}",
                        filePath = file.absolutePath,
                        templateType = template.name,
                        status = NoteStatus.RECORDING,
                        createdAt = now,
                    )
                )
                currentNoteId = id
                currentFile = file
                recordingStartedAt = now
                AudioRecordingService.start(context, file, id, template.displayName)

                // El servicio puede fallar al preparar el micrófono (ocupado, permiso revocado...).
                val started = withTimeoutOrNull(START_TIMEOUT_MS) {
                    AudioRecordingService.isRecording.first { it }
                }
                if (started == null) {
                    // StateFlow es conflado: un true→false rápido puede no verse aquí. Solo se descarta
                    // si esta grabación sigue siendo la actual y nadie la está finalizando; además
                    // discardCurrent nunca borra una nota que ya no esté en RECORDING (p. ej. PENDING).
                    if (currentNoteId == id && !finalizing) {
                        // Por si el servicio arrancó tarde: que no siga grabando a un archivo huérfano.
                        stopServiceSafely()
                        val hasAudio = withContext(Dispatchers.IO) { file.isFile && file.length() > 0 }
                        if (hasAudio) {
                            // Se grabó algo (el true→false se perdió por conflación): conservarlo.
                            startWaitJob = null // finalizeRecording no debe cancelar esta corrutina
                            finalizeRecording()
                        } else if (discardCurrent(id, file)) {
                            postMessage("No se pudo iniciar la grabación. Comprueba que el micrófono está libre.")
                        }
                    }
                } else if (currentNoteId == id && !finalizing) {
                    startTimer()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val id = currentNoteId
                if (id == PLACEHOLDER_ID) {
                    clearCurrent()
                } else if (id != null && !finalizing) {
                    stopServiceSafely()
                    discardCurrent(id, currentFile)
                }
                postMessage("No se pudo iniciar la grabación.")
            }
        }
    }

    fun stopRecording() {
        val id = currentNoteId
        if (id == null || id == PLACEHOLDER_ID) {
            // Sin nota asociada (o aún creándose): si el servicio graba, se para igualmente para que
            // el botón Parar nunca quede inútil.
            if (AudioRecordingService.isRecording.value && !stopServiceSafely()) {
                postMessage("No se pudo detener la grabación. Inténtalo de nuevo.")
            }
            return
        }
        if (finalizing) return
        if (!stopServiceSafely()) {
            postMessage("No se pudo detener la grabación. Inténtalo de nuevo.")
            return
        }
        viewModelScope.launch { finalizeRecording() }
    }

    /** Marca como importante el momento actual de la grabación. */
    fun markImportant() {
        if (runCatching { AudioRecordingService.mark(getApplication()) }.isFailure) {
            postMessage("No se pudo marcar el momento. Inténtalo de nuevo.")
        }
    }

    /** Quita la última marca. */
    fun undoMark() {
        if (runCatching { AudioRecordingService.undoMark(getApplication()) }.isFailure) {
            postMessage("No se pudo deshacer la marca. Inténtalo de nuevo.")
        }
    }

    /**
     * Para el servicio sin tumbar la app: `startService` puede lanzar IllegalStateException
     * (p. ej. app en segundo plano). Devuelve si la orden se envió.
     */
    private fun stopServiceSafely(): Boolean =
        runCatching { AudioRecordingService.stop(getApplication()) }.isSuccess

    /**
     * Cierra la grabación en curso (el usuario la paró o el servicio terminó por su cuenta):
     * valida el archivo y deja la nota en PENDING antes de cualquier llamada de red.
     */
    private suspend fun finalizeRecording() {
        val id = currentNoteId ?: return
        val file = currentFile ?: return
        if (finalizing) return
        finalizing = true
        // La espera de arranque ya no debe poder descartar esta nota.
        startWaitJob?.cancel()
        startWaitJob = null
        try {
            stopTimer()
            // Antes de esperar al cierre, para que la espera no cuente como grabación.
            val elapsedMs = System.currentTimeMillis() - recordingStartedAt
            val recorderClosed = withTimeoutOrNull(STOP_TIMEOUT_MS) {
                AudioRecordingService.isRecording.first { !it }
            } != null
            // Con timeout el servicio aún no sabe cómo ha ido el cierre.
            val stopFailed = recorderClosed && AudioRecordingService.lastStopFailed
            // La medida del servicio manda (es la que él guarda); la propia solo si no la conoce.
            val durationMs = AudioRecordingService.lastDurationMs ?: elapsedMs
            val valid = waitForFile(file)
            if (!valid) {
                // Sin audio: grabación muy corta (el servicio borra el archivo) o que no llegó a guardarse.
                if (discardCurrent(id, file)) {
                    postMessage(noAudioMessage(durationMs))
                }
                return
            }
            if (dao.getById(id) == null) {
                clearCurrent()
                return
            }
            dao.finishRecording(id, durationMs, stopFailed)
            clearCurrent()
            when (afterStopAction(recorderClosed, stopFailed)) {
                // Nada se envía a la IA hasta que el usuario elija «Crear nota».
                AfterStop.ASK -> {
                    val question = PendingQuestion(id, durationMs, AudioRecordingService.markers.value.size)
                    _uiState.update { it.copy(pendingQuestion = question) }
                }
                // El .m4a puede no estar cerrado del todo: no se procesa solo; el usuario reintenta a mano.
                AfterStop.KEEP_PENDING_UNCLOSED -> {
                    // Se recuerda qué archivo puede seguir escribiéndose para bloquear el reintento
                    // mientras el servicio siga grabando.
                    unclosedFilePath = file.absolutePath
                    postMessage("Grabación guardada como pendiente. Si el audio está completo, reinténtala desde el historial.")
                }
                // Falló stop(): no se envía solo; el usuario decide si procesarla o borrarla.
                AfterStop.KEEP_PENDING_DAMAGED ->
                    postMessage("La grabación se ha guardado, pero puede estar dañada. Puedes intentar procesarla o borrarla.")
            }
        } finally {
            finalizing = false
            // Cada grabación exige elegir modo de nuevo: así no se graba en el modo de la anterior.
            _uiState.update { it.copy(elapsedMs = 0, selectedTemplate = null) }
        }
    }

    private suspend fun waitForFile(file: File): Boolean = withContext(Dispatchers.IO) {
        repeat(FILE_POLL_ATTEMPTS) {
            if (file.isFile && file.length() > 0) return@withContext true
            delay(FILE_POLL_INTERVAL_MS)
        }
        file.isFile && file.length() > 0
    }

    /**
     * Descarta la grabación en curso (fila + .m4a) solo si la nota sigue en RECORDING.
     * Nunca borra una nota que ya esté en PENDING u otro estado. Devuelve si se descartó.
     */
    private suspend fun discardCurrent(id: Long, file: File?): Boolean {
        stopTimer()
        val note = dao.getById(id)
        val discard = note == null || canDiscardRecording(note.status)
        if (discard) {
            note?.let { dao.delete(it) }
            file?.let { withContext(Dispatchers.IO) { it.delete() } }
        }
        clearCurrent()
        _uiState.update { it.copy(elapsedMs = 0) }
        return discard
    }

    private fun clearCurrent() {
        currentNoteId = null
        currentFile = null
    }

    private suspend fun observeRecordingState() {
        var wasRecording = AudioRecordingService.isRecording.value
        AudioRecordingService.isRecording.collect { recording ->
            _uiState.update { it.copy(isRecording = recording) }
            // El servicio paró sin que el usuario lo pidiera (error, sistema): finaliza igualmente.
            if (wasRecording && !recording && currentNoteId != null && currentNoteId != PLACEHOLDER_ID && !finalizing) {
                viewModelScope.launch { finalizeRecording() }
            }
            wasRecording = recording
        }
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (isActive) {
                _uiState.update { it.copy(elapsedMs = System.currentTimeMillis() - recordingStartedAt) }
                delay(1000)
            }
        }
    }

    private fun stopTimer() {
        timerJob?.cancel()
        timerJob = null
    }

    /**
     * Si el servicio sigue grabando (la Activity se cerró y se reabrió en el mismo proceso),
     * adopta la nota RECORDING en vez de resetearla. Si no, `resetInterrupted` devuelve a
     * PENDING lo que quedó a medias al morir el proceso.
     */
    /** Devuelve el id de la nota RECORDING adoptada, o null. */
    private suspend fun recoverOrResetInterrupted(): Long? {
        if (!AudioRecordingService.isRecording.value) {
            dao.resetInterrupted()
            return null
        }
        val notes = dao.observeAll().first()
        val recording = notes.firstOrNull { it.status == NoteStatus.RECORDING }
        notes.filter { it.status == NoteStatus.PROCESSING }
            .forEach { dao.update(it.copy(status = NoteStatus.PENDING)) }
        if (recording != null) {
            currentNoteId = recording.id
            currentFile = File(recording.filePath)
            recordingStartedAt = recording.createdAt
            startTimer()
            return recording.id
        }
        return null
    }

    // endregion

    // region Pregunta al parar

    /** «Crear nota»: el único camino que procesa una grabación recién parada. */
    fun createNote(id: Long) {
        if (!closeQuestion(id)) return
        viewModelScope.launch {
            if (!hasApiKey()) {
                postMessage("Grabación guardada. Configura tu API key en Ajustes para procesarla.")
                return@launch
            }
            process(id)
        }
    }

    /** «Guardar solo el audio» (también al tocar fuera o pulsar Atrás): la nota ya está en PENDING. */
    fun keepAudioOnly(id: Long) {
        closeQuestion(id)
    }

    /** Pide o cancela la confirmación de «Descartar». */
    fun confirmDiscard(id: Long, confirming: Boolean) {
        _uiState.update { state ->
            val question = state.pendingQuestion?.takeIf { it.noteId == id } ?: return@update state
            state.copy(pendingQuestion = question.copy(confirmingDiscard = confirming))
        }
    }

    /** Descarte ya confirmado: borra la nota y su audio. */
    fun discardRecording(id: Long) {
        if (closeQuestion(id)) deleteNote(id)
    }

    /**
     * Cierra la pregunta sobre la nota [id]. Devuelve false si ya no estaba abierta (doble toque),
     * para que cada respuesta se atienda una sola vez.
     */
    private fun closeQuestion(id: Long): Boolean {
        if (_uiState.value.pendingQuestion?.noteId != id) return false
        _uiState.update { it.copy(pendingQuestion = null) }
        return true
    }

    // endregion

    // region Procesamiento

    /**
     * Vuelve a procesar una nota ya completada (p. ej. salió cortada o se quiere el formato nuevo
     * de su plantilla). El Markdown anterior se conserva hasta que llegue el nuevo.
     */
    fun reprocess(id: Long) {
        viewModelScope.launch {
            val note = dao.getById(id) ?: return@launch
            if (note.status != NoteStatus.COMPLETED) return@launch
            if (!hasApiKey()) {
                postMessage("Configura tu API key en Ajustes para procesar la nota.")
                return@launch
            }
            dao.update(note.copy(status = NoteStatus.PENDING))
            process(id)
        }
    }

    fun retry(id: Long) {
        viewModelScope.launch {
            val note = dao.getById(id) ?: return@launch
            if (note.status != NoteStatus.PENDING && note.status != NoteStatus.ERROR) return@launch
            if (!hasApiKey()) {
                postMessage("Configura tu API key en Ajustes para procesar la nota.")
                return@launch
            }
            process(id)
        }
    }

    /**
     * Comprueba lo que depende de la UI (archivo aún abierto, API key) y encola el procesado como
     * tarea del sistema ([ProcessNoteWorker]). La tarea actualiza la nota en Room; la UI lo ve por
     * `observeAll` y el progreso por [observeProcessingWork].
     */
    private fun process(id: Long) {
        viewModelScope.launch {
            val note = dao.getById(id) ?: return@launch
            val serviceRecording = AudioRecordingService.isRecording.value
            if (!serviceRecording) unclosedFilePath = null // el servicio ya cerró el archivo
            if (isFileStillBeingWritten(serviceRecording, note.filePath, unclosedFilePath, currentFile?.absolutePath)) {
                postMessage("La grabación aún se está cerrando, inténtalo en unos segundos.")
                return@launch
            }
            if (!hasApiKey()) {
                postMessage("Configura tu API key en Ajustes para procesar la nota.")
                return@launch
            }
            ProcessNoteWorker.enqueue(getApplication(), id)
        }
    }

    /**
     * Refleja en la UI qué notas tienen un procesado en marcha (o esperando red) y avisa cuando
     * termina uno. Los procesados ya terminados antes de abrir la app no generan aviso.
     */
    private suspend fun observeProcessingWork() {
        val announced = mutableSetOf<java.util.UUID>()
        var firstEmission = true
        WorkManager.getInstance(getApplication()).getWorkInfosByTagFlow(ProcessNoteWorker.TAG).collect { infos ->
            val active = infos.filter { !it.state.isFinished }
                .mapNotNull { ProcessNoteWorker.noteIdFrom(it.tags) }
                .toSet()
            _uiState.update { it.copy(processingIds = active) }
            infos.filter { it.state.isFinished && it.id !in announced }.forEach { info ->
                announced += info.id
                if (!firstEmission) {
                    info.outputData.getString(ProcessNoteWorker.KEY_MESSAGE)?.let(::postMessage)
                }
            }
            firstEmission = false
        }
    }

    // endregion

    // region Buscador

    fun selectModeFilter(templateType: String?) {
        _uiState.update { it.copy(modeFilter = templateType) }
    }

    fun clearSearch() {
        searchQuery.clearText()
        selectModeFilter(null)
    }

    /**
     * Filtra fuera del main thread. `mapLatest` abandona la búsqueda anterior y espera a que acabe
     * antes de empezar otra: un resultado viejo no pisa a uno nuevo.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun observeSearch() {
        val search = NoteSearch()
        combine(
            snapshotFlow { searchQuery.text.toString() },
            uiState.map { it.modeFilter }.distinctUntilChanged(),
            uiState.map { it.notes }.distinctUntilChanged(),
        ) { query, mode, notes -> NoteFilter(query, mode) to notes }
            .mapLatest { (filter, notes) ->
                withContext(Dispatchers.Default) {
                    val ids = if (filter.isActive) search.matchingIds(notes, filter) { ensureActive() } else null
                    SearchResult(filter, ids)
                }
            }
            .collect { result -> _uiState.update { it.copy(searchResult = result) } }
    }

    // endregion

    // region Notas y exportación

    fun deleteNote(id: Long) {
        if (id == currentNoteId) {
            postMessage("No se puede borrar la nota mientras se graba.")
            return
        }
        viewModelScope.launch {
            val note = dao.getById(id) ?: return@launch
            dao.delete(note)
            withContext(Dispatchers.IO) {
                // El audio original (filesDir/recordings) y las copias temporales hechas al compartir.
                File(note.filePath).delete()
                deleteExports(exportBaseName(note.title, note.createdAt))
            }
        }
    }

    /**
     * Guarda el título y el texto cambiados a mano; en una nota sin texto solo el título ([markdown]
     * se ignora). Devuelve false, con un aviso, si no se ha guardado: la pantalla conserva el borrador.
     */
    suspend fun saveNoteEdit(id: Long, title: String, markdown: String?): Boolean {
        return try {
            val note = dao.getById(id)
            if (note == null) {
                postMessage("La nota ya no existe.")
                return false
            }
            when (val edit = planEdit(note, title, markdown, id in _uiState.value.processingIds)) {
                is NoteEdit.Rejected -> {
                    postMessage(edit.reason)
                    false
                }
                NoteEdit.Unchanged -> true
                is NoteEdit.Save -> withContext(NonCancellable) {
                    val saved = dao.updateContent(
                        id, edit.title, edit.markdownContent, edit.editedByUser, note.markdownContent,
                    ) > 0
                    if (saved) {
                        // Las copias compartidas con el nombre anterior ya no se borrarían con la nota.
                        val oldBase = exportBaseName(note.title, note.createdAt)
                        if (oldBase != exportBaseName(edit.title, note.createdAt)) {
                            withContext(Dispatchers.IO) { deleteExports(oldBase) }
                        }
                    } else {
                        postMessage("No se ha podido guardar: la nota ha cambiado o se está procesando.")
                    }
                    saved
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            postMessage("No se pudo guardar la nota.")
            false
        }
    }

    /** Empieza una edición con lo que la nota tiene ahora; descarta el borrador anterior. */
    fun openEditor(id: Long) {
        val note = _uiState.value.notes.firstOrNull { it.id == id } ?: return
        _uiState.update { it.copy(editor = NoteEditorState(note)) }
    }

    /** Para la pantalla de edición: conserva el borrador al girar y lo crea si se ha perdido. */
    fun ensureEditor(id: Long) {
        if (_uiState.value.editor?.noteId != id) openEditor(id)
    }

    /** Guarda el borrador. Si no se puede, avisa y lo conserva. */
    fun saveEditor() {
        val editor = _uiState.value.editor ?: return
        if (editor.saving) return // doble toque
        editor.saving = true
        viewModelScope.launch {
            val note = runCatching { dao.getById(editor.noteId) }.getOrNull()
            // Si ha llegado otro texto de la IA, guardar el borrador lo pisaría.
            if (note != null && note.markdownContent != editor.originalMarkdown) {
                postMessage("La nota ha cambiado mientras la editabas y no se ha guardado.")
                editor.saving = false
                return@launch
            }
            val markdown = if (editor.hasText) editor.text.text.toString() else null
            if (saveNoteEdit(editor.noteId, editor.title.text.toString(), markdown)) {
                editor.saved = true
            } else {
                editor.saving = false
            }
        }
    }

    /** Borra las copias temporales hechas al compartir. */
    private fun deleteExports(baseName: String) {
        val exports = File(getApplication<Application>().cacheDir, "exports")
        File(exports, "$baseName.m4a").delete()
        File(exports, "$baseName.md").delete()
    }

    /**
     * Escribe el Markdown en `cacheDir/exports/AAAAMMDD_<palabras-clave>_Noota.md` y devuelve el archivo (o null).
     * Es `suspend`: la pantalla lo llama desde su propio scope (que muere con ella) y comparte con su
     * Context actual, así el ViewModel no retiene ningún callback ni Context de la Activity.
     */
    suspend fun exportMarkdown(id: Long): File? {
        val note = dao.getById(id)
        val markdown = note?.markdownContent
        if (note == null || markdown.isNullOrBlank()) {
            postMessage("La nota no tiene contenido para compartir.")
            return null
        }
        return try {
            withContext(Dispatchers.IO) {
                val dir = File(getApplication<Application>().cacheDir, "exports").apply { mkdirs() }
                File(dir, "${exportBaseName(note.title, note.createdAt)}.md").apply { writeText(markdown) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            postMessage("No se pudo exportar la nota.")
            null
        }
    }

    /**
     * Copia el `.m4a` a `cacheDir/exports` con el título de la nota como nombre, para compartirlo.
     * Las grabaciones originales nunca se exponen por el FileProvider. Copia en streaming (sin OOM)
     * y borra antes los audios exportados anteriores para no llenar la caché.
     */
    suspend fun exportAudio(id: Long): File? {
        val note = dao.getById(id)
        val source = note?.filePath?.let(::File)
        if (note == null || source == null || !source.isFile || source.length() == 0L) {
            postMessage("El audio de esta nota no está en el dispositivo.")
            return null
        }
        return try {
            withContext(Dispatchers.IO) {
                val dir = File(getApplication<Application>().cacheDir, "exports").apply { mkdirs() }
                dir.listFiles { f -> f.extension == "m4a" }?.forEach { it.delete() }
                source.copyTo(File(dir, "${exportBaseName(note.title, note.createdAt)}.m4a"), overwrite = true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            postMessage("No se pudo preparar el audio para compartir.")
            null
        }
    }

    // endregion

    // region Ajustes y estado

    fun saveApiKey(key: String) {
        val trimmed = key.trim()
        if (trimmed.isEmpty()) {
            postMessage("La API key no puede estar vacía.")
            return
        }
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) { runCatching { prefs.saveApiKey(trimmed) }.getOrDefault(false) }
            refreshApiKeyState()
            postMessage(if (saved) "API key guardada." else "No se pudo guardar la API key, vuelve a intentarlo.")
        }
    }

    fun clearApiKey() {
        viewModelScope.launch {
            val cleared = withContext(Dispatchers.IO) { runCatching { prefs.clearApiKey() }.getOrDefault(false) }
            refreshApiKeyState()
            postMessage(if (cleared) "API key borrada." else "No se pudo borrar la API key, vuelve a intentarlo.")
        }
    }

    fun selectTemplate(template: NoteTemplate) {
        if (_uiState.value.isRecording || currentNoteId != null) return
        _uiState.update { it.copy(selectedTemplate = template) }
    }

    fun consumeMessage() {
        _uiState.update { it.copy(message = null) }
    }

    /** Avisos de la UI (p. ej. permiso denegado, texto copiado). */
    fun showMessage(text: String) = postMessage(text)

    private fun postMessage(text: String) {
        _uiState.update { it.copy(message = text) }
    }

    private suspend fun hasApiKey(): Boolean =
        withContext(Dispatchers.IO) { runCatching { prefs.hasApiKey() }.getOrDefault(false) }

    private fun refreshApiKeyState() {
        viewModelScope.launch {
            val key = try {
                withContext(Dispatchers.IO) { prefs.getApiKey() }
            } catch (e: Exception) {
                null
            }
            _uiState.update { it.copy(hasApiKey = !key.isNullOrBlank(), maskedApiKey = key?.takeIf { k -> k.isNotBlank() }?.let(::maskKey)) }
        }
    }

    // endregion

    companion object {
        private const val PLACEHOLDER_ID = -1L
        private const val START_TIMEOUT_MS = 5_000L
        private const val STOP_TIMEOUT_MS = 5_000L
        private const val FILE_POLL_ATTEMPTS = 10
        private const val FILE_POLL_INTERVAL_MS = 200L

        private val TITLE_FORMAT = ThreadLocal.withInitial { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }

        /**
         * Un .m4a no se puede subir mientras el servicio siga grabando y ese archivo sea el de la
         * grabación en curso o el que quedó sin confirmación de cierre (KEEP_PENDING_UNCLOSED).
         */
        internal fun isFileStillBeingWritten(
            serviceRecording: Boolean,
            notePath: String,
            unclosedPath: String?,
            currentPath: String?,
        ): Boolean = serviceRecording && (notePath == unclosedPath || notePath == currentPath)

        /** Solo se puede descartar (borrar fila + audio) una nota que sigue en RECORDING. */
        internal fun canDiscardRecording(status: NoteStatus): Boolean = status == NoteStatus.RECORDING

        /**
         * Qué hacer tras dejar la nota en PENDING; nunca se procesa sola. Si la grabación es válida
         * se pregunta al usuario. No se pregunta si el servicio no confirmó el cierre del recorder
         * (timeout de parada: el .m4a puede estar sin cerrar) ni si el cierre falló ([stopFailed]:
         * el audio puede estar dañado), porque esos casos tienen su propio aviso.
         */
        internal fun afterStopAction(recorderClosed: Boolean, stopFailed: Boolean): AfterStop = when {
            !recorderClosed -> AfterStop.KEEP_PENDING_UNCLOSED
            stopFailed -> AfterStop.KEEP_PENDING_DAMAGED
            else -> AfterStop.ASK
        }

        /** Aviso cuando no queda audio: solo se achaca a la duración si de verdad fue muy corta. */
        internal fun noAudioMessage(recordedMs: Long): String =
            if (AudioRecordingService.isTooShortToKeep(recordedMs)) {
                "La grabación era demasiado corta y se ha descartado."
            } else {
                "No se pudo guardar la grabación."
            }

        /**
         * Decide qué se guarda al editar. Con texto, el título del campo manda y se copia en la línea
         * `titulo:`; si el campo no cambia y esa línea sí, el título pasa a ser el del texto.
         */
        internal fun planEdit(note: NoteEntity, title: String, markdown: String?, processingQueued: Boolean): NoteEdit {
            if (note.status == NoteStatus.RECORDING) {
                return NoteEdit.Rejected("No se puede editar la nota mientras se graba.")
            }
            if (processingQueued || note.status == NoteStatus.PROCESSING) {
                return NoteEdit.Rejected("No se puede editar la nota mientras se procesa.")
            }
            var newTitle = title.replace(Regex("[\\r\\n]+"), " ").trim()
            if (newTitle.isEmpty()) return NoteEdit.Rejected("El título no puede estar vacío.")
            val titleChanged = newTitle != note.title.trim()
            if (!titleChanged) newTitle = note.title

            val oldText = note.markdownContent
            if (oldText.isNullOrBlank()) {
                // Solo audio: el título cambia sin marcarla como editada; al procesarla lo pondrá la IA.
                return if (titleChanged) NoteEdit.Save(newTitle, oldText, note.editedByUser) else NoteEdit.Unchanged
            }
            var newText = markdown.orEmpty()
            if (newText.isBlank()) return NoteEdit.Rejected("El texto no puede estar vacío.")
            if (titleChanged) {
                newText = PromptTemplates.replaceTitle(newText, newTitle)
            } else {
                val textTitle = PromptTemplates.extractTitle(newText)
                if (textTitle != null && textTitle != PromptTemplates.extractTitle(oldText)) newTitle = textTitle
            }
            return if (newTitle == note.title && newText == oldText) {
                NoteEdit.Unchanged
            } else {
                NoteEdit.Save(newTitle, newText, editedByUser = true)
            }
        }

        internal fun maskKey(key: String): String =
            if (key.length <= 8) "••••" else "${key.take(4)}…${key.takeLast(4)}"

        /**
         * Nombre (sin extensión) de los archivos que se comparten: `AAAAMMDD_<palabras clave>_Noota`.
         * Las palabras clave salen del título de la nota (que genera Gemini): hasta 6 palabras,
         * sin artículos ni preposiciones, sin tildes y con la inicial en mayúscula.
         * Ej.: "El ciclo de Krebs y la respiración celular" → `20261202_Ciclo_Krebs_Respiracion_Celular_Noota`.
         */
        internal fun exportBaseName(title: String, createdAt: Long): String {
            val date = SimpleDateFormat("yyyyMMdd", Locale.ROOT).format(Date(createdAt))
            val keywords = keywordsFromTitle(title)
            return if (keywords.isEmpty()) "${date}_Noota" else "${date}_${keywords.joinToString("_")}_Noota"
        }

        internal fun keywordsFromTitle(title: String, max: Int = 6): List<String> {
            val ascii = java.text.Normalizer.normalize(title, java.text.Normalizer.Form.NFD)
                .replace(Regex("\\p{M}+"), "")
            return ascii.split(Regex("[^\\p{L}\\p{N}]+"))
                .filter { it.isNotBlank() }
                // Fuera stopwords y números sueltos cortos (p. ej. la fecha/hora del título por defecto).
                .filterNot { it.lowercase(Locale.ROOT) in STOPWORDS || (it.length <= 2 && it.all(Char::isDigit)) }
                .take(max)
                .map { w -> w.replaceFirstChar { it.titlecase(Locale.ROOT) } }
        }

        private val STOPWORDS = setOf(
            "el", "la", "los", "las", "un", "una", "unos", "unas", "lo", "al", "del",
            "de", "a", "en", "y", "e", "o", "u", "con", "sin", "por", "para", "sobre", "entre",
            "que", "se", "su", "sus", "como", "mas", "muy", "es", "son",
            "the", "of", "and", "or", "to", "in", "on", "for", "with", "an",
        )

        /** El procesador de IA concreto vive en `ProcessorProvider`; la tarea de procesado lo usa desde allí. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as Application
                NotesViewModel(
                    app = app,
                    dao = AppDatabase.getInstance(app).noteDao(),
                    prefs = SecurePreferences(app), ThemePreferences(app),
                )
            }
        }
    }
}
