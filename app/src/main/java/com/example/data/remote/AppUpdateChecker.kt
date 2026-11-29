package com.example.data.remote

import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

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

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private val downloadClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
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

    suspend fun downloadApk(
        downloadUrl: String,
        targetDir: File,
        versionName: String,
        expectedSizeBytes: Long = 0L,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): File = withContext(Dispatchers.IO) {
        if (!targetDir.exists()) {
            targetDir.mkdirs()
        }
        // Clean previous cached APKs/partial files
        targetDir.listFiles()?.forEach { oldFile ->
            if (oldFile.isFile) oldFile.delete()
        }

        val safeVersion = versionName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val partFile = File(targetDir, "ExambroPro-$safeVersion.apk.part")
        val finalFile = File(targetDir, "ExambroPro-$safeVersion.apk")

        val request = Request.Builder()
            .url(downloadUrl)
            .header("User-Agent", "ExambroPro-Android")
            .build()

        downloadClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Gagal mengunduh pembaruan (HTTP ${response.code}).")
            }
            val body = response.body ?: throw IOException("Berkas APK kosong dari server.")
            val contentLength = body.contentLength().takeIf { it > 0L } ?: expectedSizeBytes
            var downloaded = 0L
            var lastEmitTimeMs = 0L
            var firstTwoBytesRead = 0
            val header = ByteArray(2)

            body.byteStream().use { input ->
                FileOutputStream(partFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break

                        if (firstTwoBytesRead < 2) {
                            val needed = 2 - firstTwoBytesRead
                            val copyLen = minOf(needed, read)
                            System.arraycopy(buffer, 0, header, firstTwoBytesRead, copyLen)
                            firstTwoBytesRead += copyLen
                        }

                        output.write(buffer, 0, read)
                        downloaded += read

                        val now = System.currentTimeMillis()
                        if (now - lastEmitTimeMs >= 100L) {
                            lastEmitTimeMs = now
                            onProgress(downloaded, contentLength)
                        }
                    }
                    output.flush()
                }
            }

            if (downloaded <= 0L || firstTwoBytesRead < 2 || header[0] != 0x50.toByte() || header[1] != 0x4B.toByte()) {
                partFile.delete()
                throw IOException("File yang diunduh bukan berkas APK yang valid (periksa koneksi atau Wi-Fi).")
            }

            onProgress(downloaded, contentLength.coerceAtLeast(downloaded))

            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }
            finalFile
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
