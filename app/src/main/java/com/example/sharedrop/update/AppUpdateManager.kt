package com.example.sharedrop.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.sharedrop.core.FileUtils
import com.example.sharedrop.core.ShareDropLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

data class AppUpdateInfo(
    val tagName: String,
    val versionName: String,
    val title: String,
    val releaseNotes: String,
    val releaseUrl: String,
    val apkDownloadUrl: String?,
    val apkName: String?,
    val apkSizeBytes: Long?,
    val publishedAt: String?
)

sealed interface UpdateCheckState {
    data object Idle : UpdateCheckState
    data object Checking : UpdateCheckState
    data class UpToDate(val currentVersion: String) : UpdateCheckState
    data class UpdateAvailable(val info: AppUpdateInfo) : UpdateCheckState
    data class Error(val message: String) : UpdateCheckState
}

sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState
    data class Downloading(
        val downloadedBytes: Long,
        val totalBytes: Long,
        val percent: Int
    ) : UpdateDownloadState
    data class ReadyToInstall(val apkFile: File) : UpdateDownloadState
    data class Error(val message: String) : UpdateDownloadState
}

enum class InstallResult {
    LAUNCHED,
    PERMISSION_REQUIRED,
    FAILED
}

/**
 * Checks public GitHub Releases for newer RimiWire Send APK versions, downloads the APK
 * directly inside the app with live progress (never sending the user to GitHub),
 * and launches Android's system package installer via FileProvider.
 */
