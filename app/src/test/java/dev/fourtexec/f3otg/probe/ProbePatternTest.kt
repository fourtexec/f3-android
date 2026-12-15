package dev.fourtexec.f3otg.probe

import org.junit.Assert.assertEquals
import org.junit.Test

class ProbePatternTest {

    @Test
    fun filledBlockValidatesAsGood() {
        val buffer = ByteArray(512)
        ProbePattern.fill(
            buffer = buffer,
            bufferOffset = 0,
            offset = 1234L * 512L,
            salt = 0x1234_5678_9ABC_DEF0L,
            blockOrder = 9,
        )

        val result = ProbePattern.validate(
            buffer = buffer,
            bufferOffset = 0,
            expectedOffset = 1234L * 512L,
            salt = 0x1234_5678_9ABC_DEF0L,
            blockOrder = 9,
        )

        assertEquals(BlockState.GOOD, result.state)
        assertEquals(1234L * 512L, result.foundOffset)
    }

    @Test
    fun blockFromAnotherAddressIsReportedAsOverwritten() {
        val buffer = ByteArray(4096)
        ProbePattern.fill(
            buffer = buffer,
            bufferOffset = 0,
            offset = 77L * 4096L,
            salt = 42L,
            blockOrder = 12,
        )

        val result = ProbePattern.validate(
            buffer = buffer,
            bufferOffset = 0,
            expectedOffset = 88L * 4096L,
            salt = 42L,
            blockOrder = 12,
        )

        assertEquals(BlockState.OVERWRITTEN, result.state)
        assertEquals(77L * 4096L, result.foundOffset)
    }

    @Test
    fun sevenBitErrorsAreTolerated() {
        val buffer = ByteArray(512)
        ProbePattern.fill(
            buffer = buffer,
            bufferOffset = 0,
            offset = 512L,
            salt = 7L,
            blockOrder = 9,
        )
        buffer[8] = (buffer[8].toInt() xor 0x7F).toByte()

        val result = ProbePattern.validate(
            buffer = buffer,
            bufferOffset = 0,
            expectedOffset = 512L,
            salt = 7L,
            blockOrder = 9,
        )

        assertEquals(BlockState.CHANGED, result.state)
    }

    @Test
    fun eightBitErrorsAreBad() {
        val buffer = ByteArray(512)
        ProbePattern.fill(
            buffer = buffer,
            bufferOffset = 0,
            offset = 512L,
            salt = 7L,
            blockOrder = 9,
        )
        buffer[8] = (buffer[8].toInt() xor 0xFF).toByte()

        val result = ProbePattern.validate(
            buffer = buffer,
            bufferOffset = 0,
            expectedOffset = 512L,
            salt = 7L,
            blockOrder = 9,
        )

        assertEquals(BlockState.BAD, result.state)
    }

    @Test
    fun offsetIsLittleEndian() {
        val buffer = ByteArray(512)
        ProbePattern.fill(
            buffer = buffer,
            bufferOffset = 0,
            offset = 0x0102_0304_0506_0708L,
            salt = 0L,
            blockOrder = 9,
        )

        assertEquals(0x08, buffer[0].toInt() and 0xFF)
        assertEquals(0x07, buffer[1].toInt() and 0xFF)
        assertEquals(0x01, buffer[7].toInt() and 0xFF)
    }
}
