package com.example.data.agentyak

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class ApiTraceSpan(
    val id: String = UUID.randomUUID().toString(),
    val endpoint: String,
    val method: String = "POST",
    val statusCode: Int,
    val latencyMs: Long,
    val requestBytes: Int,
    val responseBytes: Int,
    val success: Boolean,
    val errorMessage: String? = null,
    val timestampMs: Long = System.currentTimeMillis(),
) {
    val timeLabel: String
        get() = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault()).format(Date(timestampMs))

    val statusLabel: String
        get() = if (statusCode > 0) statusCode.toString() else "ERR"

    val totalBytesLabel: String
        get() {
            val total = requestBytes + responseBytes
            return when {
                total < 1024 -> "${total} B"
                total < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", total / 1024.0)
                else -> String.format(Locale.US, "%.2f MB", total / (1024.0 * 1024.0))
            }
        }
}

data class EndpointMetricSummary(
    val endpoint: String,
    val totalCount: Int,
    val errorCount: Int,
    val avgLatencyMs: Long,
    val maxLatencyMs: Long,
) {
    val successRatePct: Int
        get() = if (totalCount == 0) 100 else (((totalCount - errorCount) * 100.0) / totalCount).toInt()
}

data class ObservabilitySnapshot(
    val spans: List<ApiTraceSpan> = emptyList(),
    val totalRequests: Int = 0,
    val successCount: Int = 0,
    val errorCount: Int = 0,
    val successRatePct: Float = 100f,
    val avgLatencyMs: Long = 0L,
    val p95LatencyMs: Long = 0L,
    val lastLatencyMs: Long = 0L,
    val totalBytesIn: Long = 0L,
    val totalBytesOut: Long = 0L,
    val endpointBreakdown: List<EndpointMetricSummary> = emptyList(),
    val latencySeries: List<ApiTraceSpan> = emptyList(),
)

/**
 * Thread-safe in-memory ring buffer collecting real HTTP telemetry from every Agentyak API call.
 */
class TelemetryRecorder(private val maxEntries: Int = 200) {
    private val _snapshot = MutableStateFlow(ObservabilitySnapshot())
    val snapshot: StateFlow<ObservabilitySnapshot> = _snapshot.asStateFlow()

    fun record(
        endpoint: String,
        statusCode: Int,
        latencyMs: Long,
        requestBytes: Int,
        responseBytes: Int,
        success: Boolean,
        errorMessage: String? = null,
    ) {
        val span = ApiTraceSpan(
            endpoint = if (endpoint.startsWith("/")) endpoint else "/$endpoint",
            statusCode = statusCode,
            latencyMs = latencyMs.coerceAtLeast(0L),
            requestBytes = requestBytes.coerceAtLeast(0),
            responseBytes = responseBytes.coerceAtLeast(0),
            success = success,
            errorMessage = errorMessage?.take(240),
        )
        _snapshot.update { current ->
            val updated = (listOf(span) + current.spans).take(maxEntries)
            computeSnapshot(updated)
        }
    }

    fun clear() {
        _snapshot.value = ObservabilitySnapshot()
    }

    private fun computeSnapshot(spans: List<ApiTraceSpan>): ObservabilitySnapshot {
        if (spans.isEmpty()) return ObservabilitySnapshot()
        val total = spans.size
        val errors = spans.count { !it.success }
        val successes = total - errors
        val successRate = (successes * 100f) / total

        val nonListenSpans = spans.filter { it.endpoint != "/listen" }.ifEmpty { spans }
        val sortedLatencies = nonListenSpans.map { it.latencyMs }.sorted()
        val avg = sortedLatencies.average().toLong()
        val p95Index = ((sortedLatencies.size - 1) * 0.95).toInt().coerceIn(0, sortedLatencies.lastIndex)
        val p95 = sortedLatencies[p95Index]
        val bytesIn = spans.sumOf { it.responseBytes.toLong() }
        val bytesOut = spans.sumOf { it.requestBytes.toLong() }

        val byEndpoint = spans.groupBy { it.endpoint }
            .map { (ep, list) ->
                val epErrors = list.count { !it.success }
                val epAvg = list.map { it.latencyMs }.average().toLong()
                val epMax = list.maxOf { it.latencyMs }
                EndpointMetricSummary(
                    endpoint = ep,
                    totalCount = list.size,
                    errorCount = epErrors,
                    avgLatencyMs = epAvg,
                    maxLatencyMs = epMax,
                )
            }
            .sortedByDescending { it.totalCount }

        val chartSeries = nonListenSpans.take(24).reversed()

        return ObservabilitySnapshot(
            spans = spans,
            totalRequests = total,
            successCount = successes,
            errorCount = errors,
            successRatePct = successRate,
            avgLatencyMs = avg,
            p95LatencyMs = p95,
            lastLatencyMs = nonListenSpans.first().latencyMs,
            totalBytesIn = bytesIn,
            totalBytesOut = bytesOut,
            endpointBreakdown = byEndpoint,
            latencySeries = chartSeries,
        )
    }
}