class AppUpdateManager(
    private val owner: String = GITHUB_OWNER,
    private val repo: String = GITHUB_REPO
) {
    private val latestReleaseApiUrl: String
        get() = "https://api.github.com/repos/$owner/$repo/releases/latest"

    private val allowedHostPrefix: String
        get() = "https://github.com/$owner/$repo/"

    suspend fun checkForUpdate(
        currentVersion: String = BuildConfig.VERSION_NAME
    ): Result<AppUpdateInfo?> = withContext(Dispatchers.IO) {
        runCatching {
            val connection = (URL(latestReleaseApiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "RimiWire-Send-Android/$currentVersion")
            }
            try {
                val code = connection.responseCode
                if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                    return@runCatching null
                }
                if (code == HttpURLConnection.HTTP_FORBIDDEN || code == 429) {
                    return@runCatching checkViaWebRedirectFallback(currentVersion)
                }
                if (code !in 200..299) {
                    error("GitHub returned HTTP $code")
                }
                val body = BufferedReader(InputStreamReader(connection.inputStream)).use { it.readText() }
                val json = JSONObject(body)
                if (json.optBoolean("draft", false) || json.optBoolean("prerelease", false)) {
                    return@runCatching null
                }
                val tag = json.optString("tag_name").trim()
                if (tag.isBlank() || !isNewerVersion(tag, currentVersion)) {
                    return@runCatching null
                }
                val releaseUrl = sanitizeUpdateUrl(json.optString("html_url"), allowedHostPrefix)
                    ?: "https://github.com/$owner/$repo/releases/latest"

                var apkUrl: String? = null
                var apkName: String? = null
                var apkSize: Long? = null
                val assets = json.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            val candidateUrl = sanitizeUpdateUrl(
                                asset.optString("browser_download_url"),
                                allowedHostPrefix
                            )
                            if (candidateUrl != null) {
                                apkUrl = candidateUrl
                                apkName = name
                                apkSize = asset.optLong("size", 0L).takeIf { it > 0L }
                                break
                            }
                        }
                    }
                }

                AppUpdateInfo(
                    tagName = tag,
                    versionName = normalizeVersionLabel(tag),
                    title = json.optString("name").ifBlank { "RimiWire Send $tag" },
                    releaseNotes = json.optString("body").trim().ifBlank { "Bug fixes and improvements." },
                    releaseUrl = releaseUrl,
                    apkDownloadUrl = apkUrl,
                    apkName = apkName,
                    apkSizeBytes = apkSize,
                    publishedAt = json.optString("published_at").takeIf { it.isNotBlank() }
                )
            } finally {
                connection.disconnect()
            }
        }.onFailure { e ->
            ShareDropLogger.d(TAG, "Update check skipped/failed: ${e.message}")
        }
    }

    /**
     * Fallback used when api.github.com hits anonymous rate limits (HTTP 403/429) on shared IPs.
     * Follows the non-API /releases/latest redirect to discover the newest tag and APK asset URL.
     */
    private fun checkViaWebRedirectFallback(currentVersion: String): AppUpdateInfo? {
        val webUrl = "https://github.com/$owner/$repo/releases/latest"
        val conn = (URL(webUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "HEAD"
            instanceFollowRedirects = false
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("User-Agent", "RimiWire-Send-Android/$currentVersion")
        }
        return try {
            val code = conn.responseCode
            if (code !in listOf(301, 302, 303, 307, 308)) return null
            val location = conn.getHeaderField("Location") ?: return null
            val tag = location.substringAfterLast("/tag/").substringBefore("?").substringBefore("#").trim()
            if (tag.isBlank() || tag == location || !isNewerVersion(tag, currentVersion)) return null
            val version = normalizeVersionLabel(tag)
            val apkName = "RimiWire-Send-$tag.apk"
            val apkUrl = "https://github.com/$owner/$repo/releases/download/$tag/$apkName"
            AppUpdateInfo(
                tagName = tag,
                versionName = version,
                title = "RimiWire Send $tag",
                releaseNotes = "A new version ($tag) is available on GitHub Releases.",
                releaseUrl = location,
                apkDownloadUrl = sanitizeUpdateUrl(apkUrl, allowedHostPrefix),
                apkName = apkName,
                apkSizeBytes = null,
                publishedAt = null
            )
        } finally {
            conn.disconnect()
        }
    }

    suspend fun fetchReleaseHistory(
        limit: Int = 15
    ): Result<List<AppUpdateInfo>> = withContext(Dispatchers.IO) {
        runCatching {
            val apiUrl = "https://api.github.com/repos/$owner/$repo/releases?per_page=${limit.coerceIn(1, 30)}"
            val connection = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "RimiWire-Send-Android/${BuildConfig.VERSION_NAME}")
            }
            try {
                val code = connection.responseCode
                if (code == HttpURLConnection.HTTP_NOT_FOUND) return@runCatching emptyList()
                if (code !in 200..299) error("GitHub returned HTTP $code")
                val body = BufferedReader(InputStreamReader(connection.inputStream)).use { it.readText() }
                val array = org.json.JSONArray(body)
                val list = mutableListOf<AppUpdateInfo>()
                for (i in 0 until array.length()) {
                    val json = array.optJSONObject(i) ?: continue
                    if (json.optBoolean("draft", false)) continue
                    val tag = json.optString("tag_name").trim()
                    if (tag.isBlank()) continue
                    val releaseUrl = sanitizeUpdateUrl(json.optString("html_url"), allowedHostPrefix)
                        ?: "https://github.com/$owner/$repo/releases"
                    var apkUrl: String? = null
                    var apkName: String? = null
                    var apkSize: Long? = null
                    val assets = json.optJSONArray("assets")
                    if (assets != null) {
                        for (j in 0 until assets.length()) {
                            val asset = assets.optJSONObject(j) ?: continue
                            val name = asset.optString("name")
                            if (name.endsWith(".apk", ignoreCase = true)) {
                                val candidate = sanitizeUpdateUrl(
                                    asset.optString("browser_download_url"),
                                    allowedHostPrefix
                                )
                                if (candidate != null) {
                                    apkUrl = candidate
                                    apkName = name
                                    apkSize = asset.optLong("size", 0L).takeIf { it > 0L }
                                    break
                                }
                            }
                        }
                    }
                    list.add(
                        AppUpdateInfo(
                            tagName = tag,
                            versionName = normalizeVersionLabel(tag),
                            title = json.optString("name").ifBlank { "RimiWire Send $tag" },
                            releaseNotes = json.optString("body").trim().ifBlank { "Bug fixes and improvements." },
                            releaseUrl = releaseUrl,
                            apkDownloadUrl = apkUrl,
                            apkName = apkName,
                            apkSizeBytes = apkSize,
                            publishedAt = json.optString("published_at").takeIf { it.isNotBlank() }
                        )
                    )
                }
                list
            } finally {
                connection.disconnect()
            }
        }
    }

    suspend fun downloadApk(
        context: Context,
        info: AppUpdateInfo,
        onProgress: (UpdateDownloadState.Downloading) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val rawUrl = sanitizeUpdateUrl(info.apkDownloadUrl, allowedHostPrefix)
            ?: return@withContext Result.failure(IllegalStateException("No APK file attached to this release."))

        val updatesDir = File(context.cacheDir, UPDATES_DIR).apply { mkdirs() }
        // Clean up older downloaded APKs / partial files before downloading a fresh copy
        updatesDir.listFiles()?.forEach { runCatching { it.delete() } }

        val safeName = FileUtils.sanitizeFileName(
            info.apkName?.takeIf { it.endsWith(".apk", ignoreCase = true) }
                ?: "RimiWire-Send-${info.versionName}.apk"
        )
        val partFile = File(updatesDir, "$safeName.part")
        val finalFile = File(updatesDir, safeName)

        var connection: HttpURLConnection? = null
        try {
            connection = openHttpsFollowingRedirects(rawUrl, BuildConfig.VERSION_NAME)
            val code = connection.responseCode
            if (code !in 200..299) {
                error("Download failed (HTTP $code)")
            }

            val headerLength = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                connection.contentLengthLong
            } else {
                connection.contentLength.toLong()
            }
            val totalBytes = when {
                headerLength > 0L -> headerLength
                info.apkSizeBytes != null && info.apkSizeBytes > 0L -> info.apkSizeBytes
                else -> -1L
            }

            onProgress(UpdateDownloadState.Downloading(0L, totalBytes, 0))

            var downloaded = 0L
            var lastEmitMs = 0L
            val buffer = ByteArray(DOWNLOAD_BUFFER_BYTES)

            BufferedInputStream(connection.inputStream).use { input ->
                FileOutputStream(partFile).use { output ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastEmitMs >= PROGRESS_EMIT_INTERVAL_MS || (totalBytes > 0L && downloaded >= totalBytes)) {
                            lastEmitMs = now
                            val pct = if (totalBytes > 0L) {
                                ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            } else {
                                0
                            }
                            onProgress(UpdateDownloadState.Downloading(downloaded, totalBytes, pct))
                        }
                    }
                    output.flush()
                }
            }

            if (downloaded <= 0L) {
                error("Downloaded APK file is empty.")
            }
            if (headerLength > 0L && downloaded != headerLength) {
                error("Download was incomplete. Please try again.")
            }
            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }
            onProgress(UpdateDownloadState.Downloading(downloaded, downloaded, 100))
            Result.success(finalFile)
        } catch (ce: CancellationException) {
            runCatching { partFile.delete() }
            throw ce
        } catch (e: Exception) {
            runCatching { partFile.delete() }
            ShareDropLogger.e(TAG, "In-app APK download failed", e)
            Result.failure(e)
        } finally {
            connection?.disconnect()
        }
    }

    private fun openHttpsFollowingRedirects(initialUrl: String, currentVersion: String): HttpURLConnection {
        var currentUrl = initialUrl
        var redirects = 0
        while (redirects < MAX_REDIRECTS) {
            require(currentUrl.startsWith("https://", ignoreCase = true)) {
                "Blocked non-HTTPS update URL"
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = DOWNLOAD_TIMEOUT_MS
                readTimeout = DOWNLOAD_READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/octet-stream")
                setRequestProperty("User-Agent", "RimiWire-Send-Android/$currentVersion")
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                require(!location.isNullOrBlank()) { "Redirect missing Location header" }
                val resolved = URL(URL(currentUrl), location).toString()
                require(resolved.startsWith("https://", ignoreCase = true)) {
                    "Blocked insecure redirect"
                }
                currentUrl = resolved
                redirects++
            } else {
                return conn
            }
        }
        error("Too many redirects while downloading update.")
    }

    fun installApk(context: Context, apkFile: File): InstallResult {
        if (!apkFile.exists() || apkFile.length() <= 0L) {
            return InstallResult.FAILED
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            return runCatching {
                val settingsIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(settingsIntent)
                InstallResult.PERMISSION_REQUIRED
            }.getOrElse {
                ShareDropLogger.e(TAG, "Unable to open install unknown apps settings", it)
                InstallResult.FAILED
            }
        }
        return runCatching {
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, APK_MIME_TYPE)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
            InstallResult.LAUNCHED
        }.getOrElse { e ->
            ShareDropLogger.e(TAG, "Unable to launch package installer", e)
            InstallResult.FAILED
        }
    }

    fun openDownload(context: Context, info: AppUpdateInfo): Boolean {
        val target = sanitizeUpdateUrl(info.apkDownloadUrl, allowedHostPrefix)
            ?: sanitizeUpdateUrl(info.releaseUrl, allowedHostPrefix)
            ?: return false
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(target)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrElse { e ->
            ShareDropLogger.e(TAG, "Unable to open update URL", e)
            false
        }
    }

    companion object {
        private const val TAG = "AppUpdateManager"
        private const val TIMEOUT_MS = 8_000
        private const val DOWNLOAD_TIMEOUT_MS = 15_000
        private const val DOWNLOAD_READ_TIMEOUT_MS = 30_000
        private const val MAX_REDIRECTS = 6
        private const val DOWNLOAD_BUFFER_BYTES = 32 * 1024
        private const val PROGRESS_EMIT_INTERVAL_MS = 80L
        const val UPDATES_DIR = "updates"
        private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
        const val GITHUB_OWNER = "rifat-always"
        const val GITHUB_REPO = "RimiWire-Send"
        private const val DEFAULT_PREFIX = "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/"

        /**
         * Deletes downloaded update APKs that have already been installed (archive versionCode <=
         * currently running versionCode), corrupted APKs, and leftover partial (.part) downloads.
         * Keeps newer APKs that are still waiting to be installed.
         */
        @Suppress("DEPRECATION")
        fun cleanupObsoleteUpdateApks(
            context: Context,
            currentVersionCode: Long = BuildConfig.VERSION_CODE.toLong()
        ): Long {
            val updatesDir = File(context.cacheDir, UPDATES_DIR)
            if (!updatesDir.exists()) return 0L
            val files = updatesDir.listFiles() ?: return 0L
            var freed = 0L
            val pm = context.packageManager
            for (file in files) {
                if (!file.isFile) continue
                val shouldDelete = when {
                    file.name.endsWith(".part", ignoreCase = true) -> true
                    file.name.endsWith(".apk", ignoreCase = true) -> {
                        val archiveInfo = runCatching {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                pm.getPackageArchiveInfo(
                                    file.absolutePath,
                                    PackageManager.PackageInfoFlags.of(0L)
                                )
                            } else {
                                pm.getPackageArchiveInfo(file.absolutePath, 0)
                            }
                        }.getOrNull()
                        if (archiveInfo == null) {
                            true
                        } else if (archiveInfo.packageName == context.packageName) {
                            val archiveCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                                archiveInfo.longVersionCode
                            } else {
                                archiveInfo.versionCode.toLong()
                            }
                            archiveCode <= currentVersionCode
                        } else {
                            false
                        }
                    }
                    else -> false
                }
                if (shouldDelete) {
                    val len = file.length()
                    if (file.delete()) {
                        freed += len
                    }
                }
            }
            if (freed > 0L) {
                ShareDropLogger.d(TAG, "Auto-cleaned ${FileUtils.formatBytes(freed)} of obsolete update files")
            }
            return freed
        }

        fun normalizeVersionLabel(raw: String): String =
            raw.trim().removePrefix("v").removePrefix("V").substringBefore("-").substringBefore("+")

        /**
         * Compares dotted numeric semantic versions (e.g. "v1.0.0" vs "1.0" -> false,
         * "v1.0.1" vs "1.0" -> true, "v1.10" vs "1.2" -> true).
         */
        fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
            val remoteParts = parseNumericParts(remoteTag) ?: return false
            val currentParts = parseNumericParts(currentVersion) ?: return false
            val maxLen = maxOf(remoteParts.size, currentParts.size)
            for (i in 0 until maxLen) {
                val r = remoteParts.getOrElse(i) { 0 }
                val c = currentParts.getOrElse(i) { 0 }
                if (r != c) return r > c
            }
            return false
        }

        private fun parseNumericParts(raw: String): List<Int>? {
            val clean = normalizeVersionLabel(raw)
            if (clean.isBlank()) return null
            val segments = clean.split(".")
            val parsed = segments.map { seg -> seg.toIntOrNull() ?: return null }
            return if (parsed.isEmpty()) null else parsed
        }

        fun sanitizeUpdateUrl(raw: String?, allowedPrefix: String = DEFAULT_PREFIX): String? {
            if (raw.isNullOrBlank()) return null
            val trimmed = raw.trim()
            return if (trimmed.startsWith(allowedPrefix, ignoreCase = true)) trimmed else null
        }
    }
}
