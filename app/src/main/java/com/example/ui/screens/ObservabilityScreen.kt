package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.agentyak.ApiTraceSpan
import com.example.data.agentyak.EndpointMetricSummary
import com.example.data.agentyak.ObservabilitySnapshot
import com.example.data.model.ActivityLog
import com.example.data.model.AgentStatus
import com.example.data.model.LiveConnectionState
import com.example.data.model.LogSeverity
import com.example.data.model.TrackedAgent
import com.example.data.model.UiState
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.LiveBeaconChip
import com.example.ui.components.ObsidianCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.CyanMint
import com.example.ui.theme.CyanMintContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.LiveAmber
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface1
import com.example.ui.theme.ObsidianSurface2
import com.example.ui.theme.OnCyanMint
import com.example.ui.theme.SoftIndigo
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale

private enum class TraceFilter(val label: String) {
    ALL("Semua"),
    OK("Sukses"),
    ERROR("Error"),
    SLOW("Lambat >800ms"),
}

@Composable
fun ObservabilityScreen(
    telemetry: ObservabilitySnapshot,
    agentsState: UiState<List<TrackedAgent>>,
    logsState: UiState<List<ActivityLog>>,
    connectionState: LiveConnectionState,
    isBusy: Boolean,
    onRunHealthProbe: () -> Unit,
    onClearTraces: () -> Unit,
    onLogIncident: (ApiTraceSpan) -> Unit,
) {
    val agents = (agentsState as? UiState.Success)?.data.orEmpty()
    val logs = (logsState as? UiState.Success)?.data.orEmpty()

    var traceFilter by remember { mutableStateOf(TraceFilter.ALL) }
    var search by remember { mutableStateOf("") }
    var expandedSpanId by remember { mutableStateOf<String?>(null) }

    val filteredSpans = remember(telemetry.spans, traceFilter, search) {
        val q = search.trim()
        telemetry.spans.filter { span ->
            val matchFilter = when (traceFilter) {
                TraceFilter.ALL -> true
                TraceFilter.OK -> span.success
                TraceFilter.ERROR -> !span.success
                TraceFilter.SLOW -> span.latencyMs > 800L
            }
            val matchQuery = q.isEmpty() ||
                span.endpoint.contains(q, ignoreCase = true) ||
                span.statusLabel.contains(q, ignoreCase = true) ||
                span.errorMessage.orEmpty().contains(q, ignoreCase = true)
            matchFilter && matchQuery
        }
    }

    val healthLabel: String
    val healthColor: Color
    when {
        telemetry.totalRequests == 0 -> {
            healthLabel = "MENUNGGU DATA"
            healthColor = TextMuted
        }
        telemetry.successRatePct >= 98f && telemetry.p95LatencyMs < 1500L -> {
            healthLabel = "OPTIMAL"
            healthColor = CyanMint
        }
        telemetry.successRatePct >= 85f -> {
            healthLabel = "DEGRADED"
            healthColor = LiveAmber
        }
        else -> {
            healthLabel = "CRITICAL"
            healthColor = AlertCoral
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Observability",
                                style = MaterialTheme.typography.headlineLarge,
                                color = TextPrimary,
                            )
                            LiveBeaconChip(state = connectionState)
                        }
                        Text(
                            text = "Metrik HTTP real-time, P95 latensi & trace span Agentyak.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                        )
                    }
                    IconButton(
                        onClick = onClearTraces,
                        modifier = Modifier.testTag("clear_traces_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = "Bersihkan buffer trace",
                            tint = TextSecondary,
                        )
                    }
                }
            }

            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = healthColor.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, healthColor.copy(alpha = 0.45f)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(healthColor.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (healthColor == AlertCoral) Icons.Rounded.WarningAmber else Icons.Rounded.NetworkCheck,
                                    contentDescription = null,
                                    tint = healthColor,
                                    modifier = Modifier.size(21.dp),
                                )
                            }
                            Column {
                                Text(
                                    text = "SLO STATUS: $healthLabel",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = healthColor,
                                )
                                Text(
                                    text = if (telemetry.totalRequests == 0) {
                                        "Jalankan health probe untuk mengukur RTT live ke agentyak.com"
                                    } else {
                                        "Traffic: ${formatBytes(telemetry.totalBytesIn)} masuk • ${formatBytes(telemetry.totalBytesOut)} keluar"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = onRunHealthProbe,
                            enabled = !isBusy,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyanMint,
                                contentColor = OnCyanMint,
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("run_health_probe_button"),
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(Modifier.size(16.dp), OnCyanMint, strokeWidth = 2.dp)
                            } else {
                                Text("Ping", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    KpiMetricCard(
                        label = "Tingkat Sukses",
                        value = if (telemetry.totalRequests == 0) "—" else String.format(Locale.US, "%.1f%%", telemetry.successRatePct),
                        accentColor = if (telemetry.errorCount > 0 && telemetry.successRatePct < 95f) LiveAmber else CyanMint,
                        icon = Icons.Rounded.CheckCircle,
                        modifier = Modifier.weight(1f),
                    )
                    KpiMetricCard(
                        label = "Avg Latensi",
                        value = if (telemetry.totalRequests == 0) "—" else "${telemetry.avgLatencyMs}ms",
                        accentColor = ElectricCyan,
                        icon = Icons.Rounded.Speed,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    KpiMetricCard(
                        label = "P95 Latensi",
                        value = if (telemetry.totalRequests == 0) "—" else "${telemetry.p95LatencyMs}ms",
                        accentColor = if (telemetry.p95LatencyMs > 1200L) AlertCoral else LiveAmber,
                        icon = Icons.Rounded.Timeline,
                        modifier = Modifier.weight(1f),
                    )
                    KpiMetricCard(
                        label = "Req / Error",
                        value = "${telemetry.totalRequests}/${telemetry.errorCount}",
                        accentColor = if (telemetry.errorCount > 0) AlertCoral else SoftIndigo,
                        icon = Icons.Rounded.BugReport,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            item {
                ObsidianCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = "Grafik Latensi HTTP (RTT)",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                            )
                            Text(
                                text = "24 request terakhir (non-long-poll /listen)",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted,
                            )
                        }
                        if (telemetry.p95LatencyMs > 0L) {
                            StatusPill(
                                label = "P95 ${telemetry.p95LatencyMs}ms",
                                color = LiveAmber,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    if (telemetry.latencySeries.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(ObsidianSurface2.copy(alpha = 0.55f))
                                .border(1.dp, ObsidianBorder, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(16.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.QueryStats,
                                    contentDescription = null,
                                    tint = CyanMint.copy(alpha = 0.7f),
                                    modifier = Modifier.size(30.dp),
                                )
                                Text(
                                    text = "Belum ada sampel latensi real-time.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                )
                                OutlinedButton(onClick = onRunHealthProbe) {
                                    Text("Jalankan Health Probe")
                                }
                            }
                        }
                    } else {
                        LatencyLineChart(
                            spans = telemetry.latencySeries,
                            p95LatencyMs = telemetry.p95LatencyMs,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(170.dp),
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            LegendDot(color = CyanMint, label = "Sukses")
                            LegendDot(color = LiveAmber, label = "Lambat (>800ms)")
                            LegendDot(color = AlertCoral, label = "Error")
                        }
                    }
                }
            }

            item {
                ObsidianCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Distribusi Kesehatan Armada & Event",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    val onlineCount = agents.count { it.parsedStatus == AgentStatus.ONLINE }
                    val workingCount = agents.count { it.parsedStatus == AgentStatus.WORKING }
                    val idleCount = agents.count { it.parsedStatus == AgentStatus.IDLE }
                    val errAgentCount = agents.count { it.parsedStatus == AgentStatus.ERROR || it.parsedStatus == AgentStatus.OFFLINE }

                    StackedMetricBar(
                        label = "Status Agent (${agents.size})",
                        segments = listOf(
                            BarSegment("Online", onlineCount, CyanMint),
                            BarSegment("Bekerja", workingCount, ElectricCyan),
                            BarSegment("Standby", idleCount, LiveAmber),
                            BarSegment("Off/Err", errAgentCount, AlertCoral),
                        ),
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    val infoLogs = logs.count { it.parsedSeverity == LogSeverity.INFO }
                    val activeLogs = logs.count { it.parsedSeverity == LogSeverity.ACTIVE }
                    val warnLogs = logs.count { it.parsedSeverity == LogSeverity.WARN }
                    val errLogs = logs.count { it.parsedSeverity == LogSeverity.ERROR }

                    StackedMetricBar(
                        label = "Severity Event Firestore (${logs.size})",
                        segments = listOf(
                            BarSegment("Aktif", activeLogs, CyanMint),
                            BarSegment("Info", infoLogs, SoftIndigo),
                            BarSegment("Warn", warnLogs, LiveAmber),
                            BarSegment("Error", errLogs, AlertCoral),
                        ),
                    )
                }
            }

            if (telemetry.endpointBreakdown.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = "Performa per Endpoint",
                        subtitle = "Breakdown latensi & error rate setiap aksi HTTP",
                    )
                }
                items(telemetry.endpointBreakdown, key = { it.endpoint }) { ep ->
                    EndpointMetricRow(
                        summary = ep,
                        maxTotalCount = telemetry.endpointBreakdown.maxOf { it.totalCount }.coerceAtLeast(1),
                    )
                }
            }

            item {
                SectionHeader(
                    title = "Trace Explorer",
                    subtitle = "Inspeksi span HTTP live & catat insiden ke cloud",
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text("Filter endpoint, status code, atau pesan error...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = TextMuted) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("trace_search_input"),
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(TraceFilter.entries) { item ->
                            FilterChip(
                                selected = traceFilter == item,
                                onClick = { traceFilter = item },
                                label = { Text(item.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CyanMintContainer,
                                    selectedLabelColor = CyanMint,
                                ),
                            )
                        }
                    }
                }
            }

            if (filteredSpans.isEmpty()) {
                item {
                    ObsidianCard(containerColor = ObsidianSurface2.copy(alpha = 0.5f)) {
                        Text(
                            text = if (telemetry.spans.isEmpty()) {
                                "Trace span akan muncul otomatis setiap kali aplikasi memanggil endpoint agentyak.com (/get_account, /list_chats, /read_messages, /send_message, /listen)."
                            } else {
                                "Tidak ada span yang sesuai dengan filter saat ini."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                }
            } else {
                val maxLatency = filteredSpans.maxOf { it.latencyMs }.coerceAtLeast(1L)
                items(filteredSpans, key = { it.id }) { span ->
                    TraceSpanCard(
                        span = span,
                        maxLatencyMs = maxLatency,
                        expanded = expandedSpanId == span.id,
                        onToggleExpand = {
                            expandedSpanId = if (expandedSpanId == span.id) null else span.id
                        },
                        onLogIncident = { onLogIncident(span) },
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(76.dp)) }
        }
    }
}

@Composable
private fun LatencyLineChart(
    spans: List<ApiTraceSpan>,
    p95LatencyMs: Long,
    modifier: Modifier = Modifier,
) {
    val maxVal = remember(spans, p95LatencyMs) {
        maxOf(spans.maxOf { it.latencyMs }, p95LatencyMs, 100L).toFloat() * 1.15f
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val padTop = 10f
        val padBottom = 10f
        val chartH = h - padTop - padBottom

        // Horizontal subtle grid lines
        for (i in 0..3) {
            val y = padTop + chartH * (i / 3f)
            drawLine(
                color = ObsidianBorder.copy(alpha = 0.65f),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = 1f,
            )
        }

        // P95 threshold dashed line
        if (p95LatencyMs > 0L) {
            val p95Y = padTop + chartH * (1f - (p95LatencyMs.toFloat() / maxVal))
            drawLine(
                color = LiveAmber.copy(alpha = 0.85f),
                start = Offset(0f, p95Y),
                end = Offset(w, p95Y),
                strokeWidth = 2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
            )
        }

        val count = spans.size
        if (count == 0) return@Canvas
        val stepX = if (count == 1) 0f else w / (count - 1).toFloat()
        val points = spans.mapIndexed { idx, span ->
            val x = if (count == 1) w / 2f else idx * stepX
            val y = padTop + chartH * (1f - (span.latencyMs.toFloat() / maxVal))
            Offset(x, y)
        }

        if (points.size >= 2) {
            val fillPath = Path().apply {
                moveTo(points.first().x, h - padBottom)
                points.forEach { lineTo(it.x, it.y) }
                lineTo(points.last().x, h - padBottom)
                close()
            }
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(CyanMint.copy(alpha = 0.30f), Color.Transparent),
                    startY = padTop,
                    endY = h,
                ),
            )
            val linePath = Path().apply {
                moveTo(points.first().x, points.first().y)
                for (i in 1 until points.size) {
                    lineTo(points[i].x, points[i].y)
                }
            }
            drawPath(
                path = linePath,
                color = CyanMint,
                style = Stroke(width = 4f, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }

        points.forEachIndexed { idx, pt ->
            val span = spans[idx]
            val dotColor = when {
                !span.success -> AlertCoral
                span.latencyMs > 800L -> LiveAmber
                else -> CyanMint
            }
            drawCircle(color = ObsidianSurface1, radius = 7f, center = pt)
            drawCircle(color = dotColor, radius = 4.5f, center = pt)
        }
    }
}

private data class BarSegment(val label: String, val count: Int, val color: Color)

@Composable
private fun StackedMetricBar(
    label: String,
    segments: List<BarSegment>,
) {
    val total = segments.sumOf { it.count }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = TextSecondary)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(50))
                .background(ObsidianSurface2),
        ) {
            if (total <= 0) return@Canvas
            var offsetX = 0f
            segments.forEach { seg ->
                if (seg.count > 0) {
                    val segW = (seg.count.toFloat() / total.toFloat()) * size.width
                    drawRect(
                        color = seg.color,
                        topLeft = Offset(offsetX, 0f),
                        size = androidx.compose.ui.geometry.Size(segW, size.height),
                    )
                    offsetX += segW
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            segments.forEach { seg ->
                LegendDot(color = seg.color, label = "${seg.label}: ${seg.count}")
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
            maxLines = 1,
        )
    }
}

@Composable
private fun EndpointMetricRow(
    summary: EndpointMetricSummary,
    maxTotalCount: Int,
) {
    val accent = when {
        summary.successRatePct < 85 -> AlertCoral
        summary.successRatePct < 98 -> LiveAmber
        else -> CyanMint
    }
    ObsidianCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "POST ${summary.endpoint}",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary,
                modifier = Modifier.weight(1f),
            )
            StatusPill(label = "${summary.successRatePct}% OK", color = accent)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(50))
                .background(ObsidianSurface2),
        ) {
            val fraction = (summary.totalCount.toFloat() / maxTotalCount.toFloat()).coerceIn(0.05f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(accent),
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "${summary.totalCount} req (${summary.errorCount} err)",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
            )
            Text(
                text = "avg ${summary.avgLatencyMs}ms • max ${summary.maxLatencyMs}ms",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
            )
        }
    }
}

