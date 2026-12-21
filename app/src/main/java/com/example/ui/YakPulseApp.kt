package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.QueryStats
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.LocalYakPulseStore
import com.example.data.agentyak.AgentyakApiClient
import com.example.data.agentyak.AgentyakKeyStore
import com.example.data.agentyak.TelemetryRecorder
import com.example.data.model.TrackedAgent
import com.example.data.model.UiState
import com.example.data.model.WatchedChat
import com.example.ui.components.InlineStatusBanner
import com.example.ui.screens.AgentsScreen
import com.example.ui.screens.AttachKeySheet
import com.example.ui.screens.ChatDetailScreen
import com.example.ui.screens.ChatsScreen
import com.example.ui.screens.ConnectAgentSheet
import com.example.ui.screens.CreateGroupSheet
import com.example.ui.screens.LiveDashboardScreen
import com.example.ui.screens.LogWorkSheet
import com.example.ui.screens.ObservabilityScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.CyanMint
import com.example.ui.theme.CyanMintContainer
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface1
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary

private enum class YakTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String,
) {
    LIVE("Live", Icons.Rounded.Radar, Icons.Outlined.Radar, "nav_tab_live"),
    AGENTS("Agent", Icons.Rounded.Memory, Icons.Outlined.Memory, "nav_tab_agents"),
    CHATS("Chat", Icons.Rounded.Forum, Icons.Outlined.Forum, "nav_tab_chats"),
    METRICS("Metrik", Icons.Rounded.QueryStats, Icons.Outlined.QueryStats, "nav_tab_metrics"),
    SETTINGS("Akun", Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_tab_settings"),
}

@Composable
fun YakPulseApp() {
    val viewModel: YakPulseViewModel = viewModel(
        key = LocalYakPulseStore.LOCAL_USER_ID,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val telemetryRecorder = TelemetryRecorder()
                YakPulseViewModel(
                    repository = LocalYakPulseStore(app),
                    keyStore = AgentyakKeyStore(app),
                    apiClient = AgentyakApiClient(telemetry = telemetryRecorder),
                    telemetryRecorder = telemetryRecorder,
                    currentUserId = LocalYakPulseStore.LOCAL_USER_ID,
                    currentUserName = "Agentyak",
                    currentUserEmail = "",
                    currentUserPhotoUrl = null,
                )
            }
        },
    )
    MainYakPulseShell(viewModel = viewModel)
}

