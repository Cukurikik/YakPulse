package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.MarkChatUnread
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.agentyak.AgentyakBrowserLauncher
import com.example.data.model.ActivityEventType
import com.example.data.model.ActivityLog
import com.example.data.model.AgentStatus
import com.example.data.model.LiveConnectionState
import com.example.data.model.TrackedAgent
import com.example.data.model.UiState
import com.example.data.model.WatchedChat
import com.example.ui.components.AgentAvatarBadge
import com.example.ui.components.IllustratedEmptyState
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.LiveBeaconChip
import com.example.ui.components.ObsidianCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.severityColor
import com.example.ui.components.statusColor
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.CyanMint
import com.example.ui.theme.CyanMintContainer
import com.example.ui.theme.LiveAmber
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface1
import com.example.ui.theme.ObsidianSurface2
import com.example.ui.theme.OnCyanMint
import com.example.ui.theme.SoftIndigo
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun LiveDashboardScreen(
    agentsState: UiState<List<TrackedAgent>>,
    logsState: UiState<List<ActivityLog>>,
    chatsState: UiState<List<WatchedChat>>,
    connectionState: LiveConnectionState,
    lastSyncLabel: String,
    onSyncNow: () -> Unit,
    onOpenConnectSheet: () -> Unit,
    onOpenAgentsTab: () -> Unit,
    onOpenChatsTab: () -> Unit,
    onAgentClick: (TrackedAgent) -> Unit,
    onDeleteLog: (String) -> Unit,
) {
    val agents = (agentsState as? UiState.Success)?.data.orEmpty()
    val logs = (logsState as? UiState.Success)?.data.orEmpty()
    val chats = (chatsState as? UiState.Success)?.data.orEmpty()
    val context = LocalContext.current
    val hasLinkedKey = remember(agents) { agents.any { it.keyLinked } }

    var selectedFilter by remember { mutableStateOf<ActivityEventType?>(null) }

    val filteredLogs = remember(logs, selectedFilter) {
        if (selectedFilter == null) logs else logs.filter { it.parsedType == selectedFilter }
    }

    val totalUnread = remember(chats) { chats.sumOf { it.unreadCount } }
    val activeAgentsCount = remember(agents) {
        agents.count { it.parsedStatus == AgentStatus.ONLINE || it.parsedStatus == AgentStatus.WORKING }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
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
                                text = "YakPulse",
                                style = MaterialTheme.typography.headlineLarge,
                                color = TextPrimary,
                            )
                            LiveBeaconChip(state = connectionState)
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "agentyak.com • $lastSyncLabel",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onSyncNow,
                            modifier = Modifier.testTag("sync_now_button"),
                        ) {
                            if (connectionState == LiveConnectionState.SYNCING) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = CyanMint,
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Sinkronkan sekarang",
                                    tint = CyanMint,
                                )
                            }
                        }
                        IconButton(
                            onClick = onOpenConnectSheet,
                            modifier = Modifier.testTag("header_add_agent_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Hubungkan agent baru",
                                tint = TextPrimary,
                            )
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
                        label = "Agent Aktif",
                        value = "$activeAgentsCount/${agents.size}",
                        accentColor = CyanMint,
                        icon = Icons.Rounded.Memory,
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onOpenAgentsTab),
                    )
                    KpiMetricCard(
                        label = "Belum Dibaca",
                        value = totalUnread.toString(),
                        accentColor = if (totalUnread > 0) AlertCoral else SoftIndigo,
                        icon = Icons.Rounded.MarkChatUnread,
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onOpenChatsTab),
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    KpiMetricCard(
                        label = "Event Live",
                        value = logs.size.toString(),
                        accentColor = LiveAmber,
                        icon = Icons.Rounded.Bolt,
                        modifier = Modifier.weight(1f),
                    )
                    KpiMetricCard(
                        label = "Grup Dipantau",
                        value = chats.size.toString(),
                        accentColor = SoftIndigo,
                        icon = Icons.Rounded.Forum,
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onOpenChatsTab),
                    )
                }
            }

            if (!hasLinkedKey) {
                item {
                    ObsidianCard(
                        borderColor = CyanMint.copy(alpha = 0.45f),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Login Agentyak via Google (Tanpa Setup)",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                            )
                            Text(
                                text = "Setelah masuk dengan Google di agentyak.com/me, seluruh agent dan grup chat langsung mengikuti data akun Agentyak.com Anda secara live. Gunakan Key API bila ingin menarik data & metrik P95 langsung ke layar native.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Button(
                                    onClick = { AgentyakBrowserLauncher.openDashboard(context) },
                                    modifier = Modifier
                                        .weight(1.3f)
                                        .height(48.dp)
                                        .testTag("open_agentyak_google_login_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CyanMint,
                                        contentColor = OnCyanMint,
                                    ),
                                ) {
                                    Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Masuk Google", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = onOpenConnectSheet,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("dashboard_advanced_key_button"),
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Text("Key API", maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            if (agents.isEmpty() && agentsState is UiState.Success) {
                item {
                    IllustratedEmptyState(
                        drawableRes = R.drawable.img_empty_agents,
                        title = "Belum Ada Agent Terhubung",
                        description = "Masuk ke agentyak.com/me dengan Google untuk melihat langsung semua agent, atau hubungkan Bearer Key untuk sinkronisasi live & observabilitas.",
                        actionLabel = "Hubungkan Key API (Lanjutan)",
                        actionTag = "empty_connect_agent_button",
                        onAction = onOpenConnectSheet,
                    )
                }
            } else if (agents.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = "Radar Agent",
                        subtitle = "Status real-time armada AI Anda",
                        trailing = {
                            TextButton(onClick = onOpenAgentsTab) {
                                Text("Lihat Semua", color = CyanMint)
                            }
                        },
                    )
                }
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(agents, key = { it.id }) { agent ->
                            val accent = statusColor(agent.parsedStatus)
                            Surface(
                                modifier = Modifier
                                    .width(188.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onAgentClick(agent) },
                                shape = RoundedCornerShape(16.dp),
                                color = ObsidianSurface1,
                                border = androidx.compose.foundation.BorderStroke(
                                    1.dp,
                                    if (agent.parsedStatus == AgentStatus.WORKING || agent.parsedStatus == AgentStatus.ONLINE) {
                                        accent.copy(alpha = 0.4f)
                                    } else ObsidianBorder,
                                ),
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        AgentAvatarBadge(
                                            name = agent.displayName,
                                            accentColor = accent,
                                            size = 38.dp,
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = agent.displayName,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = agent.handle,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    Text(
                                        text = agent.currentTask.ifBlank { "Menunggu tugas..." },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        StatusPill(label = agent.parsedStatus.label, color = accent)
                                        if (agent.unreadCount > 0) {
                                            StatusPill(label = "${agent.unreadCount} baru", color = AlertCoral)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                SectionHeader(
                    title = "Aliran Pekerjaan Live",
                    subtitle = "Event /listen, pembaruan tugas & pesan masuk",
                )
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedFilter == null,
                            onClick = { selectedFilter = null },
                            label = { Text("Semua") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanMintContainer,
                                selectedLabelColor = CyanMint,
                            ),
                        )
                    }
                    items(ActivityEventType.entries) { type ->
                        FilterChip(
                            selected = selectedFilter == type,
                            onClick = { selectedFilter = if (selectedFilter == type) null else type },
                            label = { Text(type.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanMintContainer,
                                selectedLabelColor = CyanMint,
                            ),
                        )
                    }
                }
            }

            when (logsState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = CyanMint)
                        }
                    }
                }
                is UiState.Error -> {
                    item {
                        ObsidianCard(borderColor = AlertCoral.copy(alpha = 0.5f)) {
                            Text(
                                text = logsState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = AlertCoral,
                            )
                        }
                    }
                }
                is UiState.Success -> {
                    if (filteredLogs.isEmpty()) {
                        item {
                            ObsidianCard(containerColor = ObsidianSurface2.copy(alpha = 0.5f)) {
                                Text(
                                    text = "Belum ada aktivitas live untuk filter ini. Hubungkan agent atau catat progres kerja untuk mulai mengisi timeline.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                )
                            }
                        }
                    } else {
                        items(filteredLogs, key = { it.id }) { log ->
                            ActivityLogCard(
                                log = log,
                                onDelete = { onDeleteLog(log.id) },
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(72.dp)) }
        }
    }
}

@Composable
private fun ActivityLogCard(
    log: ActivityLog,
    onDelete: () -> Unit,
) {
    val accent = severityColor(log.parsedSeverity)
    val icon = when (log.parsedType) {
        ActivityEventType.WORK -> Icons.Rounded.Bolt
        ActivityEventType.CHAT -> Icons.Rounded.Forum
        ActivityEventType.FRIEND -> Icons.Rounded.PersonAdd
        ActivityEventType.ALERT -> Icons.Rounded.WarningAmber
        ActivityEventType.SYSTEM -> Icons.Rounded.Memory
    }
    val timeText = remember(log.createdAt) {
        log.createdAt?.toDate()?.let {
            SimpleDateFormat("dd MMM • HH:mm", Locale.getDefault()).format(it)
        } ?: "Baru saja"
    }

    ObsidianCard(
        borderColor = ObsidianBorder,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(accent.copy(alpha = 0.25f), ObsidianBg)
                        )
                    )
                    .border(1.dp, accent.copy(alpha = 0.55f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(19.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = log.agentHandle,
                        style = MaterialTheme.typography.labelMedium,
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = timeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                    )
                }
                Text(
                    text = log.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPrimary,
                )
                if (log.detail.isNotBlank()) {
                    Text(
                        text = log.detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StatusPill(label = log.parsedType.label, color = accent)
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_log_${log.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Hapus log",
                            tint = TextMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}
