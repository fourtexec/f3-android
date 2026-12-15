package dev.fourtexec.f3otg.usb

import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import java.io.Closeable
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * SCSI bulk-only transport over Android USB Host.
 *
 * All calls are blocking and must run on an I/O dispatcher.
 */
class UsbMassStorage private constructor(
    val device: UsbDevice,
    private val connection: UsbDeviceConnection,
    private val usbInterface: UsbInterface,
    private val endpointIn: UsbEndpoint,
    private val endpointOut: UsbEndpoint,
    private val timeoutMs: Int,
) : Closeable {

    private var tag = 0

    private val controlTimeout: Int
        get() = timeoutMs.coerceIn(2_000, 5_000)

    companion object {
        fun open(
            manager: UsbManager,
            device: UsbDevice,
            timeoutMs: Int = 10_000,
        ): UsbMassStorage {
            if (!manager.hasPermission(device)) {
                throw UsbException("USB permission is required")
            }

            val iface = UsbUtils.findMassStorageInterface(device)
                ?: throw UsbException("This USB device is not a mass-storage drive")

            val connection = manager.openDevice(device)
                ?: throw UsbException("Could not open the USB device")

            if (!connection.claimInterface(iface, true)) {
                connection.close()
                throw UsbException("Could not claim the mass-storage interface")
            }

            val endpointIn = findEndpoint(iface, UsbConstants.USB_DIR_IN)
            val endpointOut = findEndpoint(iface, UsbConstants.USB_DIR_OUT)

            if (endpointIn == null || endpointOut == null) {
                connection.releaseInterface(iface)
                connection.close()
                throw UsbException("The device does not expose bulk endpoints")
            }

            return UsbMassStorage(
                device = device,
                connection = connection,
                usbInterface = iface,
                endpointIn = endpointIn,
                endpointOut = endpointOut,
                timeoutMs = timeoutMs.coerceIn(5_000, 120_000),
            )
        }

        private fun findEndpoint(iface: UsbInterface, direction: Int): UsbEndpoint? {
            for (index in 0 until iface.endpointCount) {
                val endpoint = iface.getEndpoint(index)
                if (endpoint.type == UsbConstants.USB_ENDPOINT_XFER_BULK &&
                    endpoint.direction == direction
                ) {
                    return endpoint
                }
            }
            return null
        }
    }

    fun inquiry(): InquiryData {
        val data = ByteArray(36)
        execute(
            cdb = byteArrayOf(0x12, 0, 0, 0, 36, 0),
            data = data,
            dataLength = data.size,
            dataIn = true,
        )
        return InquiryData(
            vendor = ascii(data, 8, 8),
            product = ascii(data, 16, 16),
            revision = ascii(data, 32, 4),
        )
    }

    fun testUnitReady() {
        execute(
            cdb = byteArrayOf(0x00, 0, 0, 0, 0, 0),
            data = null,
            dataLength = 0,
            dataIn = false,
        )
    }

    fun readCapacity(): DriveCapacity {
        val data10 = ByteArray(8)
        execute(
            cdb = byteArrayOf(0x25, 0, 0, 0, 0, 0, 0, 0, 0, 0),
            data = data10,
            dataLength = data10.size,
            dataIn = true,
        )

        val buffer10 = ByteBuffer.wrap(data10).order(ByteOrder.BIG_ENDIAN)
        var lastLba = buffer10.int.toLong() and 0xFFFF_FFFFL
        var blockSize = buffer10.int

        if (lastLba == 0xFFFF_FFFFL) {
            val data16 = ByteArray(32)
            execute(
                cdb = byteArrayOf(
                    0x9E.toByte(), 0x10, 0, 0, 0, 0, 0, 0,
                    0, 0, 0, 0, 0, 0x20, 0, 0,
                ),
                data = data16,
                dataLength = data16.size,
                dataIn = true,
            )
            val buffer16 = ByteBuffer.wrap(data16).order(ByteOrder.BIG_ENDIAN)
            lastLba = buffer16.long
            blockSize = buffer16.int
        }

        if (blockSize <= 0) blockSize = 512
        if (lastLba < 0) throw UsbException("The drive reported an invalid capacity")
        val blockCount = lastLba + 1
        if (blockCount <= 0) throw UsbException("The drive reported an invalid capacity")

        return DriveCapacity(
            lastLba = lastLba,
            blockSize = blockSize,
            blockCount = blockCount,
        )
    }

    fun read(
        lba: Long,
        blockSize: Int,
        blocks: Int,
        into: ByteArray,
    ): ByteArray {
        val length = blocks * blockSize
        require(length > 0 && into.size >= length) {
            "Read buffer is too small"
        }
        val cdb = if (lba + blocks - 1 > 0xFFFF_FFFFL) {
            cdb16(opcode = 0x88, lba = lba, blocks = blocks)
        } else {
            cdb10(opcode = 0x28, lba = lba, blocks = blocks)
        }
        execute(
            cdb = cdb,
            data = into,
            dataLength = length,
            dataIn = true,
        )
        return into
    }

    fun write(
        lba: Long,
        blockSize: Int,
        data: ByteArray,
        length: Int = data.size,
    ) {
        require(length > 0 && length <= data.size) { "Invalid write length" }
        require(length % blockSize == 0) { "Write length is not block aligned" }
        val blocks = length / blockSize
        val cdb = if (lba + blocks - 1 > 0xFFFF_FFFFL) {
            cdb16(opcode = 0x8A, lba = lba, blocks = blocks)
        } else {
            cdb10(opcode = 0x2A, lba = lba, blocks = blocks)
        }
        execute(
            cdb = cdb,
            data = data,
            dataLength = length,
            dataIn = false,
        )
    }

    /**
     * Flushes the drive's write cache. The probe calls this once per write
     * phase, not after every sector.
     */
    fun synchronizeCache() {
        execute(
            cdb = cdb10(opcode = 0x35, lba = 0, blocks = 0),
            data = null,
            dataLength = 0,
            dataIn = false,
        )
    }

    private fun execute(
        cdb: ByteArray,
        data: ByteArray?,
        dataLength: Int,
        dataIn: Boolean,
        senseOnError: Boolean = true,
    ): Int {
        require(cdb.size in 1..16) { "Invalid SCSI command length" }
        require(dataLength == 0 || data != null) { "Missing data buffer" }

        val commandTag = nextTag()
        val cbw = ByteBuffer.allocate(31).order(ByteOrder.LITTLE_ENDIAN)
        cbw.putInt(0x4342_5355)
        cbw.putInt(commandTag)
        cbw.putInt(dataLength)
        cbw.put(if (dataIn) 0x80.toByte() else 0x00.toByte())
        cbw.put(0)
        cbw.put(cdb.size.toByte())
        cbw.put(cdb)
        while (cbw.position() < 31) cbw.put(0)

        bulkWrite(cbw.array(), 0, 31, timeoutMs)

        if (data != null && dataLength > 0) {
            if (dataIn) {
                bulkRead(data, 0, dataLength, timeoutMs)
            } else {
                bulkWrite(data, 0, dataLength, timeoutMs)
            }
        }

        val csw = ByteArray(13)
        bulkRead(csw, 0, 13, timeoutMs)

        val status = ByteBuffer.wrap(csw).order(ByteOrder.LITTLE_ENDIAN)
        val signature = status.int
        val receivedTag = status.int
        val residue = status.int
        val statusCode = status.get().toInt() and 0xFF

        if (signature != 0x5342_5355 || receivedTag != commandTag) {
            throw UsbException("Malformed SCSI status wrapper")
        }

        if (statusCode != 0) {
            val sense = if (senseOnError) {
                runCatching { requestSenseInternal() }.getOrNull()
            } else {
                null
            }
            throw ScsiException(
                status = statusCode,
                sense = sense,
                message = buildString {
                    append("SCSI status=")
                    append(statusCode)
                    if (sense != null) {
                        append(' ')
                        append(sense.description)
                    }
                    if (residue != 0) {
                        append(" residue=")
                        append(residue)
                    }
                },
            )
        }

        return residue
    }

    private fun requestSenseInternal(): SenseData {
        val data = ByteArray(18)
        execute(
            cdb = byteArrayOf(0x03, 0, 0, 0, 18, 0),
            data = data,
            dataLength = data.size,
            dataIn = true,
            senseOnError = false,
        )
        return SenseData(
            responseCode = data[0].toInt() and 0xFF,
            senseKey = data[2].toInt() and 0x0F,
            asc = data[12].toInt() and 0xFF,
            ascq = data[13].toInt() and 0xFF,
        )
    }

    private fun nextTag(): Int {
        tag += 1
        if (tag == 0) tag = 1
        return tag
    }

    private fun cdb10(
        opcode: Int,
        lba: Long,
        blocks: Int,
        flags: Int = 0,
    ): ByteArray {
        require(blocks in 0..0xFFFF) { "SCSI transfer is too large" }
        require(lba in 0..0xFFFF_FFFFL) { "SCSI LBA is out of range" }
        return byteArrayOf(
            opcode.toByte(),
            flags.toByte(),
            ((lba ushr 24) and 0xFF).toByte(),
            ((lba ushr 16) and 0xFF).toByte(),
            ((lba ushr 8) and 0xFF).toByte(),
            (lba and 0xFF).toByte(),
            0,
            ((blocks ushr 8) and 0xFF).toByte(),
            (blocks and 0xFF).toByte(),
            0,
        )
    }

    private fun cdb16(
        opcode: Int,
        lba: Long,
        blocks: Int,
        flags: Int = 0,
    ): ByteArray {
        require(blocks >= 0) { "Invalid SCSI block count" }
        return byteArrayOf(
            opcode.toByte(),
            flags.toByte(),
            ((lba ushr 56) and 0xFF).toByte(),
            ((lba ushr 48) and 0xFF).toByte(),
            ((lba ushr 40) and 0xFF).toByte(),
            ((lba ushr 32) and 0xFF).toByte(),
            ((lba ushr 24) and 0xFF).toByte(),
            ((lba ushr 16) and 0xFF).toByte(),
            ((lba ushr 8) and 0xFF).toByte(),
            (lba and 0xFF).toByte(),
            ((blocks ushr 24) and 0xFF).toByte(),
            ((blocks ushr 16) and 0xFF).toByte(),
            ((blocks ushr 8) and 0xFF).toByte(),
            (blocks and 0xFF).toByte(),
            0,
            0,
        )
    }

    private fun bulkWrite(
        buffer: ByteArray,
        offset: Int,
        length: Int,
        timeout: Int,
    ) {
        var sent = 0
        while (sent < length) {
            val transferred = connection.bulkTransfer(
                endpointOut,
                buffer,
                offset + sent,
                length - sent,
                timeout,
            )
            if (transferred <= 0) {
                resetRecovery()
                throw UsbException(
                    if (transferred == -1) "USB write timed out" else "USB write failed ($transferred)",
                )
            }
            sent += transferred
        }
    }

    private fun bulkRead(
        buffer: ByteArray,
        offset: Int,
        length: Int,
        timeout: Int,
    ) {
        var received = 0
        while (received < length) {
            val transferred = connection.bulkTransfer(
                endpointIn,
                buffer,
                offset + received,
                length - received,
                timeout,
            )
            if (transferred <= 0) {
                resetRecovery()
                throw UsbException(
                    if (transferred == -1) "USB read timed out" else "USB read failed ($transferred)",
                )
            }
            received += transferred
        }
    }

    private fun ascii(data: ByteArray, offset: Int, length: Int): String =
        String(data, offset, length, Charsets.US_ASCII).trim()

    /**
     * Bulk-Only Mass Storage Reset, then clear both bulk endpoints. This puts
     * the device back into a known state after a stalled transfer.
     */
    private fun resetRecovery() {
        runCatching {
            connection.controlTransfer(
                0x21,
                0xFE,
                0,
                usbInterface.id,
                null,
                0,
                controlTimeout,
            )
            clearHalt(endpointIn)
            clearHalt(endpointOut)
        }
    }

    private fun clearHalt(endpoint: UsbEndpoint) {
        connection.controlTransfer(
            0x02, // Host-to-device, standard, endpoint
            0x01, // CLEAR_FEATURE
            0x0000, // ENDPOINT_HALT
            endpoint.address,
            null,
            0,
            controlTimeout,
        )
    }

    override fun close() {
        runCatching { connection.releaseInterface(usbInterface) }
        connection.close()
    }
}
