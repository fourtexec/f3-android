package dev.fourtexec.f3otg.usb

import java.io.IOException

open class UsbException(
    message: String,
    cause: Throwable? = null,
) : IOException(message, cause)

class ScsiException(
    val status: Int,
    val sense: SenseData?,
    message: String,
) : UsbException(message)

data class DriveCapacity(
    val lastLba: Long,
    val blockSize: Int,
    val blockCount: Long,
) {
    val bytes: Long
        get() = blockCount * blockSize
}

data class InquiryData(
    val vendor: String,
    val product: String,
    val revision: String,
) {
    val displayName: String
        get() = listOf(vendor, product)
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .ifBlank { "USB mass storage" }
}

data class SenseData(
    val responseCode: Int,
    val senseKey: Int,
    val asc: Int,
    val ascq: Int,
) {
    val description: String
        get() = String.format(
            java.util.Locale.US,
            "key=0x%02X asc=0x%02X ascq=0x%02X",
            senseKey,
            asc,
            ascq,
        )
}
