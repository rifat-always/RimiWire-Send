package com.example.sharedrop.core

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.FileProvider
import com.example.sharedrop.domain.FileCategory
import com.example.sharedrop.domain.SharedFileItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Compresses a user-selected folder (from zero-permission OpenDocumentTree)
 * into a temporary ZIP archive inside cacheDir/shared_cache for offline sharing.
 */
object FolderZipUtils {

    private const val BUFFER_SIZE = 64 * 1024
    private const val MAX_DEPTH = 8
    private const val MAX_FILES = 500

    fun sharedCacheDir(context: Context): File =
        File(context.cacheDir, "shared_cache").apply { mkdirs() }

    suspend fun zipFolderTree(
        context: Context,
        treeUri: Uri,
        onProgress: (filesProcessed: Int, currentName: String) -> Unit = { _, _ -> }
    ): Result<SharedFileItem> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val rootUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
            val folderName = queryDisplayName(context, rootUri)
                ?.let { FileUtils.sanitizeFileName(it, "folder") }
                ?: "shared_folder"

            val cacheDir = sharedCacheDir(context)
            val zipFile = FileUtils.resolveConfinedFile(cacheDir, "${folderName}.zip")
            var filesAdded = 0
            val buffer = ByteArray(BUFFER_SIZE)

            try {
                ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile))).use { zos ->
                    zos.setLevel(1) // fast compression suited for mobile transfers

                    fun walk(parentDocId: String, relativePrefix: String, depth: Int) {
                        if (depth > MAX_DEPTH || filesAdded >= MAX_FILES) return
                        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
                        val projection = arrayOf(
                            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                            DocumentsContract.Document.COLUMN_MIME_TYPE
                        )
                        resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                            val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                            val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                            val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                            while (cursor.moveToNext() && filesAdded < MAX_FILES) {
                                if (idIdx < 0 || nameIdx < 0 || mimeIdx < 0) continue
                                val childId = cursor.getString(idIdx) ?: continue
                                val rawName = cursor.getString(nameIdx) ?: continue
                                val childMime = cursor.getString(mimeIdx).orEmpty()
                                val safeLeaf = FileUtils.sanitizeFileName(rawName)
                                val entryPath = if (relativePrefix.isEmpty()) safeLeaf else "$relativePrefix/$safeLeaf"
                                if (childMime == DocumentsContract.Document.MIME_TYPE_DIR) {
                                    walk(childId, entryPath, depth + 1)
                                } else {
                                    val childUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                                    val input = runCatching { resolver.openInputStream(childUri) }.getOrNull() ?: continue
                                    input.use { stream ->
                                        zos.putNextEntry(ZipEntry(entryPath))
                                        var read: Int
                                        while (stream.read(buffer).also { read = it } != -1) {
                                            zos.write(buffer, 0, read)
                                        }
                                        zos.closeEntry()
                                        filesAdded++
                                        onProgress(filesAdded, safeLeaf)
                                    }
                                }
                            }
                        }
                    }

                    walk(rootDocId, folderName, 0)
                }
            } catch (e: Exception) {
                zipFile.delete()
                throw e
            }

            check(filesAdded > 0) { "The selected folder doesn't contain any readable files." }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", zipFile)
            SharedFileItem(
                id = UUID.randomUUID().toString(),
                uriString = uri.toString(),
                name = zipFile.name,
                sizeBytes = zipFile.length(),
                mimeType = "application/zip",
                category = FileCategory.ARCHIVES,
                lastModified = zipFile.lastModified(),
                localPath = zipFile.absolutePath
            )
        }
    }

    private fun queryDisplayName(context: Context, docUri: Uri): String? {
        return runCatching {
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
    }
}
