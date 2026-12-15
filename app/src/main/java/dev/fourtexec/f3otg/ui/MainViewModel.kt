package dev.fourtexec.f3otg.ui

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import dev.fourtexec.f3otg.F3Application
import dev.fourtexec.f3otg.data.ProbeRecord
import dev.fourtexec.f3otg.usb.UsbDrive
import dev.fourtexec.f3otg.usb.UsbPermissionHelper
import dev.fourtexec.f3otg.usb.UsbUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val manager =
        application.getSystemService(Context.USB_SERVICE) as UsbManager
    private val history = (application as F3Application).history
    private val permissionHelper = UsbPermissionHelper(application)

    private val _devices = MutableStateFlow<List<UsbDrive>>(emptyList())
    val devices: StateFlow<List<UsbDrive>> = _devices.asStateFlow()

    private val _selectedDrive = MutableStateFlow<UsbDrive?>(null)
    val selectedDrive: StateFlow<UsbDrive?> = _selectedDrive.asStateFlow()

    val records: StateFlow<List<ProbeRecord>> = history.records

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refreshDevices()
        }
    }

    init {
        val filter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        ContextCompat.registerReceiver(
            application,
            usbReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        refreshDevices()
    }

    fun refreshDevices() {
        _devices.value = UsbUtils.massStorageDevices(manager)
    }

    fun selectDrive(drive: UsbDrive) {
        _selectedDrive.value = drive
    }

    fun clearSelectedDrive() {
        _selectedDrive.value = null
    }

    fun findDevice(drive: UsbDrive): UsbDevice? = UsbUtils.findDevice(manager, drive)

    suspend fun ensurePermission(drive: UsbDrive): Boolean {
        val device = UsbUtils.findDevice(manager, drive) ?: return false
        return permissionHelper.request(device)
    }

    fun deleteRecord(id: String) {
        history.delete(id)
    }

    fun clearHistory() {
        history.clear()
    }

    override fun onCleared() {
        runCatching {
            getApplication<Application>().unregisterReceiver(usbReceiver)
        }
        super.onCleared()
    }
}
