package com.example.util

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

sealed interface UpdateCheckResult {
    data class UpdateAvailable(
        val latestVersion: String,
        val releaseNotes: String,
        val releaseUrl: String
    ) : UpdateCheckResult

    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

/**
 * Zero-dependency GitHub Releases update checker triggered strictly on user tap.
 */
object UpdateChecker {

    suspend fun checkLatestRelease(currentVersion: String): UpdateCheckResult =
        withContext(Dispatchers.IO) {
            var connection: HttpURLConnection? = null
            try {
                val url = URL(DeveloperInfo.GITHUB_LATEST_RELEASE_API)
                connection = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 5_000
                    readTimeout = 5_000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "Vanishly-Android")
                }

                val code = connection.responseCode
                if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                    return@withContext UpdateCheckResult.UpToDate(currentVersion)
                }
                if (code !in 200..299) {
                    return@withContext UpdateCheckResult.Error(
                        "Unable to check updates right now (HTTP $code)."
                    )
                }

                val body = connection.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                val tagName = json.optString("tag_name").trim()
                val htmlUrl = json.optString("html_url").ifBlank { DeveloperInfo.RELEASES_URL }
                val notes = json.optString("body").trim().take(500)

                if (tagName.isBlank()) {
                    return@withContext UpdateCheckResult.UpToDate(currentVersion)
                }

                if (isNewerVersion(remoteTag = tagName, currentVersion = currentVersion)) {
                    UpdateCheckResult.UpdateAvailable(
                        latestVersion = tagName.removePrefix("v").removePrefix("V"),
                        releaseNotes = notes,
                        releaseUrl = htmlUrl
                    )
                } else {
                    UpdateCheckResult.UpToDate(currentVersion)
                }
            } catch (_: Exception) {
                UpdateCheckResult.Error(
                    "Couldn't reach GitHub. Check your connection and try again."
                )
            } finally {
                runCatching { connection?.disconnect() }
            }
        }

    fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
        val remoteParts = parseVersionParts(remoteTag)
        val currentParts = parseVersionParts(currentVersion)
        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r != c) return r > c
        }
        return false
    }

    private fun parseVersionParts(raw: String): List<Int> {
        val cleaned = raw.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
        return cleaned.split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
    }
}
