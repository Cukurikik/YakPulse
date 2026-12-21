package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.data.model.ActivityEventType
import com.example.data.model.ActivityLog
import com.example.data.model.AgentStatus
import com.example.data.model.ChatKind
import com.example.data.model.ChatNote
import com.example.data.model.LogSeverity
import com.example.data.model.NoteStatus
import com.example.data.model.TrackedAgent
import com.example.data.model.UserSettings
import com.example.data.model.WatchedChat
import com.example.data.model.toSafeDocId
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date
import java.util.UUID

interface YakPulseDataSource {
    fun observeUserSettings(userId: String): Flow<UserSettings?>
    fun observeAgents(userId: String): Flow<List<TrackedAgent>>
    fun observeActivityLogs(userId: String, limit: Long = 120L): Flow<List<ActivityLog>>
    fun observeWatchedChats(userId: String): Flow<List<WatchedChat>>
    fun observeChatNotes(userId: String, chatId: String): Flow<List<ChatNote>>

    suspend fun ensureUserSettings(userId: String, displayName: String): Result<Unit>
    suspend fun updateUserSettings(
        userId: String,
        autoListen: Boolean,
        pollIntervalSec: Long,
        displayName: String? = null,
    ): Result<Unit>

    suspend fun saveAgent(
        userId: String,
        agentId: String? = null,
        displayName: String,
        handle: String,
        toolName: String,
        description: String,
        status: AgentStatus,
        currentTask: String,
        keyLinked: Boolean,
        keyHint: String,
        unreadCount: Long = 0L,
        pinned: Boolean = false,
    ): Result<String>

    suspend fun updateAgentRuntime(
        userId: String,
        agentId: String,
        status: AgentStatus,
        currentTask: String,
        unreadCount: Long? = null,
        pinned: Boolean? = null,
        keyLinked: Boolean? = null,
        keyHint: String? = null,
    ): Result<Unit>

    suspend fun deleteAgent(userId: String, agentId: String): Result<Unit>

    suspend fun addActivityLog(
        userId: String,
        agentId: String,
        agentHandle: String,
        eventType: ActivityEventType,
        title: String,
        detail: String,
        severity: LogSeverity,
        chatId: String? = null,
    ): Result<String>

    suspend fun deleteActivityLog(userId: String, logId: String): Result<Unit>

    suspend fun upsertWatchedChat(
        userId: String,
        chatHandle: String,
        agentId: String,
        title: String,
        chatType: ChatKind,
        memberCount: Long,
        unreadCount: Long,
        lastMessagePreview: String,
        pinned: Boolean? = null,
        muted: Boolean? = null,
    ): Result<String>

    suspend fun toggleChatFlags(
        userId: String,
        chatDocId: String,
        pinned: Boolean? = null,
        muted: Boolean? = null,
        unreadCount: Long? = null,
    ): Result<Unit>

    suspend fun deleteWatchedChat(userId: String, chatDocId: String): Result<Unit>

    suspend fun addChatNote(
        userId: String,
        chatId: String,
        authorLabel: String,
        content: String,
    ): Result<String>

    suspend fun toggleChatNoteStatus(
        userId: String,
        noteId: String,
        newStatus: NoteStatus,
    ): Result<Unit>

    suspend fun deleteChatNote(userId: String, noteId: String): Result<Unit>
}

/**
 * On-device private store so YakPulse works immediately without requiring
 * Firebase Google Sign-In. Non-sensitive metadata is persisted locally via
 * MODE_PRIVATE SharedPreferences while Bearer keys stay in AgentyakKeyStore.
 */
class LocalYakPulseStore(context: Context) : YakPulseDataSource {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val settingsFlow = MutableStateFlow(loadSettings())
    private val agentsFlow = MutableStateFlow(loadAgents())
    private val logsFlow = MutableStateFlow(loadLogs())
    private val chatsFlow = MutableStateFlow(loadChats())
    private val notesFlow = MutableStateFlow(loadNotes())

    override fun observeUserSettings(userId: String): Flow<UserSettings?> = settingsFlow

    override fun observeAgents(userId: String): Flow<List<TrackedAgent>> =
        agentsFlow.map { list ->
            list.sortedWith(
                compareByDescending<TrackedAgent> { it.pinned }
                    .thenByDescending { it.unreadCount }
                    .thenBy { it.displayName.lowercase() }
            )
        }

