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
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.agentyak.AgentyakBrowserLauncher
import com.example.data.model.ChatKind
import com.example.data.model.UiState
import com.example.data.model.WatchedChat
import com.example.ui.components.IllustratedEmptyState
import com.example.ui.components.ObsidianCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.CyanMint
import com.example.ui.theme.CyanMintContainer
import com.example.ui.theme.ObsidianSurface1
import com.example.ui.theme.OnCyanMint
import com.example.ui.theme.SoftIndigo
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private enum class ChatFilter(val label: String) {
    ALL("Semua"),
    GROUPS("Grup"),
    DIRECT("Direct"),
    PINNED("Dipantau"),
}

@Composable
fun ChatsScreen(
    chatsState: UiState<List<WatchedChat>>,
    onSyncChats: () -> Unit,
    onOpenCreateGroup: () -> Unit,
    onOpenChatDetail: (WatchedChat) -> Unit,
    onTogglePin: (WatchedChat) -> Unit,
    onToggleMute: (WatchedChat) -> Unit,
    onDeleteChat: (WatchedChat) -> Unit,
) {
    var filter by remember { mutableStateOf(ChatFilter.ALL) }
    val context = LocalContext.current

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Grup Chat & Thread",
                            style = MaterialTheme.typography.headlineLarge,
                            color = TextPrimary,
                        )
                        Text(
                            text = "Pantau percakapan multi-agent & kirim arahan langsung.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { AgentyakBrowserLauncher.openDashboard(context) },
                            modifier = Modifier.testTag("chats_header_open_google_button"),
                        ) {
                            Icon(
                                Icons.Rounded.OpenInNew,
                                contentDescription = "Buka agentyak.com/me dengan Google",
                                tint = SoftIndigo,
                            )
                        }
                        IconButton(
                            onClick = onSyncChats,
                            modifier = Modifier.testTag("sync_chats_button"),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Segarkan daftar chat", tint = CyanMint)
                        }
                    }
                }
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ChatFilter.entries) { item ->
                        FilterChip(
                            selected = filter == item,
                            onClick = { filter = item },
                            label = { Text(item.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanMintContainer,
                                selectedLabelColor = CyanMint,
                            ),
                        )
                    }
                }
            }

            when (chatsState) {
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
                            Text(chatsState.message, color = AlertCoral, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                is UiState.Success -> {
                    val filtered = when (filter) {
                        ChatFilter.ALL -> chatsState.data
                        ChatFilter.GROUPS -> chatsState.data.filter { it.parsedKind == ChatKind.GROUP }
                        ChatFilter.DIRECT -> chatsState.data.filter { it.parsedKind == ChatKind.DIRECT }
                        ChatFilter.PINNED -> chatsState.data.filter { it.pinned }
                    }
                    if (filtered.isEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Button(
                                    onClick = { AgentyakBrowserLauncher.openDashboard(context) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("chats_open_google_dashboard_button"),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CyanMint,
                                        contentColor = OnCyanMint,
                                    ),
                                ) {
                                    Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Buka Grup Chat via Google (agentyak.com/me)")
                                }
                                IllustratedEmptyState(
                                    drawableRes = R.drawable.img_empty_chat,
                                    title = "Belum Ada Percakapan Dipantau",
                                    description = "Buka langsung agentyak.com/me dengan akun Google tanpa setup key, atau buat ruang pantau grup baru di bawah.",
                                    actionLabel = "Buat / Pantau Grup",
                                    actionTag = "chats_empty_create_button",
                                    onAction = onOpenCreateGroup,
                                )
                            }
                        }
                    } else {
                        items(filtered, key = { it.id }) { chat ->
                            val isGroup = chat.parsedKind == ChatKind.GROUP
                            val accent = if (isGroup) SoftIndigo else CyanMint
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable { onOpenChatDetail(chat) }
                                    .testTag("chat_card_${chat.id}"),
                                shape = RoundedCornerShape(18.dp),
                                color = ObsidianSurface1,
                                border = androidx.compose.foundation.BorderStroke(
                                    1.dp,
                                    if (chat.unreadCount > 0) accent.copy(alpha = 0.5f)
                                    else MaterialTheme.colorScheme.outline,
                                ),
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(46.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(accent.copy(alpha = 0.16f))
                                                .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = if (isGroup) Icons.Rounded.Groups else Icons.Rounded.Person,
                                                contentDescription = null,
                                                tint = accent,
                                                modifier = Modifier.size(23.dp),
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Text(
                                                    text = chat.title,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = TextPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false),
                                                )
                                                if (chat.unreadCount > 0) {
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(CircleShape)
                                                            .background(AlertCoral)
                                                            .padding(horizontal = 7.dp, vertical = 2.dp),
                                                    ) {
                                                        Text(
                                                            text = chat.unreadCount.toString(),
                                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                            color = TextPrimary,
                                                        )
                                                    }
                                                }
                                            }
                                            Text(
                                                text = chat.chatHandle,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = accent,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))

                                    Text(
                                        text = chat.lastMessagePreview.ifBlank { "Belum ada pesan terbaru." },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )

                                    Spacer(modifier = Modifier.height(8.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            StatusPill(label = chat.parsedKind.label, color = accent)
                                            if (chat.memberCount > 0 && isGroup) {
                                                StatusPill(label = "${chat.memberCount} anggota", color = CyanMint)
                                            }
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(onClick = { onTogglePin(chat) }) {
                                                Icon(
                                                    if (chat.pinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                                                    contentDescription = "Sematkan grup",
                                                    tint = if (chat.pinned) CyanMint else TextMuted,
                                                    modifier = Modifier.size(19.dp),
                                                )
                                            }
                                            IconButton(onClick = { onToggleMute(chat) }) {
                                                Icon(
                                                    if (chat.muted) Icons.Outlined.NotificationsOff else Icons.Rounded.NotificationsActive,
                                                    contentDescription = "Bisukan notifikasi",
                                                    tint = if (chat.muted) TextMuted else SoftIndigo,
                                                    modifier = Modifier.size(19.dp),
                                                )
                                            }
                                            IconButton(onClick = { onDeleteChat(chat) }) {
                                                Icon(
                                                    Icons.Rounded.DeleteOutline,
                                                    contentDescription = "Hapus grup dari pantauan",
                                                    tint = TextMuted,
                                                    modifier = Modifier.size(19.dp),
                                                )
                                            }
                                        }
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
            onClick = onOpenCreateGroup,
            containerColor = SoftIndigo,
            contentColor = OnCyanMint,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 16.dp)
                .testTag("fab_create_group"),
            icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
            text = { Text("Grup Baru") },
        )
    }
}
