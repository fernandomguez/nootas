package com.fernandomguez.nootas.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.fernandomguez.nootas.data.local.AppDatabase
import com.fernandomguez.nootas.data.local.NoteDao
import com.fernandomguez.nootas.data.local.addMarker
import com.fernandomguez.nootas.data.local.formatMarkers
import com.fernandomguez.nootas.data.local.undoMarker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.log10

class AudioRecordingService : Service() {

    private var mediaRecorder: MediaRecorder? = null
    private var outputFile: File? = null
    /** Fila de Room de la grabación en curso: ahí se guardan sus marcas y su duración. */
    private var noteId = NO_NOTE_ID
    /** `elapsedRealtime` en el que `MediaRecorder.start()` terminó; mide la duración real grabada. */
    private var recorderStartedAt = 0L
    /** Hora de inicio para el cronómetro de la notificación: se conserva al actualizarla. */
    private var notificationStartedAt = 0L
    private var templateLabel: String? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val levelHandler = Handler(Looper.getMainLooper())

    /**
     * Lee el nivel del micrófono para dibujar las ondas. Solo trabaja de verdad mientras alguien
     * lo está mirando (la pantalla Grabar abierta); con la pantalla apagada apenas consume.
     */
    private val levelPoller = object : Runnable {
        override fun run() {
            val recorder = mediaRecorder ?: return
            val watched = _micLevel.subscriptionCount.value > 0
            if (watched) {
                val amp = runCatching { recorder.maxAmplitude }.getOrDefault(0)
                _micLevel.value = amplitudeToLevel(amp)
            }
            levelHandler.postDelayed(this, if (watched) LEVEL_INTERVAL_MS else 1_000L)
        }
    }

    companion object {
        const val ACTION_START = "ACTION_START"
        const val ACTION_STOP = "ACTION_STOP"
        const val ACTION_MARK = "ACTION_MARK"
        const val ACTION_UNDO_MARK = "ACTION_UNDO_MARK"
        const val EXTRA_NOTE_ID = "EXTRA_NOTE_ID"
        const val EXTRA_FILE_PATH = "EXTRA_FILE_PATH"
        const val EXTRA_TEMPLATE_LABEL = "EXTRA_TEMPLATE_LABEL"
        private const val CHANNEL_ID = "voice_recording_channel_v2"
        /** Canal de versiones anteriores, silencioso (IMPORTANCE_LOW). */
        private const val OLD_CHANNEL_ID = "voice_recording_channel"
        private const val NOTIFICATION_ID = 101
        /** El 0 es el de abrir la app. */
        private const val REQUEST_MARK = 1
        private const val REQUEST_STOP = 2
        private const val NO_NOTE_ID = -1L
        private const val MARK_VIBRATION_MS = 40L

        private val _isRecording = MutableStateFlow(false)
        val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

        private val _markers = MutableStateFlow<List<Long>>(emptyList())
        /** Momentos importantes (ms desde el inicio) de la grabación en curso o de la última. */
        val markers: StateFlow<List<Long>> = _markers.asStateFlow()

        /** No se cancela al parar el servicio, para que las escrituras pendientes terminen. */
        private val persistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private var lastWrite: Job? = null

        /** Escribe en Room después de la escritura anterior. Llamar solo desde el main thread. */
        private fun persist(context: Context, write: suspend NoteDao.() -> Unit) {
            val appContext = context.applicationContext
            val previous = lastWrite
            lastWrite = persistScope.launch {
                previous?.join()
                // Un fallo de disco no debe tumbar la grabación.
                runCatching { AppDatabase.getInstance(appContext).noteDao().write() }
            }
        }

        /** `stop()` falló al cerrar la última grabación: el .m4a puede estar dañado. */
        var lastStopFailed = false
            private set

        /** Duración de la última grabación cerrada; null si el servicio aún no la conoce. */
        var lastDurationMs: Long? = null
            private set

        private fun resetLastStop() {
            lastStopFailed = false
            lastDurationMs = null
        }

        /** Por debajo de esta duración, un cierre fallido se considera sin audio aprovechable. */
        private const val MIN_KEPT_DURATION_MS = 2_000L

        /** Por debajo de esta duración se descarta siempre, aunque el cierre haya ido bien. */
        private const val MIN_RECORDING_MS = 1_000L

        internal fun isTooShortToKeep(durationMs: Long): Boolean = durationMs < MIN_KEPT_DURATION_MS

        internal fun shouldDiscardAudio(durationMs: Long, stopFailed: Boolean): Boolean =
            durationMs < MIN_RECORDING_MS || (stopFailed && isTooShortToKeep(durationMs))

        internal fun notificationText(markCount: Int): String = when (markCount) {
            0 -> "La grabación continúa aunque bloquees la pantalla"
            1 -> "1 momento importante"
            else -> "$markCount momentos importantes"
        }

        private const val LEVEL_INTERVAL_MS = 90L

        private val _micLevel = MutableStateFlow(0f)
        /** Nivel del micrófono de 0 a 1 (escala en dB, suelo de -50 dB). 0 cuando no se graba. */
        val micLevel: StateFlow<Float> = _micLevel.asStateFlow()

        /** `MediaRecorder.getMaxAmplitude()` (0..32767) a 0..1 en escala logarítmica, como lo percibe el oído. */
        internal fun amplitudeToLevel(amp: Int): Float {
            if (amp <= 0) return 0f
            val db = 20f * log10(amp / 32767f)
            return ((db + 50f) / 50f).coerceIn(0f, 1f)
        }

        /** Arranca la grabación en primer plano hacia [file], de la nota [noteId]. */
        fun start(context: Context, file: File, noteId: Long, label: String? = null) {
            val intent = Intent(context, AudioRecordingService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_FILE_PATH, file.absolutePath)
                putExtra(EXTRA_NOTE_ID, noteId)
                putExtra(EXTRA_TEMPLATE_LABEL, label)
            }
            resetLastStop()
            ContextCompat.startForegroundService(context, intent)
        }

