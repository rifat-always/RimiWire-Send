package com.example.sharedrop.filemanager

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.sharedrop.core.FileUtils
import com.example.sharedrop.domain.FileCategory
import com.example.sharedrop.domain.FileSortOrder
import com.example.sharedrop.domain.SharedFileItem
import com.example.sharedrop.domain.StorageSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Real file manager backed by RimiWire Send's zero-permission public MediaStore folders
 * (Pictures/ShareDrop, Movies/ShareDrop, Music/ShareDrop, Download/ShareDrop on Android 10+)
 * plus legacy app-internal received files.
 */
class LocalFileRepository(private val context: Context) {

    suspend fun listReceivedFiles(
        category: FileCategory? = null,
        query: String = "",
        sortOrder: FileSortOrder = FileSortOrder.DATE_DESC
    ): List<SharedFileItem> = withContext(Dispatchers.IO) {
        val combined = LinkedHashMap<String, SharedFileItem>()

        // 1. Public MediaStore rows owned by RimiWire Send (Android 10+, zero broad permissions)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collections = listOf(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                MediaStore.Downloads.EXTERNAL_CONTENT_URI
            )
            collections.forEach { collectionUri ->
                queryMediaStoreCollection(collectionUri).forEach { item ->
                    combined[item.id] = item
                }
            }
        }

        // 2. Legacy / fallback files inside app-private received directory
        val dir = FileUtils.receivedDir(context)
        dir.listFiles()
            ?.filter { it.isFile && !it.name.startsWith(".part_") }
            ?.forEach { file ->
                val mime = FileUtils.guessMimeType(file.name)
                val uri = runCatching {
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                }.getOrNull()?.toString() ?: file.toURI().toString()
                val item = SharedFileItem(
                    id = file.absolutePath,
                    uriString = uri,
                    name = file.name,
                    sizeBytes = file.length(),
                    mimeType = mime,
                    category = FileUtils.classifyCategory(file.name, mime),
                    lastModified = file.lastModified(),
                    localPath = file.absolutePath,
                    isReceived = true
                )
                combined[item.id] = item
            }

        val filtered = combined.values.filter { item ->
            (category == null || item.category == category) &&
                (query.isBlank() || item.name.contains(query, ignoreCase = true))
        }
        sortItems(filtered, sortOrder)
    }

    private fun queryMediaStoreCollection(collectionUri: Uri): List<SharedFileItem> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return emptyList()
        val items = mutableListOf<SharedFileItem>()
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.RELATIVE_PATH
        )
        val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
        val args = arrayOf("%${FileUtils.PUBLIC_SUBFOLDER}%")
        runCatching {
            context.contentResolver.query(
                collectionUri,
                projection,
                selection,
                args,
                "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                val mimeIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
                val modIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
                while (cursor.moveToNext()) {
                    val rowId = cursor.getLong(idIdx)
                    val name = cursor.getString(nameIdx) ?: continue
                    if (name.startsWith(".part_")) continue
                    val size = cursor.getLong(sizeIdx).coerceAtLeast(0L)
                    val rawMime = cursor.getString(mimeIdx)
                    val mime = rawMime?.takeIf { it.isNotBlank() } ?: FileUtils.guessMimeType(name)
                    val modifiedSec = cursor.getLong(modIdx)
                    val contentUri = ContentUris.withAppendedId(collectionUri, rowId)
                    items.add(
                        SharedFileItem(
                            id = contentUri.toString(),
                            uriString = contentUri.toString(),
                            name = name,
                            sizeBytes = size,
                            mimeType = mime,
                            category = FileUtils.classifyCategory(name, mime),
                            lastModified = if (modifiedSec > 0L) modifiedSec * 1000L else System.currentTimeMillis(),
                            localPath = null,
                            isReceived = true
                        )
                    )
                }
            }
        }
        return items
    }

    suspend fun renameFile(item: SharedFileItem, newName: String): Result<SharedFileItem> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeName = FileUtils.sanitizeFileName(newName)
                if (item.localPath == null && item.uriString.startsWith("content://")) {
                    val uri = Uri.parse(item.uriString)
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, safeName)
                    }
                    val updated = context.contentResolver.update(uri, values, null, null)
                    check(updated > 0) { "Could not rename file." }
                    val mime = FileUtils.guessMimeType(safeName)
                    return@runCatching item.copy(
                        name = safeName,
                        mimeType = mime,
                        category = FileUtils.classifyCategory(safeName, mime),
                        lastModified = System.currentTimeMillis()
                    )
                }

                val baseDir = FileUtils.receivedDir(context)
                val source = item.localPath?.let(::File)
                    ?: error("Only files stored inside RimiWire Send can be renamed here.")
                require(FileUtils.isPathConfined(baseDir, source)) { "Invalid file path." }
                val target = FileUtils.resolveConfinedFile(baseDir, safeName)
                check(source.renameTo(target)) { "Could not rename file." }
                val mime = FileUtils.guessMimeType(target.name)
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", target)
                item.copy(
                    id = target.absolutePath,
                    name = target.name,
                    localPath = target.absolutePath,
                    uriString = uri.toString(),
                    mimeType = mime,
                    category = FileUtils.classifyCategory(target.name, mime),
                    lastModified = target.lastModified()
                )
            }
        }

    suspend fun deleteFile(item: SharedFileItem): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (item.localPath == null && item.uriString.startsWith("content://")) {
                val uri = Uri.parse(item.uriString)
                val deleted = context.contentResolver.delete(uri, null, null)
                check(deleted > 0) { "Could not delete file." }
                return@runCatching Unit
            }

            val baseDir = FileUtils.receivedDir(context)
            val source = item.localPath?.let(::File)
                ?: error("Only files stored inside RimiWire Send can be deleted here.")
            require(FileUtils.isPathConfined(baseDir, source)) { "Invalid file path." }
            check(source.delete()) { "Could not delete file." }
            Unit
        }
    }

    fun buildShareIntent(item: SharedFileItem): Intent? {
        if (item.localPath == null && item.uriString.startsWith("content://")) {
            return Intent(Intent.ACTION_SEND).apply {
                type = item.mimeType
                putExtra(Intent.EXTRA_STREAM, Uri.parse(item.uriString))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        val file = item.localPath?.let(::File) ?: return null
        if (!file.exists()) return null
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = item.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun createSampleNoteInReceived(title: String, body: String): SharedFileItem {
        val dir = FileUtils.receivedDir(context)
        val file = FileUtils.resolveConfinedFile(dir, "${FileUtils.sanitizeFileName(title)}.txt")
        file.writeText(body)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return SharedFileItem(
            id = file.absolutePath,
            uriString = uri.toString(),
            name = file.name,
            sizeBytes = file.length(),
            mimeType = "text/plain",
            category = FileCategory.DOCUMENTS,
            lastModified = file.lastModified(),
            localPath = file.absolutePath,
            isReceived = true
        )
    }

    fun storageSummary(): StorageSummary = FileUtils.getStorageSummary(context)

    fun sortItems(items: List<SharedFileItem>, order: FileSortOrder): List<SharedFileItem> {
        return when (order) {
            FileSortOrder.NAME_ASC -> items.sortedBy { it.name.lowercase() }
            FileSortOrder.DATE_DESC -> items.sortedByDescending { it.lastModified }
            FileSortOrder.SIZE_DESC -> items.sortedByDescending { it.sizeBytes }
        }
    }

    fun uniqueId(): String = UUID.randomUUID().toString()
}
