package dev.guacandroid

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject

/** Test-only counters at native arrival, before the UI queue. Never retain payloads. */
internal class CaretTransportProbe(controller: RemoteController) : AutoCloseable {
    private val transport = RemoteController::class.java.getDeclaredField("transport").apply { isAccessible = true }.get(controller)
    private val field = RemoteTransport::class.java.getDeclaredField("emit").apply { isAccessible = true }
    @Suppress("UNCHECKED_CAST")
    private val original = field.get(transport) as (String, String, Int) -> Unit
    private val main = Handler(Looper.getMainLooper())
    private val gaps = mutableListOf<Double>()
    private val queues = mutableListOf<Double>()
    private val bins = linkedMapOf<Long, Int>()
    private var last = 0L
    private var count = 0
    private var characters = 0L
    @Volatile private var closed = false
    @Volatile private var recording = false
    fun begin() { synchronized(this) { last = 0; recording = true } }
    fun end() { recording = false }
    init {
        val measured: (String, String, Int) -> Unit = { type, data, code ->
            if (type == "message" && !closed && recording) {
                val now = SystemClock.elapsedRealtimeNanos()
                synchronized(this) {
                    count++; characters += data.length
                    if (last != 0L && gaps.size < 4096) gaps += (now - last) / 1e6
                    last = now
                    val bin = System.currentTimeMillis() / 100
                    if (bins.size < 2048) bins[bin] = (bins[bin] ?: 0) + 1
                }
                main.post { synchronized(this) { if (!closed && queues.size < 4096) queues += (SystemClock.elapsedRealtimeNanos() - now) / 1e6 } }
            }
            original(type, data, code)
        }
        field.set(transport, measured)
    }
    @Synchronized fun result(): JSONObject {
        fun stats(values: List<Double>): JSONObject {
            val sorted = values.sorted()
            fun percentile(p: Double): Any = sorted.getOrNull(((sorted.size - 1) * p).toInt()) ?: JSONObject.NULL
            return JSONObject().put("n", sorted.size).put("total", sorted.sum()).put("median", percentile(.5))
                .put("p95", percentile(.95)).put("p99", percentile(.99)).put("max", sorted.lastOrNull() ?: JSONObject.NULL)
        }
        return JSONObject().put("messages", count).put("characters", characters).put("arrivalGaps", stats(gaps))
            .put("mainQueue", stats(queues)).put("arrivalBins100ms", JSONArray(bins.map { (time, count) -> JSONArray(listOf(time, count)) }))
    }
    override fun close() { closed = true; field.set(transport, original) }
}
