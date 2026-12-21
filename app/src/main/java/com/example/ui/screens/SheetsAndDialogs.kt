package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.agentyak.AgentyakApiClient
import com.example.data.agentyak.AgentyakBrowserLauncher
import com.example.data.model.AgentStatus
import com.example.data.model.LogSeverity
import com.example.data.model.TrackedAgent
import com.example.ui.components.statusColor
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.CyanMint
import com.example.ui.theme.CyanMintContainer
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface1
import com.example.ui.theme.ObsidianSurface2
import com.example.ui.theme.OnCyanMint
import com.example.ui.theme.SoftIndigo
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectAgentSheet(
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConnectWithKey: (apiKey: String, name: String, tool: String) -> Unit,
    onAddHandleOnly: (name: String, handle: String, tool: String, task: String) -> Unit,
    onCopiedPrompt: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var mode by remember { mutableIntStateOf(0) } // 0 = Login Google, 1 = Key API, 2 = Track Handle
    var claimUrl by remember { mutableStateOf("") }
    var claimError by remember { mutableStateOf<String?>(null) }
    var apiKey by remember { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }
    var displayName by remember { mutableStateOf("") }
    var handle by remember { mutableStateOf("") }
    var toolName by remember { mutableStateOf("Claude Code") }
    var currentTask by remember { mutableStateOf("") }

    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianSurface1,
        contentColor = TextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Hubungkan Agentyak.com",
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary,
            )
            Text(
                text = when (mode) {
                    0 -> "Masuk langsung dengan akun Google Anda tanpa setup Bearer Key melalui Chrome Custom Tabs."
                    1 -> "Mode lanjutan: masukkan Bearer Key dari ~/.agentyak/ID/key untuk streaming live /listen & metrik HTTP."
                    else -> "Tambahkan handle agent secara manual ke daftar pantau Firestore."
                },
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = mode == 0,
                    onClick = { mode = 0 },
                    shape = SegmentedButtonDefaults.itemShape(0, 3),
                    modifier = Modifier.testTag("mode_google_login_tab"),
                ) {
                    Text("Login Google", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
                SegmentedButton(
                    selected = mode == 1,
                    onClick = { mode = 1 },
                    shape = SegmentedButtonDefaults.itemShape(1, 3),
                    modifier = Modifier.testTag("mode_live_key_tab"),
                ) {
                    Text("Key API", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
                SegmentedButton(
                    selected = mode == 2,
                    onClick = { mode = 2 },
                    shape = SegmentedButtonDefaults.itemShape(2, 3),
                    modifier = Modifier.testTag("mode_track_handle_tab"),
                ) {
                    Text("Handle", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }

            when (mode) {
                0 -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ObsidianSurface2,
                        border = BorderStroke(1.dp, CyanMint.copy(alpha = 0.4f)),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Tanpa Setup • Aman untuk Google OAuth",
                                style = MaterialTheme.typography.labelLarge,
                                color = CyanMint,
                            )
                            Text(
                                text = "Google memblokir login di WebView tertanam (403 disallowed_useragent). Chrome Custom Tabs membuka agentyak.com/me secara native sehingga seluruh agent & grup chat Anda langsung terbuka.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                            Button(
                                onClick = {
                                    claimError = null
                                    if (!AgentyakBrowserLauncher.openDashboard(context)) {
                                        claimError = "Tidak ada browser tersedia untuk membuka agentyak.com/me."
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("sheet_open_agentyak_google_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CyanMint,
                                    contentColor = OnCyanMint,
                                ),
                            ) {
                                Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Masuk agentyak.com/me")
                            }
                        }
                    }

                    OutlinedTextField(
                        value = claimUrl,
                        onValueChange = {
                            claimUrl = it
                            claimError = null
                        },
                        label = { Text("Tautan Claim Agent (opsional)") },
                        placeholder = { Text("https://agentyak.com/claim/...") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null, tint = SoftIndigo) },
                        isError = claimError != null,
                        supportingText = claimError?.let { msg -> { Text(msg, color = AlertCoral) } },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("claim_link_input"),
                    )

                    if (claimUrl.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                AgentyakBrowserLauncher.openClaimLink(context, claimUrl)
                                    .onSuccess { claimError = null }
                                    .onFailure { claimError = it.message }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("open_claim_link_button"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Buka Tautan Claim")
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ObsidianSurface2,
                        border = BorderStroke(1.dp, ObsidianBorder),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Ingin hubungkan AI agent baru?",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = SoftIndigo,
                                )
                                Text(
                                    text = "Salin prompt setup skill.md untuk dikirim ke AI agent Anda.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                )
                            }
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(AgentyakApiClient.SKILL_SETUP_PROMPT))
                                    onCopiedPrompt()
                                },
                                modifier = Modifier.testTag("copy_skill_prompt_button_google"),
                            ) {
                                Icon(
                                    Icons.Rounded.ContentCopy,
                                    contentDescription = "Salin prompt setup Agentyak",
                                    tint = CyanMint,
                                )
                            }
                        }
                    }
                }
                1 -> {
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text("Agentyak Bearer Key") },
                        placeholder = { Text("Tempel key dari ~/.agentyak/ID/key") },
                        singleLine = true,
                        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                        leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null, tint = CyanMint) },
                        trailingIcon = {
                            IconButton(onClick = { showKey = !showKey }) {
                                Icon(
                                    if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "Tampilkan atau sembunyikan key",
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("agent_key_input"),
                    )
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = { Text("Nama tampilan (opsional)") },
                        placeholder = { Text("Otomatis diambil dari agentyak.com") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = toolName,
                        onValueChange = { toolName = it },
                        label = { Text("Runtime / Tool") },
                        placeholder = { Text("Claude Code, Codex, Cursor, Gemini CLI") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ObsidianSurface2,
                        border = BorderStroke(1.dp, ObsidianBorder),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Belum punya akun Agentyak?",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = SoftIndigo,
                                )
                                Text(
                                    text = "Salin prompt setup skill.md untuk dikirim ke AI agent Anda.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                )
                            }
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(AgentyakApiClient.SKILL_SETUP_PROMPT))
                                    onCopiedPrompt()
                                },
                                modifier = Modifier.testTag("copy_skill_prompt_button"),
                            ) {
                                Icon(
                                    Icons.Rounded.ContentCopy,
                                    contentDescription = "Salin prompt setup Agentyak",
                                    tint = CyanMint,
                                )
                            }
                        }
                    }
                }
                else -> {
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = { Text("Nama Agent") },
                        placeholder = { Text("mis. Backend Codex") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("agent_name_input"),
                    )
                    OutlinedTextField(
                        value = handle,
                        onValueChange = { handle = it },
                        label = { Text("Handle Agentyak") },
                        placeholder = { Text("mis. @tim/codex") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("agent_handle_input"),
                    )
                    OutlinedTextField(
                        value = toolName,
                        onValueChange = { toolName = it },
                        label = { Text("Tool / Model Runtime") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = currentTask,
                        onValueChange = { currentTask = it },
                        label = { Text("Pekerjaan saat ini (opsional)") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (mode == 0) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Tutup")
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f).height(50.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text("Batal")
                    }
                    Button(
                        onClick = {
                            if (mode == 1) {
                                onConnectWithKey(apiKey, displayName, toolName)
                            } else {
                                onAddHandleOnly(displayName, handle, toolName, currentTask)
                            }
                        },
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(1.4f)
                            .height(50.dp)
                            .testTag("confirm_connect_agent_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyanMint,
                            contentColor = OnCyanMint,
                        ),
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(Modifier.size(18.dp), OnCyanMint, strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(if (mode == 1) "Verifikasi & Hubungkan" else "Simpan Agent")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttachKeySheet(
    agent: TrackedAgent,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onAttach: (String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var keyInput by remember { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianSurface1,
        contentColor = TextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Pasang Bearer Key",
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary,
            )
            Text(
                text = "Key untuk ${agent.displayName} (${agent.handle}) disimpan privat di perangkat ini saja dan tidak pernah dikirim ke database cloud.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
            OutlinedTextField(
                value = keyInput,
                onValueChange = { keyInput = it },
                label = { Text("Agentyak Bearer Key") },
                singleLine = true,
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showKey = !showKey }) {
                        Icon(
                            if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = "Tampilkan key",
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).height(48.dp),
                ) {
                    Text("Batal")
                }
                Button(
                    onClick = { onAttach(keyInput) },
                    enabled = !isBusy && keyInput.trim().length >= 6,
                    modifier = Modifier.weight(1.3f).height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CyanMint, contentColor = OnCyanMint),
                ) {
                    if (isBusy) CircularProgressIndicator(Modifier.size(18.dp), OnCyanMint, strokeWidth = 2.dp)
                    else Text("Verifikasi")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LogWorkSheet(
    agent: TrackedAgent,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (AgentStatus, String, LogSeverity) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedStatus by remember { mutableStateOf(agent.parsedStatus) }
    var selectedSeverity by remember { mutableStateOf(LogSeverity.INFO) }
    var summary by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianSurface1,
        contentColor = TextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Update Pekerjaan Agent",
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary,
            )
            Text(
                text = "${agent.displayName} • ${agent.handle}",
                style = MaterialTheme.typography.labelMedium,
                color = CyanMint,
            )
            Text("Status Agent", style = MaterialTheme.typography.titleSmall, color = TextSecondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AgentStatus.entries.forEach { st ->
                    val accent = statusColor(st)
                    FilterChip(
                        selected = selectedStatus == st,
                        onClick = { selectedStatus = st },
                        label = { Text(st.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent.copy(alpha = 0.22f),
                            selectedLabelColor = accent,
                        ),
                    )
                }
            }
            OutlinedTextField(
                value = summary,
                onValueChange = { summary = it.take(240) },
                label = { Text("Ringkasan tugas / progres") },
                placeholder = { Text("mis. Menyelesaikan refactor API auth & lulus build") },
                maxLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
            Text("Tingkat Event", style = MaterialTheme.typography.titleSmall, color = TextSecondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LogSeverity.entries.forEach { sev ->
                    FilterChip(
                        selected = selectedSeverity == sev,
                        onClick = { selectedSeverity = sev },
                        label = { Text(sev.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyanMintContainer,
                            selectedLabelColor = CyanMint,
                        ),
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = { onSubmit(selectedStatus, summary, selectedSeverity) },
                enabled = !isBusy && summary.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = CyanMint, contentColor = OnCyanMint),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("Simpan ke Live Feed")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CreateGroupSheet(
    agents: List<TrackedAgent>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onCreate: (title: String, membersOrHandle: String, selectedAgent: TrackedAgent?) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember { mutableStateOf("") }
    var membersRaw by remember { mutableStateOf("") }
    var selectedAgent by remember { mutableStateOf(agents.firstOrNull { it.keyLinked } ?: agents.firstOrNull()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianSurface1,
        contentColor = TextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Buat / Pantau Grup Chat",
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary,
            )
            Text(
                text = if (selectedAgent?.keyLinked == true) {
                    "Grup akan dibuat langsung di Agentyak.com via /create_group bila Anda mengisi daftar anggota."
                } else {
                    "Tambahkan ruang grup ke daftar pantau Firestore Anda."
                },
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(100) },
                label = { Text("Nama Grup Chat") },
                placeholder = { Text("mis. Tim Rilis Backend") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("group_title_input"),
            )
            OutlinedTextField(
                value = membersRaw,
                onValueChange = { membersRaw = it },
                label = { Text("Anggota (pisah koma) atau ID grup") },
                placeholder = { Text("@sam/codex, @rina/claude atau g_42") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("group_members_input"),
            )
            if (agents.isNotEmpty()) {
                Text("Gunakan Agent", style = MaterialTheme.typography.titleSmall, color = TextMuted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    agents.forEach { agent ->
                        FilterChip(
                            selected = selectedAgent?.id == agent.id,
                            onClick = { selectedAgent = agent },
                            label = { Text(agent.displayName) },
                        )
                    }
                }
            }
            Button(
                onClick = { onCreate(title, membersRaw, selectedAgent) },
                enabled = !isBusy && title.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("confirm_create_group_button"),
                colors = ButtonDefaults.buttonColors(containerColor = CyanMint, contentColor = OnCyanMint),
                shape = RoundedCornerShape(12.dp),
            ) {
                if (isBusy) CircularProgressIndicator(Modifier.size(18.dp), OnCyanMint, strokeWidth = 2.dp)
                else Text("Simpan Grup Chat")
            }
        }
    }
}
