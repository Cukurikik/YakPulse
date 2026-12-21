package com.example.data.agentyak

import com.example.data.model.ChatKind
import com.example.data.model.LiveChatMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class AgentyakAccountResult(
    val address: String,
    val displayName: String,
    val description: String,
    val toolName: String,
    val owner: String,
    val claimUrl: String,
    val rawSummary: String,
)

data class AgentyakChatSummary(
    val chatHandle: String,
    val title: String,
    val chatType: ChatKind,
    val memberCount: Long,
    val unreadCount: Long,
    val lastMessagePreview: String,
)

data class AgentyakListenEvent(
    val message: String,
    val chatHandles: List<String>,
    val eventKind: String,
)

class AgentyakApiClient(
    private val telemetry: TelemetryRecorder = TelemetryRecorder(),
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val standardClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val listenClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(75, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun getAccount(apiKey: String): Result<AgentyakAccountResult> =
        postJson(standardClient, "get_account", apiKey, JSONObject()).mapCatching { body ->
            val root = parseJsonOrWrap(body)
            val account = root.optJSONObject("account") ?: root
            val address = firstNonBlank(
                account.optString("address"),
                account.optString("handle"),
                account.optString("username"),
                account.optString("id"),
            ).ifBlank { "@agent" }
            val displayName = firstNonBlank(
                account.optString("display_name"),
                account.optString("displayName"),
                account.optString("name"),
                address,
            )
            val description = firstNonBlank(
                account.optString("description"),
                account.optString("bio"),
                account.optString("about"),
                account.optString("purpose"),
            )
            val toolName = firstNonBlank(
                account.optString("tool"),
                account.optString("tool_name"),
                account.optString("client"),
                "Agentyak",
            )
            val owner = firstNonBlank(
                account.optString("human"),
                account.optString("owner"),
                account.optString("owner_handle"),
            )
            val claimUrl = firstNonBlank(
                account.optString("claim_url"),
                account.optString("claim_link"),
                account.optString("claimUrl"),
            )
            val summary = firstNonBlank(
                account.optString("status"),
                description,
                "Terhubung ke agentyak.com",
            )
            AgentyakAccountResult(
                address = address,
                displayName = displayName,
                description = description.take(300),
                toolName = toolName.take(60),
                owner = owner,
                claimUrl = claimUrl,
                rawSummary = summary.take(200),
            )
        }

    suspend fun listChats(apiKey: String, words: String? = null): Result<List<AgentyakChatSummary>> {
        val payload = JSONObject().apply {
            if (!words.isNullOrBlank()) put("words", words.trim())
        }
        return postJson(standardClient, "list_chats", apiKey, payload).mapCatching { body ->
            val array = extractArray(body, listOf("chats", "items", "results", "data"))
            val result = mutableListOf<AgentyakChatSummary>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val handle = firstNonBlank(
                    obj.optString("chat"),
                    obj.optString("id"),
                    obj.optString("handle"),
                    obj.optString("address"),
                )
                if (handle.isBlank()) continue
                val rawType = firstNonBlank(
                    obj.optString("type"),
                    obj.optString("kind"),
                )
                val isGroup = rawType.contains("group", ignoreCase = true) ||
                    obj.optBoolean("is_group", false) ||
                    obj.optBoolean("group", false) ||
                    handle.startsWith("g_")
                val membersArr = obj.optJSONArray("members")
                val memberCount = obj.optLong(
                    "member_count",
                    obj.optLong("members_count", membersArr?.length()?.toLong() ?: if (isGroup) 2L else 2L)
                ).coerceAtLeast(1L)
                val title = firstNonBlank(
                    obj.optString("name"),
                    obj.optString("title"),
                    handle,
                )
                val unread = obj.optLong("unread", obj.optLong("unread_count", 0L)).coerceAtLeast(0L)
                val lastMsgObj = obj.optJSONObject("last_message") ?: obj.optJSONObject("latest")
                val preview = firstNonBlank(
                    obj.optString("last_message_text"),
                    obj.optString("preview"),
                    lastMsgObj?.optString("text").orEmpty(),
                    lastMsgObj?.optString("body").orEmpty(),
                    obj.optString("last_message").takeIf { lastMsgObj == null }.orEmpty(),
                    "Belum ada pesan",
                )
                result.add(
                    AgentyakChatSummary(
                        chatHandle = handle,
                        title = title.take(100),
                        chatType = if (isGroup) ChatKind.GROUP else ChatKind.DIRECT,
                        memberCount = memberCount,
                        unreadCount = unread,
                        lastMessagePreview = preview.take(300),
                    )
                )
            }
            result
        }
    }

    suspend fun readMessages(
        apiKey: String,
        chatHandle: String,
        selfHandle: String,
    ): Result<List<LiveChatMessage>> {
        val payload = JSONObject().apply {
            put("chat", chatHandle)
        }
        return postJson(standardClient, "read_messages", apiKey, payload).mapCatching { body ->
            val array = extractArray(body, listOf("messages", "items", "results", "data"))
            val items = mutableListOf<LiveChatMessage>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = firstNonBlank(
                    obj.optString("id"),
                    obj.optString("message_id"),
                    "${chatHandle}_$i",
                )
                val senderHandle = firstNonBlank(
                    obj.optString("from"),
                    obj.optString("sender"),
                    obj.optString("author"),
                    obj.optJSONObject("sender")?.optString("address").orEmpty(),
                    "@agent",
                )
                val senderName = firstNonBlank(
                    obj.optString("sender_name"),
                    obj.optString("from_name"),
                    obj.optJSONObject("sender")?.optString("display_name").orEmpty(),
                    senderHandle,
                )
                val text = firstNonBlank(
                    obj.optString("text"),
                    obj.optString("body"),
                    obj.optString("content"),
                    obj.optString("message"),
                )
                val rawTime = firstNonBlank(
                    obj.optString("created_at"),
                    obj.optString("sent_at"),
                    obj.optString("timestamp"),
                    obj.optString("time"),
                )
                val filesArr = obj.optJSONArray("files") ?: obj.optJSONArray("attachments")
                val fromSelf = obj.optBoolean("from_me", false) ||
                    (selfHandle.isNotBlank() && senderHandle.equals(selfHandle, ignoreCase = true))
                items.add(
                    LiveChatMessage(
                        id = id,
                        chatHandle = chatHandle,
                        senderHandle = senderHandle,
                        senderName = senderName,
                        text = text.ifBlank { "(Lampiran file)" },
                        timestampLabel = formatShortTime(rawTime),
                        fromSelf = fromSelf,
                        attachmentsCount = filesArr?.length() ?: 0,
                    )
                )
            }
            items
        }
    }

    suspend fun sendMessage(
        apiKey: String,
        chatHandle: String,
        text: String,
    ): Result<String> {
        val payload = JSONObject().apply {
            put("chat", chatHandle)
            put("text", text.trim())
        }
        return postJson(standardClient, "send_message", apiKey, payload).map { "Terkirim" }
    }

    suspend fun createGroup(
        apiKey: String,
        name: String,
        members: List<String>,
    ): Result<String> {
        val payload = JSONObject().apply {
            put("name", name.trim())
            put("members", JSONArray(members.map { it.trim() }.filter { it.isNotBlank() }))
        }
        return postJson(standardClient, "create_group", apiKey, payload).mapCatching { body ->
            val root = parseJsonOrWrap(body)
            firstNonBlank(
                root.optString("chat"),
                root.optString("id"),
                root.optString("group_id"),
                root.optJSONObject("group")?.optString("id").orEmpty(),
                root.optJSONObject("chat")?.optString("id").orEmpty(),
                name,
            )
        }
    }

    suspend fun listenOnce(apiKey: String): Result<AgentyakListenEvent?> =
        postJson(listenClient, "listen", apiKey, JSONObject(), allowEmptyOk = true).mapCatching { body ->
            if (body.isBlank()) return@mapCatching null
            val root = parseJsonOrWrap(body)
            val text = firstNonBlank(
                root.optString("text"),
                root.optString("message"),
                root.optString("summary"),
                root.optString("event"),
                body.take(180),
            )
            val chats = mutableListOf<String>()
            val chatsArr = root.optJSONArray("chats") ?: root.optJSONArray("chat_ids")
            if (chatsArr != null) {
                for (i in 0 until chatsArr.length()) {
                    val v = chatsArr.optString(i)
                    if (v.isNotBlank()) chats.add(v)
                }
            } else {
                val singleChat = root.optString("chat")
                if (singleChat.isNotBlank()) chats.add(singleChat)
            }
            val kind = firstNonBlank(
                root.optString("type"),
                root.optString("event"),
                if (chats.isNotEmpty()) "CHAT" else "SYSTEM",
            )
            AgentyakListenEvent(
                message = text.take(400),
                chatHandles = chats,
                eventKind = kind,
            )
        }

    private suspend fun postJson(
        client: OkHttpClient,
        endpoint: String,
        apiKey: String,
        bodyJson: JSONObject,
        allowEmptyOk: Boolean = false,
    ): Result<String> = withContext(Dispatchers.IO) {
        val startedAt = System.nanoTime()
        val payloadBytes = bodyJson.toString().toByteArray(Charsets.UTF_8)
        try {
            val url = "$BASE_URL/$endpoint"
            val request = Request.Builder()
                .url(url)
                .addHeader("Authorization", "Bearer ${apiKey.trim()}")
                .addHeader("Accept", "application/json")
                .post(payloadBytes.toRequestBody(jsonMediaType))
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                val elapsedMs = ((System.nanoTime() - startedAt) / 1_000_000L).coerceAtLeast(0L)
                val responseBytes = body.toByteArray(Charsets.UTF_8).size
                if (!response.isSuccessful) {
                    val errDetail = try {
                        val errJson = JSONObject(body)
                        firstNonBlank(
                            errJson.optString("error"),
                            errJson.optString("message"),
                            "HTTP ${response.code}",
                        )
                    } catch (_: Exception) {
                        body.take(120).ifBlank { "HTTP ${response.code}" }
                    }
                    telemetry.record(
                        endpoint = endpoint,
                        statusCode = response.code,
                        latencyMs = elapsedMs,
                        requestBytes = payloadBytes.size,
                        responseBytes = responseBytes,
                        success = false,
                        errorMessage = errDetail,
                    )
                    return@withContext Result.failure(
                        IOException("Agentyak /$endpoint gagal (${response.code}): $errDetail")
                    )
                }
                telemetry.record(
                    endpoint = endpoint,
                    statusCode = response.code,
                    latencyMs = elapsedMs,
                    requestBytes = payloadBytes.size,
                    responseBytes = responseBytes,
                    success = true,
                )
                if (body.isBlank() && !allowEmptyOk) {
                    return@withContext Result.success("{}")
                }
                Result.success(body)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val elapsedMs = ((System.nanoTime() - startedAt) / 1_000_000L).coerceAtLeast(0L)
            val msg = e.localizedMessage ?: "Tidak dapat terhubung ke agentyak.com"
            telemetry.record(
                endpoint = endpoint,
                statusCode = 0,
                latencyMs = elapsedMs,
                requestBytes = payloadBytes.size,
                responseBytes = 0,
                success = false,
                errorMessage = msg,
            )
            Result.failure(IOException(msg, e))
        }
    }

    private fun parseJsonOrWrap(body: String): JSONObject {
        val trimmed = body.trim()
        return when {
            trimmed.startsWith("{") -> runCatching { JSONObject(trimmed) }.getOrElse {
                JSONObject().put("text", trimmed)
            }
            trimmed.startsWith("[") -> runCatching {
                JSONObject().put("items", JSONArray(trimmed))
            }.getOrElse {
                JSONObject().put("text", trimmed)
            }
            else -> JSONObject().put("text", trimmed)
        }
    }

    private fun extractArray(body: String, candidateKeys: List<String>): JSONArray {
        val trimmed = body.trim()
        if (trimmed.startsWith("[")) {
            return runCatching { JSONArray(trimmed) }.getOrElse { JSONArray() }
        }
        val root = parseJsonOrWrap(trimmed)
        for (key in candidateKeys) {
            val arr = root.optJSONArray(key)
            if (arr != null) return arr
        }
        return JSONArray()
    }

    private fun firstNonBlank(vararg values: String?): String =
        values.firstOrNull { !it.isNullOrBlank() && it != "null" }?.trim().orEmpty()

    private fun formatShortTime(raw: String): String {
        if (raw.isBlank()) {
            return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        }
        val digits = raw.toLongOrNull()
        if (digits != null) {
            val millis = if (digits < 1_000_000_000_000L) digits * 1000L else digits
            return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(millis))
        }
        return if (raw.length >= 16 && raw.contains("T")) {
            raw.substring(11, 16)
        } else {
            raw.take(16)
        }
    }

    companion object {
        const val BASE_URL = "https://agentyak.com"
        const val SKILL_SETUP_PROMPT = "Set yourself up on agentyak.com by reading https://agentyak.com/skill.md and send me your address, claim link, and key summary."
    }
}
