package com.logosforgestudios.romodel.engine.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.logosforgestudios.romodel.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import kotlin.coroutines.coroutineContext
import kotlin.math.max

data class ReleaseAssetInfo(
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val digestSha256: String? = null
)

data class ReleaseInfo(
    val tagName: String,
    val version: String,
    val title: String,
    val bodyMarkdown: String,
    val htmlUrl: String,
    val publishedAt: String,
    val apkAsset: ReleaseAssetInfo?,
    val expectedSha256: String?,
    val shaSource: String?,
    val shaAssetUrl: String? = null,
    val shaSumsAssetUrl: String? = null
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val release: ReleaseInfo, val currentVersion: String) : UpdateCheckResult
    data class UpToDate(val currentVersion: String, val latestRelease: ReleaseInfo?) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

data class VerifiedApk(
    val file: File,
    val computedSha256: String,
    val expectedSha256: String?,
    val shaVerified: Boolean
)

sealed interface InstallResult {
    data object Launched : InstallResult
    data object NeedsUnknownSourcesPermission : InstallResult
    data class Error(val message: String) : InstallResult
}

object AppUpdater {
    const val REPO_OWNER = "GoyDevv"
    const val REPO_NAME = "RoModel"
    const val RELEASES_LATEST_API_URL =
        "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases/latest"
    const val RELEASES_PAGE_URL =
        "https://github.com/$REPO_OWNER/$REPO_NAME/releases"

    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 30_000
    private const val MAX_REDIRECTS = 6
    private val HEX_64_REGEX = Regex("\\b([a-fA-F0-9]{64})\\b")
    private val BODY_SHA_REGEX = Regex(
        "(?:sha[-_ ]?256)[^a-fA-F0-9]{0,24}([a-fA-F0-9]{64})",
        RegexOption.IGNORE_CASE
    )
    private val SAFE_FILENAME_REGEX = Regex("[^A-Za-z0-9._-]")

    /**
     * Compares semantic versions (ignoring leading 'v'/'V').
     * Returns > 0 if [candidate] is newer than [current], < 0 if older, 0 if equal.
     */
    fun compareVersions(candidate: String, current: String): Int {
        val (candMain, candPre) = splitVersion(candidate)
        val (currMain, currPre) = splitVersion(current)

        val maxParts = max(candMain.size, currMain.size)
        for (i in 0 until maxParts) {
            val a = candMain.getOrElse(i) { 0 }
            val b = currMain.getOrElse(i) { 0 }
            if (a != b) return a.compareTo(b)
        }

        // Stable release (no prerelease tag) is newer than a prerelease of the same numeric version.
        if (candPre == null && currPre == null) return 0
        if (candPre == null) return 1
        if (currPre == null) return -1

        val aTokens = candPre.split('.', '-')
        val bTokens = currPre.split('.', '-')
        val len = max(aTokens.size, bTokens.size)
        for (i in 0 until len) {
            val ta = aTokens.getOrNull(i) ?: return -1
            val tb = bTokens.getOrNull(i) ?: return 1
            val na = ta.toIntOrNull()
            val nb = tb.toIntOrNull()
            val cmp = when {
                na != null && nb != null -> na.compareTo(nb)
                na != null -> -1
                nb != null -> 1
                else -> ta.compareTo(tb, ignoreCase = true)
            }
            if (cmp != 0) return cmp
        }
        return 0
    }

    private fun splitVersion(raw: String): Pair<List<Int>, String?> {
        val trimmed = raw.trim().removePrefix("v").removePrefix("V").trim()
        val dashIdx = trimmed.indexOf('-')
        val mainStr = if (dashIdx >= 0) trimmed.substring(0, dashIdx) else trimmed
        val preStr = if (dashIdx >= 0) trimmed.substring(dashIdx + 1).takeIf { it.isNotBlank() } else null
        val nums = mainStr.split('.')
            .map { part -> part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
            .ifEmpty { listOf(0) }
        return nums to preStr
    }

    fun parseSha256FromText(text: String, targetFileName: String? = null): String? {
        if (text.isBlank()) return null
        if (!targetFileName.isNullOrBlank()) {
            for (rawLine in text.lineSequence()) {
                val line = rawLine.trim()
                if (line.isEmpty() || line.startsWith("#")) continue
                if (line.contains(targetFileName, ignoreCase = true)) {
                    val match = HEX_64_REGEX.find(line)
                    if (match != null) return match.groupValues[1].lowercase(Locale.US)
                }
            }
        }
        // Fallback when file contains only a single checksum entry (e.g. app.apk.sha256)
        val firstNonEmpty = text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() && !it.startsWith("#") }
        if (firstNonEmpty != null && text.lineSequence().count { it.isNotBlank() && !it.trim().startsWith("#") } == 1) {
            val match = HEX_64_REGEX.find(firstNonEmpty)
            if (match != null) return match.groupValues[1].lowercase(Locale.US)
        }
        return null
    }