        /** Detiene la grabación en curso. */
        fun stop(context: Context) {
            val intent = Intent(context, AudioRecordingService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        /** Marca como importante el momento actual de la grabación. */
        fun mark(context: Context) = sendWhileRecording(context, ACTION_MARK)

        /** Quita la última marca. */
        fun undoMark(context: Context) = sendWhileRecording(context, ACTION_UNDO_MARK)

        /** Sin grabación en curso no se envía nada: así no se arranca el servicio para nada. */
        private fun sendWhileRecording(context: Context, action: String) {
            if (!_isRecording.value) return
            context.startService(Intent(context, AudioRecordingService::class.java).setAction(action))
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    /** Abre la app al pulsar la notificación, como el icono del lanzador (trae la tarea existente al frente). */
    private fun openAppIntent(): PendingIntent? {
        val launch = packageManager.getLaunchIntentForPackage(packageName) ?: return null
        return PendingIntent.getActivity(
            this, 0, launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** Botón de la notificación que envía [action] a este servicio. */
    private fun serviceAction(action: String, requestCode: Int): PendingIntent = PendingIntent.getService(
        this, requestCode, Intent(this, AudioRecordingService::class.java).setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** La notificación con las marcas que haya en ese momento. */
    private fun buildNotification(): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(if (templateLabel.isNullOrBlank()) "Grabando audio" else "Grabando · $templateLabel")
            .setContentText(notificationText(_markers.value.size))
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            // Al actualizarla no vuelve a avisar.
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent())
            // Cronómetro del sistema: cuenta desde el inicio sin tener que actualizar la notificación.
            .setWhen(notificationStartedAt)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .addAction(0, "Importante", serviceAction(ACTION_MARK, REQUEST_MARK))
            .addAction(0, "Parar", serviceAction(ACTION_STOP, REQUEST_STOP))
            .build()

    /** Solo con grabación en curso. Sin permiso de notificaciones el sistema la ignora. */
    private fun updateNotification() {
        // Un fallo al avisar no debe tumbar la grabación.
        runCatching {
            getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification())
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                // Ya grabando: ignora el START para no perder el recorder ni el wake lock actuales.
                // El servicio ya está en primer plano, así que no hace falta llamar a startForeground.
                if (_isRecording.value) return START_NOT_STICKY
                intent.getStringExtra(EXTRA_FILE_PATH)?.let {
                    noteId = intent.getLongExtra(EXTRA_NOTE_ID, NO_NOTE_ID)
                    startRecording(File(it), intent.getStringExtra(EXTRA_TEMPLATE_LABEL))
                }
            }
            ACTION_STOP -> stopRecording()
            // Si llegan sin grabación (p. ej. un botón rezagado), el servicio no se queda arrancado.
            ACTION_MARK -> if (_isRecording.value) markNow() else stopSelf(startId)
            ACTION_UNDO_MARK -> if (_isRecording.value) undoLastMark() else stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    private fun startRecording(file: File, label: String?) {
        createNotificationChannel()
        templateLabel = label
        notificationStartedAt = System.currentTimeMillis()
        // Antes de construir la notificación, para que no salgan las marcas de la grabación anterior.
        _markers.value = emptyList()
        val notification = buildNotification()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        // Evita que la CPU entre en deep sleep con pantalla apagada (máx 3h)
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Nootas::RecordingWakeLock").apply {
            acquire(3 * 60 * 60 * 1000L)
        }

        outputFile = file
        resetLastStop()
        try {
            mediaRecorder = (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(this) else @Suppress("DEPRECATION") MediaRecorder()).apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioChannels(1)
                setAudioSamplingRate(16000)
                setAudioEncodingBitRate(64000)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            recorderStartedAt = SystemClock.elapsedRealtime()
            _isRecording.value = true
            levelHandler.post(levelPoller)
        } catch (e: Exception) {
            // prepare()/start() fallaron (micrófono ocupado, permiso revocado...): limpia todo.
            mediaRecorder?.release()
            mediaRecorder = null
            if (wakeLock?.isHeld == true) wakeLock?.release()
            wakeLock = null
            file.delete()
            outputFile = null
            _isRecording.value = false
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun markNow() {
        saveMarkers(addMarker(_markers.value, SystemClock.elapsedRealtime() - recorderStartedAt))
        vibrate()
    }

    private fun undoLastMark() {
        if (_markers.value.isNotEmpty()) saveMarkers(undoMarker(_markers.value))
    }

    private fun saveMarkers(markers: List<Long>) {
        _markers.value = markers
        val id = noteId
        val text = formatMarkers(markers)
        persist(this) { updateMarkers(id, text) }
        updateNotification()
    }

    /** Aviso corto al marcar. Sin vibrador, o si el sistema falla, no pasa nada. */
    private fun vibrate() {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator?.hasVibrator() == true) {
                vibrator.vibrate(VibrationEffect.createOneShot(MARK_VIBRATION_MS, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }
    }

    private fun stopRecording() {
        levelHandler.removeCallbacks(levelPoller)
        _micLevel.value = 0f
        // Sin recorder (STOP repetido) no se toca el resultado del cierre anterior ni su archivo.
        val durationMs = mediaRecorder?.let { SystemClock.elapsedRealtime() - recorderStartedAt }
        if (durationMs != null) lastDurationMs = durationMs
        var stopFailed = false
        try {
            mediaRecorder?.stop()
        } catch (e: RuntimeException) {
            // Se marca antes de publicar isRecording = false, para que el ViewModel no lea un valor antiguo.
            lastStopFailed = true
            stopFailed = true
        } finally {
            // Libera el recurso nativo siempre, aunque stop() haya fallado.
            mediaRecorder?.release()
            mediaRecorder = null
            // Antes de publicar isRecording = false, para que el ViewModel lo vea ya borrado y descarte la nota.
            val discard = durationMs != null && shouldDiscardAudio(durationMs, stopFailed)
            if (discard) outputFile?.delete()
            if (wakeLock?.isHeld == true) wakeLock?.release()
            wakeLock = null
            // Se guarda aquí por si ya no hay ViewModel; si se descarta, tampoco debe quedar la fila sin audio.
            if (durationMs != null) {
                val id = noteId
                persist(this) {
                    if (discard) deleteIfRecording(id) else updateRecordingResult(id, durationMs, stopFailed)
                }
            }
            _isRecording.value = false
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun createNotificationChannel() {
        // IMPORTANCE_DEFAULT y no LOW: las silenciosas no salen en la pantalla de bloqueo y ahí están
        // «Importante» y «Parar». Sin sonido ni vibración para que no moleste ni se cuele en el audio.
        val channel = NotificationChannel(CHANNEL_ID, "Grabación de voz", NotificationManager.IMPORTANCE_DEFAULT).apply {
            setSound(null, null)
            enableVibration(false)
            enableLights(false)
        }
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)
        // La importancia de un canal ya creado no se puede subir desde código: por eso el id es nuevo.
        manager.deleteNotificationChannel(OLD_CHANNEL_ID)
    }

    override fun onDestroy() {
        levelHandler.removeCallbacks(levelPoller)
        _micLevel.value = 0f
        mediaRecorder?.release()
        mediaRecorder = null
        if (wakeLock?.isHeld == true) wakeLock?.release()
        wakeLock = null
        _isRecording.value = false
        super.onDestroy()
    }
}
