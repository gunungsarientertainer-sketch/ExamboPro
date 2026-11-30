package com.example.data.remote

import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.ConnectionPool
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.ResponseBody
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.net.Inet4Address
import java.net.InetAddress
import java.nio.ByteBuffer
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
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

    private const val BUFFER_SIZE = 128 * 1024
    private const val PARALLEL_CONNECTIONS = 4
    private const val MULTI_CONNECTION_MIN_BYTES = 2L * 1024L * 1024L
    private const val PROGRESS_EMIT_INTERVAL_NS = 200_000_000L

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

    private val downloadClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(ipv4PreferredDns)
            .protocols(listOf(Protocol.HTTP_1_1))
            .connectionPool(ConnectionPool(8, 2, TimeUnit.MINUTES))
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
        onProgress: (downloadedBytes: Long, totalBytes: Long, bytesPerSecond: Long) -> Unit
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

        try {
            val probeRequest = Request.Builder()
                .url(downloadUrl)
                .header("User-Agent", "ExambroPro-Android")
                .header("Accept-Encoding", "identity")
                .header("Range", "bytes=0-0")
                .build()

            var handled = false
            var resolvedUrl = downloadUrl
            var totalBytesForParallel = -1L

            downloadClient.newCall(probeRequest).execute().use { response ->
                when (response.code) {
                    206 -> {
                        val contentRangeTotal = parseTotalFromContentRange(response.header("Content-Range"))
                        val resolvedTotal = contentRangeTotal ?: expectedSizeBytes.takeIf { it > 0L } ?: -1L
                        resolvedUrl = response.request.url.toString()
                        if (resolvedTotal >= MULTI_CONNECTION_MIN_BYTES) {
                            totalBytesForParallel = resolvedTotal
                        }
                    }
                    200 -> {
                        val body = response.body ?: throw IOException("Berkas APK kosong dari server.")
                        val contentLength = body.contentLength().takeIf { it > 0L } ?: expectedSizeBytes
                        streamSingleBody(
                            body = body,
                            partFile = partFile,
                            totalBytes = contentLength,
                            onProgress = onProgress
                        )
                        handled = true
                    }
                    in 400..499 -> {
                        // Some proxies reject Range probes; fallback below to plain GET
                        if (response.code != 416 && response.code != 400 && response.code != 405) {
                            throw IOException("Gagal mengunduh pembaruan (HTTP ${response.code}).")
                        }
                    }
                    else -> {
                        throw IOException("Gagal mengunduh pembaruan (HTTP ${response.code}).")
                    }
                }
            }

            if (!handled) {
                if (totalBytesForParallel >= MULTI_CONNECTION_MIN_BYTES) {
                    downloadInParallelChunks(
                        primaryUrl = resolvedUrl,
                        fallbackUrl = downloadUrl,
                        partFile = partFile,
                        totalBytes = totalBytesForParallel,
                        onProgress = onProgress
                    )
                } else {
                    downloadSingleStream(
                        downloadUrl = downloadUrl,
                        partFile = partFile,
                        expectedSizeBytes = expectedSizeBytes,
                        onProgress = onProgress
                    )
                }
            }

            if (!hasValidApkHeader(partFile)) {
                partFile.delete()
                throw IOException("File yang diunduh bukan berkas APK yang valid (periksa koneksi atau Wi-Fi).")
            }

            val finalSize = partFile.length()
            val finalTotal = maxOf(finalSize, expectedSizeBytes, totalBytesForParallel)
            onProgress(finalSize, finalTotal, 0L)

            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }
            finalFile
        } catch (t: Throwable) {
            partFile.delete()
            throw t
        }
    }

    private suspend fun downloadSingleStream(
        downloadUrl: String,
        partFile: File,
        expectedSizeBytes: Long,
        onProgress: (downloadedBytes: Long, totalBytes: Long, bytesPerSecond: Long) -> Unit
    ) {
        val request = Request.Builder()
            .url(downloadUrl)
            .header("User-Agent", "ExambroPro-Android")
            .header("Accept-Encoding", "identity")
            .build()

        downloadClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Gagal mengunduh pembaruan (HTTP ${response.code}).")
            }
            val body = response.body ?: throw IOException("Berkas APK kosong dari server.")
            val contentLength = body.contentLength().takeIf { it > 0L } ?: expectedSizeBytes
            streamSingleBody(
                body = body,
                partFile = partFile,
                totalBytes = contentLength,
                onProgress = onProgress
            )
        }
    }

    private suspend fun streamSingleBody(
        body: ResponseBody,
        partFile: File,
        totalBytes: Long,
        onProgress: (downloadedBytes: Long, totalBytes: Long, bytesPerSecond: Long) -> Unit
    ) {
        val tracker = ProgressTracker(totalBytes = totalBytes, onProgress = onProgress)
        body.byteStream().use { input ->
            BufferedOutputStream(FileOutputStream(partFile), BUFFER_SIZE).use { output ->
                val buffer = ByteArray(BUFFER_SIZE)
                while (true) {
                    coroutineContext.ensureActive()
                    val read = input.read(buffer)
                    if (read == -1) break
                    output.write(buffer, 0, read)
                    tracker.addBytes(read.toLong())
                }
                output.flush()
            }
        }
        tracker.emitFinal()
    }

    private suspend fun downloadInParallelChunks(
        primaryUrl: String,
        fallbackUrl: String,
        partFile: File,
        totalBytes: Long,
        onProgress: (downloadedBytes: Long, totalBytes: Long, bytesPerSecond: Long) -> Unit
    ) {
        RandomAccessFile(partFile, "rw").use { raf ->
            raf.setLength(totalBytes)
        }

        val chunkCount = PARALLEL_CONNECTIONS
        val chunkSize = totalBytes / chunkCount
        val ranges = (0 until chunkCount).map { index ->
            val start = index * chunkSize
            val end = if (index == chunkCount - 1) totalBytes - 1L else ((index + 1) * chunkSize) - 1L
            start to end
        }

        val tracker = ProgressTracker(totalBytes = totalBytes, onProgress = onProgress)
        coroutineScope {
            ranges.map { (start, end) ->
                async(Dispatchers.IO) {
                    downloadChunkRange(
                        primaryUrl = primaryUrl,
                        fallbackUrl = fallbackUrl,
                        partFile = partFile,
                        rangeStart = start,
                        rangeEnd = end,
                        tracker = tracker
                    )
                }
            }.awaitAll()
        }
        tracker.emitFinal()
    }

    private suspend fun downloadChunkRange(
        primaryUrl: String,
        fallbackUrl: String,
        partFile: File,
        rangeStart: Long,
        rangeEnd: Long,
        tracker: ProgressTracker
    ) {
        var currentOffset = rangeStart
        var activeUrl = primaryUrl
        var attempts = 0
        val maxAttempts = 3

        while (currentOffset <= rangeEnd) {
            coroutineContext.ensureActive()
            attempts++
            try {
                val request = Request.Builder()
                    .url(activeUrl)
                    .header("User-Agent", "ExambroPro-Android")
                    .header("Accept-Encoding", "identity")
                    .header("Range", "bytes=$currentOffset-$rangeEnd")
                    .build()

                downloadClient.newCall(request).execute().use { response ->
                    if (response.code == 403 || response.code == 410) {
                        if (activeUrl != fallbackUrl) {
                            activeUrl = fallbackUrl
                            throw IOException("Signed asset URL expired, retrying via main release URL")
                        }
                    }
                    if (response.code != 206) {
                        throw IOException("Server gagal melayani unduhan paralel (HTTP ${response.code}).")
                    }
                    val body = response.body ?: throw IOException("Potongan berkas APK kosong.")
                    val expectedChunkBytes = (rangeEnd - currentOffset) + 1L
                    var writtenThisAttempt = 0L

                    body.byteStream().use { input ->
                        RandomAccessFile(partFile, "rw").channel.use { channel ->
                            val buffer = ByteArray(BUFFER_SIZE)
                            while (writtenThisAttempt < expectedChunkBytes) {
                                coroutineContext.ensureActive()
                                val maxToRead = minOf(buffer.size.toLong(), expectedChunkBytes - writtenThisAttempt).toInt()
                                val read = input.read(buffer, 0, maxToRead)
                                if (read == -1) break

                                val byteBuffer = ByteBuffer.wrap(buffer, 0, read)
                                var pos = currentOffset
                                while (byteBuffer.hasRemaining()) {
                                    pos += channel.write(byteBuffer, pos)
                                }
                                currentOffset += read
                                writtenThisAttempt += read
                                tracker.addBytes(read.toLong())
                            }
                        }
                    }

                    if (currentOffset <= rangeEnd) {
                        throw IOException("Koneksi terpotong sebelum potongan selesai.")
                    }
                }
            } catch (e: IOException) {
                if (attempts >= maxAttempts) throw e
            }
        }
    }

    private fun parseTotalFromContentRange(header: String?): Long? {
        if (header.isNullOrBlank()) return null
        val slashIndex = header.lastIndexOf('/')
        if (slashIndex == -1 || slashIndex == header.lastIndex) return null
        val totalPart = header.substring(slashIndex + 1).trim()
        if (totalPart == "*") return null
        return totalPart.toLongOrNull()?.takeIf { it > 0L }
    }

    private fun hasValidApkHeader(file: File): Boolean {
        if (!file.exists() || file.length() < 2L) return false
        val header = ByteArray(2)
        val read = FileInputStream(file).use { it.read(header) }
        return read == 2 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte()
    }

    private class ProgressTracker(
        private val totalBytes: Long,
        private val onProgress: (downloadedBytes: Long, totalBytes: Long, bytesPerSecond: Long) -> Unit
    ) {
        private val downloaded = AtomicLong(0L)
        private val lock = Any()
        private val startNs = System.nanoTime()
        private var lastEmitNs = startNs
        private var lastSpeedSampleNs = startNs
        private var lastSpeedSampleBytes = 0L
        private var smoothedSpeedBps = 0L

        fun addBytes(delta: Long) {
            if (delta <= 0L) return
            val totalNow = downloaded.addAndGet(delta)
            val nowNs = System.nanoTime()
            if (nowNs - lastEmitNs < PROGRESS_EMIT_INTERVAL_NS) return

            val speedToEmit: Long
            synchronized(lock) {
                if (nowNs - lastEmitNs < PROGRESS_EMIT_INTERVAL_NS) return
                lastEmitNs = nowNs

                val sampleElapsedNs = nowNs - lastSpeedSampleNs
                if (sampleElapsedNs >= 400_000_000L) {
                    val sampleBytes = totalNow - lastSpeedSampleBytes
                    val instantBps = ((sampleBytes.toDouble() / sampleElapsedNs.toDouble()) * 1_000_000_000.0).toLong()
                    smoothedSpeedBps = if (smoothedSpeedBps == 0L) {
                        instantBps
                    } else {
                        ((smoothedSpeedBps * 6L) + (instantBps * 4L)) / 10L
                    }
                    lastSpeedSampleNs = nowNs
                    lastSpeedSampleBytes = totalNow
                } else if (smoothedSpeedBps == 0L) {
                    val totalElapsedNs = (nowNs - startNs).coerceAtLeast(1L)
                    smoothedSpeedBps = ((totalNow.toDouble() / totalElapsedNs.toDouble()) * 1_000_000_000.0).toLong()
                }
                speedToEmit = smoothedSpeedBps
            }

            onProgress(totalNow, totalBytes, speedToEmit)
        }

        fun emitFinal() {
            val totalNow = downloaded.get()
            val totalElapsedNs = (System.nanoTime() - startNs).coerceAtLeast(1L)
            val avgSpeed = ((totalNow.toDouble() / totalElapsedNs.toDouble()) * 1_000_000_000.0).toLong()
            val finalSpeed = if (smoothedSpeedBps > 0L) smoothedSpeedBps else avgSpeed
            onProgress(totalNow, totalBytes.coerceAtLeast(totalNow), finalSpeed)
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
