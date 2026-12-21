package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.YakPulseDataSource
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
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class YakPulseRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) : YakPulseDataSource {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUserId: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("Pengguna harus masuk dengan Google terlebih dahulu.")
        if (expectedUserId != null) {
            check(uid == expectedUserId) { "Sesi akun berubah; operasi dibatalkan." }
        }
        return uid
    }

    private fun <T> Flow<T>.logFirestoreErrors(uid: String, operation: OperationType, path: String): Flow<T> =
        this.catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val toLog = firestoreError ?: (error as? Exception)
            if (toLog != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(toLog, operation, path)
            }
            throw error
        }

    override fun observeUserSettings(userId: String): Flow<UserSettings?> = flow {
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserSettings::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .logFirestoreErrors(userId, OperationType.GET, path)
        )
    }

    override fun observeAgents(userId: String): Flow<List<TrackedAgent>> = flow {
        val path = "users/$userId/agents"
        emitAll(
            db.collection("users").document(userId).collection("agents")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        TrackedAgent::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<TrackedAgent> { it.pinned }
                            .thenByDescending { it.unreadCount }
                            .thenBy { it.displayName.lowercase() }
                    )
                }
                .logFirestoreErrors(userId, OperationType.LIST, path)
        )
    }

    override fun observeActivityLogs(userId: String, limit: Long): Flow<List<ActivityLog>> = flow {
        val path = "users/$userId/activity_logs"
        emitAll(
            db.collection("users").document(userId).collection("activity_logs")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(limit)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ActivityLog::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .logFirestoreErrors(userId, OperationType.LIST, path)
        )
    }

    override fun observeWatchedChats(userId: String): Flow<List<WatchedChat>> = flow {
        val path = "users/$userId/watched_chats"
        emitAll(
            db.collection("users").document(userId).collection("watched_chats")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        WatchedChat::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<WatchedChat> { it.pinned }
                            .thenByDescending { it.unreadCount }
                            .thenByDescending { it.updatedAt?.seconds ?: 0L }
                    )
                }
                .logFirestoreErrors(userId, OperationType.LIST, path)
        )
    }

    override fun observeChatNotes(userId: String, chatId: String): Flow<List<ChatNote>> = flow {
        val path = "users/$userId/chat_notes"
        emitAll(
            db.collection("users").document(userId).collection("chat_notes")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChatNote::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).filter { it.chatId == chatId }
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .logFirestoreErrors(userId, OperationType.LIST, path)
        )
    }

    override suspend fun ensureUserSettings(userId: String, displayName: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val docRef = db.collection("users").document(uid)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val safeName = displayName.trim().ifBlank { "Supervisor" }.take(80)
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to safeName,
                        "autoListen" to true,
                        "pollIntervalSec" to 20L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateUserSettings(
        userId: String,
        autoListen: Boolean,
        pollIntervalSec: Long,
        displayName: String?,
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val boundedInterval = pollIntervalSec.coerceIn(5L, 300L)
            val updates = mutableMapOf<String, Any>(
                "autoListen" to autoListen,
                "pollIntervalSec" to boundedInterval,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (!displayName.isNullOrBlank()) {
                updates["displayName"] = displayName.trim().take(80)
            }
            val docRef = db.collection("users").document(uid)
            if (docRef.get().await().exists()) {
                docRef.update(updates).await()
            } else {
                docRef.set(
                    updates + mapOf(
                        "userId" to uid,
                        "displayName" to (displayName?.trim()?.ifBlank { "Supervisor" } ?: "Supervisor").take(80),
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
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
        var docPath = "users/$userId/agents"
        return try {
            val uid = requireUserId(userId)
            val col = db.collection("users").document(uid).collection("agents")
            val safeId = agentId?.takeIf { it.isNotBlank() }?.let(::toSafeDocId)
            val docRef = if (safeId != null) col.document(safeId) else col.document()
            docPath = docRef.path

            val safeDisplay = displayName.trim().ifBlank { handle.trim().ifBlank { "Agent" } }.take(80)
            val safeHandle = handle.trim().ifBlank { "@agent" }.take(80)
            val safeTool = toolName.trim().take(60)
            val safeDesc = description.trim().take(300)
            val safeTask = currentTask.trim().take(240)
            val safeHint = keyHint.trim().take(24)
            val safeUnread = unreadCount.coerceIn(0L, 100000L)

            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "displayName" to safeDisplay,
                        "handle" to safeHandle,
                        "toolName" to safeTool,
                        "description" to safeDesc,
                        "status" to status.name,
                        "currentTask" to safeTask,
                        "keyLinked" to keyLinked,
                        "keyHint" to safeHint,
                        "unreadCount" to safeUnread,
                        "pinned" to pinned,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to safeDisplay,
                        "handle" to safeHandle,
                        "toolName" to safeTool,
                        "description" to safeDesc,
                        "status" to status.name,
                        "currentTask" to safeTask,
                        "keyLinked" to keyLinked,
                        "keyHint" to safeHint,
                        "unreadCount" to safeUnread,
                        "pinned" to pinned,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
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
        val docPath = "users/$userId/agents/$agentId"
        return try {
            val uid = requireUserId(userId)
            val updates = mutableMapOf<String, Any>(
                "status" to status.name,
                "currentTask" to currentTask.trim().take(240),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (unreadCount != null) updates["unreadCount"] = unreadCount.coerceIn(0L, 100000L)
            if (pinned != null) updates["pinned"] = pinned
            if (keyLinked != null) updates["keyLinked"] = keyLinked
            if (keyHint != null) updates["keyHint"] = keyHint.trim().take(24)

            db.collection("users").document(uid)
                .collection("agents").document(agentId)
                .update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteAgent(userId: String, agentId: String): Result<Unit> {
        val docPath = "users/$userId/agents/$agentId"
        return try {
            val uid = requireUserId(userId)
            db.collection("users").document(uid)
                .collection("agents").document(agentId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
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
        var docPath = "users/$userId/activity_logs"
        return try {
            val uid = requireUserId(userId)
            val docRef = db.collection("users").document(uid)
                .collection("activity_logs").document()
            docPath = docRef.path

            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "agentId" to agentId.trim().ifBlank { "system" }.take(128),
                "agentHandle" to agentHandle.trim().ifBlank { "@system" }.take(80),
                "eventType" to eventType.name,
                "title" to title.trim().ifBlank { "Aktivitas Agent" }.take(120),
                "detail" to detail.trim().take(600),
                "chatId" to chatId?.takeIf { it.isNotBlank() }?.take(128),
                "severity" to severity.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            @Suppress("UNCHECKED_CAST")
            docRef.set(payload as Map<String, Any>).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteActivityLog(userId: String, logId: String): Result<Unit> {
        val docPath = "users/$userId/activity_logs/$logId"
        return try {
            val uid = requireUserId(userId)
            db.collection("users").document(uid)
                .collection("activity_logs").document(logId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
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
        val docPath = "users/$userId/watched_chats/$docId"
        return try {
            val uid = requireUserId(userId)
            val docRef = db.collection("users").document(uid)
                .collection("watched_chats").document(docId)
            val existing = docRef.get().await()

            val safeTitle = title.trim().ifBlank { chatHandle.trim().ifBlank { "Chat" } }.take(100)
            val safeHandle = chatHandle.trim().ifBlank { docId }.take(120)
            val safePreview = lastMessagePreview.trim().take(300)
            val safeMembers = memberCount.coerceIn(0L, 1000L)
            val safeUnread = unreadCount.coerceIn(0L, 100000L)

            if (existing.exists()) {
                val updates = mutableMapOf<String, Any>(
                    "agentId" to agentId.trim().take(128),
                    "title" to safeTitle,
                    "chatHandle" to safeHandle,
                    "chatType" to chatType.name,
                    "memberCount" to safeMembers,
                    "unreadCount" to safeUnread,
                    "lastMessagePreview" to safePreview,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (pinned != null) updates["pinned"] = pinned
                if (muted != null) updates["muted"] = muted
                docRef.update(updates).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "agentId" to agentId.trim().take(128),
                        "title" to safeTitle,
                        "chatHandle" to safeHandle,
                        "chatType" to chatType.name,
                        "memberCount" to safeMembers,
                        "unreadCount" to safeUnread,
                        "lastMessagePreview" to safePreview,
                        "pinned" to (pinned ?: false),
                        "muted" to (muted ?: false),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun toggleChatFlags(
        userId: String,
        chatDocId: String,
        pinned: Boolean?,
        muted: Boolean?,
        unreadCount: Long?,
    ): Result<Unit> {
        val docPath = "users/$userId/watched_chats/$chatDocId"
        return try {
            val uid = requireUserId(userId)
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (pinned != null) updates["pinned"] = pinned
            if (muted != null) updates["muted"] = muted
            if (unreadCount != null) updates["unreadCount"] = unreadCount.coerceIn(0L, 100000L)
            db.collection("users").document(uid)
                .collection("watched_chats").document(chatDocId)
                .update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteWatchedChat(userId: String, chatDocId: String): Result<Unit> {
        val docPath = "users/$userId/watched_chats/$chatDocId"
        return try {
            val uid = requireUserId(userId)
            db.collection("users").document(uid)
                .collection("watched_chats").document(chatDocId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun addChatNote(
        userId: String,
        chatId: String,
        authorLabel: String,
        content: String,
    ): Result<String> {
        var docPath = "users/$userId/chat_notes"
        return try {
            val uid = requireUserId(userId)
            val trimmedContent = content.trim()
            require(trimmedContent.isNotEmpty()) { "Isi catatan tidak boleh kosong." }
            val docRef = db.collection("users").document(uid)
                .collection("chat_notes").document()
            docPath = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "chatId" to chatId.trim().take(128),
                    "authorLabel" to authorLabel.trim().ifBlank { "Supervisor" }.take(80),
                    "content" to trimmedContent.take(500),
                    "status" to NoteStatus.OPEN.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun toggleChatNoteStatus(
        userId: String,
        noteId: String,
        newStatus: NoteStatus,
    ): Result<Unit> {
        val docPath = "users/$userId/chat_notes/$noteId"
        return try {
            val uid = requireUserId(userId)
            db.collection("users").document(uid)
                .collection("chat_notes").document(noteId)
                .update(
                    mapOf(
                        "status" to newStatus.name,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteChatNote(userId: String, noteId: String): Result<Unit> {
        val docPath = "users/$userId/chat_notes/$noteId"
        return try {
            val uid = requireUserId(userId)
            db.collection("users").document(uid)
                .collection("chat_notes").document(noteId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
