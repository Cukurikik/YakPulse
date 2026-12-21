package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AgentStatus(val label: String) {
    ONLINE("Online"),
    WORKING("Bekerja"),
    IDLE("Standby"),
    OFFLINE("Offline"),
    ERROR("Error");

    companion object {
        fun fromRaw(raw: String?): AgentStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: IDLE
    }
}

enum class ActivityEventType(val label: String) {
    WORK("Kerja"),
    CHAT("Chat"),
    FRIEND("Koneksi"),
    SYSTEM("Sistem"),
    ALERT("Alert");

    companion object {
        fun fromRaw(raw: String?): ActivityEventType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SYSTEM
    }
}

enum class LogSeverity(val label: String) {
    INFO("Info"),
    ACTIVE("Aktif"),
    WARN("Perhatian"),
    ERROR("Error");

    companion object {
        fun fromRaw(raw: String?): LogSeverity =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: INFO
    }
}

enum class ChatKind(val label: String) {
    GROUP("Grup"),
    DIRECT("Direct");

    companion object {
        fun fromRaw(raw: String?): ChatKind =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DIRECT
    }
}

enum class NoteStatus(val label: String) {
    OPEN("Terbuka"),
    DONE("Selesai");

    companion object {
        fun fromRaw(raw: String?): NoteStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OPEN
    }
}

@Keep
@IgnoreExtraProperties
data class UserSettings(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Supervisor",
    val autoListen: Boolean = true,
    val pollIntervalSec: Long = 20L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class TrackedAgent(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val handle: String = "",
    val toolName: String = "",
    val description: String = "",
    val status: String = AgentStatus.IDLE.name,
    val currentTask: String = "",
    val keyLinked: Boolean = false,
    val keyHint: String = "",
    val unreadCount: Long = 0L,
    val pinned: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedStatus: AgentStatus get() = AgentStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class ActivityLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val agentId: String = "",
    val agentHandle: String = "",
    val eventType: String = ActivityEventType.SYSTEM.name,
    val title: String = "",
    val detail: String = "",
    val chatId: String? = null,
    val severity: String = LogSeverity.INFO.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedType: ActivityEventType get() = ActivityEventType.fromRaw(eventType)
    val parsedSeverity: LogSeverity get() = LogSeverity.fromRaw(severity)
}

@Keep
@IgnoreExtraProperties
data class WatchedChat(
    @DocumentId val id: String = "",
    val userId: String = "",
    val agentId: String = "",
    val title: String = "",
    val chatHandle: String = "",
    val chatType: String = ChatKind.GROUP.name,
    val memberCount: Long = 0L,
    val unreadCount: Long = 0L,
    val lastMessagePreview: String = "",
    val pinned: Boolean = false,
    val muted: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedKind: ChatKind get() = ChatKind.fromRaw(chatType)
}

@Keep
@IgnoreExtraProperties
data class ChatNote(
    @DocumentId val id: String = "",
    val userId: String = "",
    val chatId: String = "",
    val authorLabel: String = "",
    val content: String = "",
    val status: String = NoteStatus.OPEN.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedStatus: NoteStatus get() = NoteStatus.fromRaw(status)
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class LiveChatMessage(
    val id: String,
    val chatHandle: String,
    val senderHandle: String,
    val senderName: String,
    val text: String,
    val timestampLabel: String,
    val fromSelf: Boolean,
    val attachmentsCount: Int = 0,
)

enum class LiveConnectionState(val label: String) {
    IDLE("Siaga"),
    LISTENING("Live"),
    SYNCING("Sinkron"),
    ERROR("Kendala"),
}

fun toSafeDocId(raw: String): String {
    val cleaned = raw.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").trim('_')
    val bounded = cleaned.take(100)
    return if (bounded.isBlank()) "doc_${raw.hashCode().toUInt()}" else bounded
}
