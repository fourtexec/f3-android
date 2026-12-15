package dev.fourtexec.f3otg.probe

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import dev.fourtexec.f3otg.F3Application
import dev.fourtexec.f3otg.MainActivity
import dev.fourtexec.f3otg.R
import dev.fourtexec.f3otg.data.ProbeRecord
import dev.fourtexec.f3otg.usb.UsbDrive
import dev.fourtexec.f3otg.usb.UsbException
import dev.fourtexec.f3otg.usb.UsbMassStorage
import dev.fourtexec.f3otg.usb.UsbUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class ProbeService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var lastNotificationNs = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                if (job?.isActive != true) startProbe(intent)
            }

            ACTION_CANCEL -> {
                val running = job
                if (running != null) {
                    running.cancel()
                } else {
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun startProbe(intent: Intent) {
        val deviceId = intent.getIntExtra(EXTRA_DEVICE_ID, -1)
        val mode = runCatching {
            ProbeMode.valueOf(intent.getStringExtra(EXTRA_MODE) ?: ProbeMode.BALANCED.name)
        }.getOrDefault(ProbeMode.BALANCED)
        val config = ProbeConfig(
            mode = mode,
            timeoutMs = intent.getIntExtra(EXTRA_TIMEOUT, mode.defaultTimeoutMs)
                .coerceIn(5_000, 60_000),
            maxCacheScanBytes = intent.getLongExtra(
                EXTRA_MAX_CACHE,
                mode.maxCacheScanBytes,
            ).coerceIn(1L * 1024 * 1024, 2L * 1024 * 1024 * 1024),
            samplingMax = intent.getIntExtra(EXTRA_SAMPLING_MAX, mode.samplingMax)
                .coerceIn(8, 16_384),
        )

        createChannel()
        lastNotificationNs = 0L
        startForegroundCompat(
            buildOngoingNotification(
                text = getString(R.string.notification_preparing),
                percent = 0,
                indeterminate = true,
            ),
        )
        acquireWakeLock()

        val app = application as F3Application

        job = scope.launch {
            var drive: UsbDrive? = null
            try {
                val manager = getSystemService(Context.USB_SERVICE) as UsbManager
                val device = manager.deviceList.values.firstOrNull { it.deviceId == deviceId }
                    ?: throw UsbException(getString(R.string.error_disconnected))

                val driveInfo = UsbUtils.driveOf(device)
                drive = driveInfo

                if (!manager.hasPermission(device)) {
                    throw UsbException(getString(R.string.error_permission))
                }

                UsbMassStorage.open(manager, device, config.timeoutMs).use { transport ->
                    runCatching { transport.testUnitReady() }
                    val capacity = transport.readCapacity()
                    val engine = ProbeEngine(
                        transport = transport,
                        capacity = capacity,
                        config = config,
                        onProgress = { progress ->
                            ProbeController.update(ProbeRunState.Running(progress, driveInfo))
                            updateOngoingNotification(progress)
                        },
                    )

                    val result = engine.run()
                    val record = ProbeRecord.from(result, driveInfo, mode)
                    app.history.add(record)
                    ProbeController.update(ProbeRunState.Completed(result, record))
                    notifyFinished(result)
                }
            } catch (e: CancellationException) {
                ProbeController.update(ProbeRunState.Cancelled(drive))
            } catch (e: Exception) {
                ProbeController.update(
                    ProbeRunState.Failed(
                        message = e.message ?: e.javaClass.simpleName,
                        drive = drive,
                    ),
                )
                notifyFailed(e)
            } finally {
                releaseWakeLock()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.notification_channel_desc)
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
    }

    private fun startForegroundCompat(notification: Notification) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
    }

    private fun updateOngoingNotification(progress: ProbeProgress) {
        val now = System.nanoTime()
        if (now - lastNotificationNs < NOTIFICATION_INTERVAL_NS) return
        lastNotificationNs = now

        val label = getString(progress.phase.labelRes)
        val percent = (progress.fraction * 100f).toInt().coerceIn(0, 100)
        val text = getString(R.string.notification_progress, label, percent)
        val notification = buildOngoingNotification(
            text = text,
            percent = percent,
            indeterminate = progress.indeterminate,
        )
        getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, notification)
    }

    private fun buildOngoingNotification(
        text: String,
        percent: Int,
        indeterminate: Boolean,
    ): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val cancelIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, ProbeService::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_probe)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(text)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, percent, indeterminate)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, getString(R.string.notification_cancel), cancelIntent)
            .build()
    }

    private fun notifyFinished(result: ProbeResult) {
        val text = when (result.verdict) {
            Verdict.GENUINE -> getString(R.string.notification_done_genuine)
            Verdict.FAKE -> getString(R.string.notification_done_fake)
            else -> getString(R.string.notification_failed)
        }
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_probe)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(text)
            .setContentIntent(openIntent)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
        getSystemService(NotificationManager::class.java)?.notify(FINAL_NOTIFICATION_ID, notification)
    }

    private fun notifyFailed(error: Exception) {
        val text = error.message ?: getString(R.string.notification_failed)
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_probe)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(text)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
        getSystemService(NotificationManager::class.java)?.notify(FINAL_NOTIFICATION_ID, notification)
    }

    private fun acquireWakeLock() {
        val powerManager = getSystemService(PowerManager::class.java) ?: return
        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "F3OTG:probe",
        ).apply {
            setReferenceCounted(false)
            acquire(2L * 60L * 60L * 1000L)
        }
    }

    private fun releaseWakeLock() {
        val lock = wakeLock
        if (lock != null && lock.isHeld) lock.release()
        wakeLock = null
    }

    override fun onDestroy() {
        releaseWakeLock()
        scope.cancel()
        if (ProbeController.state.value is ProbeRunState.Running) {
            ProbeController.update(
                ProbeRunState.Failed(
                    message = "The probe service was stopped before the probe finished",
                    drive = null,
                ),
            )
        }
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "dev.fourtexec.f3otg.action.START"
        const val ACTION_CANCEL = "dev.fourtexec.f3otg.action.CANCEL"

        const val EXTRA_DEVICE_ID = "device_id"
        const val EXTRA_MODE = "mode"
        const val EXTRA_TIMEOUT = "timeout"
        const val EXTRA_MAX_CACHE = "max_cache"
        const val EXTRA_SAMPLING_MAX = "sampling_max"

        private const val CHANNEL_ID = "probe_progress"
        private const val NOTIFICATION_ID = 41
        private const val FINAL_NOTIFICATION_ID = 42
        private const val NOTIFICATION_INTERVAL_NS = 500_000_000L
    }
}