@Composable
private fun TraceSpanCard(
    span: ApiTraceSpan,
    maxLatencyMs: Long,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onLogIncident: () -> Unit,
) {
    val accent = when {
        !span.success -> AlertCoral
        span.latencyMs > 800L -> LiveAmber
        else -> CyanMint
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onToggleExpand),
        shape = RoundedCornerShape(14.dp),
        color = ObsidianSurface1,
        border = BorderStroke(1.dp, if (!span.success) AlertCoral.copy(alpha = 0.45f) else ObsidianBorder),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatusPill(label = span.statusLabel, color = accent)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${span.method} ${span.endpoint}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${span.timeLabel} • ${span.totalBytesLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                    )
                }
                Text(
                    text = "${span.latencyMs}ms",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = accent,
                )
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = "Detail trace",
                    tint = TextMuted,
                    modifier = Modifier.size(18.dp),
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Waterfall timing bar
            val barFraction = (span.latencyMs.toFloat() / maxLatencyMs.toFloat()).coerceIn(0.04f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(ObsidianSurface2),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(barFraction)
                        .height(4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(accent),
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Req: ${span.requestBytes} B • Res: ${span.responseBytes} B",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                    )
                    if (!span.errorMessage.isNullOrBlank()) {
                        Text(
                            text = "Error: ${span.errorMessage}",
                            style = MaterialTheme.typography.bodySmall,
                            color = AlertCoral,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(onClick = onLogIncident) {
                            Text("Catat ke Feed Cloud", color = CyanMint)
                        }
                    }
                }
            }
        }
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
}