@Composable
private fun MainYakPulseShell(
    viewModel: YakPulseViewModel,
) {
    val settingsState by viewModel.settingsState.collectAsStateWithLifecycle()
    val agentsState by viewModel.agentsState.collectAsStateWithLifecycle()
    val logsState by viewModel.logsState.collectAsStateWithLifecycle()
    val chatsState by viewModel.chatsState.collectAsStateWithLifecycle()
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val lastSyncLabel by viewModel.lastSyncLabel.collectAsStateWithLifecycle()
    val telemetryState by viewModel.telemetryState.collectAsStateWithLifecycle()
    val banner by viewModel.banner.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val activeMessages by viewModel.activeChatMessages.collectAsStateWithLifecycle()
    val activeNotes by viewModel.activeChatNotes.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(YakTab.LIVE) }
    var activeChat by remember { mutableStateOf<WatchedChat?>(null) }
    var showConnectSheet by remember { mutableStateOf(false) }
    var showCreateGroupSheet by remember { mutableStateOf(false) }
    var attachKeyAgent by remember { mutableStateOf<TrackedAgent?>(null) }
    var logWorkAgent by remember { mutableStateOf<TrackedAgent?>(null) }

    val agents = (agentsState as? UiState.Success)?.data.orEmpty()
    val chats = (chatsState as? UiState.Success)?.data.orEmpty()
    val totalUnread = remember(chats) { chats.sumOf { it.unreadCount } }

    if (activeChat != null) {
        val currentChatObj = chats.firstOrNull { it.id == activeChat!!.id } ?: activeChat!!
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBg)
                .windowInsetsPadding(WindowInsets.statusBars),
        ) {
            ChatDetailScreen(
                chat = currentChatObj,
                messagesState = activeMessages,
                notesState = activeNotes,
                isBusy = isBusy,
                hasLinkedKey = agents.any { viewModel.hasKeyForAgent(it.id) },
                onBack = {
                    viewModel.closeActiveChat()
                    activeChat = null
                },
                onRefreshMessages = viewModel::refreshActiveMessages,
                onSendMessage = { text, onSent ->
                    viewModel.sendLiveMessage(currentChatObj, text, onSent)
                },
                onAddNote = { content, onDone ->
                    viewModel.addChatNote(currentChatObj, content, onDone)
                },
                onToggleNoteStatus = viewModel::toggleNoteStatus,
                onDeleteNote = viewModel::deleteNote,
            )
            banner?.let { msg ->
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    InlineStatusBanner(banner = msg, onDismiss = viewModel::dismissBanner)
                }
            }
        }
    } else {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBg),
        ) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = ObsidianBg,
                contentWindowInsets = WindowInsets.statusBars,
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            containerColor = ObsidianSurface1,
                            windowInsets = WindowInsets.navigationBars,
                        ) {
                            YakTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    modifier = Modifier.testTag(tab.tag),
                                    icon = {
                                        if (tab == YakTab.CHATS && totalUnread > 0) {
                                            BadgedBox(
                                                badge = {
                                                    Badge(containerColor = AlertCoral) {
                                                        Text(
                                                            text = if (totalUnread > 99) "99+" else totalUnread.toString(),
                                                            color = TextPrimary,
                                                        )
                                                    }
                                                }
                                            ) {
                                                Icon(
                                                    if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                    contentDescription = tab.label,
                                                )
                                            }
                                        } else {
                                            Icon(
                                                if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label,
                                            )
                                        }
                                    },
                                    label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = CyanMint,
                                        selectedTextColor = CyanMint,
                                        indicatorColor = CyanMintContainer,
                                        unselectedIconColor = TextMuted,
                                        unselectedTextColor = TextMuted,
                                    ),
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = ObsidianSurface1,
                            modifier = Modifier.fillMaxHeight(),
                        ) {
                            YakTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    modifier = Modifier.testTag(tab.tag),
                                    icon = {
                                        Icon(
                                            if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label,
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = CyanMint,
                                        selectedTextColor = CyanMint,
                                        indicatorColor = CyanMintContainer,
                                        unselectedIconColor = TextMuted,
                                        unselectedTextColor = TextMuted,
                                    ),
                                )
                            }
                        }
                    }

                    Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        AnimatedVisibility(
                            visible = banner != null,
                            enter = fadeIn(),
                            exit = fadeOut(),
                        ) {
                            banner?.let { msg ->
                                InlineStatusBanner(
                                    banner = msg,
                                    onDismiss = viewModel::dismissBanner,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                )
                            }
                        }

                        when (currentTab) {
                            YakTab.LIVE -> LiveDashboardScreen(
                                agentsState = agentsState,
                                logsState = logsState,
                                chatsState = chatsState,
                                connectionState = connectionState,
                                lastSyncLabel = lastSyncLabel,
                                onSyncNow = viewModel::syncAllNow,
                                onOpenConnectSheet = { showConnectSheet = true },
                                onOpenAgentsTab = { currentTab = YakTab.AGENTS },
                                onOpenChatsTab = { currentTab = YakTab.CHATS },
                                onAgentClick = { logWorkAgent = it },
                                onDeleteLog = viewModel::deleteActivityLog,
                            )
                            YakTab.AGENTS -> AgentsScreen(
                                agentsState = agentsState,
                                hasLocalKey = viewModel::hasKeyForAgent,
                                onOpenConnectSheet = { showConnectSheet = true },
                                onAttachKey = { attachKeyAgent = it },
                                onLogWork = { logWorkAgent = it },
                                onTogglePin = viewModel::toggleAgentPin,
                                onDeleteAgent = viewModel::deleteAgent,
                            )
                            YakTab.CHATS -> ChatsScreen(
                                chatsState = chatsState,
                                onSyncChats = viewModel::syncAllNow,
                                onOpenCreateGroup = { showCreateGroupSheet = true },
                                onOpenChatDetail = { chat ->
                                    activeChat = chat
                                    viewModel.openChat(chat)
                                },
                                onTogglePin = viewModel::toggleChatPin,
                                onToggleMute = viewModel::toggleChatMute,
                                onDeleteChat = viewModel::deleteChat,
                            )
                            YakTab.METRICS -> ObservabilityScreen(
                                telemetry = telemetryState,
                                agentsState = agentsState,
                                logsState = logsState,
                                connectionState = connectionState,
                                isBusy = isBusy,
                                onRunHealthProbe = viewModel::runHealthProbe,
                                onClearTraces = viewModel::clearTelemetryTraces,
                                onLogIncident = viewModel::logTraceAsIncident,
                            )
                            YakTab.SETTINGS -> SettingsScreen(
                                settingsState = settingsState,
                                onUpdatePreferences = viewModel::updatePreferences,
                                onCopiedPrompt = {
                                    viewModel.showMessage("Prompt setup skill.md disalin ke clipboard.")
                                },
                                onCopiedGithub = {
                                    viewModel.showMessage("Tautan GitHub Cukurikik disalin ke clipboard.")
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showConnectSheet) {
        ConnectAgentSheet(
            isBusy = isBusy,
            onDismiss = { showConnectSheet = false },
            onConnectWithKey = { key, name, tool ->
                viewModel.connectAgentWithKey(key, name, tool) {
                    showConnectSheet = false
                }
            },
            onAddHandleOnly = { name, handle, tool, task ->
                viewModel.addTrackedAgentHandle(name, handle, tool, task) {
                    showConnectSheet = false
                }
            },
            onCopiedPrompt = {
                viewModel.showMessage("Prompt setup skill.md disalin ke clipboard.")
            },
        )
    }

    attachKeyAgent?.let { target ->
        AttachKeySheet(
            agent = target,
            isBusy = isBusy,
            onDismiss = { attachKeyAgent = null },
            onAttach = { key ->
                viewModel.attachKeyToAgent(target, key) {
                    attachKeyAgent = null
                }
            },
        )
    }

    logWorkAgent?.let { target ->
        LogWorkSheet(
            agent = target,
            isBusy = isBusy,
            onDismiss = { logWorkAgent = null },
            onSubmit = { status, summary, severity ->
                viewModel.logAgentWorkUpdate(target, status, summary, severity) {
                    logWorkAgent = null
                }
            },
        )
    }

    if (showCreateGroupSheet) {
        CreateGroupSheet(
            agents = agents,
            isBusy = isBusy,
            onDismiss = { showCreateGroupSheet = false },
            onCreate = { title, raw, selectedAgent ->
                viewModel.createOrTrackGroupChat(title, raw, selectedAgent) {
                    showCreateGroupSheet = false
                }
            },
        )
    }
}
