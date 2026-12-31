package com.example.sharedrop.core

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.example.sharedrop.domain.FileCategory
import com.example.sharedrop.domain.SharedFileItem
import com.example.sharedrop.domain.StorageSummary
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID

object FileUtils {

    private val INVALID_CHARS_REGEX = Regex("""[\\/:*?"<>|\u0000-\u001F]""")
    private const val BUFFER_SIZE = 64 * 1024 // 64 KB bounded buffer

    const val PUBLIC_SUBFOLDER = "ShareDrop"

    fun receivedDir(context: Context): File {
        val dir = File(context.filesDir, "received")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    /**
     * Human-readable destination folder shown in UI so users immediately know
     * where received files appear in Gallery / File Manager.
     */
    fun publicFolderLabel(fileName: String, mimeType: String?): String {
        val resolvedMime = mimeType?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
            ?: guessMimeType(fileName)
        return when {
            resolvedMime.startsWith("image/") -> "Gallery • Pictures/$PUBLIC_SUBFOLDER"
            resolvedMime.startsWith("video/") -> "Gallery • Movies/$PUBLIC_SUBFOLDER"
            resolvedMime.startsWith("audio/") -> "Music/$PUBLIC_SUBFOLDER"
            else -> "Downloads/$PUBLIC_SUBFOLDER"
        }
    }

    /**
     * Moves a verified temporary file into public shared storage on Android 10+ (zero permissions)
     * so photos/videos appear immediately in Gallery and other files appear in Downloads/ShareDrop.
     * Falls back cleanly to internal RimiWire Send storage on older Android or if MediaStore rejects a MIME.
     */
    data class SavedFileResult(
        val displayName: String,
        val uriString: String,
        val folderLabel: String,
        val localPath: String? = null
    )

    fun saveReceivedFile(
        context: Context,
        tempFile: File,
        safeName: String,
        mimeType: String?,
        customFolderUri: String? = null,
        customFolderLabel: String? = null
    ): SavedFileResult {
        val resolvedMime = mimeType?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
            ?: guessMimeType(safeName)

        // 0. If the user configured a custom save folder via SAF, write there first
        if (!customFolderUri.isNullOrBlank()) {
            val savedToCustom = runCatching {
                saveIntoSafTree(
                    context = context,
                    treeUri = Uri.parse(customFolderUri),
                    tempFile = tempFile,
                    displayName = safeName,
                    mimeType = resolvedMime,
                    folderLabel = customFolderLabel ?: "Custom folder"
                )
            }.getOrNull()
            if (savedToCustom != null) {
                tempFile.delete()
                return savedToCustom
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val primaryCollection = when {
                resolvedMime.startsWith("image/") ->
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_PICTURES}/$PUBLIC_SUBFOLDER"
                resolvedMime.startsWith("video/") ->
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_MOVIES}/$PUBLIC_SUBFOLDER"
                resolvedMime.startsWith("audio/") ->
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_MUSIC}/$PUBLIC_SUBFOLDER"
                else ->
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_DOWNLOADS}/$PUBLIC_SUBFOLDER"
            }

            val candidates = if (primaryCollection.first == MediaStore.Downloads.EXTERNAL_CONTENT_URI) {
                listOf(primaryCollection to "Downloads/$PUBLIC_SUBFOLDER")
            } else {
                listOf(
                    primaryCollection to publicFolderLabel(safeName, resolvedMime),
                    (MediaStore.Downloads.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_DOWNLOADS}/$PUBLIC_SUBFOLDER") to
                        "Downloads/$PUBLIC_SUBFOLDER"
                )
            }

