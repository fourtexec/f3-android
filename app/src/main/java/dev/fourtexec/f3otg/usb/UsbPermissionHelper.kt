package dev.fourtexec.f3otg.usb

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

class UsbPermissionHelper(context: Context) {
    private val appContext = context.applicationContext
    private val manager =
        appContext.getSystemService(Context.USB_SERVICE) as UsbManager

    suspend fun request(
        device: UsbDevice,
        timeoutMs: Long = 30_000,
    ): Boolean = withContext(Dispatchers.Main) {
        if (manager.hasPermission(device)) return@withContext true

        withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { continuation ->
                val action = "${appContext.packageName}.USB_PERMISSION.${System.nanoTime()}"
                val receiver = object : BroadcastReceiver() {
                    override fun onReceive(context: Context?, intent: Intent?) {
                        if (intent?.action != action) return
                        val granted = intent.getBooleanExtra(
                            UsbManager.EXTRA_PERMISSION_GRANTED,
                            false,
                        )
                        runCatching { appContext.unregisterReceiver(this) }
                        if (continuation.isActive) {
                            continuation.resume(granted)
                        }
                    }
                }

                ContextCompat.registerReceiver(
                    appContext,
                    receiver,
                    IntentFilter(action),
                    ContextCompat.RECEIVER_NOT_EXPORTED,
                )

                continuation.invokeOnCancellation {
                    runCatching { appContext.unregisterReceiver(receiver) }
                }

                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        PendingIntent.FLAG_MUTABLE
                    } else {
                        0
                    }
                val pendingIntent = PendingIntent.getBroadcast(
                    appContext,
                    device.deviceId,
                    Intent(action).setPackage(appContext.packageName),
                    flags,
                )
                manager.requestPermission(device, pendingIntent)
            }
        } ?: false
    }
}
