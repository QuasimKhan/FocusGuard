package com.focusguard.app

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseUpdate(
    val latestTag: String,
    val releaseNotes: String,
    val downloadUrl: String
)

sealed class UpdateCheckResult {
    data class UpdateAvailable(val update: ReleaseUpdate) : UpdateCheckResult()
    data class UpToDate(val currentVersion: String) : UpdateCheckResult()
    data class Error(val reason: String) : UpdateCheckResult()
}

object UpdateChecker {
    private const val LATEST_RELEASE_API_URL = "https://api.github.com/repos/quasimkhan/FocusGuard/releases/latest"
    private const val PREF_NAME = "focus_guard_updates"
    private const val KEY_LAST_CHECK_MS = "last_update_check_ms"
    private const val KEY_CACHED_TAG = "cached_update_tag"
    private const val KEY_CACHED_NOTES = "cached_update_notes"
    private const val KEY_CACHED_URL = "cached_update_url"
    private const val CHECK_INTERVAL_MS = 15 * 60_000L

    private val releaseApkRegex = Regex(
        """^https://github\.com/quasimkhan/focusguard/releases/download/[^/?#]+/[^/?#]+\.apk$""",
        RegexOption.IGNORE_CASE
    )
    private val ignoredApkTokens = listOf("debug", "unsigned", "androidtest")

    fun getInstalledVersion(context: Context): String = runCatching {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0.0"
    }.getOrDefault("1.0.0")

    fun shouldAutoCheck(context: Context, nowMs: Long = System.currentTimeMillis()): Boolean {
        val last = prefs(context).getLong(KEY_LAST_CHECK_MS, 0L)
        return last <= 0L || nowMs < last || nowMs - last >= CHECK_INTERVAL_MS
    }

    /** Returns the persisted mandatory update if it is still newer than [installedVersion]; clears otherwise. */
    fun getPendingUpdate(
        context: Context,
        installedVersion: String = getInstalledVersion(context)
    ): ReleaseUpdate? {
        val p = prefs(context)
        val tag = p.getString(KEY_CACHED_TAG, null)?.trim().orEmpty()
        val url = p.getString(KEY_CACHED_URL, null)?.trim().orEmpty()
        if (tag.isBlank() || url.isBlank()) return null
        if (!isValidReleaseApkUrl(url) || !isNewerVersion(tag, installedVersion)) {
            clearPendingUpdate(context)
            return null
        }
        val notes = p.getString(KEY_CACHED_NOTES, null)
            ?.takeIf { it.isNotBlank() }
            ?: defaultNotes(tag)
        return ReleaseUpdate(tag, notes, url)
    }

    fun cachePendingUpdate(context: Context, update: ReleaseUpdate) {
        if (!isValidReleaseApkUrl(update.downloadUrl)) return
        prefs(context).edit()
            .putString(KEY_CACHED_TAG, update.latestTag)
            .putString(KEY_CACHED_NOTES, update.releaseNotes)
            .putString(KEY_CACHED_URL, update.downloadUrl)
            .apply()
    }

    fun clearPendingUpdate(context: Context) {
        prefs(context).edit()
            .remove(KEY_CACHED_TAG)
            .remove(KEY_CACHED_NOTES)
            .remove(KEY_CACHED_URL)
            .apply()
    }

    suspend fun checkForUpdate(
        context: Context,
        force: Boolean = false,
        installedVersion: String = getInstalledVersion(context)
    ): UpdateCheckResult {
        val cached = getPendingUpdate(context, installedVersion)
        if (!force && !shouldAutoCheck(context)) {
            return if (cached != null) UpdateCheckResult.UpdateAvailable(cached)
            else UpdateCheckResult.UpToDate(installedVersion)
        }

        return withContext(Dispatchers.IO) {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(LATEST_RELEASE_API_URL).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = true
                    connectTimeout = 6000
                    readTimeout = 6000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "FocusGuard-Android")
                }

                val code = conn.responseCode
                if (code == 404) {
                    markChecked(context)
                    return@withContext cached?.let { UpdateCheckResult.UpdateAvailable(it) }
                        ?: UpdateCheckResult.Error("No public release found")
                }
                if (code != 200) {
                    return@withContext cached?.let { UpdateCheckResult.UpdateAvailable(it) }
                        ?: UpdateCheckResult.Error("GitHub returned HTTP $code")
                }

                val body = conn.inputStream.bufferedReader().use { it.readText() }
                markChecked(context)
                val parsed = parseLatestRelease(body, installedVersion)
                when (parsed) {
                    is UpdateCheckResult.UpdateAvailable -> cachePendingUpdate(context, parsed.update)
                    is UpdateCheckResult.UpToDate -> clearPendingUpdate(context)
                    is UpdateCheckResult.Error -> Unit
                }
                if (parsed is UpdateCheckResult.Error && cached != null) {
                    UpdateCheckResult.UpdateAvailable(cached)
                } else {
                    parsed
                }
            } catch (_: Exception) {
                cached?.let { UpdateCheckResult.UpdateAvailable(it) }
                    ?: UpdateCheckResult.Error("Unable to reach GitHub (check internet connection)")
            } finally {
                conn?.disconnect()
            }
        }
    }

    internal fun parseLatestRelease(jsonBody: String, installedVersion: String): UpdateCheckResult {
        val obj = runCatching { JSONObject(jsonBody) }.getOrNull()
            ?: return UpdateCheckResult.Error("Invalid release response")
        if (obj.optBoolean("draft", false) || obj.optBoolean("prerelease", false)) {
            return UpdateCheckResult.UpToDate(installedVersion)
        }
        val tagName = obj.optString("tag_name", "").trim()
        if (tagName.isBlank()) return UpdateCheckResult.Error("Missing release version tag")
        if (!isNewerVersion(tagName, installedVersion)) {
            return UpdateCheckResult.UpToDate(installedVersion)
        }
        val assets = obj.optJSONArray("assets")
        var apkUrl: String? = null
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val url = asset.optString("browser_download_url", "").trim()
                if (isValidReleaseApkUrl(url)) {
                    apkUrl = url
                    break
                }
            }
        }
        val resolvedUrl = apkUrl
            ?: return UpdateCheckResult.Error("No release APK found for $tagName")
        val notes = obj.optString("body", "").trim().ifBlank { defaultNotes(tagName) }
        return UpdateCheckResult.UpdateAvailable(
            ReleaseUpdate(
                latestTag = tagName,
                releaseNotes = notes,
                downloadUrl = resolvedUrl
            )
        )
    }

    internal fun isValidReleaseApkUrl(url: String): Boolean {
        if (!releaseApkRegex.matches(url)) return false
        val fileName = url.substringAfterLast('/').lowercase()
        return ignoredApkTokens.none { token -> token in fileName }
    }

    internal fun isNewerVersion(remoteTag: String, localVersion: String): Boolean {
        val remoteParts = versionParts(remoteTag)
        val localParts = versionParts(localVersion)
        val maxLen = maxOf(remoteParts.size, localParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val l = localParts.getOrElse(i) { 0 }
            if (r > l) return true
            if (r < l) return false
        }
        return false
    }

    private fun versionParts(raw: String): List<Int> =
        raw.trim().trimStart('v', 'V').substringBefore('-').substringBefore('+')
            .split('.').map { it.toIntOrNull() ?: 0 }

    private fun defaultNotes(tagName: String) =
        "A required update ($tagName) is available on GitHub. Please update to continue using FocusGuard."

    private fun markChecked(context: Context) {
        prefs(context).edit().putLong(KEY_LAST_CHECK_MS, System.currentTimeMillis()).apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
}
