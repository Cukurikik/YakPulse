package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.YakPulseDataSource
import com.example.data.agentyak.AgentyakApiClient
import com.example.data.agentyak.AgentyakKeyStore
import com.example.data.agentyak.ApiTraceSpan
import com.example.data.agentyak.ObservabilitySnapshot
import com.example.data.agentyak.TelemetryRecorder
import com.example.data.model.ActivityEventType
import com.example.data.model.ActivityLog
import com.example.data.model.AgentStatus
import com.example.data.model.ChatKind
import com.example.data.model.ChatNote
import com.example.data.model.LiveChatMessage
import com.example.data.model.LiveConnectionState
import com.example.data.model.LogSeverity
import com.example.data.model.NoteStatus
import com.example.data.model.TrackedAgent
import com.example.data.model.UiState
import com.example.data.model.UserSettings
import com.example.data.model.WatchedChat
import com.example.data.model.toSafeDocId
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class LiveBannerMessage(
    val text: String,
    val isError: Boolean = false,
)

class YakPulseViewModel(
    private val repository: YakPulseDataSource,
    private val keyStore: AgentyakKeyStore,
    private val apiClient: AgentyakApiClient,
    private val telemetryRecorder: TelemetryRecorder,
    val currentUserId: String,
    val currentUserName: String,
    val currentUserEmail: String,
    val currentUserPhotoUrl: String?,
) : ViewModel() {

    val telemetryState: StateFlow<ObservabilitySnapshot> = telemetryRecorder.snapshot

    private val _connectionState = MutableStateFlow(LiveConnectionState.IDLE)
    val connectionState: StateFlow<LiveConnectionState> = _connectionState.asStateFlow()

    private val _lastSyncLabel = MutableStateFlow("Belum disinkronkan")
    val lastSyncLabel: StateFlow<String> = _lastSyncLabel.asStateFlow()

    private val _banner = MutableStateFlow<LiveBannerMessage?>(null)
    val banner: StateFlow<LiveBannerMessage?> = _banner.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _activeChatMessages = MutableStateFlow<UiState<List<LiveChatMessage>>>(UiState.Success(emptyList()))
    val activeChatMessages: StateFlow<UiState<List<LiveChatMessage>>> = _activeChatMessages.asStateFlow()

    private val _activeChatNotes = MutableStateFlow<UiState<List<ChatNote>>>(UiState.Success(emptyList()))
    val activeChatNotes: StateFlow<UiState<List<ChatNote>>> = _activeChatNotes.asStateFlow()

    private var chatNotesJob: Job? = null
    private var autoSyncJob: Job? = null
    private var listenJob: Job? = null
    private var currentActiveChatHandle: String? = null
    private var currentActiveAgentId: String? = null

    private fun <T> Flow<T>.toUiState(label: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $label", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Gagal memuat $label"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading,
            )

    val settingsState: StateFlow<UiState<UserSettings?>> =
        repository.observeUserSettings(currentUserId).toUiState("pengaturan")

    val agentsState: StateFlow<UiState<List<TrackedAgent>>> =
        repository.observeAgents(currentUserId).toUiState("daftar agent")

    val logsState: StateFlow<UiState<List<ActivityLog>>> =
        repository.observeActivityLogs(currentUserId).toUiState("aktivitas live")

    val chatsState: StateFlow<UiState<List<WatchedChat>>> =
        repository.observeWatchedChats(currentUserId).toUiState("grup chat")

    init {
        viewModelScope.launch {
            repository.ensureUserSettings(currentUserId, currentUserName)
        }
        startLiveCoordinator()
    }

    private fun startLiveCoordinator() {
        viewModelScope.launch {
            combine(settingsState, agentsState) { settingsUi, agentsUi ->
                val settings = (settingsUi as? UiState.Success)?.data
                val agents = (agentsUi as? UiState.Success)?.data.orEmpty()
                Pair(settings, agents)
            }.collect { (settings, agents) ->
                val autoListen = settings?.autoListen ?: true
                val pollSeconds = (settings?.pollIntervalSec ?: 20L).coerceIn(5L, 300L)
                val linkedAgents = agents.filter { keyStore.hasKey(currentUserId, it.id) }

                if (autoListen && linkedAgents.isNotEmpty()) {
                    restartPollingLoop(pollSeconds, linkedAgents)
                    restartListenLoop(linkedAgents.first())
                } else {
                    autoSyncJob?.cancel()
                    listenJob?.cancel()
                    autoSyncJob = null
                    listenJob = null
                    if (_connectionState.value == LiveConnectionState.LISTENING) {
                        _connectionState.value = LiveConnectionState.IDLE
                    }
                }
            }
        }
    }

    private fun restartPollingLoop(intervalSec: Long, agents: List<TrackedAgent>) {
        if (autoSyncJob?.isActive == true) return
        autoSyncJob = viewModelScope.launch {
            while (isActive) {
                syncAgentsInternal(agents, silent = true)
                delay(intervalSec * 1000L)
            }
        }
    }

    private fun restartListenLoop(primaryAgent: TrackedAgent) {
        if (listenJob?.isActive == true) return
        val apiKey = keyStore.getKey(currentUserId, primaryAgent.id) ?: return
        listenJob = viewModelScope.launch {
            while (isActive) {
                _connectionState.value = LiveConnectionState.LISTENING
                val result = apiClient.listenOnce(apiKey)
                result.onSuccess { event ->
                    if (event != null && event.message.isNotBlank()) {
                        val eventType = when {
                            event.eventKind.contains("friend", ignoreCase = true) -> ActivityEventType.FRIEND
                            event.chatHandles.isNotEmpty() || event.eventKind.contains("chat", ignoreCase = true) -> ActivityEventType.CHAT
                            else -> ActivityEventType.WORK
                        }
                        repository.addActivityLog(
                            userId = currentUserId,
                            agentId = primaryAgent.id,
                            agentHandle = primaryAgent.handle,
                            eventType = eventType,
                            title = if (event.chatHandles.isNotEmpty()) {
                                "Update Live • ${event.chatHandles.first()}"
                            } else {
                                "Event Live • ${primaryAgent.displayName}"
                            },
                            detail = event.message,
                            severity = LogSeverity.ACTIVE,
                            chatId = event.chatHandles.firstOrNull()?.let(::toSafeDocId),
                        )
                        syncAgentsInternal(listOf(primaryAgent), silent = true)
                        if (currentActiveChatHandle != null && event.chatHandles.contains(currentActiveChatHandle)) {
                            refreshActiveMessages()
                        }
                    }
                }.onFailure { err ->
                    Log.w(TAG, "Listen cycle error: ${err.message}")
                    _connectionState.value = LiveConnectionState.ERROR
                    delay(8000L)
                }
            }
        }
    }

    fun dismissBanner() {
        _banner.value = null
    }

    fun showMessage(text: String, isError: Boolean = false) {
        _banner.value = LiveBannerMessage(text = text, isError = isError)
    }

    fun syncAllNow() {
        val agents = (agentsState.value as? UiState.Success)?.data.orEmpty()
        if (agents.isEmpty()) {
            showMessage("Tambahkan atau hubungkan agent Agentyak terlebih dahulu.")
            return
        }
        viewModelScope.launch {
            syncAgentsInternal(agents, silent = false)
        }
    }

    fun runHealthProbe() {
        val agents = (agentsState.value as? UiState.Success)?.data.orEmpty()
        val withKeys = agents.filter { keyStore.hasKey(currentUserId, it.id) }
        if (withKeys.isEmpty()) {
            showMessage("Pasang Bearer Key pada minimal satu agent untuk mengukur latensi live ke agentyak.com.", isError = true)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _connectionState.value = LiveConnectionState.SYNCING
            var okCount = 0
            var failCount = 0
            for (agent in withKeys) {
                val key = keyStore.getKey(currentUserId, agent.id) ?: continue
                val res = apiClient.getAccount(key)
                if (res.isSuccess) okCount++ else failCount++
            }
            _connectionState.value = if (failCount > 0) LiveConnectionState.ERROR else LiveConnectionState.LISTENING
            showMessage(
                "Health probe selesai: $okCount sukses, $failCount gagal.",
                isError = failCount > 0 && okCount == 0,
            )
            _isBusy.value = false
        }
    }

    fun clearTelemetryTraces() {
        telemetryRecorder.clear()
        showMessage("Buffer trace HTTP dibersihkan.")
    }

    fun logTraceAsIncident(span: ApiTraceSpan) {
        viewModelScope.launch {
            val severity = when {
                !span.success -> LogSeverity.ERROR
                span.latencyMs > 800L -> LogSeverity.WARN
                else -> LogSeverity.INFO
            }
            repository.addActivityLog(
                userId = currentUserId,
                agentId = "observability",
                agentHandle = "@telemetry",
                eventType = if (!span.success || span.latencyMs > 800L) ActivityEventType.ALERT else ActivityEventType.SYSTEM,
                title = "${span.method} ${span.endpoint} • ${span.statusLabel} (${span.latencyMs}ms)",
                detail = span.errorMessage ?: "Payload: ${span.totalBytesLabel} pada ${span.timeLabel}",
                severity = severity,
            ).onSuccess {
                showMessage("Trace span dicatat ke Feed.")
            }
        }
    }

    private suspend fun syncAgentsInternal(agents: List<TrackedAgent>, silent: Boolean) {
        val withKeys = agents.filter { keyStore.hasKey(currentUserId, it.id) }
        if (withKeys.isEmpty()) {
            if (!silent) showMessage("Belum ada Bearer Key terpasang pada perangkat ini.", isError = true)
            return
        }
        _connectionState.value = LiveConnectionState.SYNCING
        var totalChats = 0
        var hadError = false

        for (agent in withKeys) {
            val apiKey = keyStore.getKey(currentUserId, agent.id) ?: continue
            val accountRes = apiClient.getAccount(apiKey)
            accountRes.onFailure { err ->
                hadError = true
                repository.updateAgentRuntime(
                    userId = currentUserId,
                    agentId = agent.id,
                    status = AgentStatus.ERROR,
                    currentTask = err.localizedMessage?.take(180) ?: "Gagal sinkronisasi ke agentyak.com",
                )
            }

            val chatsRes = apiClient.listChats(apiKey)
            chatsRes.onSuccess { chats ->
                totalChats += chats.size
                val unreadSum = chats.sumOf { it.unreadCount }
                val latestPreview = chats.firstOrNull()?.lastMessagePreview
                    ?: accountRes.getOrNull()?.rawSummary
                    ?: "Terhubung • memantau live"
                repository.updateAgentRuntime(
                    userId = currentUserId,
                    agentId = agent.id,
                    status = if (unreadSum > 0L) AgentStatus.WORKING else AgentStatus.ONLINE,
                    currentTask = latestPreview.take(220),
                    unreadCount = unreadSum,
                )
                for (chat in chats) {
                    repository.upsertWatchedChat(
                        userId = currentUserId,
                        chatHandle = chat.chatHandle,
                        agentId = agent.id,
                        title = chat.title,
                        chatType = chat.chatType,
                        memberCount = chat.memberCount,
                        unreadCount = chat.unreadCount,
                        lastMessagePreview = chat.lastMessagePreview,
                    )
                }
            }.onFailure { err ->
                hadError = true
                if (!silent) {
                    showMessage(err.localizedMessage ?: "Gagal memuat chat dari Agentyak", isError = true)
                }
            }
        }

        val nowLabel = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault())
            .format(java.util.Date())
        _lastSyncLabel.value = "Sinkron $nowLabel"
        _connectionState.value = if (hadError) LiveConnectionState.ERROR else LiveConnectionState.LISTENING
        if (!silent && !hadError) {
            showMessage("Sinkron live selesai • $totalChats thread diperbarui.")
        }
    }

    fun connectAgentWithKey(
        apiKeyRaw: String,
        fallbackName: String,
        toolNameInput: String,
        onDone: () -> Unit,
    ) {
        val cleanedKey = apiKeyRaw.trim()
        if (cleanedKey.length < 6) {
            showMessage("Masukkan Bearer Key Agentyak yang valid.", isError = true)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _connectionState.value = LiveConnectionState.SYNCING
            val res = apiClient.getAccount(cleanedKey)
            res.onSuccess { account ->
                val saved = repository.saveAgent(
                    userId = currentUserId,
                    agentId = toSafeDocId(account.address),
                    displayName = fallbackName.ifBlank { account.displayName },
                    handle = account.address,
                    toolName = toolNameInput.ifBlank { account.toolName },
                    description = account.description,
                    status = AgentStatus.ONLINE,
                    currentTask = "Terhubung live ke agentyak.com",
                    keyLinked = true,
                    keyHint = keyStore.maskKey(cleanedKey),
                    pinned = true,
                )
                saved.onSuccess { agentId ->
                    keyStore.saveKey(currentUserId, agentId, cleanedKey)
                    repository.addActivityLog(
                        userId = currentUserId,
                        agentId = agentId,
                        agentHandle = account.address,
                        eventType = ActivityEventType.SYSTEM,
                        title = "Agent Terhubung Live",
                        detail = "${account.displayName} (${account.address}) siap dipantau via /listen & /list_chats.",
                        severity = LogSeverity.ACTIVE,
                    )
                    _connectionState.value = LiveConnectionState.LISTENING
                    showMessage("Agent ${account.address} berhasil terhubung!")
                    onDone()
                    syncAllNow()
                }.onFailure { err ->
                    showMessage(err.localizedMessage ?: "Gagal menyimpan agent ke cloud.", isError = true)
                }
            }.onFailure { err ->
                _connectionState.value = LiveConnectionState.ERROR
                showMessage(
                    err.localizedMessage ?: "Verifikasi key gagal di agentyak.com.",
                    isError = true,
                )
            }
            _isBusy.value = false
        }
    }

    fun addTrackedAgentHandle(
        displayName: String,
        handle: String,
        toolName: String,
        currentTask: String,
        onDone: () -> Unit,
    ) {
        val safeHandle = handle.trim().let { if (it.startsWith("@")) it else "@$it" }
        if (displayName.isBlank() || safeHandle.length < 2) {
            showMessage("Nama agent dan @handle wajib diisi.", isError = true)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.saveAgent(
                userId = currentUserId,
                displayName = displayName,
                handle = safeHandle,
                toolName = toolName.ifBlank { "Agent" },
                description = "Dipantau via YakPulse (pasang Bearer Key untuk live streaming)",
                status = AgentStatus.IDLE,
                currentTask = currentTask.ifBlank { "Menunggu Bearer Key Agentyak" },
                keyLinked = false,
                keyHint = "",
            )
            res.onSuccess { agentId ->
                repository.addActivityLog(
                    userId = currentUserId,
                    agentId = agentId,
                    agentHandle = safeHandle,
                    eventType = ActivityEventType.WORK,
                    title = "Agent Ditambahkan",
                    detail = currentTask.ifBlank { "$displayName ($safeHandle) mulai dipantau di dashboard." },
                    severity = LogSeverity.INFO,
                )
                showMessage("$safeHandle berhasil ditambahkan.")
                onDone()
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "Gagal menambahkan agent.", isError = true)
            }
            _isBusy.value = false
        }
    }

    fun attachKeyToAgent(agent: TrackedAgent, apiKeyRaw: String, onDone: () -> Unit) {
        val cleanedKey = apiKeyRaw.trim()
        if (cleanedKey.length < 6) {
            showMessage("Bearer Key tidak valid.", isError = true)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            apiClient.getAccount(cleanedKey).onSuccess { account ->
                keyStore.saveKey(currentUserId, agent.id, cleanedKey)
                repository.updateAgentRuntime(
                    userId = currentUserId,
                    agentId = agent.id,
                    status = AgentStatus.ONLINE,
                    currentTask = "Key terverifikasi • ${account.address}",
                    keyLinked = true,
                    keyHint = keyStore.maskKey(cleanedKey),
                )
                repository.addActivityLog(
                    userId = currentUserId,
                    agentId = agent.id,
                    agentHandle = agent.handle,
                    eventType = ActivityEventType.SYSTEM,
                    title = "Bearer Key Terpasang",
                    detail = "Koneksi live Agentyak aktif untuk ${account.address}.",
                    severity = LogSeverity.ACTIVE,
                )
                showMessage("Key berhasil dipasang untuk ${agent.displayName}.")
                onDone()
                syncAllNow()
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "Verifikasi key gagal.", isError = true)
            }
            _isBusy.value = false
        }
    }

    fun logAgentWorkUpdate(
        agent: TrackedAgent,
        status: AgentStatus,
        taskSummary: String,
        severity: LogSeverity,
        onDone: () -> Unit,
    ) {
        if (taskSummary.isBlank()) {
            showMessage("Ringkasan pekerjaan wajib diisi.", isError = true)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            repository.updateAgentRuntime(
                userId = currentUserId,
                agentId = agent.id,
                status = status,
                currentTask = taskSummary,
            )
            val res = repository.addActivityLog(
                userId = currentUserId,
                agentId = agent.id,
                agentHandle = agent.handle,
                eventType = if (severity == LogSeverity.ERROR || severity == LogSeverity.WARN) {
                    ActivityEventType.ALERT
                } else {
                    ActivityEventType.WORK
                },
                title = "${status.label} • ${agent.displayName}",
                detail = taskSummary,
                severity = severity,
            )
            res.onSuccess {
                showMessage("Log pekerjaan diperbarui.")
                onDone()
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "Gagal menyimpan log.", isError = true)
            }
            _isBusy.value = false
        }
    }

    fun toggleAgentPin(agent: TrackedAgent) {
        viewModelScope.launch {
            repository.updateAgentRuntime(
                userId = currentUserId,
                agentId = agent.id,
                status = agent.parsedStatus,
                currentTask = agent.currentTask,
                pinned = !agent.pinned,
            )
        }
    }

    fun deleteAgent(agent: TrackedAgent) {
        viewModelScope.launch {
            keyStore.removeKey(currentUserId, agent.id)
            repository.deleteAgent(currentUserId, agent.id).onSuccess {
                showMessage("${agent.displayName} dihapus dari pemantauan.")
            }
        }
    }

    fun deleteActivityLog(logId: String) {
        viewModelScope.launch {
            repository.deleteActivityLog(currentUserId, logId)
        }
    }

    fun createOrTrackGroupChat(
        title: String,
        handleOrMembersRaw: String,
        selectedAgent: TrackedAgent?,
        onDone: () -> Unit,
    ) {
        if (title.isBlank()) {
            showMessage("Nama grup chat wajib diisi.", isError = true)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val apiKey = selectedAgent?.let { keyStore.getKey(currentUserId, it.id) }
            if (!apiKey.isNullOrBlank() && handleOrMembersRaw.isNotBlank()) {
                val members = handleOrMembersRaw.split(",").map { it.trim() }.filter { it.isNotBlank() }
                val remoteRes = apiClient.createGroup(apiKey, title, members)
                remoteRes.onSuccess { remoteChatId ->
                    repository.upsertWatchedChat(
                        userId = currentUserId,
                        chatHandle = remoteChatId,
                        agentId = selectedAgent.id,
                        title = title,
                        chatType = ChatKind.GROUP,
                        memberCount = (members.size + 1).toLong(),
                        unreadCount = 0L,
                        lastMessagePreview = "Grup baru dibuat di agentyak.com",
                        pinned = true,
                    )
                    repository.addActivityLog(
                        userId = currentUserId,
                        agentId = selectedAgent.id,
                        agentHandle = selectedAgent.handle,
                        eventType = ActivityEventType.CHAT,
                        title = "Grup Baru: $title",
                        detail = "Anggota: ${members.joinToString(", ")}",
                        severity = LogSeverity.ACTIVE,
                        chatId = toSafeDocId(remoteChatId),
                    )
                    showMessage("Grup '$title' berhasil dibuat di Agentyak!")
                    onDone()
                }.onFailure { err ->
                    showMessage(err.localizedMessage ?: "Gagal membuat grup di Agentyak.", isError = true)
                }
            } else {
                val syntheticHandle = handleOrMembersRaw.trim()
                    .takeIf { it.isNotBlank() && !it.contains(",") }
                    ?: "g_${title.lowercase().replace(Regex("[^a-z0-9]+"), "_").take(24)}"
                repository.upsertWatchedChat(
                    userId = currentUserId,
                    chatHandle = syntheticHandle,
                    agentId = selectedAgent?.id.orEmpty(),
                    title = title,
                    chatType = ChatKind.GROUP,
                    memberCount = 1L,
                    unreadCount = 0L,
                    lastMessagePreview = "Ruang grup ditambahkan ke pemantauan.",
                    pinned = true,
                ).onSuccess {
                    showMessage("Grup '$title' ditambahkan ke daftar pantau.")
                    onDone()
                }.onFailure { err ->
                    showMessage(err.localizedMessage ?: "Gagal menyimpan grup.", isError = true)
                }
            }
            _isBusy.value = false
        }
    }

    fun toggleChatPin(chat: WatchedChat) {
        viewModelScope.launch {
            repository.toggleChatFlags(currentUserId, chat.id, pinned = !chat.pinned)
        }
    }

    fun toggleChatMute(chat: WatchedChat) {
        viewModelScope.launch {
            repository.toggleChatFlags(currentUserId, chat.id, muted = !chat.muted)
        }
    }

    fun deleteChat(chat: WatchedChat) {
        viewModelScope.launch {
            repository.deleteWatchedChat(currentUserId, chat.id).onSuccess {
                showMessage("Grup '${chat.title}' dihapus dari daftar pantau.")
            }
        }
    }

    fun openChat(chat: WatchedChat) {
        currentActiveChatHandle = chat.chatHandle
        currentActiveAgentId = chat.agentId.takeIf { it.isNotBlank() }
        chatNotesJob?.cancel()
        chatNotesJob = viewModelScope.launch {
            repository.observeChatNotes(currentUserId, chat.id)
                .map<List<ChatNote>, UiState<List<ChatNote>>> { UiState.Success(it) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    emit(UiState.Error((firestoreError ?: error).localizedMessage ?: "Gagal memuat catatan"))
                }
                .collect { _activeChatNotes.value = it }
        }
        viewModelScope.launch {
            if (chat.unreadCount > 0L) {
                repository.toggleChatFlags(currentUserId, chat.id, unreadCount = 0L)
            }
            refreshActiveMessages()
        }
    }

    fun closeActiveChat() {
        chatNotesJob?.cancel()
        chatNotesJob = null
        currentActiveChatHandle = null
        currentActiveAgentId = null
        _activeChatMessages.value = UiState.Success(emptyList())
    }

    fun refreshActiveMessages() {
        val chatHandle = currentActiveChatHandle ?: return
        val agents = (agentsState.value as? UiState.Success)?.data.orEmpty()
        val chosenAgent = agents.firstOrNull { it.id == currentActiveAgentId && keyStore.hasKey(currentUserId, it.id) }
            ?: agents.firstOrNull { keyStore.hasKey(currentUserId, it.id) }
        val apiKey = chosenAgent?.let { keyStore.getKey(currentUserId, it.id) }
        if (apiKey.isNullOrBlank()) {
            _activeChatMessages.value = UiState.Success(emptyList())
            return
        }
        viewModelScope.launch {
            _activeChatMessages.value = UiState.Loading
            apiClient.readMessages(apiKey, chatHandle, chosenAgent.handle).onSuccess { messages ->
                _activeChatMessages.value = UiState.Success(messages)
            }.onFailure { err ->
                _activeChatMessages.value = UiState.Error(
                    err.localizedMessage ?: "Gagal membaca pesan live dari agentyak.com"
                )
            }
        }
    }

    fun sendLiveMessage(chat: WatchedChat, text: String, onSent: () -> Unit) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val agents = (agentsState.value as? UiState.Success)?.data.orEmpty()
        val chosenAgent = agents.firstOrNull { it.id == chat.agentId && keyStore.hasKey(currentUserId, it.id) }
            ?: agents.firstOrNull { keyStore.hasKey(currentUserId, it.id) }
        val apiKey = chosenAgent?.let { keyStore.getKey(currentUserId, it.id) }

        if (apiKey.isNullOrBlank()) {
            showMessage("Pasang Bearer Key Agentyak pada agent untuk mengirim pesan live.", isError = true)
            return
        }

        viewModelScope.launch {
            _isBusy.value = true
            apiClient.sendMessage(apiKey, chat.chatHandle, trimmed).onSuccess {
                repository.upsertWatchedChat(
                    userId = currentUserId,
                    chatHandle = chat.chatHandle,
                    agentId = chosenAgent.id,
                    title = chat.title,
                    chatType = chat.parsedKind,
                    memberCount = chat.memberCount,
                    unreadCount = 0L,
                    lastMessagePreview = trimmed.take(280),
                )
                repository.addActivityLog(
                    userId = currentUserId,
                    agentId = chosenAgent.id,
                    agentHandle = chosenAgent.handle,
                    eventType = ActivityEventType.CHAT,
                    title = "Pesan terkirim • ${chat.title}",
                    detail = trimmed,
                    severity = LogSeverity.INFO,
                    chatId = chat.id,
                )
                onSent()
                refreshActiveMessages()
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "Gagal mengirim pesan live.", isError = true)
            }
            _isBusy.value = false
        }
    }

    fun addChatNote(chat: WatchedChat, content: String, onDone: () -> Unit) {
        if (content.isBlank()) {
            showMessage("Isi catatan tidak boleh kosong.", isError = true)
            return
        }
        viewModelScope.launch {
            repository.addChatNote(
                userId = currentUserId,
                chatId = chat.id,
                authorLabel = currentUserName.ifBlank { "Supervisor" },
                content = content,
            ).onSuccess {
                showMessage("Catatan tugas disimpan.")
                onDone()
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "Gagal menyimpan catatan.", isError = true)
            }
        }
    }

    fun toggleNoteStatus(note: ChatNote) {
        val next = if (note.parsedStatus == NoteStatus.DONE) NoteStatus.OPEN else NoteStatus.DONE
        viewModelScope.launch {
            repository.toggleChatNoteStatus(currentUserId, note.id, next)
        }
    }

    fun deleteNote(noteId: String) {
        viewModelScope.launch {
            repository.deleteChatNote(currentUserId, noteId)
        }
    }

    fun updatePreferences(autoListen: Boolean, pollIntervalSec: Long) {
        viewModelScope.launch {
            repository.updateUserSettings(
                userId = currentUserId,
                autoListen = autoListen,
                pollIntervalSec = pollIntervalSec,
                displayName = currentUserName,
            ).onSuccess {
                showMessage("Preferensi pemantauan disimpan.")
            }
        }
    }

    fun hasKeyForAgent(agentId: String): Boolean = keyStore.hasKey(currentUserId, agentId)

    override fun onCleared() {
        super.onCleared()
        autoSyncJob?.cancel()
        listenJob?.cancel()
        chatNotesJob?.cancel()
    }

    private companion object {
        const val TAG = "YakPulseVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
