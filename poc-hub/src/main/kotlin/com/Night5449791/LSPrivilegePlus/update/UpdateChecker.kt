package com.Night5449791.LSPrivilegePlus.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Reads the newest GitHub release of the project and compares it with the
 * installed build. Only the public release feed is contacted; no data is sent.
 */
object UpdateChecker {
    private const val RELEASES_API =
        "https://api.github.com/repos/Night5449791/LSPrivilegePlus/releases/latest"

    data class Release(
        val tag: String,
        val version: List<Int>,
        val pageUrl: String,
        val apkUrl: String?,
        val notes: String,
    )

    suspend fun latest(): Release? = withContext(Dispatchers.IO) {
        runCatching {
            val connection = (URL(RELEASES_API).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "LSPrivilegePlus")
            }
            try {
                if (connection.responseCode != HttpURLConnection.HTTP_OK) return@runCatching null
                val body = connection.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                val tag = json.optString("tag_name").trim()
                if (tag.isEmpty()) return@runCatching null
                val assets = json.optJSONArray("assets")
                var apkUrl: String? = null
                for (index in 0 until (assets?.length() ?: 0)) {
                    val asset = assets?.optJSONObject(index) ?: continue
                    val name = asset.optString("name")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url")
                        break
                    }
                }
                Release(
                    tag = tag,
                    version = parseVersion(tag),
                    pageUrl = json.optString("html_url"),
                    apkUrl = apkUrl,
                    notes = json.optString("body").trim(),
                )
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }

    /** `v1.3.1` -> [1, 3, 1]; unparsable parts are dropped. */
    fun parseVersion(raw: String): List<Int> = raw
        .removePrefix("v")
        .removePrefix("V")
        .split('.', '-', '+')
        .mapNotNull { part -> part.takeWhile(Char::isDigit).toIntOrNull() }

    fun isNewer(remote: List<Int>, current: List<Int>): Boolean {
        val size = maxOf(remote.size, current.size)
        for (index in 0 until size) {
            val left = remote.getOrElse(index) { 0 }
            val right = current.getOrElse(index) { 0 }
            if (left != right) return left > right
        }
        return false
    }

    fun openRelease(context: Context, release: Release) {
        val target = release.apkUrl ?: release.pageUrl
        if (target.isBlank()) return
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(target))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}
