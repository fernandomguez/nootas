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
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import kotlin.math.log10

class AudioRecordingService : Service() {

    private var mediaRecorder: MediaRecorder? = null
    private var outputFile: File? = null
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
        const val EXTRA_FILE_PATH = "EXTRA_FILE_PATH"
        const val EXTRA_TEMPLATE_LABEL = "EXTRA_TEMPLATE_LABEL"
        private const val CHANNEL_ID = "voice_recording_channel"
        private const val NOTIFICATION_ID = 101

        private val _isRecording = MutableStateFlow(false)
        val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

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

        /** Arranca la grabación en primer plano hacia [file]. */
        fun start(context: Context, file: File, label: String? = null) {
            val intent = Intent(context, AudioRecordingService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_FILE_PATH, file.absolutePath)
                putExtra(EXTRA_TEMPLATE_LABEL, label)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        /** Detiene la grabación en curso. */
        fun stop(context: Context) {
            val intent = Intent(context, AudioRecordingService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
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

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                // Ya grabando: ignora el START para no perder el recorder ni el wake lock actuales.
                // El servicio ya está en primer plano, así que no hace falta llamar a startForeground.
                if (_isRecording.value) return START_NOT_STICKY
                intent.getStringExtra(EXTRA_FILE_PATH)?.let {
                    startRecording(File(it), intent.getStringExtra(EXTRA_TEMPLATE_LABEL))
                }
            }
            ACTION_STOP -> stopRecording()
        }
        return START_NOT_STICKY
    }

    private fun startRecording(file: File, label: String?) {
        createNotificationChannel()
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(if (label.isNullOrBlank()) "Grabando audio" else "Grabando · $label")
            .setContentText("La grabación continúa aunque bloquees la pantalla")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .setContentIntent(openAppIntent())
            // Cronómetro del sistema: cuenta desde el inicio sin tener que actualizar la notificación.
            .setWhen(System.currentTimeMillis())
            .setShowWhen(true)
            .setUsesChronometer(true)
            .build()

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

    private fun stopRecording() {
        levelHandler.removeCallbacks(levelPoller)
        _micLevel.value = 0f
        try {
            mediaRecorder?.stop()
        } catch (e: RuntimeException) {
            outputFile?.delete() // Borra archivo corrupto si duró < 1s
        } finally {
            // Libera el recurso nativo siempre, aunque stop() haya fallado.
            mediaRecorder?.release()
            mediaRecorder = null
            if (wakeLock?.isHeld == true) wakeLock?.release()
            wakeLock = null
            _isRecording.value = false
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(CHANNEL_ID, "Grabación de voz", NotificationManager.IMPORTANCE_LOW)
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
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
