package dev.fourtexec.f3otg.usb

import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import java.util.Locale
data class UsbDrive(
    val deviceId: Int,
    val deviceName: String,
    val vendorId: Int,
    val productId: Int,
    val manufacturer: String?,
    val product: String?,
    val serial: String?,
) {
    val displayName: String
        get() = listOfNotNull(
            manufacturer?.trim()?.takeIf { it.isNotEmpty() },
            product?.trim()?.takeIf { it.isNotEmpty() },
        ).joinToString(" ").ifBlank { "USB drive" }

    val vendorHex: String
        get() = String.format(Locale.US, "0x%04X", vendorId)

    val productHex: String
        get() = String.format(Locale.US, "0x%04X", productId)
}

object UsbUtils {
    fun massStorageDevices(manager: UsbManager): List<UsbDrive> =
        manager.deviceList.values
            .filter { findMassStorageInterface(it) != null }
            .map { it.toDrive() }
            .sortedBy { it.displayName.lowercase(Locale.US) }

    fun findMassStorageInterface(device: UsbDevice): android.hardware.usb.UsbInterface? {
        var fallback: android.hardware.usb.UsbInterface? = null
        for (index in 0 until device.interfaceCount) {
            val iface = device.getInterface(index)
            if (iface.interfaceClass != UsbConstants.USB_CLASS_MASS_STORAGE) continue
            if (iface.interfaceSubclass == 6 && iface.interfaceProtocol == 0x50) {
                return iface
            }
            if (fallback == null) fallback = iface
        }
        return fallback
    }

    fun findDevice(manager: UsbManager, drive: UsbDrive): UsbDevice? =
        manager.deviceList.values.firstOrNull { it.deviceId == drive.deviceId }

    fun driveOf(device: UsbDevice): UsbDrive = device.toDrive()

    private fun UsbDevice.toDrive(): UsbDrive = UsbDrive(
        deviceId = this.deviceId,
        deviceName = this.deviceName,
        vendorId = this.vendorId,
        productId = this.productId,
        manufacturer = this.manufacturerName,
        product = this.productName,
        serial = this.serialNumber,
    )
}
