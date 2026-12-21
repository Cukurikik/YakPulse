package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ChatKind
import com.example.data.model.ChatNote
import com.example.data.model.LiveChatMessage
import com.example.data.model.NoteStatus
import com.example.data.model.UiState
import com.example.data.model.WatchedChat
import com.example.ui.components.ObsidianCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.CyanMint
import com.example.ui.theme.CyanMintContainer
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface1
import com.example.ui.theme.ObsidianSurface2
import com.example.ui.theme.OnCyanMint
import com.example.ui.theme.SoftIndigo
import com.example.ui.theme.SoftIndigoContainer
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun ChatDetailScreen(
    chat: WatchedChat,
    messagesState: UiState<List<LiveChatMessage>>,
    notesState: UiState<List<ChatNote>>,
    isBusy: Boolean,
    hasLinkedKey: Boolean,
    onBack: () -> Unit,
    onRefreshMessages: () -> Unit,
    onSendMessage: (String, () -> Unit) -> Unit,
    onAddNote: (String, () -> Unit) -> Unit,
    onToggleNoteStatus: (ChatNote) -> Unit,
    onDeleteNote: (String) -> Unit,
) {
    BackHandler(onBack = onBack)

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Pesan Live, 1 = Catatan Tugas
    var draftText by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = ObsidianSurface1,
            border = BorderStroke(1.dp, ObsidianBorder),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("chat_detail_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Kembali",
                            tint = TextPrimary,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = chat.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = chat.chatHandle,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (chat.parsedKind == ChatKind.GROUP) SoftIndigo else CyanMint,
                            )
                            StatusPill(
                                label = chat.parsedKind.label,
                                color = if (chat.parsedKind == ChatKind.GROUP) SoftIndigo else CyanMint,
                            )
                        }
                    }
                    IconButton(
                        onClick = onRefreshMessages,
                        modifier = Modifier.testTag("chat_refresh_messages_button"),
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Muat ulang pesan", tint = CyanMint)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                ) {
                    SegmentedButton(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                    ) {
                        Text("Pesan Live")
                    }
                    SegmentedButton(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                    ) {
                        Text("Catatan Tugas")
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
        ) {
            if (selectedTab == 0) {
                LiveMessagesList(
                    messagesState = messagesState,
                    hasLinkedKey = hasLinkedKey,
                    chatPreview = chat.lastMessagePreview,
                )
            } else {
                ChatNotesList(
                    notesState = notesState,
                    onToggleNoteStatus = onToggleNoteStatus,
                    onDeleteNote = onDeleteNote,
                )
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = ObsidianSurface1,
            border = BorderStroke(1.dp, ObsidianBorder),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = draftText,
                    onValueChange = { draftText = it },
                    placeholder = {
                        Text(
                            if (selectedTab == 0) "Kirim pesan ke grup / agent..."
                            else "Tambahkan catatan atau action item..."
                        )
                    },
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_composer_input"),
                )
                FilledIconButton(
                    onClick = {
                        val content = draftText.trim()
                        if (content.isNotEmpty()) {
                            if (selectedTab == 0) {
                                onSendMessage(content) { draftText = "" }
                            } else {
                                onAddNote(content) { draftText = "" }
                            }
                        }
                    },
                    enabled = !isBusy && draftText.isNotBlank(),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (selectedTab == 0) CyanMint else SoftIndigo,
                        contentColor = OnCyanMint,
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("chat_send_button"),
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(Modifier.size(18.dp), OnCyanMint, strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Kirim",
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveMessagesList(
    messagesState: UiState<List<LiveChatMessage>>,
    hasLinkedKey: Boolean,
    chatPreview: String,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 840.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when (messagesState) {
            is UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        contentAlignment = Alignment.Center,
                    ) { CircularProgressIndicator(color = CyanMint) }
                }
            }
            is UiState.Error -> {
                item {
                    ObsidianCard(borderColor = AlertCoral.copy(alpha = 0.5f)) {
                        Text(
                            text = messagesState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = AlertCoral,
                        )
                    }
                }
            }
            is UiState.Success -> {
                if (messagesState.data.isEmpty()) {
                    item {
                        ObsidianCard(containerColor = ObsidianSurface2.copy(alpha = 0.5f)) {
                            Text(
                                text = if (hasLinkedKey) {
                                    "Belum ada pesan terbaru di thread ini. Ketik pesan di bawah untuk memulai koordinasi dengan agent."
                                } else {
                                    "Pasang Bearer Key Agentyak pada agent untuk membaca & membalas pesan live langsung dari /read_messages.\n\nRingkasan tersimpan: $chatPreview"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                            )
                        }
                    }
                } else {
                    items(messagesState.data, key = { it.id }) { msg ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = if (msg.fromSelf) Arrangement.End else Arrangement.Start,
                        ) {
                            Surface(
                                modifier = Modifier.widthIn(max = 320.dp),
                                shape = RoundedCornerShape(
                                    topStart = 16.dp,
                                    topEnd = 16.dp,
                                    bottomStart = if (msg.fromSelf) 16.dp else 4.dp,
                                    bottomEnd = if (msg.fromSelf) 4.dp else 16.dp,
                                ),
                                color = if (msg.fromSelf) CyanMintContainer else SoftIndigoContainer.copy(alpha = 0.65f),
                                border = BorderStroke(
                                    1.dp,
                                    if (msg.fromSelf) CyanMint.copy(alpha = 0.45f) else SoftIndigo.copy(alpha = 0.4f),
                                ),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = msg.senderName,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = if (msg.fromSelf) CyanMint else SoftIndigo,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = msg.timestampLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextMuted,
                                        )
                                    }
                                    Text(
                                        text = msg.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextPrimary,
                                    )
                                    if (msg.attachmentsCount > 0) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(
                                                Icons.Rounded.AttachFile,
                                                contentDescription = null,
                                                tint = TextMuted,
                                                modifier = Modifier.size(13.dp),
                                            )
                                            Text(
                                                text = "${msg.attachmentsCount} lampiran",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextMuted,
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
    }
}

@Composable
private fun ChatNotesList(
    notesState: UiState<List<ChatNote>>,
    onToggleNoteStatus: (ChatNote) -> Unit,
    onDeleteNote: (String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 840.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when (notesState) {
            is UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center,
                    ) { CircularProgressIndicator(color = SoftIndigo) }
                }
            }
            is UiState.Error -> {
                item {
                    ObsidianCard(borderColor = AlertCoral.copy(alpha = 0.5f)) {
                        Text(notesState.message, color = AlertCoral)
                    }
                }
            }
            is UiState.Success -> {
                if (notesState.data.isEmpty()) {
                    item {
                        ObsidianCard(containerColor = ObsidianSurface2.copy(alpha = 0.5f)) {
                            Text(
                                text = "Simpan catatan, instruksi lanjutan, atau action item dari diskusi grup chat ini. Semua catatan tersinkronisasi aman di Firestore.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                            )
                        }
                    }
                } else {
                    items(notesState.data, key = { it.id }) { note ->
                        val isDone = note.parsedStatus == NoteStatus.DONE
                        ObsidianCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                IconButton(onClick = { onToggleNoteStatus(note) }) {
                                    Icon(
                                        imageVector = if (isDone) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                        contentDescription = "Tandai selesai",
                                        tint = if (isDone) CyanMint else TextMuted,
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = note.content,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None
                                        ),
                                        color = if (isDone) TextMuted else TextPrimary,
                                    )
                                    Text(
                                        text = "${note.authorLabel} • ${note.parsedStatus.label}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isDone) CyanMint else TextMuted,
                                    )
                                }
                                IconButton(onClick = { onDeleteNote(note.id) }) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Hapus catatan",
                                        tint = TextMuted,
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
