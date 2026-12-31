package com.example.ai.kotensor.otaktiru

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
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Foreground Service + WakeLock khusus training Otak Tiru agar proses latih tetap
 * berjalan saat layar mati atau aplikasi di-minimize (mengikuti pola KotensorTrainingService).
 */
class OtakTiruTrainingService : Service() {

    companion object {
        const val CHANNEL_ID = "otak_tiru_training_channel"
        const val NOTIFICATION_ID = 7082
        const val ACTION_STOP = "com.example.ai.otaktiru.ACTION_STOP"

        const val EXTRA_DATASET_DIR = "extra_dataset_dir"
        const val EXTRA_UKURAN = "extra_ukuran"
        const val EXTRA_EPOCHS = "extra_epochs"
        const val EXTRA_BATCH_SIZE = "extra_batch_size"
        const val EXTRA_LR = "extra_lr"
        const val EXTRA_OUTPUT_PATH = "extra_output_path"

        private const val WAKELOCK_TAG = "OtakTiru::TrainingTag"
        private const val WAKELOCK_TIMEOUT_MS = 3L * 60L * 60L * 1000L
        private const val NOTIF_THROTTLE_MS = 600L

        fun start(
            context: Context,
            datasetDir: String = OtakTiruDataset.DEFAULT_DATASET_DIR,
            ukuran: String = "kecil",
            epochs: Int = 20000,
            batchSize: Int = 16,
            lr: Float = 3e-4f,
            outputPath: String = OtakTiruTrainer.DEFAULT_MODEL_PATH
        ) {
            val appCtx = context.applicationContext
            val intent = Intent(appCtx, OtakTiruTrainingService::class.java).apply {
                putExtra(EXTRA_DATASET_DIR, datasetDir)
                putExtra(EXTRA_UKURAN, ukuran)
                putExtra(EXTRA_EPOCHS, epochs)
                putExtra(EXTRA_BATCH_SIZE, batchSize)
                putExtra(EXTRA_LR, lr)
                putExtra(EXTRA_OUTPUT_PATH, outputPath)
            }
            ContextCompat.startForegroundService(appCtx, intent)
        }

        fun stop(context: Context) {
            OtakTiruTrainer.requestStop()
            val appCtx = context.applicationContext
            val intent = Intent(appCtx, OtakTiruTrainingService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { appCtx.startService(intent) }
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var trainingJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private lateinit var notificationManager: NotificationManager

    @Volatile
    private var lastNotifMs = 0L

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            OtakTiruTrainer.requestStop()
            trainingJob?.cancel()
            OtakTiruStateHolder.update { it.copy(isTraining = false, statusMessage = "Training dihentikan") }
            OtakTiruStateHolder.addLog("OtakTiru: training dihentikan oleh pengguna")
            releaseWakeLock()
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }

        promoteToForeground("Menyiapkan training Otak Tiru...")
        if (trainingJob?.isActive == true) return START_NOT_STICKY

        val datasetDir = intent?.getStringExtra(EXTRA_DATASET_DIR) ?: OtakTiruDataset.DEFAULT_DATASET_DIR
        val ukuran = intent?.getStringExtra(EXTRA_UKURAN) ?: "kecil"
        val epochs = (intent?.getIntExtra(EXTRA_EPOCHS, 20000) ?: 20000).coerceIn(1, 100_000)
        val batchSize = (intent?.getIntExtra(EXTRA_BATCH_SIZE, 16) ?: 16).coerceIn(1, 64)
        val lr = (intent?.getFloatExtra(EXTRA_LR, 3e-4f) ?: 3e-4f).coerceIn(1e-6f, 0.1f)
        val outputPath = intent?.getStringExtra(EXTRA_OUTPUT_PATH) ?: OtakTiruTrainer.DEFAULT_MODEL_PATH

        acquireWakeLock()
        OtakTiruStateHolder.update {
            it.copy(
                isTraining = true,
                modelUkuran = ukuran,
                currentStep = 0,
                totalSteps = epochs,
                statusMessage = "Melatih Otak Tiru ($ukuran)..."
            )
        }

        trainingJob = serviceScope.launch {
            try {
                val cached = OtakTiruStateHolder.cachedDataset
                val dataset = if (cached != null && cached.data.isNotEmpty()) {
                    cached
                } else {
                    val scanned = OtakTiruDataset.bacaFolder(datasetDir)
                    OtakTiruStateHolder.cachedDataset = scanned
                    OtakTiruStateHolder.update {
                        it.copy(
                            datasetFiles = scanned.files,
                            datasetCuplikan = scanned.cuplikan,
                            datasetJamMain = scanned.jamMain
                        )
                    }
                    OtakTiruStateHolder.addLog(
                        String.format(
                            Locale.US,
                            "OtakTiru: dataset %d file, %d cuplikan, ~%.1f jam main",
                            scanned.files, scanned.cuplikan, scanned.jamMain
                        )
                    )
                    scanned
                }

                if (dataset.data.isEmpty()) {
                    throw IllegalStateException("Tidak ada rekaman .jsonl valid di $datasetDir")
                }

                val result = OtakTiruTrainer.latih(
                    data = dataset.data,
                    ukuran = ukuran,
                    epochs = epochs,
                    batchSize = batchSize,
                    lr = lr,
                    outputPath = outputPath,
                    context = applicationContext,
                    segments = dataset.segments
                ) { step, benarPct, rugi, elapsedSec ->
                    OtakTiruStateHolder.update {
                        it.copy(
                            currentStep = step,
                            totalSteps = epochs,
                            currentAcc = benarPct,
                            currentLoss = rugi,
                            elapsedSec = elapsedSec,
                            statusMessage = String.format(
                                Locale.US,
                                "Putaran %d/%d • benar %.1f%% • rugi %.3f",
                                step, epochs, benarPct, rugi
                            )
                        )
                    }
                    updateNotifThrottled(
                        String.format(Locale.US, "Putaran %d/%d — benar %.1f%%, rugi %.3f", step, epochs, benarPct, rugi)
                    )
                }

                OtakTiruStateHolder.update {
                    it.copy(
                        isTraining = false,
                        modelLoaded = true,
                        modelPath = result.modelPath,
                        modelSizeBytes = result.sizeBytes,
                        modelAccuracy = result.metrics.benar,
                        statusMessage = String.format(
                            Locale.US,
                            "Selesai: %s (%.1f%%)",
                            java.io.File(result.modelPath).name,
                            result.metrics.benar
                        )
                    )
                }
                showDoneNotif(
                    "Otak Tiru Selesai",
                    String.format(Locale.US, "Akurasi %.1f%% — %s", result.metrics.benar, result.modelPath)
                )
            } catch (_: CancellationException) {
                OtakTiruStateHolder.update { it.copy(isTraining = false, statusMessage = "Dibatalkan") }
            } catch (t: Throwable) {
                val msg = t.message ?: "Gagal melatih Otak Tiru"
                OtakTiruStateHolder.update { it.copy(isTraining = false, statusMessage = "Error: $msg") }
                OtakTiruStateHolder.addLog("OtakTiru error: $msg", isError = true)
                showDoneNotif("Otak Tiru Gagal", msg)
            } finally {
                releaseWakeLock()
                stopForegroundCompat()
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        OtakTiruTrainer.requestStop()
        trainingJob?.cancel()
        serviceScope.cancel()
        releaseWakeLock()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "Otak Tiru Training",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Progres training Transformer Encoder Otak Tiru di latar belakang"
                setShowBadge(false)
            }
            notificationManager.createNotificationChannel(ch)
        }
    }

    private fun promoteToForeground(text: String) {
        val notif = buildNotif("Otak Tiru Training", text, ongoing = true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notif)
        }
    }