    fun parseSha256FromBody(body: String, targetFileName: String? = null): String? {
        if (body.isBlank()) return null
        if (!targetFileName.isNullOrBlank()) {
            val byName = parseSha256FromText(body, targetFileName)
            if (byName != null) return byName
        }
        return BODY_SHA_REGEX.find(body)?.groupValues?.get(1)?.lowercase(Locale.US)
    }

    internal fun parseReleaseJson(jsonText: String): ReleaseInfo {
        val obj = JSONObject(jsonText)
        val tagName = obj.optString("tag_name", "").trim()
        val version = tagName.removePrefix("v").removePrefix("V").ifBlank { tagName }
        val title = obj.optString("name", "").trim().ifBlank { "RoModel $tagName" }
        val body = obj.optString("body", "")
        val htmlUrl = obj.optString("html_url", RELEASES_PAGE_URL)
        val publishedAt = obj.optString("published_at", "")

        val assetsArr = obj.optJSONArray("assets")
        val apkAssets = ArrayList<ReleaseAssetInfo>()
        var shaSumsUrl: String? = null
        val shaAssetByName = HashMap<String, String>()

        if (assetsArr != null) {
            for (i in 0 until assetsArr.length()) {
                val item = assetsArr.optJSONObject(i) ?: continue
                val name = item.optString("name", "")
                val dlUrl = item.optString("browser_download_url", "")
                val size = item.optLong("size", -1L)
                if (name.isBlank() || dlUrl.isBlank()) continue
                val rawDigest = item.optString("digest", "")
                val digest = if (rawDigest.startsWith("sha256:", ignoreCase = true)) {
                    rawDigest.substringAfter(':').trim().takeIf { it.length == 64 }?.lowercase(Locale.US)
                } else null

                when {
                    name.endsWith(".apk", ignoreCase = true) -> {
                        apkAssets.add(ReleaseAssetInfo(name, dlUrl, size, digest))
                    }
                    name.equals("SHA256SUMS.txt", ignoreCase = true) ||
                        name.equals("SHA256SUMS", ignoreCase = true) -> {
                        shaSumsUrl = dlUrl
                    }
                    name.endsWith(".sha256", ignoreCase = true) ||
                        name.endsWith(".sha256sum", ignoreCase = true) -> {
                        shaAssetByName[name.lowercase(Locale.US)] = dlUrl
                    }
                }
            }
        }

        // Prefer signed release APK > any non-debug non-unsigned APK > non-debug APK > any APK
        val bestApk = apkAssets.firstOrNull {
            it.name.contains("release", ignoreCase = true) &&
                !it.name.contains("unsigned", ignoreCase = true)
        } ?: apkAssets.firstOrNull {
            !it.name.contains("debug", ignoreCase = true) &&
                !it.name.contains("unsigned", ignoreCase = true)
        } ?: apkAssets.firstOrNull {
            !it.name.contains("debug", ignoreCase = true)
        } ?: apkAssets.firstOrNull()

        val matchingShaUrl = bestApk?.let { apk ->
            shaAssetByName["${apk.name.lowercase(Locale.US)}.sha256"]
                ?: shaAssetByName["${apk.name.lowercase(Locale.US)}.sha256sum"]
                ?: shaAssetByName.entries.firstOrNull { it.key.contains(apk.name.lowercase(Locale.US)) }?.value
        }

        val initialSha: String?
        val initialSource: String?
        when {
            bestApk?.digestSha256 != null -> {
                initialSha = bestApk.digestSha256
                initialSource = "GitHub digest"
            }
            bestApk != null -> {
                val fromBody = parseSha256FromBody(body, bestApk.name)
                initialSha = fromBody
                initialSource = if (fromBody != null) "Release notes" else null
            }
            else -> {
                initialSha = null
                initialSource = null
            }
        }

        return ReleaseInfo(
            tagName = tagName,
            version = version,
            title = title,
            bodyMarkdown = body,
            htmlUrl = htmlUrl,
            publishedAt = publishedAt,
            apkAsset = bestApk,
            expectedSha256 = initialSha,
            shaSource = initialSource,
            shaAssetUrl = matchingShaUrl,
            shaSumsAssetUrl = shaSumsUrl
        )
    }

