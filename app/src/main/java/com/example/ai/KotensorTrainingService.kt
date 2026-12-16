package com.example.ai

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground Service untuk menjalankan Kotensor Native Training (Pre-training & Fine-tuning)
 * agar proses pelatihan tetap aktif saat aplikasi di-minimize atau layar mati.
 */
class KotensorTrainingService : Service() {

    companion object {
        const val CHANNEL_ID = "kotensor_training_channel"
        const val NOTIFICATION_ID = 7041

        const val EXTRA_MODE = "extra_mode"
        const val EXTRA_EPOCHS = "extra_epochs"
        const val EXTRA_LEARNING_RATE = "extra_learning_rate"
        const val EXTRA_EMBED_SIZE = "extra_embed_size"
        const val EXTRA_NUM_LAYERS = "extra_num_layers"
        const val EXTRA_BATCH_SIZE = "extra_batch_size"
        const val EXTRA_ARCHITECTURE = "extra_architecture"

        const val MODE_PRETRAIN = "pretrain"
        const val MODE_FINETUNE = "finetune"

        const val ACTION_STOP_TRAINING = "com.example.ai.ACTION_STOP_KOTENSOR_TRAINING"
        const val ACTION_TRAINING_STATE = "com.example.ai.ACTION_KOTENSOR_TRAINING_STATE"
        const val EXTRA_STATE_STATUS = "extra_state_status"
        const val EXTRA_STATE_MESSAGE = "extra_state_message"

        private const val WAKELOCK_TAG = "Kotensor::TrainingTag"
        private const val WAKELOCK_TIMEOUT_MS = 2L * 60L * 60L * 1000L
        private const val NOTIFICATION_UPDATE_THROTTLE_MS = 500L
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var trainingJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private lateinit var notificationManager: NotificationManager

    @Volatile
    private var lastNotificationUpdateMs: Long = 0L

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_TRAINING) {
            stopTrainingAndService("Training dihentikan oleh pengguna.")
            return START_NOT_STICKY
        }

        // Wajib memanggil startForeground secepat mungkin agar tidak ANR/Crash di Android 8+
        promoteToForeground("Kotensor Training sedang berjalan...")

        if (trainingJob?.isActive == true) {
            return START_NOT_STICKY
        }

        val mode = intent?.getStringExtra(EXTRA_MODE) ?: MODE_FINETUNE
        val epochs = (intent?.getIntExtra(EXTRA_EPOCHS, 5) ?: 5).coerceIn(1, 100)
        val learningRate = (intent?.getFloatExtra(EXTRA_LEARNING_RATE, 0.002f) ?: 0.002f)
            .coerceIn(1e-6f, 0.5f)
        val embedSize = (intent?.getIntExtra(EXTRA_EMBED_SIZE, 128) ?: 128).coerceIn(32, 512)
        val numLayers = (intent?.getIntExtra(EXTRA_NUM_LAYERS, 4) ?: 4).coerceIn(1, 12)
        val batchSize = (intent?.getIntExtra(EXTRA_BATCH_SIZE, 4) ?: 4).coerceIn(1, 32)
        val architecture = KotensorArchitecture.fromId(intent?.getStringExtra(EXTRA_ARCHITECTURE))
        val modeLabel = if (mode == MODE_PRETRAIN) "Pre-training" else "Fine-tuning"

        acquireWakeLockSafely()
        KotensorRepository.onServiceTrainingStarted(
            modeLabel = modeLabel,
            embedSize = embedSize,
            numLayers = numLayers,
            batchSize = batchSize,
            architecture = architecture
        )
        sendTrainingBroadcast("running", "Kotensor $modeLabel (${architecture.displayName}) dimulai...")