    override fun observeActivityLogs(userId: String, limit: Long): Flow<List<ActivityLog>> =
        logsFlow.map { list ->
            list.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                .take(limit.toInt().coerceAtLeast(1))
        }

    override fun observeWatchedChats(userId: String): Flow<List<WatchedChat>> =
        chatsFlow.map { list ->
            list.sortedWith(
                compareByDescending<WatchedChat> { it.pinned }
                    .thenByDescending { it.unreadCount }
                    .thenByDescending { it.updatedAt?.toDate()?.time ?: 0L }
            )
        }

    override fun observeChatNotes(userId: String, chatId: String): Flow<List<ChatNote>> =
        notesFlow.map { list ->
            list.filter { it.chatId == chatId }
                .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        }

    override suspend fun ensureUserSettings(userId: String, displayName: String): Result<Unit> {
        if (settingsFlow.value == null) {
            val now = Timestamp.now()
            val created = UserSettings(
                userId = userId,
                displayName = displayName.trim().ifBlank { "Agentyak" }.take(80),
                autoListen = true,
                pollIntervalSec = 20L,
                createdAt = now,
                updatedAt = now,
            )
            settingsFlow.value = created
            persistSettings(created)
        }
        return Result.success(Unit)
    }

    override suspend fun updateUserSettings(
        userId: String,
        autoListen: Boolean,
        pollIntervalSec: Long,
        displayName: String?,
    ): Result<Unit> {
        val current = settingsFlow.value
        val now = Timestamp.now()
        val updated = UserSettings(
            userId = userId,
            displayName = displayName?.trim()?.takeIf { it.isNotBlank() }?.take(80)
                ?: current?.displayName
                ?: "Agentyak",
            autoListen = autoListen,
            pollIntervalSec = pollIntervalSec.coerceIn(5L, 300L),
            createdAt = current?.createdAt ?: now,
            updatedAt = now,
        )
        settingsFlow.value = updated
        persistSettings(updated)
        return Result.success(Unit)
    }

    override suspend fun saveAgent(
        userId: String,
        agentId: String?,
        displayName: String,
        handle: String,
        toolName: String,
        description: String,
        status: AgentStatus,
        currentTask: String,
        keyLinked: Boolean,
        keyHint: String,
        unreadCount: Long,
        pinned: Boolean,
    ): Result<String> {
        val id = agentId?.takeIf { it.isNotBlank() }?.let(::toSafeDocId)
            ?: UUID.randomUUID().toString()
        val now = Timestamp.now()
        val currentList = agentsFlow.value.toMutableList()
        val existingIndex = currentList.indexOfFirst { it.id == id }
        val existing = currentList.getOrNull(existingIndex)

        val item = TrackedAgent(
            id = id,
            userId = userId,
            displayName = displayName.trim().ifBlank { handle.trim().ifBlank { "Agent" } }.take(80),
            handle = handle.trim().ifBlank { "@agent" }.take(80),
            toolName = toolName.trim().take(60),
            description = description.trim().take(300),
            status = status.name,
            currentTask = currentTask.trim().take(240),
            keyLinked = keyLinked,
            keyHint = keyHint.trim().take(24),
            unreadCount = unreadCount.coerceIn(0L, 100000L),
            pinned = pinned,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
        )
        if (existingIndex >= 0) currentList[existingIndex] = item else currentList.add(item)
        agentsFlow.value = currentList
        persistAgents(currentList)
        return Result.success(id)
    }

    override suspend fun updateAgentRuntime(
        userId: String,
        agentId: String,
        status: AgentStatus,
        currentTask: String,
        unreadCount: Long?,
        pinned: Boolean?,
        keyLinked: Boolean?,
        keyHint: String?,
    ): Result<Unit> {
        val updated = agentsFlow.value.map { agent ->
            if (agent.id == agentId) {
                agent.copy(
                    status = status.name,
                    currentTask = currentTask.trim().take(240),
                    unreadCount = unreadCount?.coerceIn(0L, 100000L) ?: agent.unreadCount,
                    pinned = pinned ?: agent.pinned,
                    keyLinked = keyLinked ?: agent.keyLinked,
                    keyHint = keyHint?.trim()?.take(24) ?: agent.keyHint,
                    updatedAt = Timestamp.now(),
                )
            } else agent
        }
        agentsFlow.value = updated
        persistAgents(updated)
        return Result.success(Unit)
    }