            for ((collectionAndPath, folderLabel) in candidates) {
                val (collectionUri, relPath) = collectionAndPath
                val inserted = runCatching {
                    insertIntoMediaStore(
                        resolver = context.contentResolver,
                        collectionUri = collectionUri,
                        relativePath = relPath,
                        tempFile = tempFile,
                        displayName = safeName,
                        mimeType = resolvedMime
                    )
                }.getOrNull()
                if (inserted != null) {
                    tempFile.delete()
                    return inserted.copy(folderLabel = folderLabel)
                }
            }
        }

        // Fallback: app-private received folder (always accessible inside RimiWire Send's Files tab)
        val receiveDir = receivedDir(context)
        val destFile = resolveConfinedFile(receiveDir, safeName)
        if (!tempFile.renameTo(destFile)) {
            tempFile.copyTo(destFile, overwrite = true)
            tempFile.delete()
        }
        return SavedFileResult(
            displayName = destFile.name,
            uriString = destFile.toURI().toString(),
            folderLabel = "RimiWire Send app storage",
            localPath = destFile.absolutePath
        )
    }

    private fun insertIntoMediaStore(
        resolver: ContentResolver,
        collectionUri: Uri,
        relativePath: String,
        tempFile: File,
        displayName: String,
        mimeType: String
    ): SavedFileResult? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collectionUri, values) ?: return null
        return try {
            val out = resolver.openOutputStream(uri) ?: error("Unable to open MediaStore stream")
            out.use { outputStream ->
                tempFile.inputStream().use { inputStream ->
                    inputStream.copyTo(outputStream, BUFFER_SIZE)
                }
            }
            val finalize = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            resolver.update(uri, finalize, null, null)
            var savedName = displayName
            runCatching {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0 && !c.isNull(idx)) savedName = c.getString(idx)
                    }
                }
            }
            SavedFileResult(
                displayName = savedName,
                uriString = uri.toString(),
                folderLabel = relativePath,
                localPath = null
            )
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
    }

    private fun saveIntoSafTree(
        context: Context,
        treeUri: Uri,
        tempFile: File,
        displayName: String,
        mimeType: String,
        folderLabel: String
    ): SavedFileResult? {
        val resolver = context.contentResolver
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
        val createdUri = DocumentsContract.createDocument(resolver, parentUri, mimeType, displayName)
            ?: return null
        return try {
            val out = resolver.openOutputStream(createdUri) ?: error("Unable to open custom folder stream")
            out.use { outputStream ->
                tempFile.inputStream().use { inputStream ->
                    inputStream.copyTo(outputStream, BUFFER_SIZE)
                }
            }
            SavedFileResult(
                displayName = displayName,
                uriString = createdUri.toString(),
                folderLabel = folderLabel,
                localPath = null
            )
        } catch (e: Exception) {
            runCatching { DocumentsContract.deleteDocument(resolver, createdUri) }
            throw e
        }
    }

    fun resolveTreeFolderLabel(context: Context, treeUri: Uri): String {
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
        if (rootDocId != null) {
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
            val queried = runCatching {
                context.contentResolver.query(
                    docUri,
                    arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                        if (idx >= 0 && !cursor.isNull(idx)) cursor.getString(idx) else null
                    } else null
                }
            }.getOrNull()
            if (!queried.isNullOrBlank()) return queried
        }
        return treeUri.lastPathSegment?.substringAfterLast(':')?.ifBlank { "Custom folder" } ?: "Custom folder"
    }

    /**
     * Computes bytes occupied by RimiWire Send temporary cache files (staged APKs, zipped folders,
     * downloaded in-app update APKs, and incomplete .part resume files).
     */
    fun tempCacheBytes(context: Context): Long {
        var total = 0L
        val sharedCache = File(context.cacheDir, "shared_cache")
        if (sharedCache.exists()) {
            total += sharedCache.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }
        val updatesCache = File(context.cacheDir, "updates")
        if (updatesCache.exists()) {
            total += updatesCache.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }
        val resumeDir = File(receivedDir(context), ".resume")
        if (resumeDir.exists()) {
            total += resumeDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }
        return total
    }

    /**
     * Deletes temporary staged APKs, folder ZIP archives, downloaded in-app update APKs,
     * and partial resume files. Never deletes received user files or transfer history.
     */
    fun clearTempCache(context: Context): Long {
        var freed = 0L
        val sharedCache = File(context.cacheDir, "shared_cache")
        if (sharedCache.exists()) {
            sharedCache.walkTopDown().filter { it.isFile }.forEach { file ->
                val len = file.length()
                if (file.delete()) freed += len
            }
        }
        val updatesCache = File(context.cacheDir, "updates")
        if (updatesCache.exists()) {
            updatesCache.walkTopDown().filter { it.isFile }.forEach { file ->
                val len = file.length()
                if (file.delete()) freed += len
            }
        }
        val resumeDir = File(receivedDir(context), ".resume")
        if (resumeDir.exists()) {
            resumeDir.walkTopDown().filter { it.isFile }.forEach { file ->
                val len = file.length()
                if (file.delete()) freed += len
            }
        }
        return freed
    }

    /**
     * Sanitizes an untrusted filename from peers or browsers, blocking path traversal.
     */
    fun sanitizeFileName(rawName: String, fallbackPrefix: String = "file"): String {
        val leaf = rawName
            .replace('\\', '/')
            .substringAfterLast('/')
            .replace("..", "_")
            .replace(INVALID_CHARS_REGEX, "_")
            .trim()
            .trimStart('.')
            .take(180)
        return if (leaf.isBlank()) "${fallbackPrefix}_${System.currentTimeMillis()}" else leaf
    }

    /**
     * Resolves a target file strictly inside [baseDir], throwing if path escapes boundary.
     */
    fun resolveConfinedFile(baseDir: File, untrustedName: String): File {
        val safeName = sanitizeFileName(untrustedName)
        val canonicalBase = baseDir.canonicalFile
        var candidate = File(canonicalBase, safeName).canonicalFile
        require(candidate.path.startsWith(canonicalBase.path + File.separator)) {
            "Unsafe file path blocked"
        }
        if (candidate.exists()) {
            val dot = safeName.lastIndexOf('.')
            val stem = if (dot > 0) safeName.substring(0, dot) else safeName
            val ext = if (dot > 0) safeName.substring(dot) else ""
            var index = 1
            while (candidate.exists() && index < 999) {
                candidate = File(canonicalBase, "${stem}_($index)$ext").canonicalFile
                index++
            }
            require(candidate.path.startsWith(canonicalBase.path + File.separator)) {
                "Unsafe file path blocked"
            }
        }
        return candidate
    }

    fun isPathConfined(baseDir: File, targetFile: File): Boolean {
        val canonicalBase = baseDir.canonicalFile
        val canonicalTarget = targetFile.canonicalFile
        return canonicalTarget.path.startsWith(canonicalBase.path + File.separator)
    }

    fun computeSha256(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(BUFFER_SIZE)
        var read: Int
        while (input.read(buffer).also { read = it } != -1) {
            digest.update(buffer, 0, read)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun computeSha256(file: File): String = file.inputStream().use { computeSha256(it) }

    fun classifyCategory(fileName: String, mimeType: String?): FileCategory {
        val lowerName = fileName.lowercase(Locale.ROOT)
        val lowerMime = mimeType?.lowercase(Locale.ROOT).orEmpty()
        return when {
            lowerMime.startsWith("image/") ||
                lowerName.endsWithAny(".jpg", ".jpeg", ".png", ".webp", ".gif", ".heic", ".bmp") ->
                FileCategory.PHOTOS
            lowerMime.startsWith("video/") ||
                lowerName.endsWithAny(".mp4", ".mkv", ".mov", ".avi", ".webm", ".3gp") ->
                FileCategory.VIDEOS
            lowerMime.startsWith("audio/") ||
                lowerName.endsWithAny(".mp3", ".wav", ".m4a", ".flac", ".ogg", ".aac", ".opus") ->
                FileCategory.AUDIO
            lowerMime == "application/vnd.android.package-archive" || lowerName.endsWith(".apk") ->
                FileCategory.APKS
            lowerMime.contains("zip") || lowerMime.contains("archive") || lowerMime.contains("compressed") ||
                lowerName.endsWithAny(".zip", ".rar", ".7z", ".tar", ".gz", ".bz2") ->
                FileCategory.ARCHIVES
            lowerMime.startsWith("text/") || lowerMime.contains("pdf") ||
                lowerMime.contains("document") || lowerMime.contains("spreadsheet") ||
                lowerMime.contains("presentation") ||
                lowerName.endsWithAny(".pdf", ".doc", ".docx", ".xls", ".xlsx", ".ppt", ".pptx", ".txt", ".md", ".csv", ".json") ->
                FileCategory.DOCUMENTS
            else -> FileCategory.OTHER
        }
    }

    fun guessMimeType(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (ext == "apk") return "application/vnd.android.package-archive"
        if (ext.isNotEmpty()) {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)?.let { return it }
        }
        return "application/octet-stream"
    }

    fun inspectUri(contentResolver: ContentResolver, uri: Uri): SharedFileItem? {
        var displayName = "shared_file"
        var sizeBytes = 0L
        var lastModified = System.currentTimeMillis()
        try {
            contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        displayName = sanitizeFileName(cursor.getString(nameIdx))
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        sizeBytes = cursor.getLong(sizeIdx).coerceAtLeast(0L)
                    }
                }
            }
        } catch (_: SecurityException) {
            return null
        } catch (_: Exception) {
            return null
        }
        val mime = contentResolver.getType(uri) ?: guessMimeType(displayName)
        return SharedFileItem(
            id = UUID.randomUUID().toString(),
            uriString = uri.toString(),
            name = displayName,
            sizeBytes = sizeBytes,
            mimeType = mime,
            category = classifyCategory(displayName, mime),
            lastModified = lastModified
        )
    }

    fun publicShortFolder(fileName: String, mimeType: String?): String {
        val resolvedMime = mimeType?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
            ?: guessMimeType(fileName)
        return when {
            resolvedMime.startsWith("image/") || resolvedMime.startsWith("video/") -> "Gallery"
            resolvedMime.startsWith("audio/") -> "Music"
            else -> "Downloads"
        }
    }

    fun getStorageSummary(context: Context): StorageSummary {
        return try {
            val targetDir = context.filesDir ?: Environment.getDataDirectory()
            val stat = StatFs(targetDir.path)
            val total = stat.totalBytes
            val available = stat.availableBytes
            var receivedBytes = receivedDir(context).walkTopDown()
                .filter { it.isFile }
                .sumOf { it.length() }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val collections = listOf(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI
                )
                val projection = arrayOf(MediaStore.MediaColumns.SIZE)
                val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
                val args = arrayOf("%$PUBLIC_SUBFOLDER%")
                collections.forEach { uri ->
                    runCatching {
                        context.contentResolver.query(uri, projection, selection, args, null)?.use { c ->
                            val sizeIdx = c.getColumnIndex(MediaStore.MediaColumns.SIZE)
                            if (sizeIdx >= 0) {
                                while (c.moveToNext()) {
                                    receivedBytes += c.getLong(sizeIdx).coerceAtLeast(0L)
                                }
                            }
                        }
                    }
                }
            }
            StorageSummary(
                totalBytes = total,
                availableBytes = available,
                usedBytes = (total - available).coerceAtLeast(0L),
                shareDropBytes = receivedBytes
            )
        } catch (_: Exception) {
            StorageSummary(0L, 0L, 0L, 0L)
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var unitIdx = 0
        while (value >= 1024.0 && unitIdx < units.lastIndex) {
            value /= 1024.0
            unitIdx++
        }
        return if (unitIdx == 0) {
            "${value.toLong()} B"
        } else {
            String.format(Locale.US, "%.1f %s", value, units[unitIdx])
        }
    }

    fun formatSpeed(bytesPerSecond: Long): String {
        if (bytesPerSecond <= 0L) return "0 KB/s"
        return "${formatBytes(bytesPerSecond)}/s"
    }

    fun formatEta(seconds: Long): String {
        if (seconds <= 0L) return "Calculating..."
        val hrs = seconds / 3600
        val mins = (seconds % 3600) / 60
        val secs = seconds % 60
        return when {
            hrs > 0 -> "${hrs}h ${mins}m left"
            mins > 0 -> "${mins}m ${secs}s left"
            else -> "${secs}s left"
        }
    }

    private fun String.endsWithAny(vararg suffixes: String): Boolean =
        suffixes.any { this.endsWith(it) }
}
