package dev.fourtexec.f3otg.probe

import java.util.Locale

object ProbeMath {
    /** Least power of two greater than or equal to [value]. */
    fun clp2(value: Long): Long {
        require(value > 0) { "Value must be positive" }
        if (value == 1L) return 1L
        val highest = java.lang.Long.highestOneBit(value - 1)
        return if (highest >= (1L shl 62)) Long.MAX_VALUE else highest shl 1
    }

    /** Smallest integer k such that 2^k >= [value]. */
    fun ceilLog2(value: Long): Int {
        if (value <= 1L) return 0
        return 64 - java.lang.Long.numberOfLeadingZeros(value - 1)
    }

    fun blockBytes(block: Long, blockOrder: Int): Long = block shl blockOrder

    fun formatBytes(bytes: Long, decimals: Int = 2): String {
        if (bytes < 0L) return "—"
        val units = arrayOf("B", "KB", "MB", "GB", "TB", "PB", "EB")
        var value = bytes.toDouble()
        var unit = 0
        while (value >= 1024.0 && unit < units.lastIndex) {
            value /= 1024.0
            unit++
        }
        return String.format(Locale.US, "%.${decimals}f %s", value, units[unit])
    }

    fun formatSpeed(bytesPerSecond: Double): String =
        "${formatBytes(bytesPerSecond.toLong(), decimals = 2)}/s"

    fun formatDuration(durationMs: Long): String {
        if (durationMs < 0L) return "—"
        val totalSeconds = durationMs / 1000.0
        return when {
            totalSeconds < 60.0 -> String.format(Locale.US, "%.1f s", totalSeconds)
            totalSeconds < 3600.0 -> {
                val minutes = (totalSeconds / 60).toInt()
                val seconds = (totalSeconds % 60).toInt()
                String.format(Locale.US, "%d:%02d", minutes, seconds)
            }
            else -> {
                val hours = (totalSeconds / 3600).toInt()
                val minutes = ((totalSeconds % 3600) / 60).toInt()
                val seconds = (totalSeconds % 60).toInt()
                String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
            }
        }
    }

    fun hex(value: Int): String = String.format(Locale.US, "0x%04X", value)
}