    private fun updateNotifThrottled(text: String) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastNotifMs >= NOTIF_THROTTLE_MS) {
            lastNotifMs = now
            notificationManager.notify(NOTIFICATION_ID, buildNotif("Otak Tiru Training", text, ongoing = true))
        }
    }

    private fun showDoneNotif(title: String, msg: String) {
        runCatching {
            notificationManager.notify(NOTIFICATION_ID + 1, buildNotif(title, msg, ongoing = false))
        }
    }

    private fun buildNotif(title: String, text: String, ongoing: Boolean): Notification {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPi = launchIntent?.let {
            PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
        val stopPi = PendingIntent.getService(
            this,
            2,
            Intent(this, OtakTiruTrainingService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setOnlyAlertOnce(true)
            .setOngoing(ongoing)
            .setAutoCancel(!ongoing)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .apply {
                if (contentPi != null) setContentIntent(contentPi)
                if (ongoing) addAction(android.R.drawable.ic_media_pause, "Hentikan", stopPi)
            }
            .build()
    }

    private fun acquireWakeLock() {
        runCatching {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            if (wakeLock == null) {
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKELOCK_TAG).apply {
                    setReferenceCounted(false)
                }
            }
            if (wakeLock?.isHeld == false) {
                wakeLock?.acquire(WAKELOCK_TIMEOUT_MS)
            }
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
    }

    private fun stopForegroundCompat() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        }
    }
}
