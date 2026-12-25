package com.fernandomguez.nootas.work

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.fernandomguez.nootas.R
import com.fernandomguez.nootas.data.local.AppDatabase
import com.fernandomguez.nootas.data.local.NoteStatus
import com.fernandomguez.nootas.data.local.SecurePreferences
import com.fernandomguez.nootas.data.local.parseMarkers
import com.fernandomguez.nootas.data.remote.AudioProcessor
import com.fernandomguez.nootas.data.remote.NoteTemplate
import com.fernandomguez.nootas.data.remote.ProcessorProvider
import com.fernandomguez.nootas.data.remote.PromptTemplates
import com.fernandomguez.nootas.ui.viewmodel.ErrorSummary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.io.File
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

/**
 * Procesa una nota (subida a Gemini + generación) como tarea del sistema:
 * - corre en primer plano con la notificación "Procesando nota…", así Android no la corta
 *   aunque se cierre la app o se bloquee la pantalla;
 * - solo arranca con red, y si la red se cae a mitad se reintenta sola cuando vuelve;
 * - si el sistema la detiene, la nota vuelve a PENDING y WorkManager la relanza.
 * El audio nunca se borra: si falla de verdad, la nota queda en ERROR para reintentar a mano.
 */
class ProcessNoteWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    private val processor: AudioProcessor = ProcessorProvider.processor

    override suspend fun getForegroundInfo(): ForegroundInfo {
        createChannel(applicationContext)
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setContentTitle("Procesando nota…")
            .setContentText("Puedes cerrar la app: la nota se terminará igualmente.")
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setOngoing(true)
            .setProgress(0, 0, true)
            .setContentIntent(openAppIntent(applicationContext))
            .build()
        val notificationId = NOTIFICATION_BASE_ID + (inputData.getLong(KEY_NOTE_ID, 0L) % 1000).toInt()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(notificationId, notification)
        }
    }

    /** Abre la app al pulsar la notificación, como el icono del lanzador. */
    private fun openAppIntent(context: Context): PendingIntent? {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
        return PendingIntent.getActivity(
            context, 0, launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    override suspend fun doWork(): Result {
        val noteId = inputData.getLong(KEY_NOTE_ID, -1L)
        val dao = AppDatabase.getInstance(applicationContext).noteDao()
        val note = dao.getById(noteId) ?: return Result.success() // borrada entretanto
        if (note.status == NoteStatus.COMPLETED || note.status == NoteStatus.RECORDING) return Result.success()

        // En primer plano si se puede. Si Android no lo permite (app en segundo plano en API 31+),
        // la tarea sigue igualmente como trabajo normal del sistema.
        runCatching { setForeground(getForegroundInfo()) }

        val file = File(note.filePath)
        val fileOk = withContext(Dispatchers.IO) { file.isFile && file.length() > 0 }
        if (!fileOk) {
            dao.updateStatus(noteId, NoteStatus.ERROR, "El archivo de audio no existe o está vacío.")
            return Result.success(outcome(false, "El audio de la nota no existe o está vacío."))
        }
        val apiKey = withContext(Dispatchers.IO) { runCatching { SecurePreferences(applicationContext).getApiKey() }.getOrNull() }
        if (apiKey.isNullOrBlank()) {
            dao.updateStatus(noteId, NoteStatus.PENDING, note.errorMessage)
            return Result.success(outcome(false, "Configura tu API key en Ajustes para procesar la nota."))
        }
        val template = NoteTemplate.entries.firstOrNull { it.name == note.templateType } ?: NoteTemplate.CLASS
        dao.updateStatus(noteId, NoteStatus.PROCESSING, null)

        val result = try {
            processor.processAudio(file, template, apiKey, parseMarkers(note.markersMs))
        } catch (e: CancellationException) {
            // El sistema detuvo la tarea (p. ej. se fue la red): vuelve a PENDING y WorkManager la relanzará.
            withContext(NonCancellable) {
                dao.getById(noteId)?.takeIf { it.status == NoteStatus.PROCESSING }
                    ?.let { dao.updateStatus(noteId, NoteStatus.PENDING, it.errorMessage) }
            }
            throw e
        } catch (e: Exception) {
            kotlin.Result.failure(e)
        }

        val current = dao.getById(noteId) ?: return Result.success() // borrada mientras se procesaba
        return result.fold(
            onSuccess = { markdown ->
                // El título lo pone la IA (`titulo:` del frontmatter); si no viene, se queda el de la grabación.
                val title = PromptTemplates.extractTitle(markdown) ?: current.title
                dao.update(
                    // Si la IA ha podido procesar el audio, deja de estar bajo sospecha.
                    current.copy(
                        status = NoteStatus.COMPLETED,
                        title = title,
                        markdownContent = markdown,
                        errorMessage = null,
                        audioMayBeDamaged = false,
                        editedByUser = false,
                    ),
                )
                Result.success(outcome(true, "Nota procesada: $title"))
            },
            onFailure = { e ->
                val detail = ErrorSummary.detail(e, apiKey)
                if (isNetworkProblem(e) && runAttemptCount < MAX_NETWORK_ATTEMPTS) {
                    // Sin red a mitad: queda pendiente y se reintenta sola cuando vuelva la conexión.
                    dao.updateStatus(noteId, NoteStatus.PENDING, detail)
                    Result.retry()
                } else {
                    dao.updateStatus(noteId, NoteStatus.ERROR, detail)
                    Result.success(outcome(false, ErrorSummary.summarize(detail)))
                }
            },
        )
    }

    private fun outcome(ok: Boolean, message: String) =
        workDataOf(KEY_OK to ok, KEY_MESSAGE to message)

    companion object {
        const val TAG = "process-note"
        const val KEY_NOTE_ID = "noteId"
        const val KEY_OK = "ok"
        const val KEY_MESSAGE = "message"
        private const val NOTE_TAG_PREFIX = "note:"
        private const val CHANNEL_ID = "note_processing_channel"
        private const val NOTIFICATION_BASE_ID = 2000
        private const val MAX_NETWORK_ATTEMPTS = 5

        /** Encola el procesado de la nota; si ya hay uno en marcha para esa nota, no hace nada. */
        fun enqueue(context: Context, noteId: Long) {
            val request = OneTimeWorkRequestBuilder<ProcessNoteWorker>()
                .setInputData(workDataOf(KEY_NOTE_ID to noteId))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .addTag(TAG)
                .addTag("$NOTE_TAG_PREFIX$noteId")
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("$TAG-$noteId", ExistingWorkPolicy.KEEP, request)
        }

        /** Id de la nota a partir de las etiquetas de un WorkInfo. */
        fun noteIdFrom(tags: Set<String>): Long? =
            tags.firstOrNull { it.startsWith(NOTE_TAG_PREFIX) }?.removePrefix(NOTE_TAG_PREFIX)?.toLongOrNull()

        /** Fallos de red que merece la pena reintentar cuando vuelva la conexión. */
        internal fun isNetworkProblem(e: Throwable): Boolean =
            e is UnknownHostException || e is ConnectException || e is SocketTimeoutException ||
                e.cause?.let { isNetworkProblem(it) } == true

        private fun createChannel(context: Context) {
            val channel = NotificationChannel(CHANNEL_ID, "Procesado de notas", NotificationManager.IMPORTANCE_LOW)
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }
}
