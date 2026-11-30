package com.example.data.remote

import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.TimeUnit

@Serializable
data class GitHubAsset(
    val name: String = "",
    val size: Long = 0L,
    @SerialName("browser_download_url") val browserDownloadUrl: String = ""
)

@Serializable
data class GitHubRelease(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GitHubAsset> = emptyList()
)

data class AvailableUpdate(
    val versionName: String,
    val releaseNotes: String,
    val downloadUrl: String,
    val isDirectApk: Boolean = false,
    val expectedSizeBytes: Long = 0L
)

object AppUpdateChecker {

    private val ipv4PreferredDns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            return Dns.SYSTEM.lookup(hostname).sortedBy { if (it is Inet4Address) 0 else 1 }
        }
    }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(ipv4PreferredDns)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    suspend fun checkForUpdate(
        githubRepo: String = BuildConfig.GITHUB_REPO,
        currentVersion: String = BuildConfig.VERSION_NAME
    ): AvailableUpdate? = withContext(Dispatchers.IO) {
        val repo = githubRepo.trim()
        if (repo.isEmpty() || !repo.contains("/")) return@withContext null

        try {
            val request = Request.Builder()
                .url("https://api.github.com/repos/$repo/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "ExambroPro-Android")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val rawBody = response.body?.string() ?: return@withContext null
                val release = NetworkModule.json.decodeFromString<GitHubRelease>(rawBody)
                if (release.draft || release.prerelease) return@withContext null

                val remoteVersion = release.tagName.removePrefix("v").removePrefix("V").trim()
                if (remoteVersion.isEmpty()) return@withContext null

                if (compareVersions(remoteVersion, currentVersion) > 0) {
                    val apkAsset = release.assets.firstOrNull {
                        it.name.endsWith(".apk", ignoreCase = true) && it.browserDownloadUrl.isNotBlank()
                    }
                    val targetUrl = apkAsset?.browserDownloadUrl ?: release.htmlUrl
                    if (targetUrl.isBlank()) return@withContext null

                    AvailableUpdate(
                        versionName = remoteVersion,
                        releaseNotes = release.body.trim().ifBlank {
                            "Versi terbaru ExambroPro ($remoteVersion) tersedia untuk dipasang."
                        },
                        downloadUrl = targetUrl,
                        isDirectApk = apkAsset != null,
                        expectedSizeBytes = apkAsset?.size ?: 0L
                    )
                } else {
                    null
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    fun compareVersions(remote: String, current: String): Int {
        val rParts = remote.removePrefix("v").removePrefix("V").split(".").map {
            it.takeWhile { ch -> ch.isDigit() }.toIntOrNull() ?: 0
        }
        val cParts = current.removePrefix("v").removePrefix("V").split(".").map {
            it.takeWhile { ch -> ch.isDigit() }.toIntOrNull() ?: 0
        }
        val maxLen = maxOf(rParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val c = cParts.getOrElse(i) { 0 }
            if (r != c) return r.compareTo(c)
        }
        return 0
    }
}
