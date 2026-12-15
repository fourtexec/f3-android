package dev.fourtexec.f3otg.data

import dev.fourtexec.f3otg.probe.ProbeMode
import dev.fourtexec.f3otg.probe.ProbeResult
import dev.fourtexec.f3otg.probe.Verdict
import dev.fourtexec.f3otg.usb.UsbDrive
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class ProbeRecord(
    val id: String,
    val timestamp: Long,
    val deviceName: String,
    val vendorId: Int,
    val productId: Int,
    val serial: String?,
    val verdict: Verdict,
    val announcedBytes: Long,
    val usableBytes: Long,
    val cacheBytes: Long,
    val moduleBytes: Long?,
    val blockSize: Int,
    val wrap: Int,
    val seqWrite: Double,
    val randWrite: Double,
    val randRead: Double,
    val durationMs: Long,
    val mode: ProbeMode,
    val error: String? = null,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("timestamp", timestamp)
        put("deviceName", deviceName)
        put("vendorId", vendorId)
        put("productId", productId)
        put("serial", serial ?: JSONObject.NULL)
        put("verdict", verdict.name)
        put("announcedBytes", announcedBytes)
        put("usableBytes", usableBytes)
        put("cacheBytes", cacheBytes)
        put("moduleBytes", moduleBytes ?: JSONObject.NULL)
        put("blockSize", blockSize)
        put("wrap", wrap)
        put("seqWrite", seqWrite)
        put("randWrite", randWrite)
        put("randRead", randRead)
        put("durationMs", durationMs)
        put("mode", mode.name)
        put("error", error ?: JSONObject.NULL)
    }

    companion object {
        fun from(result: ProbeResult, drive: UsbDrive, mode: ProbeMode): ProbeRecord =
            ProbeRecord(
                id = UUID.randomUUID().toString(),
                timestamp = System.currentTimeMillis(),
                deviceName = drive.displayName,
                vendorId = drive.vendorId,
                productId = drive.productId,
                serial = drive.serial,
                verdict = result.verdict,
                announcedBytes = result.announcedBytes,
                usableBytes = result.usableBytes,
                cacheBytes = result.cacheBytes,
                moduleBytes = result.moduleBytes,
                blockSize = result.blockSize,
                wrap = result.wrap,
                seqWrite = result.seqWriteBytesPerSecond,
                randWrite = result.randWriteBytesPerSecond,
                randRead = result.randReadBytesPerSecond,
                durationMs = result.durationMs,
                mode = mode,
                error = result.error,
            )

        fun fromJson(obj: JSONObject): ProbeRecord = ProbeRecord(
            id = obj.optString("id", UUID.randomUUID().toString()),
            timestamp = obj.optLong("timestamp", 0L),
            deviceName = obj.optString("deviceName", "USB drive"),
            vendorId = obj.optInt("vendorId", 0),
            productId = obj.optInt("productId", 0),
            serial = obj.optString("serial", "").takeIf { it.isNotEmpty() },
            verdict = runCatching {
                Verdict.valueOf(obj.optString("verdict", Verdict.ERROR.name))
            }.getOrDefault(Verdict.ERROR),
            announcedBytes = obj.optLong("announcedBytes", 0L),
            usableBytes = obj.optLong("usableBytes", 0L),
            cacheBytes = obj.optLong("cacheBytes", 0L),
            moduleBytes = if (obj.has("moduleBytes") && !obj.isNull("moduleBytes")) {
                obj.optLong("moduleBytes")
            } else {
                null
            },
            blockSize = obj.optInt("blockSize", 512),
            wrap = obj.optInt("wrap", 0),
            seqWrite = obj.optDouble("seqWrite", 0.0),
            randWrite = obj.optDouble("randWrite", 0.0),
            randRead = obj.optDouble("randRead", 0.0),
            durationMs = obj.optLong("durationMs", 0L),
            mode = runCatching {
                ProbeMode.valueOf(obj.optString("mode", ProbeMode.BALANCED.name))
            }.getOrDefault(ProbeMode.BALANCED),
            error = obj.optString("error", "").takeIf { it.isNotEmpty() },
        )
    }
}

class HistoryRepository(context: android.content.Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)
    private val _records = kotlinx.coroutines.flow.MutableStateFlow(load())
    val records: kotlinx.coroutines.flow.StateFlow<List<ProbeRecord>> = _records

    @Synchronized
    fun add(record: ProbeRecord) {
        val next = (listOf(record) + _records.value).take(MAX_RECORDS)
        _records.value = next
        save(next)
    }

    @Synchronized
    fun delete(id: String) {
        val next = _records.value.filterNot { it.id == id }
        _records.value = next
        save(next)
    }

    @Synchronized
    fun clear() {
        _records.value = emptyList()
        save(emptyList())
    }

    private fun load(): List<ProbeRecord> {
        val raw = prefs.getString(KEY_RECORDS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    add(ProbeRecord.fromJson(array.getJSONObject(index)))
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun save(records: List<ProbeRecord>) {
        val array = JSONArray()
        records.forEach { array.put(it.toJson()) }
        prefs.edit().putString(KEY_RECORDS, array.toString()).apply()
    }

    private companion object {
        const val PREFS_NAME = "probe_history"
        const val KEY_RECORDS = "records"
        const val MAX_RECORDS = 50
    }
}
