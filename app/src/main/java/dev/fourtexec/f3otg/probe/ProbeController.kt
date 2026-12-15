package dev.fourtexec.f3otg.probe

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import dev.fourtexec.f3otg.usb.UsbDrive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object ProbeController {
    private val _state = MutableStateFlow<ProbeRunState>(ProbeRunState.Idle)
    val state: StateFlow<ProbeRunState> = _state.asStateFlow()

    fun start(context: Context, drive: UsbDrive, config: ProbeConfig) {
        if (_state.value is ProbeRunState.Running) return

        _state.value = ProbeRunState.Running(ProbeProgress.preparing(), drive)

        val intent = Intent(context, ProbeService::class.java).apply {
            action = ProbeService.ACTION_START
            putExtra(ProbeService.EXTRA_DEVICE_ID, drive.deviceId)
            putExtra(ProbeService.EXTRA_MODE, config.mode.name)
            putExtra(ProbeService.EXTRA_TIMEOUT, config.timeoutMs)
            putExtra(ProbeService.EXTRA_MAX_CACHE, config.maxCacheScanBytes)
            putExtra(ProbeService.EXTRA_SAMPLING_MAX, config.samplingMax)
        }

        runCatching {
            ContextCompat.startForegroundService(context, intent)
        }.onFailure { error ->
            _state.value = ProbeRunState.Failed(
                message = error.message ?: "Could not start the probe service",
                drive = drive,
            )
        }
    }

    fun cancel(context: Context) {
        val intent = Intent(context, ProbeService::class.java)
            .setAction(ProbeService.ACTION_CANCEL)
        runCatching { context.startService(intent) }
    }

    fun resetIfFinished() {
        if (_state.value !is ProbeRunState.Running) {
            _state.value = ProbeRunState.Idle
        }
    }

    internal fun update(state: ProbeRunState) {
        _state.value = state
    }
}
