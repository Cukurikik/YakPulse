package com.example.ui.screens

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.TrackedAgent
import com.example.data.model.UiState
import com.example.ui.components.AgentAvatarBadge
import com.example.ui.components.IllustratedEmptyState
import com.example.ui.components.ObsidianCard
import com.example.ui.components.StatusPill
import com.example.ui.components.statusColor
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.CyanMint
import com.example.ui.theme.LiveAmber
import com.example.ui.theme.OnCyanMint
import com.example.ui.theme.SoftIndigo
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun AgentsScreen(
    agentsState: UiState<List<TrackedAgent>>,
    hasLocalKey: (String) -> Boolean,
    onOpenConnectSheet: () -> Unit,
    onAttachKey: (TrackedAgent) -> Unit,
    onLogWork: (TrackedAgent) -> Unit,
    onTogglePin: (TrackedAgent) -> Unit,
    onDeleteAgent: (TrackedAgent) -> Unit,
) {
    var search by remember { mutableStateOf("") }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Armada Agent",
                        style = MaterialTheme.typography.headlineLarge,
                        color = TextPrimary,
                    )
                    Text(
                        text = "Kelola seluruh AI agent Agentyak.com yang Anda pantau.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                    )
                }
            }

            item {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Cari nama, @handle, atau tool...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = TextMuted) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("agents_search_input"),
                )
            }

            when (agentsState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 40.dp),
                            contentAlignment = Alignment.Center,
                        ) { CircularProgressIndicator(color = CyanMint) }
                    }
                }
                is UiState.Error -> {
                    item {
                        ObsidianCard(borderColor = AlertCoral.copy(alpha = 0.5f)) {
                            Text(agentsState.message, color = AlertCoral, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                is UiState.Success -> {
                    val query = search.trim()
                    val filtered = if (query.isEmpty()) agentsState.data else {
                        agentsState.data.filter {
                            it.displayName.contains(query, ignoreCase = true) ||
                                it.handle.contains(query, ignoreCase = true) ||
                                it.toolName.contains(query, ignoreCase = true)
                        }
                    }
                    if (filtered.isEmpty()) {
                        item {
                            IllustratedEmptyState(
                                drawableRes = R.drawable.img_empty_agents,
                                title = if (query.isEmpty()) "Belum Ada Agent" else "Agent Tidak Ditemukan",
                                description = if (query.isEmpty()) {
                                    "Tambahkan agent Agentyak menggunakan Bearer Key atau handle untuk memantau status kerjanya."
                                } else {
                                    "Tidak ada agent yang cocok dengan kata kunci \"$query\"."
                                },
                                actionLabel = if (query.isEmpty()) "Tambah Agent" else null,
                                actionTag = "agents_empty_add_button",
                                onAction = if (query.isEmpty()) onOpenConnectSheet else null,
                            )
                        }
                    } else {
                        items(filtered, key = { it.id }) { agent ->
                            val localKeyActive = hasLocalKey(agent.id)
                            val accent = statusColor(agent.parsedStatus)
                            ObsidianCard(
                                modifier = Modifier.fillMaxWidth(),
                                borderColor = if (agent.pinned) CyanMint.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outline,
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    AgentAvatarBadge(
                                        name = agent.displayName,
                                        accentColor = accent,
                                        size = 48.dp,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = agent.displayName,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = agent.handle,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = CyanMint,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    IconButton(
                                        onClick = { onTogglePin(agent) },
                                        modifier = Modifier.testTag("pin_agent_${agent.id}"),
                                    ) {
                                        Icon(
                                            imageVector = if (agent.pinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                                            contentDescription = "Sematkan agent",
                                            tint = if (agent.pinned) CyanMint else TextMuted,
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                Text(
                                    text = agent.currentTask.ifBlank { "Belum ada pekerjaan terbaru" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )

                                Spacer(modifier = Modifier.height(10.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    StatusPill(label = agent.parsedStatus.label, color = accent)
                                    if (agent.toolName.isNotBlank()) {
                                        StatusPill(label = agent.toolName, color = SoftIndigo)
                                    }
                                    if (localKeyActive) {
                                        StatusPill(
                                            label = "KEY ${agent.keyHint.ifBlank { "AKTIF" }}",
                                            color = CyanMint,
                                        )
                                    } else {
                                        StatusPill(label = "KEY BELUM", color = LiveAmber)
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row {
                                        TextButton(
                                            onClick = { onLogWork(agent) },
                                            modifier = Modifier.testTag("log_work_${agent.id}"),
                                        ) {
                                            Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.size(4.dp))
                                            Text("Update Tugas")
                                        }
                                        TextButton(
                                            onClick = { onAttachKey(agent) },
                                            modifier = Modifier.testTag("attach_key_${agent.id}"),
                                        ) {
                                            Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.size(4.dp))
                                            Text(if (localKeyActive) "Ganti Key" else "Pasang Key")
                                        }
                                    }
                                    IconButton(
                                        onClick = { onDeleteAgent(agent) },
                                        modifier = Modifier.testTag("delete_agent_${agent.id}"),
                                    ) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "Hapus agent",
                                            tint = TextMuted,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(86.dp)) }
        }

        ExtendedFloatingActionButton(
            onClick = onOpenConnectSheet,
            containerColor = CyanMint,
            contentColor = OnCyanMint,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 16.dp)
                .testTag("fab_add_agent"),
            icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
            text = { Text("Agent Baru") },
        )
    }
}
