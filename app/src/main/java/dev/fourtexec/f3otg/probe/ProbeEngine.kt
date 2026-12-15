package dev.fourtexec.f3otg.probe

import dev.fourtexec.f3otg.usb.DriveCapacity
import dev.fourtexec.f3otg.usb.UsbException
import dev.fourtexec.f3otg.usb.UsbMassStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.Arrays
import kotlin.random.Random

/**
 * A native Kotlin port of the F3 probe strategy.
 *
 * The probe never flushes the drive cache after each sector. It writes a
 * batch, sends one SYNCHRONIZE CACHE, and only then reads the samples back.
 * Bulk-transfer timeouts are intentionally long so fake sectors can stall.
 */
class ProbeEngine(
    private val transport: UsbMassStorage,
    private val capacity: DriveCapacity,
    private val config: ProbeConfig,
    private val onProgress: (ProbeProgress) -> Unit,
) {
    private val blockSize = capacity.blockSize
    private val blockOrder: Int
    private val chunkBlocks: Int
    private val seqBuffer: ByteArray
    private val blockBuffer: ByteArray
    private val samplingMax: Int
    private val salt: Long = Random.nextLong()
    private val random = Random(System.nanoTime())

    private var writtenBlocks = 0L
    private var readBlocks = 0L
    private var writtenBytes = 0L
    private var readBytes = 0L

    private var startNs = 0L
    private var lastReportNs = 0L

    private var seqWriteNs = 0L
    private var seqWriteBytes = 0L
    private var randWriteNs = 0L
    private var randWriteBytes = 0L
    private var randReadNs = 0L
    private var randReadBytes = 0L

    private var cachePos = 0L
    private var cacheSizeBlocks = 0L

    private var rangeStart: Long? = null
    private var rangeEnd: Long? = null
    private var fraction = 0f
    private var indeterminate = true

    private val log = ArrayDeque<String>(64)

    init {
        require(blockSize in 512..65_536) { "Unsupported block size: $blockSize bytes" }
        require(Integer.bitCount(blockSize) == 1) { "Block size is not a power of two: $blockSize" }
        blockOrder = Integer.numberOfTrailingZeros(blockSize)
        chunkBlocks = (1024 * 1024 / blockSize).coerceAtLeast(1)
        seqBuffer = ByteArray(chunkBlocks * blockSize)
        blockBuffer = ByteArray(blockSize)
        samplingMax = Integer.highestOneBit(config.samplingMax.coerceAtLeast(8))
    }

    suspend fun run(): ProbeResult {
        startNs = System.nanoTime()
        try {
            logLine("Device: ${capacity.blockCount} blocks x $blockSize B")
            report(
                phase = ProbePhase.PREPARING,
                detail = "Reading device geometry",
                fraction = 0f,
                indeterminate = true,
                force = true,
            )

            val leftPos = (1L shl 20) / blockSize - 1
            val rightStart = capacity.blockCount

            if (leftPos >= rightStart - 1) {
                return buildResult(
                    verdict = Verdict.INCONCLUSIVE,
                    usableBytes = 0,
                    wrap = ProbeMath.ceilLog2(capacity.bytes),
                    error = "The drive is too small to probe safely",
                )
            }

            val midDrive = ProbeMath.clp2(capacity.blockCount / 2)
            if (midDrive <= leftPos || midDrive >= rightStart) {
                return buildResult(
                    verdict = Verdict.INCONCLUSIVE,
                    usableBytes = 0,
                    wrap = ProbeMath.ceilLog2(capacity.bytes),
                    error = "The drive geometry is not suitable for probing",
                )
            }

            var rightPos = findCacheSize(midDrive - 1, rightStart)
            cachePos = rightPos

            val wrapRight = findWrap(leftPos, rightPos)
            val wrap = ProbeMath.ceilLog2(wrapRight * blockSize)

            rightPos = samplingProbe(leftPos, wrapRight)

            val usableBytes = if (rightPos <= leftPos + 1) 0L else rightPos * blockSize
            val verdict = if (usableBytes == 0L || usableBytes < capacity.bytes) {
                Verdict.FAKE
            } else {
                Verdict.GENUINE
            }

            report(
                phase = ProbePhase.FINISHING,
                detail = "Calculating result",
                fraction = 1f,
                indeterminate = false,
                force = true,
            )

            return buildResult(
                verdict = verdict,
                usableBytes = usableBytes,
                wrap = wrap,
                error = null,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: FakeDriveException) {
            return buildResult(
                verdict = Verdict.FAKE,
                usableBytes = 0,
                wrap = ProbeMath.ceilLog2(capacity.bytes),
                error = e.message,
            )
        } catch (e: Exception) {
            return buildResult(
                verdict = Verdict.ERROR,
                usableBytes = 0,
                wrap = ProbeMath.ceilLog2(capacity.bytes),
                error = e.message ?: e.javaClass.simpleName,
            )
        }
    }

    private suspend fun findCacheSize(leftPos: Long, rightPosIn: Long): Long {
        var rightPos = rightPosIn
        val endPos = rightPos - 1
        var writeTarget = 1L
        val finalWriteTarget = (config.maxCacheScanBytes / blockSize).coerceAtLeast(1L)
        var firstPos = rightPos

        report(
            phase = ProbePhase.CACHE,
            detail = "Scanning the upper half for cache aliasing",
            fraction = 0f,
            indeterminate = true,
            force = true,
        )

        while (writeTarget <= finalWriteTarget) {
            val lastPos = firstPos - 1

            when {
                firstPos > leftPos + writeTarget -> firstPos -= writeTarget
                firstPos > leftPos + 1 -> firstPos = leftPos + 1
                else -> break
            }

            if (firstPos > lastPos) break

            setRange(firstPos, endPos)
            report(
                phase = ProbePhase.CACHE,
                detail = "Cache scan: writing ${lastPos - firstPos + 1} blocks",
                fraction = (writeTarget.toFloat() / finalWriteTarget.toFloat())
                    .coerceIn(0f, 1f),
                indeterminate = false,
                force = true,
            )

            writeRange(firstPos, lastPos, ProbePhase.CACHE)
            syncCache(ProbePhase.CACHE)

            if (probabilisticTest(firstPos, endPos, ProbePhase.CACHE)) {
                cacheSizeBlocks = if (writeTarget == 1L) {
                    0L
                } else {
                    endPos - firstPos + 1
                }
                logLine("Cache boundary at LBA $firstPos")
                return firstPos
            }

            writeTarget = writeTarget shl 1
        }

        cacheSizeBlocks = 0L
        logLine("No cache aliasing detected in the scanned window")
        return endPos + 1
    }

    private suspend fun findWrap(leftPos: Long, rightPosIn: Long): Long {
        var rightPos = rightPosIn
        val goodBlock = leftPos + 1
        if (goodBlock >= rightPos) return rightPos

        val m = ProbeMath.ceilLog2(goodBlock + 1)
        val aux = if (rightPos > goodBlock) {
            ProbeMath.ceilLog2(rightPos - goodBlock)
        } else {
            0
        }
        val nSamples = (aux - m).coerceAtLeast(0)

        report(
            phase = ProbePhase.WRAP,
            detail = "Writing reference block $goodBlock",
            fraction = 0f,
            indeterminate = true,
            force = true,
        )

        val expectedOffset = goodBlock shl blockOrder
        writeRandomBlocks(longArrayOf(goodBlock), ProbePhase.WRAP)
        overwhelmCache(ProbePhase.WRAP)
        syncCache(ProbePhase.WRAP)

        val reference = readWithRetry(goodBlock, expectedOffset)
        if (reference.state != BlockState.GOOD) {
            logLine("Reference block is ${reference.state}")
            throw FakeDriveException("The reference block could not be verified")
        }

        if (nSamples == 0) return rightPos

        val positions = LongArray(nSamples)
        var highBit = 1L shl m
        for (index in 0 until nSamples) {
            positions[index] = highBit + goodBlock
            highBit = highBit shl 1
        }

        report(
            phase = ProbePhase.WRAP,
            detail = "Probing ${positions.size} wrap candidates",
            fraction = 0f,
            indeterminate = false,
            force = true,
        )

        val expectedOffsets = LongArray(nSamples) { expectedOffset }
        val found = findFirstXBlock(
            positions = positions,
            expectedOffsets = expectedOffsets,
            accept = { it == BlockState.GOOD || it == BlockState.CHANGED },
            phase = ProbePhase.WRAP,
        )

        if (found != null) {
            val candidate = positions[found.first]
            rightPos = candidate - goodBlock
            logLine(
                "LBA $candidate returned offset ${found.second.foundOffset}; " +
                    "wrap boundary $rightPos",
            )
        }

        return rightPos
    }

    private suspend fun samplingProbe(leftPosIn: Long, rightPosIn: Long): Long {
        var leftPos = leftPosIn
        var rightPos = rightPosIn
        var nSamples = 8
        var phase1 = true
        val initialRange = (rightPos - leftPos).coerceAtLeast(1L)

        report(
            phase = ProbePhase.SAMPLING,
            detail = "Narrowing the last good block",
            fraction = 0f,
            indeterminate = true,
            force = true,
        )

        while (rightPos > leftPos + nSamples + 1) {
            val bad = findABadBlock(nSamples, leftPos, rightPos)
            if (bad != null) {
                rightPos = bad
                reportSampling(leftPos, rightPos, initialRange)
                continue
            }

            if (phase1) {
                nSamples = nSamples shl 1
                if (nSamples <= samplingMax) continue
                phase1 = false
                nSamples = 8
            }

            leftPos = (rightPos + leftPos) / 2
            reportSampling(leftPos, rightPos, initialRange)
        }

        val bad = findABadBlock(nSamples, leftPos, rightPos)
        if (bad != null) rightPos = bad
        reportSampling(leftPos, rightPos, initialRange)
        return rightPos
    }

    private suspend fun findABadBlock(
        nSamples: Int,
        leftPos: Long,
        rightPos: Long,
    ): Long? {
        if (nSamples == 0 || rightPos <= leftPos + 1) return null

        val samples = LongArray(nSamples)
        val fill = fillSamples(
            samples = samples,
            count = nSamples,
            firstPos = leftPos + 1,
            lastPos = rightPos - 1,
            sorted = true,
        )

        if (fill.linear) {
            writeRange(leftPos + 1, rightPos - 1, ProbePhase.SAMPLING)
        } else {
            writeRandomBlocks(samples.copyOf(fill.count), ProbePhase.SAMPLING)
        }

        overwhelmCache(ProbePhase.SAMPLING)
        syncCache(ProbePhase.SAMPLING)

        val expectedOffsets = LongArray(fill.count) { samples[it] shl blockOrder }
        val found = findFirstXBlock(
            positions = samples.copyOf(fill.count),
            expectedOffsets = expectedOffsets,
            accept = { it != BlockState.GOOD },
            phase = ProbePhase.SAMPLING,
        )

        if (found == null) return null
        val badPos = samples[found.first]
        logBadBlock(badPos, found.second)
        return badPos
    }

    private suspend fun probabilisticTest(
        firstPos: Long,
        lastPos: Long,
        phase: ProbePhase,
    ): Boolean {
        if (firstPos > lastPos) return false

        val samples = LongArray(64)
        val fill = fillSamples(
            samples = samples,
            count = 64,
            firstPos = firstPos,
            lastPos = lastPos,
            sorted = false,
        )

        setRange(firstPos, lastPos)
        report(
            phase = phase,
            detail = "Sampling ${fill.count} blocks from $firstPos to $lastPos",
            fraction = 0f,
            indeterminate = false,
            force = true,
        )

        val expectedOffsets = LongArray(fill.count) { samples[it] shl blockOrder }
        val found = findFirstXBlock(
            positions = samples.copyOf(fill.count),
            expectedOffsets = expectedOffsets,
            accept = { it != BlockState.GOOD },
            phase = phase,
        )

        if (found == null) return false
        logBadBlock(samples[found.first], found.second)
        return true
    }

    private suspend fun findFirstXBlock(
        positions: LongArray,
        expectedOffsets: LongArray,
        accept: (BlockState) -> Boolean,
        phase: ProbePhase,
    ): Pair<Int, BlockValidation>? {
        require(positions.size == expectedOffsets.size)

        for (index in positions.indices) {
            currentCoroutineContext().ensureActive()
            val validation = readWithRetry(positions[index], expectedOffsets[index])
            if (accept(validation.state)) {
                return index to validation
            }
            report(
                phase = phase,
                detail = "Checked ${index + 1}/${positions.size} samples",
                fraction = (index + 1f) / positions.size,
                indeterminate = false,
                force = false,
            )
        }

        return null
    }

    private suspend fun writeRange(firstPos: Long, lastPos: Long, phase: ProbePhase) {
        if (firstPos > lastPos) return

        val started = System.nanoTime()
        var pos = firstPos

        while (pos <= lastPos) {
            currentCoroutineContext().ensureActive()
            val count = minOf(chunkBlocks.toLong(), lastPos - pos + 1).toInt()
            val length = count * blockSize

            for (index in 0 until count) {
                ProbePattern.fill(
                    buffer = seqBuffer,
                    bufferOffset = index * blockSize,
                    offset = (pos + index) shl blockOrder,
                    salt = salt,
                    blockOrder = blockOrder,
                )
            }

            writeWithRetry(pos, seqBuffer, length)

            writtenBlocks += count
            writtenBytes += length
            pos += count

            setRange(firstPos, lastPos)
            report(
                phase = phase,
                detail = "Writing ${pos - firstPos} of ${lastPos - firstPos + 1} blocks",
                fraction = (pos - firstPos).toFloat() / (lastPos - firstPos + 1).toFloat(),
                indeterminate = false,
                force = false,
            )
        }

        seqWriteNs += System.nanoTime() - started
        seqWriteBytes += (lastPos - firstPos + 1) * blockSize
        report(
            phase = phase,
            detail = "Wrote ${lastPos - firstPos + 1} blocks",
            fraction = 1f,
            indeterminate = false,
            force = true,
        )
    }

    private suspend fun writeRandomBlocks(positions: LongArray, phase: ProbePhase) {
        if (positions.isEmpty()) return

        val started = System.nanoTime()
        for (index in positions.indices) {
            currentCoroutineContext().ensureActive()
            val pos = positions[index]
            ProbePattern.fill(
                buffer = blockBuffer,
                bufferOffset = 0,
                offset = pos shl blockOrder,
                salt = salt,
                blockOrder = blockOrder,
            )
            writeWithRetry(pos, blockBuffer, blockSize)

            writtenBlocks += 1
            writtenBytes += blockSize

            setRangeBytes(pos shl blockOrder, (pos + 1) shl blockOrder)
            report(
                phase = phase,
                detail = "Writing random block ${index + 1}/${positions.size}",
                fraction = (index + 1f) / positions.size,
                indeterminate = false,
                force = false,
            )
        }

        randWriteNs += System.nanoTime() - started
        randWriteBytes += positions.size.toLong() * blockSize
        report(
            phase = phase,
            detail = "Wrote ${positions.size} random blocks",
            fraction = 1f,
            indeterminate = false,
            force = true,
        )
    }

    private suspend fun overwhelmCache(phase: ProbePhase) {
        if (cacheSizeBlocks == 0L) return
        logLine("Overwhelming cache with $cacheSizeBlocks blocks at $cachePos")
        writeRange(cachePos, cachePos + cacheSizeBlocks - 1, phase)
    }

    private suspend fun syncCache(phase: ProbePhase) {
        currentCoroutineContext().ensureActive()
        logLine("SYNCHRONIZE CACHE")
        report(
            phase = phase,
            detail = "Synchronizing the drive cache once for this write phase",
            fraction = 1f,
            indeterminate = true,
            force = true,
        )
        transport.synchronizeCache()
    }

    private fun writeWithRetry(lba: Long, data: ByteArray, length: Int) {
        try {
            transport.write(lba, blockSize, data, length)
        } catch (e: UsbException) {
            logLine("Retrying write at LBA $lba: ${e.message}")
            transport.write(lba, blockSize, data, length)
        }
    }

    private fun readWithRetry(lba: Long, expectedOffset: Long): BlockValidation {
        val started = System.nanoTime()
        try {
            transport.read(lba, blockSize, 1, blockBuffer)
        } catch (e: UsbException) {
            logLine("Retrying read at LBA $lba: ${e.message}")
            transport.read(lba, blockSize, 1, blockBuffer)
        }

        val validation = ProbePattern.validate(
            buffer = blockBuffer,
            bufferOffset = 0,
            expectedOffset = expectedOffset,
            salt = salt,
            blockOrder = blockOrder,
        )

        readBlocks += 1
        readBytes += blockSize
        randReadNs += System.nanoTime() - started
        randReadBytes += blockSize
        return validation
    }

    private fun fillSamples(
        samples: LongArray,
        count: Int,
        firstPos: Long,
        lastPos: Long,
        sorted: Boolean,
    ): SampleFill {
        require(count > 0 && samples.size >= count)
        val gap = lastPos - firstPos + 1
        if (gap <= count) {
            val n = gap.toInt()
            for (index in 0 until n) samples[index] = firstPos + index
            return SampleFill(count = n, linear = gap > 1)
        }

        val chosen = HashSet<Long>(count * 2)
        while (chosen.size < count) {
            chosen.add(firstPos + random.nextLong(gap))
        }
        var index = 0
        for (value in chosen) {
            samples[index++] = value
        }
        if (sorted) Arrays.sort(samples, 0, count)
        return SampleFill(count = count, linear = false)
    }

    private fun reportSampling(leftPos: Long, rightPos: Long, initialRange: Long) {
        setRange(leftPos, rightPos)
        val done = 1f - ((rightPos - leftPos).toFloat() / initialRange.toFloat())
        report(
            phase = ProbePhase.SAMPLING,
            detail = "Range narrowed to LBA $leftPos..$rightPos",
            fraction = done.coerceIn(0f, 1f),
            indeterminate = false,
            force = true,
        )
    }

    private fun logBadBlock(pos: Long, validation: BlockValidation) {
        val detail = if (validation.state == BlockState.OVERWRITTEN) {
            " (returned offset ${validation.foundOffset})"
        } else {
            ""
        }
        logLine("Bad block at LBA $pos: ${validation.state}$detail")
    }

    private fun setRange(firstBlock: Long, lastBlock: Long) {
        rangeStart = firstBlock shl blockOrder
        rangeEnd = (lastBlock + 1) shl blockOrder
    }

    private fun setRangeBytes(start: Long, end: Long) {
        rangeStart = start
        rangeEnd = end
    }

    private fun report(
        phase: ProbePhase,
        detail: String,
        fraction: Float,
        indeterminate: Boolean,
        force: Boolean,
    ) {
        val now = System.nanoTime()
        if (!force && now - lastReportNs < REPORT_INTERVAL_NS) return
        lastReportNs = now

        this.fraction = fraction.coerceIn(0f, 1f)
        this.indeterminate = indeterminate

        val elapsedMs = (now - startNs) / 1_000_000
        val totalBytes = writtenBytes + readBytes
        val speed = if (elapsedMs > 0) totalBytes * 1000.0 / elapsedMs else 0.0

        onProgress(
            ProbeProgress(
                phase = phase,
                title = phase.name,
                detail = detail,
                rangeStart = rangeStart,
                rangeEnd = rangeEnd,
                writtenBlocks = writtenBlocks,
                readBlocks = readBlocks,
                writtenBytes = writtenBytes,
                readBytes = readBytes,
                elapsedMs = elapsedMs,
                speedBytesPerSecond = speed,
                fraction = this.fraction,
                indeterminate = this.indeterminate,
                log = log.toList(),
            ),
        )
    }

    private fun logLine(line: String) {
        if (log.size >= 64) log.removeFirst()
        log.addLast(line)
    }

    private fun buildResult(
        verdict: Verdict,
        usableBytes: Long,
        wrap: Int,
        error: String?,
    ): ProbeResult {
        val durationMs = (System.nanoTime() - startNs) / 1_000_000
        return ProbeResult(
            verdict = verdict,
            announcedBytes = capacity.bytes,
            usableBytes = usableBytes,
            cacheBytes = cacheSizeBlocks * blockSize,
            moduleBytes = if (wrap in 0..62) 1L shl wrap else null,
            blockSize = blockSize,
            wrap = wrap,
            seqWriteBytesPerSecond = speed(seqWriteBytes, seqWriteNs),
            randWriteBytesPerSecond = speed(randWriteBytes, randWriteNs),
            randReadBytesPerSecond = speed(randReadBytes, randReadNs),
            durationMs = durationMs,
            error = error,
            log = log.toList(),
        )
    }

    private fun speed(bytes: Long, nanos: Long): Double =
        if (nanos > 0L) bytes * 1_000_000_000.0 / nanos else 0.0

    private data class SampleFill(
        val count: Int,
        val linear: Boolean,
    )

    private class FakeDriveException(message: String) : Exception(message)

    private companion object {
        const val REPORT_INTERVAL_NS = 80_000_000L
    }
}