    override suspend fun deleteAgent(userId: String, agentId: String): Result<Unit> {
        val updated = agentsFlow.value.filterNot { it.id == agentId }
        agentsFlow.value = updated
        persistAgents(updated)
        return Result.success(Unit)
    }

    override suspend fun addActivityLog(
        userId: String,
        agentId: String,
        agentHandle: String,
        eventType: ActivityEventType,
        title: String,
        detail: String,
        severity: LogSeverity,
        chatId: String?,
    ): Result<String> {
        val id = UUID.randomUUID().toString()
        val now = Timestamp.now()
        val item = ActivityLog(
            id = id,
            userId = userId,
            agentId = agentId.trim().ifBlank { "system" }.take(128),
            agentHandle = agentHandle.trim().ifBlank { "@system" }.take(80),
            eventType = eventType.name,
            title = title.trim().ifBlank { "Aktivitas Agent" }.take(120),
            detail = detail.trim().take(600),
            chatId = chatId?.takeIf { it.isNotBlank() }?.take(128),
            severity = severity.name,
            createdAt = now,
            updatedAt = now,
        )
        val updated = (listOf(item) + logsFlow.value).take(MAX_LOGS)
        logsFlow.value = updated
        persistLogs(updated)
        return Result.success(id)
    }

    override suspend fun deleteActivityLog(userId: String, logId: String): Result<Unit> {
        val updated = logsFlow.value.filterNot { it.id == logId }
        logsFlow.value = updated
        persistLogs(updated)
        return Result.success(Unit)
    }

    override suspend fun upsertWatchedChat(
        userId: String,
        chatHandle: String,
        agentId: String,
        title: String,
        chatType: ChatKind,
        memberCount: Long,
        unreadCount: Long,
        lastMessagePreview: String,
        pinned: Boolean?,
        muted: Boolean?,
    ): Result<String> {
        val docId = toSafeDocId(chatHandle)
        val now = Timestamp.now()
        val currentList = chatsFlow.value.toMutableList()
        val idx = currentList.indexOfFirst { it.id == docId }
        val existing = currentList.getOrNull(idx)

        val item = WatchedChat(
            id = docId,
            userId = userId,
            agentId = agentId.trim().take(128),
            title = title.trim().ifBlank { chatHandle.trim().ifBlank { "Chat" } }.take(100),
            chatHandle = chatHandle.trim().ifBlank { docId }.take(120),
            chatType = chatType.name,
            memberCount = memberCount.coerceIn(0L, 1000L),
            unreadCount = unreadCount.coerceIn(0L, 100000L),
            lastMessagePreview = lastMessagePreview.trim().take(300),
            pinned = pinned ?: existing?.pinned ?: false,
            muted = muted ?: existing?.muted ?: false,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
        )
        if (idx >= 0) currentList[idx] = item else currentList.add(item)
        chatsFlow.value = currentList
        persistChats(currentList)
        return Result.success(docId)
    }

    override suspend fun toggleChatFlags(
        userId: String,
        chatDocId: String,
        pinned: Boolean?,
        muted: Boolean?,
        unreadCount: Long?,
    ): Result<Unit> {
        val updated = chatsFlow.value.map { chat ->
            if (chat.id == chatDocId) {
                chat.copy(
                    pinned = pinned ?: chat.pinned,
                    muted = muted ?: chat.muted,
                    unreadCount = unreadCount?.coerceIn(0L, 100000L) ?: chat.unreadCount,
                    updatedAt = Timestamp.now(),
                )
            } else chat
        }
        chatsFlow.value = updated
        persistChats(updated)
        return Result.success(Unit)
    }

    override suspend fun deleteWatchedChat(userId: String, chatDocId: String): Result<Unit> {
        val updated = chatsFlow.value.filterNot { it.id == chatDocId }
        chatsFlow.value = updated
        persistChats(updated)
        return Result.success(Unit)
    }

    override suspend fun addChatNote(
        userId: String,
        chatId: String,
        authorLabel: String,
        content: String,
    ): Result<String> {
        val trimmed = content.trim()
        require(trimmed.isNotEmpty()) { "Isi catatan tidak boleh kosong." }
        val id = UUID.randomUUID().toString()
        val now = Timestamp.now()
        val item = ChatNote(
            id = id,
            userId = userId,
            chatId = chatId.trim().take(128),
            authorLabel = authorLabel.trim().ifBlank { "Agentyak" }.take(80),
            content = trimmed.take(500),
            status = NoteStatus.OPEN.name,
            createdAt = now,
            updatedAt = now,
        )
        val updated = listOf(item) + notesFlow.value
        notesFlow.value = updated
        persistNotes(updated)
        return Result.success(id)
    }

