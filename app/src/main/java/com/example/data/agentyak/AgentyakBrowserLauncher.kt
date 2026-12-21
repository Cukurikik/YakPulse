package com.example.data.agentyak

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle

/**
 * Opens agentyak.com in Chrome Custom Tabs so Google Sign-In works natively
 * without triggering WebView's 403 disallowed_useragent error.
 */
object AgentyakBrowserLauncher {
    const val DASHBOARD_URL = "https://agentyak.com/me"
    private const val EXTRA_SESSION = "android.support.customtabs.extra.SESSION"
    private const val EXTRA_TOOLBAR_COLOR = "android.support.customtabs.extra.TOOLBAR_COLOR"
    private const val EXTRA_TITLE_VISIBILITY = "android.support.customtabs.extra.TITLE_VISIBILITY"
    private const val OBSIDIAN_TOOLBAR_COLOR = 0xFF0A0E14.toInt()

    fun openDashboard(context: Context): Boolean = openTrustedUrl(context, DASHBOARD_URL)

    fun openClaimLink(context: Context, rawUrl: String): Result<Unit> {
        val trimmed = rawUrl.trim()
        val uri = runCatching { Uri.parse(trimmed) }.getOrNull()
            ?: return Result.failure(IllegalArgumentException("Format tautan tidak valid."))
        val scheme = uri.scheme?.lowercase().orEmpty()
        val host = uri.host?.lowercase().orEmpty()
        if (scheme != "https" || (host != "agentyak.com" && !host.endsWith(".agentyak.com"))) {
            return Result.failure(IllegalArgumentException("Hanya tautan https://agentyak.com yang didukung."))
        }
        return if (openTrustedUrl(context, uri.toString())) {
            Result.success(Unit)
        } else {
            Result.failure(IllegalStateException("Tidak ada browser tersedia untuk membuka tautan."))
        }
    }

    private fun openTrustedUrl(context: Context, url: String): Boolean {
        val uri = Uri.parse(url)
        val customTabIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            val extras = Bundle().apply {
                putBinder(EXTRA_SESSION, null)
                putInt(EXTRA_TOOLBAR_COLOR, OBSIDIAN_TOOLBAR_COLOR)
                putInt(EXTRA_TITLE_VISIBILITY, 1)
            }
            putExtras(extras)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(customTabIntent)
            true
        }.getOrElse {
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                true
            }.getOrDefault(false)
        }
    }
}