        trainingJob = serviceScope.launch {
            try {
                val outFile = if (mode == MODE_PRETRAIN) {
                    KotensorHelper.startPretrainTraining(
                        context = applicationContext,
                        epochs = epochs,
                        learningRate = learningRate,
                        embedSize = embedSize,
                        numLayers = numLayers,
                        batchSize = batchSize,
                        architecture = architecture
                    ) { progressMsg ->
                        KotensorRepository.onServiceTrainingProgress(progressMsg, epochs)
                        updateNotificationThrottled(progressMsg)
                        sendTrainingBroadcast("progress", progressMsg)
                    }
                } else {
                    KotensorHelper.startFinetuneTraining(
                        context = applicationContext,
                        epochs = epochs,
                        learningRate = learningRate,
                        embedSize = embedSize,
                        numLayers = numLayers,
                        batchSize = batchSize,
                        architecture = architecture
                    ) { progressMsg ->
                        KotensorRepository.onServiceTrainingProgress(progressMsg, epochs)
                        updateNotificationThrottled(progressMsg)
                        sendTrainingBroadcast("progress", progressMsg)
                    }
                }

                KotensorRepository.onServiceTrainingCompleted(
                    context = applicationContext,
                    outFile = outFile,
                    modeLabel = modeLabel
                )
                sendTrainingBroadcast("completed", "$modeLabel selesai: ${outFile.name}")
                showCompletionNotification("Kotensor $modeLabel Selesai", "Model tersimpan: ${outFile.name}")
            } catch (_: CancellationException) {
                KotensorRepository.onServiceTrainingFailed(modeLabel, "Training dibatalkan.")
                sendTrainingBroadcast("cancelled", "Training dibatalkan.")
            } catch (t: Throwable) {
                val errMsg = t.message ?: "Terjadi kesalahan saat training Kotensor."
                KotensorRepository.onServiceTrainingFailed(modeLabel, errMsg)
                sendTrainingBroadcast("error", errMsg)
                showCompletionNotification("Kotensor $modeLabel Gagal", errMsg)
            } finally {
                releaseWakeLockSafely()
                stopForegroundCompat()
                stopSelf()
            }
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        trainingJob?.cancel()
        serviceScope.cancel()
        releaseWakeLockSafely()
        KotensorRepository.onServiceDestroyedIfInterrupted()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun stopTrainingAndService(reason: String) {
        trainingJob?.cancel()
        releaseWakeLockSafely()
        KotensorRepository.onServiceTrainingFailed("Kotensor", reason)
        sendTrainingBroadcast("cancelled", reason)
        stopForegroundCompat()
        stopSelf()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Kotensor AI Training",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Menampilkan progres pelatihan model Kotensor di latar belakang"
                setShowBadge(false)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun promoteToForeground(contentText: String) {
        val notification = buildNotification("Kotensor AI Training", contentText, ongoing = true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotificationThrottled(progressText: String) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastNotificationUpdateMs >= NOTIFICATION_UPDATE_THROTTLE_MS) {
            lastNotificationUpdateMs = now
            val notification = buildNotification("Kotensor Training sedang berjalan...", progressText, ongoing = true)
            notificationManager.notify(NOTIFICATION_ID, notification)
        }
    }

    private fun showCompletionNotification(title: String, message: String) {
        try {
            val doneNotification = buildNotification(title, message, ongoing = false)
            notificationManager.notify(NOTIFICATION_ID + 1, doneNotification)
        } catch (_: Throwable) {
        }
    }

    private fun buildNotification(
        title: String,
        contentText: String,
        ongoing: Boolean
    ): Notification {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = if (launchIntent != null) {
            PendingIntent.getActivity(
                this,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else null

        val stopIntent = Intent(this, KotensorTrainingService::class.java).apply {
            action = ACTION_STOP_TRAINING
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setOnlyAlertOnce(true)
            .setOngoing(ongoing)
            .setPriority(NotificationCompat.PRIORITY_LOW)

        if (contentPendingIntent != null) {
            builder.setContentIntent(contentPendingIntent)
        }
        if (ongoing) {
            builder.addAction(
                android.R.drawable.ic_media_pause,
                "Hentikan",
                stopPendingIntent
            )
        } else {
            builder.setAutoCancel(true)
        }
        return builder.build()
    }

    private fun acquireWakeLockSafely() {
        try {
            val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            if (wakeLock == null) {
                wakeLock = powerManager.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    WAKELOCK_TAG
                ).apply {
                    setReferenceCounted(false)
                }
            }
            if (wakeLock?.isHeld == false) {
                wakeLock?.acquire(WAKELOCK_TIMEOUT_MS)
            }
        } catch (_: Throwable) {
        }
    }

    private fun releaseWakeLockSafely() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Throwable) {
        }
    }

    private fun stopForegroundCompat() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        } catch (_: Throwable) {
        }
    }

    private fun sendTrainingBroadcast(status: String, message: String) {
        val intent = Intent(ACTION_TRAINING_STATE).apply {
            setPackage(packageName)
            putExtra(EXTRA_STATE_STATUS, status)
            putExtra(EXTRA_STATE_MESSAGE, message)
        }
        sendBroadcast(intent)
    }
}