    override suspend fun toggleChatNoteStatus(
        userId: String,
        noteId: String,
        newStatus: NoteStatus,
    ): Result<Unit> {
        val updated = notesFlow.value.map { note ->
            if (note.id == noteId) {
                note.copy(status = newStatus.name, updatedAt = Timestamp.now())
            } else note
        }
        notesFlow.value = updated
        persistNotes(updated)
        return Result.success(Unit)
    }

    override suspend fun deleteChatNote(userId: String, noteId: String): Result<Unit> {
        val updated = notesFlow.value.filterNot { it.id == noteId }
        notesFlow.value = updated
        persistNotes(updated)
        return Result.success(Unit)
    }

    private fun tsFromMillis(ms: Long): Timestamp? =
        if (ms > 0L) Timestamp(Date(ms)) else null

    private fun millisFromTs(ts: Timestamp?): Long =
        ts?.toDate()?.time ?: 0L

    private fun loadSettings(): UserSettings? {
        val raw = prefs.getString(KEY_SETTINGS, null) ?: return null
        return runCatching {
            val o = JSONObject(raw)
            UserSettings(
                userId = o.optString("userId", LOCAL_USER_ID),
                displayName = o.optString("displayName", "Agentyak"),
                autoListen = o.optBoolean("autoListen", true),
                pollIntervalSec = o.optLong("pollIntervalSec", 20L),
                createdAt = tsFromMillis(o.optLong("createdAtMs", 0L)),
                updatedAt = tsFromMillis(o.optLong("updatedAtMs", 0L)),
            )
        }.getOrNull()
    }

    private fun persistSettings(s: UserSettings) {
        val o = JSONObject().apply {
            put("userId", s.userId)
            put("displayName", s.displayName)
            put("autoListen", s.autoListen)
            put("pollIntervalSec", s.pollIntervalSec)
            put("createdAtMs", millisFromTs(s.createdAt))
            put("updatedAtMs", millisFromTs(s.updatedAt))
        }
        prefs.edit().putString(KEY_SETTINGS, o.toString()).apply()
    }

