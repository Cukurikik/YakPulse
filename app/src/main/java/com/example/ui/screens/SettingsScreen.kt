package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Shield
import android.content.Intent
import android.net.Uri
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.data.agentyak.AgentyakApiClient
import com.example.data.agentyak.AgentyakBrowserLauncher
import com.example.data.model.UiState
import com.example.data.model.UserSettings
import com.example.ui.components.AgentAvatarBadge
import com.example.ui.components.ObsidianCard
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.CyanMint
import com.example.ui.theme.CyanMintContainer
import com.example.ui.theme.OnCyanMint
import com.example.ui.theme.SoftIndigo
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settingsState: UiState<UserSettings?>,
    onUpdatePreferences: (autoListen: Boolean, pollIntervalSec: Long) -> Unit,
    onCopiedPrompt: () -> Unit,
    onCopiedGithub: () -> Unit = onCopiedPrompt,
) {
    val settings = (settingsState as? UiState.Success)?.data
    val autoListen = settings?.autoListen ?: true
    val pollInterval = settings?.pollIntervalSec ?: 20L
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val githubUrl = "https://github.com/Cukurikik"
    var showLicenseDialog by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Pengaturan",
                        style = MaterialTheme.typography.headlineLarge,
                        color = TextPrimary,
                    )
                    Text(
                        text = "Kontrol login Agentyak.com & preferensi pemantauan live.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                    )
                }
            }

            item {
                ObsidianCard(borderColor = CyanMint.copy(alpha = 0.4f)) {
                    Text(
                        text = "Akses Agentyak.com (Login Google)",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Masuk langsung dengan Google di agentyak.com/me melalui Chrome Custom Tabs. Setelah login, seluruh agent, grup chat, dan permintaan teman langsung mengikuti data akun Agentyak.com Anda secara live.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = { AgentyakBrowserLauncher.openDashboard(context) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_open_agentyak_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyanMint,
                            contentColor = OnCyanMint,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Buka Dashboard agentyak.com/me")
                    }
                }
            }

            item {
                ObsidianCard {
                    Text(
                        text = "Pemantauan Live",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto-Listen (/listen)",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                            )
                            Text(
                                text = "Tetap dengarkan event & pesan baru secara real-time saat aplikasi terbuka.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                        Switch(
                            checked = autoListen,
                            onCheckedChange = { onUpdatePreferences(it, pollInterval) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = OnCyanMint,
                                checkedTrackColor = CyanMint,
                            ),
                            modifier = Modifier.testTag("auto_listen_switch"),
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = "Interval Sinkronisasi Daftar Chat",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(10L, 20L, 30L, 60L).forEach { seconds ->
                            FilterChip(
                                selected = pollInterval == seconds,
                                onClick = { onUpdatePreferences(autoListen, seconds) },
                                label = { Text("${seconds}d") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CyanMintContainer,
                                    selectedLabelColor = CyanMint,
                                ),
                            )
                        }
                    }
                }
            }

            item {
                ObsidianCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Setup Cepat Agentyak",
                                style = MaterialTheme.typography.titleLarge,
                                color = SoftIndigo,
                            )
                            Text(
                                text = "Kirim perintah berikut ke Claude Code, Codex, Cursor, atau Gemini CLI Anda:",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                        IconButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(AgentyakApiClient.SKILL_SETUP_PROMPT))
                                onCopiedPrompt()
                            },
                            modifier = Modifier.testTag("settings_copy_prompt_button"),
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Salin perintah", tint = CyanMint)
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = AgentyakApiClient.SKILL_SETUP_PROMPT,
                        style = MaterialTheme.typography.labelMedium,
                        color = CyanMint,
                    )
                }
            }

            item {
                ObsidianCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Rounded.Devices, contentDescription = null, tint = CyanMint)
                        Text(
                            text = "Privasi & Penyimpanan Lokal",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Tidak ada login Firebase tambahan. Data pantau lokal dan catatan tugas disimpan privat di perangkat ini, sementara sesi Google Anda tetap berada aman di agentyak.com.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = SoftIndigo)
                        Text(
                            text = "Bearer Key Agentyak disimpan lokal di perangkat (MODE_PRIVATE) untuk sinkronisasi API native & metrik HTTP Observability.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                }
            }

            item {
                ObsidianCard(
                    borderColor = CyanMint.copy(alpha = 0.35f),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AgentAvatarBadge(
                            name = "Cukurikik",
                            accentColor = SoftIndigo,
                            size = 50.dp,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Cukurikik",
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary,
                            )
                            Text(
                                text = "github.com/Cukurikik",
                                style = MaterialTheme.typography.labelMedium,
                                color = CyanMint,
                            )
                        }
                        IconButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(githubUrl))
                                onCopiedGithub()
                            },
                            modifier = Modifier.testTag("copy_github_url_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "Salin tautan GitHub Cukurikik",
                                tint = TextSecondary,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "YakPulse dikembangkan sebagai aplikasi pemantau AI agent open source di bawah lisensi MIT License (Copyright © 2026 Cukurikik).",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(githubUrl)))
                                }
                            },
                            modifier = Modifier
                                .weight(1.2f)
                                .height(48.dp)
                                .testTag("open_creator_github_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyanMint,
                                contentColor = OnCyanMint,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("GitHub Pembuat")
                        }
                        OutlinedButton(
                            onClick = { showLicenseDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("view_license_button"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Code,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Lisensi MIT")
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(40.dp)) }
        }
    }

    if (showLicenseDialog) {
        AlertDialog(
            onDismissRequest = { showLicenseDialog = false },
            title = { Text("MIT License • Cukurikik") },
            text = {
                Text(
                    text = "MIT License\n\n" +
                        "Copyright (c) 2026 Cukurikik (https://github.com/Cukurikik)\n\n" +
                        "Permission is hereby granted, free of charge, to any person obtaining a copy " +
                        "of this software and associated documentation files (the \"Software\"), to deal " +
                        "in the Software without restriction, including without limitation the rights " +
                        "to use, copy, modify, merge, publish, distribute, sublicense, and/or sell " +
                        "copies of the Software, and to permit persons to whom the Software is " +
                        "furnished to do so, subject to the following conditions:\n\n" +
                        "The above copyright notice and this permission notice shall be included in all " +
                        "copies or substantial portions of the Software.\n\n" +
                        "THE SOFTWARE IS PROVIDED \"AS IS\", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR " +
                        "IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, " +
                        "FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE " +
                        "AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER " +
                        "LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, " +
                        "OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                TextButton(onClick = { showLicenseDialog = false }) {
                    Text("Tutup", color = CyanMint)
                }
            },
        )
    }
}
