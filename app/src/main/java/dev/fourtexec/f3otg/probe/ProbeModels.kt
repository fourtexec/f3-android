package dev.fourtexec.f3otg.probe

import androidx.annotation.StringRes
import dev.fourtexec.f3otg.R
import dev.fourtexec.f3otg.data.ProbeRecord
import dev.fourtexec.f3otg.usb.UsbDrive

enum class ProbeMode(
    @StringRes val labelRes: Int,
    @StringRes val descriptionRes: Int,
    val maxCacheScanBytes: Long,
    val samplingMax: Int,
    val defaultTimeoutMs: Int,
) {
    QUICK(
        labelRes = R.string.probe_mode_quick,
        descriptionRes = R.string.probe_mode_quick_desc,
        maxCacheScanBytes = 32L * 1024 * 1024,
        samplingMax = 256,
        defaultTimeoutMs = 10_000,
    ),
    BALANCED(
        labelRes = R.string.probe_mode_balanced,
        descriptionRes = R.string.probe_mode_balanced_desc,
        maxCacheScanBytes = 128L * 1024 * 1024,
        samplingMax = 1024,
        defaultTimeoutMs = 10_000,
    ),
    THOROUGH(
        labelRes = R.string.probe_mode_thorough,
        descriptionRes = R.string.probe_mode_thorough_desc,
        maxCacheScanBytes = 512L * 1024 * 1024,
        samplingMax = 4096,
        defaultTimeoutMs = 15_000,
    ),
}

enum class ProbePhase(@StringRes val labelRes: Int) {
    PREPARING(R.string.probe_phase_preparing),
    CACHE(R.string.probe_phase_cache),
    WRAP(R.string.probe_phase_wrap),
    SAMPLING(R.string.probe_phase_sampling),
    FINISHING(R.string.probe_phase_finishing),
}

enum class Verdict {
    GENUINE,
    FAKE,
    INCONCLUSIVE,
    ERROR,
}

data class ProbeConfig(
    val mode: ProbeMode = ProbeMode.BALANCED,
    val timeoutMs: Int = mode.defaultTimeoutMs,
    val maxCacheScanBytes: Long = mode.maxCacheScanBytes,
    val samplingMax: Int = mode.samplingMax,
) {
    companion object {
        fun forMode(mode: ProbeMode, timeoutMs: Int = mode.defaultTimeoutMs): ProbeConfig =
            ProbeConfig(
                mode = mode,
                timeoutMs = timeoutMs,
                maxCacheScanBytes = mode.maxCacheScanBytes,
                samplingMax = mode.samplingMax,
            )
    }
}

data class ProbeProgress(
    val phase: ProbePhase,
    val title: String,
    val detail: String,
    val rangeStart: Long? = null,
    val rangeEnd: Long? = null,
    val writtenBlocks: Long = 0,
    val readBlocks: Long = 0,
    val writtenBytes: Long = 0,
    val readBytes: Long = 0,
    val elapsedMs: Long = 0,
    val speedBytesPerSecond: Double = 0.0,
    val fraction: Float = 0f,
    val indeterminate: Boolean = true,
    val log: List<String> = emptyList(),
) {
    companion object {
        fun preparing(): ProbeProgress = ProbeProgress(
            phase = ProbePhase.PREPARING,
            title = "Preparing",
            detail = "Reading device geometry",
            log = emptyList(),
        )
    }
}

data class ProbeResult(
    val verdict: Verdict,
    val announcedBytes: Long,
    val usableBytes: Long,
    val cacheBytes: Long,
    val moduleBytes: Long?,
    val blockSize: Int,
    val wrap: Int,
    val seqWriteBytesPerSecond: Double,
    val randWriteBytesPerSecond: Double,
    val randReadBytesPerSecond: Double,
    val durationMs: Long,
    val error: String? = null,
    val log: List<String> = emptyList(),
)

sealed interface ProbeRunState {
    data object Idle : ProbeRunState

    data class Running(
        val progress: ProbeProgress,
        val drive: UsbDrive,
    ) : ProbeRunState

    data class Completed(
        val result: ProbeResult,
        val record: ProbeRecord,
    ) : ProbeRunState

    data class Failed(
        val message: String,
        val drive: UsbDrive?,
    ) : ProbeRunState

    data class Cancelled(
        val drive: UsbDrive?,
    ) : ProbeRunState
}
