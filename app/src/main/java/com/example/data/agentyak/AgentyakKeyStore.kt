package com.example.data.agentyak

import android.content.Context
import android.content.SharedPreferences

/**
 * Stores Agentyak Bearer API keys strictly on-device in private app preferences,
 * isolated per Firebase Auth UID. Full keys are never written to Firestore or logs.
 */
class AgentyakKeyStore(context: Context) {
    private val prefs: SharedPreferences = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveKey(userId: String, agentId: String, rawKey: String) {
        val cleaned = rawKey.trim()
        if (cleaned.isBlank()) return
        prefs.edit().putString(entryKey(userId, agentId), cleaned).apply()
    }

    fun getKey(userId: String, agentId: String): String? =
        prefs.getString(entryKey(userId, agentId), null)?.takeIf { it.isNotBlank() }

    fun removeKey(userId: String, agentId: String) {
        prefs.edit().remove(entryKey(userId, agentId)).apply()
    }

    fun hasKey(userId: String, agentId: String): Boolean =
        !getKey(userId, agentId).isNullOrBlank()

    fun maskKey(rawKey: String): String {
        val cleaned = rawKey.trim()
        if (cleaned.isEmpty()) return ""
        val suffix = cleaned.takeLast(4.coerceAtMost(cleaned.length))
        return "••••$suffix"
    }

    private fun entryKey(userId: String, agentId: String): String =
        "yak_key_${userId}_${agentId}"

    private companion object {
        const val PREFS_NAME = "yakpulse_device_keys"
    }
}
