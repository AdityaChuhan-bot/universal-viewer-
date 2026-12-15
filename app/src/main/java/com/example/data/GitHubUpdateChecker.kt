package com.example.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseUpdateInfo(
    val tagName: String,
    val title: String,
    val releaseNotes: String,
    val releaseUrl: String,
    val publishedAt: String,
)

sealed interface UpdateCheckResult {
    data object Idle : UpdateCheckResult
    data object Checking : UpdateCheckResult
    data object Offline : UpdateCheckResult
    data object UpToDate : UpdateCheckResult
    data class UpdateAvailable(val info: ReleaseUpdateInfo) : UpdateCheckResult
    data class Failed(val reason: String) : UpdateCheckResult
}

/**
 * Pure-Kotlin semantic version comparator for GitHub release tags (e.g. "v1.2.0" vs "1.0").
 */
object SemVerComparator {

    fun parseVersionParts(raw: String): List<Int> {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
        if (cleaned.isBlank()) return emptyList()
        return cleaned.split('.').mapNotNull { it.toIntOrNull() }
    }

    fun isNewer(remoteVersion: String, installedVersion: String): Boolean {
        val remote = parseVersionParts(remoteVersion)
        val local = parseVersionParts(installedVersion)
        if (remote.isEmpty() || local.isEmpty()) return false
        val maxLen = maxOf(remote.size, local.size)
        for (i in 0 until maxLen) {
            val r = remote.getOrElse(i) { 0 }
            val l = local.getOrElse(i) { 0 }
            if (r != l) return r > l
        }
        return false
    }

    fun isTrustedReleaseUrl(url: String): Boolean {
        return url.startsWith("https://github.com/AdityaChuhan-bot/universal-viewer-/", ignoreCase = true)
    }
}

/**
 * Optional, lightweight GitHub Releases checker using Android's standard HttpURLConnection.
 * Only makes a single HTTPS GET request when the device is online and the user allows update checks.
 */
object GitHubUpdateChecker {

    private const val LATEST_RELEASE_API =
        "https://api.github.com/repos/AdityaChuhan-bot/universal-viewer-/releases/latest"
    private const val FALLBACK_RELEASES_PAGE =
        "https://github.com/AdityaChuhan-bot/universal-viewer-/releases/latest"

    fun hasValidatedInternet(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    suspend fun checkLatestRelease(
        context: Context,
        installedVersion: String,
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        if (!hasValidatedInternet(context)) {
            return@withContext UpdateCheckResult.Offline
        }

        var conn: HttpURLConnection? = null
        try {
            conn = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6_000
                readTimeout = 6_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "UniversalViewer-Android/$installedVersion")
            }

            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                return@withContext UpdateCheckResult.UpToDate
            }
            if (code !in 200..299) {
                return@withContext UpdateCheckResult.Failed("GitHub returned HTTP $code")
            }

            val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use {
                it.readText()
            }
            parseReleaseJson(body, installedVersion)
        } catch (_: Exception) {
            UpdateCheckResult.Failed("Could not reach GitHub Releases.")
        } finally {
            conn?.disconnect()
        }
    }

    fun parseReleaseJson(rawJson: String, installedVersion: String): UpdateCheckResult {
        return try {
            val json = JSONObject(rawJson)
            if (json.optBoolean("draft", false) || json.optBoolean("prerelease", false)) {
                return UpdateCheckResult.UpToDate
            }
            val tag = json.optString("tag_name").trim()
            if (tag.isBlank() || !SemVerComparator.isNewer(tag, installedVersion)) {
                return UpdateCheckResult.UpToDate
            }
            val rawUrl = json.optString("html_url").trim()
            val safeUrl = if (SemVerComparator.isTrustedReleaseUrl(rawUrl)) rawUrl else FALLBACK_RELEASES_PAGE
            val title = json.optString("name").trim().ifBlank { "Universal Viewer $tag" }
            val notes = json.optString("body").trim()
                .ifBlank { "A newer stable release of Universal Viewer is available on GitHub." }
                .take(480)
            val published = json.optString("published_at").take(10)

            UpdateCheckResult.UpdateAvailable(
                ReleaseUpdateInfo(
                    tagName = tag,
                    title = title,
                    releaseNotes = notes,
                    releaseUrl = safeUrl,
                    publishedAt = published,
                ),
            )
        } catch (_: Exception) {
            UpdateCheckResult.Failed("Malformed release response.")
        }
    }
}