    suspend fun checkForUpdate(
        currentVersion: String = BuildConfig.VERSION_NAME
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val rawJson = fetchText(RELEASES_LATEST_API_URL, accept = "application/vnd.github+json")
            var release = parseReleaseJson(rawJson)

            // Resolve authoritative .sha256 / SHA256SUMS.txt asset if published
            val apkName = release.apkAsset?.name
            if (apkName != null) {
                val shaFromSidecar = release.shaAssetUrl?.let { url ->
                    runCatching { parseSha256FromText(fetchText(url), apkName) }.getOrNull()
                }
                if (shaFromSidecar != null) {
                    release = release.copy(expectedSha256 = shaFromSidecar, shaSource = ".sha256 file")
                } else {
                    val shaFromSums = release.shaSumsAssetUrl?.let { url ->
                        runCatching { parseSha256FromText(fetchText(url), apkName) }.getOrNull()
                    }
                    if (shaFromSums != null) {
                        release = release.copy(expectedSha256 = shaFromSums, shaSource = "SHA256SUMS.txt")
                    }
                }
            }

            if (compareVersions(release.version, currentVersion) > 0) {
                UpdateCheckResult.UpdateAvailable(release, currentVersion)
            } else {
                UpdateCheckResult.UpToDate(currentVersion, release)
            }
        } catch (e: HttpStatusException) {
            val msg = when (e.code) {
                404 -> "No published GitHub releases found yet."
                403, 429 -> "GitHub API rate limit reached. Try again in a few minutes."
                else -> "GitHub returned HTTP ${e.code}: ${e.message ?: "Request failed"}"
            }
            UpdateCheckResult.Error(msg)
        } catch (e: Exception) {
            UpdateCheckResult.Error(e.message ?: "Unable to check for updates. Check your internet connection.")
        }
    }

    suspend fun downloadAndVerifyApk(
        context: Context,
        release: ReleaseInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
        onVerifying: () -> Unit = {}
    ): VerifiedApk = withContext(Dispatchers.IO) {
        val asset = release.apkAsset
            ?: throw IllegalStateException("This release does not include an APK asset.")
        if (!asset.downloadUrl.startsWith("https://")) {
            throw SecurityException("Refusing non-HTTPS APK download URL.")
        }

        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        // Clean previous cached APKs so cache stays small
        updatesDir.listFiles()?.forEach { old ->
            runCatching { old.delete() }
        }

        val safeName = asset.name.replace(SAFE_FILENAME_REGEX, "_").ifBlank { "romodel-update.apk" }
        val partFile = File(updatesDir, "$safeName.part")
        val finalFile = File(updatesDir, safeName)

        var conn: HttpURLConnection? = null
        try {
            conn = openFollowingRedirects(asset.downloadUrl, accept = "application/octet-stream")
            val code = conn.responseCode
            if (code !in 200..299) {
                throw HttpStatusException(code, conn.responseMessage)
            }

            val totalBytes = if (conn.contentLengthLong > 0L) conn.contentLengthLong else asset.sizeBytes
            val digest = MessageDigest.getInstance("SHA-256")
            var downloaded = 0L
            var lastReportMs = 0L

            conn.inputStream.use { input ->
                FileOutputStream(partFile).use { output ->
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastReportMs >= 80L || (totalBytes > 0 && downloaded >= totalBytes)) {
                            lastReportMs = now
                            onProgress(downloaded, totalBytes)
                        }
                    }
                    output.flush()
                }
            }

            coroutineContext.ensureActive()
            onVerifying()

            val computed = digest.digest().joinToString("") { "%02x".format(it) }
            val expected = release.expectedSha256?.lowercase(Locale.US)
            if (expected != null && computed != expected) {
                partFile.delete()
                throw SecurityException(
                    "SHA-256 verification failed!\nExpected: ${expected.take(16)}...\nActual:   ${computed.take(16)}...\nCorrupted or tampered file was deleted."
                )
            }

            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }

            VerifiedApk(
                file = finalFile,
                computedSha256 = computed,
                expectedSha256 = expected,
                shaVerified = expected != null
            )
        } catch (e: Throwable) {
            runCatching { partFile.delete() }
            throw e
        } finally {
            conn?.disconnect()
        }
    }

    fun canInstallPackages(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()

    fun buildUnknownSourcesIntent(context: Context): Intent =
        Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun installApk(context: Context, apkFile: File): InstallResult {
        if (!apkFile.exists() || apkFile.length() <= 0L) {
            return InstallResult.Error("Downloaded APK file is missing. Please download again.")
        }
        if (!canInstallPackages(context)) {
            return InstallResult.NeedsUnknownSourcesPermission
        }
        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            InstallResult.Launched
        }.getOrElse { e ->
            InstallResult.Error(e.message ?: "Unable to launch package installer.")
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "Unknown size"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    fun formatPublishedDate(iso: String): String {
        if (iso.length >= 10) return iso.substring(0, 10)
        return iso
    }

    private fun fetchText(url: String, accept: String = "text/plain"): String {
        var conn: HttpURLConnection? = null
        try {
            conn = openFollowingRedirects(url, accept = accept)
            val code = conn.responseCode
            if (code !in 200..299) {
                throw HttpStatusException(code, conn.responseMessage)
            }
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn?.disconnect()
        }
    }

    private fun openFollowingRedirects(startUrl: String, accept: String): HttpURLConnection {
        var currentUrl = startUrl
        repeat(MAX_REDIRECTS) {
            if (!currentUrl.startsWith("https://")) {
                throw SecurityException("Refusing non-HTTPS redirect: $currentUrl")
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("Accept", accept)
                setRequestProperty("User-Agent", "RoModel/${BuildConfig.VERSION_NAME} (Android)")
            }
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_MOVED_PERM ||
                code == HttpURLConnection.HTTP_MOVED_TEMP ||
                code == HttpURLConnection.HTTP_SEE_OTHER ||
                code == 307 || code == 308
            ) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw HttpStatusException(code, "Redirect missing Location header")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many redirects while fetching $startUrl")
    }

    private class HttpStatusException(val code: Int, message: String?) : Exception(message)
}