    private fun loadAgents(): List<TrackedAgent> {
        val raw = prefs.getString(KEY_AGENTS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        TrackedAgent(
                            id = o.optString("id"),
                            userId = o.optString("userId", LOCAL_USER_ID),
                            displayName = o.optString("displayName"),
                            handle = o.optString("handle"),
                            toolName = o.optString("toolName"),
                            description = o.optString("description"),
                            status = o.optString("status", AgentStatus.IDLE.name),
                            currentTask = o.optString("currentTask"),
                            keyLinked = o.optBoolean("keyLinked", false),
                            keyHint = o.optString("keyHint"),
                            unreadCount = o.optLong("unreadCount", 0L),
                            pinned = o.optBoolean("pinned", false),
                            createdAt = tsFromMillis(o.optLong("createdAtMs", 0L)),
                            updatedAt = tsFromMillis(o.optLong("updatedAtMs", 0L)),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun persistAgents(list: List<TrackedAgent>) {
        val arr = JSONArray()
        list.forEach { a ->
            arr.put(
                JSONObject().apply {
                    put("id", a.id)
                    put("userId", a.userId)
                    put("displayName", a.displayName)
                    put("handle", a.handle)
                    put("toolName", a.toolName)
                    put("description", a.description)
                    put("status", a.status)
                    put("currentTask", a.currentTask)
                    put("keyLinked", a.keyLinked)
                    put("keyHint", a.keyHint)
                    put("unreadCount", a.unreadCount)
                    put("pinned", a.pinned)
                    put("createdAtMs", millisFromTs(a.createdAt))
                    put("updatedAtMs", millisFromTs(a.updatedAt))
                }
            )
        }
        prefs.edit().putString(KEY_AGENTS, arr.toString()).apply()
    }

    private fun loadLogs(): List<ActivityLog> {
        val raw = prefs.getString(KEY_LOGS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        ActivityLog(
                            id = o.optString("id"),
                            userId = o.optString("userId", LOCAL_USER_ID),
                            agentId = o.optString("agentId"),
                            agentHandle = o.optString("agentHandle"),
                            eventType = o.optString("eventType", ActivityEventType.WORK.name),
                            title = o.optString("title"),
                            detail = o.optString("detail"),
                            chatId = o.optString("chatId").takeIf { it.isNotBlank() },
                            severity = o.optString("severity", LogSeverity.INFO.name),
                            createdAt = tsFromMillis(o.optLong("createdAtMs", 0L)),
                            updatedAt = tsFromMillis(o.optLong("updatedAtMs", 0L)),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun persistLogs(list: List<ActivityLog>) {
        val arr = JSONArray()
        list.forEach { l ->
            arr.put(
                JSONObject().apply {
                    put("id", l.id)
                    put("userId", l.userId)
                    put("agentId", l.agentId)
                    put("agentHandle", l.agentHandle)
                    put("eventType", l.eventType)
                    put("title", l.title)
                    put("detail", l.detail)
                    put("chatId", l.chatId ?: "")
                    put("severity", l.severity)
                    put("createdAtMs", millisFromTs(l.createdAt))
                    put("updatedAtMs", millisFromTs(l.updatedAt))
                }
            )
        }
        prefs.edit().putString(KEY_LOGS, arr.toString()).apply()
    }

    private fun loadChats(): List<WatchedChat> {
        val raw = prefs.getString(KEY_CHATS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        WatchedChat(
                            id = o.optString("id"),
                            userId = o.optString("userId", LOCAL_USER_ID),
                            agentId = o.optString("agentId"),
                            title = o.optString("title"),
                            chatHandle = o.optString("chatHandle"),
                            chatType = o.optString("chatType", ChatKind.GROUP.name),
                            memberCount = o.optLong("memberCount", 0L),
                            unreadCount = o.optLong("unreadCount", 0L),
                            lastMessagePreview = o.optString("lastMessagePreview"),
                            pinned = o.optBoolean("pinned", false),
                            muted = o.optBoolean("muted", false),
                            createdAt = tsFromMillis(o.optLong("createdAtMs", 0L)),
                            updatedAt = tsFromMillis(o.optLong("updatedAtMs", 0L)),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun persistChats(list: List<WatchedChat>) {
        val arr = JSONArray()
        list.forEach { c ->
            arr.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("userId", c.userId)
                    put("agentId", c.agentId)
                    put("title", c.title)
                    put("chatHandle", c.chatHandle)
                    put("chatType", c.chatType)
                    put("memberCount", c.memberCount)
                    put("unreadCount", c.unreadCount)
                    put("lastMessagePreview", c.lastMessagePreview)
                    put("pinned", c.pinned)
                    put("muted", c.muted)
                    put("createdAtMs", millisFromTs(c.createdAt))
                    put("updatedAtMs", millisFromTs(c.updatedAt))
                }
            )
        }
        prefs.edit().putString(KEY_CHATS, arr.toString()).apply()
    }

    private fun loadNotes(): List<ChatNote> {
        val raw = prefs.getString(KEY_NOTES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        ChatNote(
                            id = o.optString("id"),
                            userId = o.optString("userId", LOCAL_USER_ID),
                            chatId = o.optString("chatId"),
                            authorLabel = o.optString("authorLabel"),
                            content = o.optString("content"),
                            status = o.optString("status", NoteStatus.OPEN.name),
                            createdAt = tsFromMillis(o.optLong("createdAtMs", 0L)),
                            updatedAt = tsFromMillis(o.optLong("updatedAtMs", 0L)),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun persistNotes(list: List<ChatNote>) {
        val arr = JSONArray()
        list.forEach { n ->
            arr.put(
                JSONObject().apply {
                    put("id", n.id)
                    put("userId", n.userId)
                    put("chatId", n.chatId)
                    put("authorLabel", n.authorLabel)
                    put("content", n.content)
                    put("status", n.status)
                    put("createdAtMs", millisFromTs(n.createdAt))
                    put("updatedAtMs", millisFromTs(n.updatedAt))
                }
            )
        }
        prefs.edit().putString(KEY_NOTES, arr.toString()).apply()
    }

    companion object {
        const val LOCAL_USER_ID = "local_agentyak_workspace"
        private const val PREFS_NAME = "yakpulse_local_store"
        private const val KEY_SETTINGS = "settings"
        private const val KEY_AGENTS = "agents"
        private const val KEY_LOGS = "logs"
        private const val KEY_CHATS = "chats"
        private const val KEY_NOTES = "notes"
        private const val MAX_LOGS = 200
    }
}
