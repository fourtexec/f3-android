package dev.fourtexec.f3otg.probe

import java.nio.ByteBuffer
import java.nio.ByteOrder

enum class BlockState {
    GOOD,
    CHANGED,
    OVERWRITTEN,
    BAD,
}

data class BlockValidation(
    val state: BlockState,
    val foundOffset: Long,
)

/**
 * Salted block pattern used by the probe.
 *
 * The first 64-bit word is the absolute byte offset of the block. The rest
 * is a deterministic sequence seeded by offset XOR salt. The drive knows the
 * offset, so the salt is deliberately not mixed into the first word.
 */
object ProbePattern {
    private const val BIT_ERROR_TOLERANCE = 7
    private const val MULTIPLIER = 4_294_967_311L
    private const val INCREMENT = 17L

    fun fill(
        buffer: ByteArray,
        bufferOffset: Int,
        offset: Long,
        salt: Long,
        blockOrder: Int,
    ) {
        require(blockOrder >= 9) { "Block order is too small" }
        val longs = 1 shl (blockOrder - 3)
        val bytes = longs * 8
        require(bufferOffset >= 0 && bufferOffset + bytes <= buffer.size) {
            "Block does not fit in the buffer"
        }

        val byteBuffer = ByteBuffer.wrap(buffer).order(ByteOrder.LITTLE_ENDIAN)
        byteBuffer.putLong(bufferOffset, offset)
        var random = offset xor salt
        for (index in 1 until longs) {
            random = next(random)
            byteBuffer.putLong(bufferOffset + index * 8, random)
        }
    }

    fun validate(
        buffer: ByteArray,
        bufferOffset: Int,
        expectedOffset: Long,
        salt: Long,
        blockOrder: Int,
    ): BlockValidation {
        require(blockOrder >= 9) { "Block order is too small" }
        val longs = 1 shl (blockOrder - 3)
        val bytes = longs * 8
        require(bufferOffset >= 0 && bufferOffset + bytes <= buffer.size) {
            "Block does not fit in the buffer"
        }

        val byteBuffer = ByteBuffer.wrap(buffer).order(ByteOrder.LITTLE_ENDIAN)
        val foundOffset = byteBuffer.getLong(bufferOffset)
        var random = foundOffset xor salt
        var bitErrors = 0

        for (index in 1 until longs) {
            random = next(random)
            val actual = byteBuffer.getLong(bufferOffset + index * 8)
            if (actual != random) {
                bitErrors += java.lang.Long.bitCount(actual xor random)
                if (bitErrors > BIT_ERROR_TOLERANCE) break
            }
        }

        val state = when {
            foundOffset == expectedOffset && bitErrors == 0 -> BlockState.GOOD
            foundOffset == expectedOffset && bitErrors <= BIT_ERROR_TOLERANCE -> BlockState.CHANGED
            bitErrors <= BIT_ERROR_TOLERANCE -> BlockState.OVERWRITTEN
            else -> BlockState.BAD
        }

        return BlockValidation(state, foundOffset)
    }

    private fun next(value: Long): Long = value * MULTIPLIER + INCREMENT
}
