package dev.fourtexec.f3otg.probe

import org.junit.Assert.assertEquals
import org.junit.Test

class ProbeMathTest {

    @Test
    fun clp2RoundsUpToPowerOfTwo() {
        assertEquals(1L, ProbeMath.clp2(1))
        assertEquals(2L, ProbeMath.clp2(2))
        assertEquals(4L, ProbeMath.clp2(3))
        assertEquals(1024L, ProbeMath.clp2(1024))
        assertEquals(2048L, ProbeMath.clp2(1025))
    }

    @Test
    fun ceilLog2MatchesPowerBoundaries() {
        assertEquals(0, ProbeMath.ceilLog2(1))
        assertEquals(1, ProbeMath.ceilLog2(2))
        assertEquals(2, ProbeMath.ceilLog2(3))
        assertEquals(2, ProbeMath.ceilLog2(4))
        assertEquals(10, ProbeMath.ceilLog2(1024))
        assertEquals(11, ProbeMath.ceilLog2(1025))
    }

    @Test
    fun blockBytesShiftsByBlockOrder() {
        assertEquals(1024L, ProbeMath.blockBytes(2, 9))
        assertEquals(4096L, ProbeMath.blockBytes(1, 12))
    }

    @Test
    fun formatBytesUsesBinaryUnits() {
        assertEquals("0.00 B", ProbeMath.formatBytes(0))
        assertEquals("1.00 KB", ProbeMath.formatBytes(1024))
        assertEquals("1.50 KB", ProbeMath.formatBytes(1536))
        assertEquals("1.00 GB", ProbeMath.formatBytes(1024L * 1024L * 1024L))
    }

    @Test
    fun formatDurationHandlesMinutesAndHours() {
        assertEquals("1.5 s", ProbeMath.formatDuration(1500))
        assertEquals("1:05", ProbeMath.formatDuration(65_000))
        assertEquals("1:01:01", ProbeMath.formatDuration(3_661_000))
    }

    @Test
    fun formatSpeedAppendsPerSecond() {
        assertEquals("1.00 MB/s", ProbeMath.formatSpeed(1024.0 * 1024.0))
    }
}
