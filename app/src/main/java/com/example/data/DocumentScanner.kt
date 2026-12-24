package com.example.data

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import com.example.model.ScannedFolder
import com.example.model.ScannedPhoto

/**
 * Fast zero-permission SAF directory traversal using DocumentsContract directly
 * (avoids DocumentFile per-property IPC overhead on folders with hundreds of pole photos).
 */
object DocumentScanner {
    private val PROJECTION = arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
        DocumentsContract.Document.COLUMN_LAST_MODIFIED,
    )

    private const val DIR_MIME = DocumentsContract.Document.MIME_TYPE_DIR

    fun queryDisplayName(contentResolver: ContentResolver, uri: Uri): String {
        return try {
            contentResolver.query(
                uri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (_: Exception) {
            null
        } ?: uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':') ?: "File"
    }

    fun queryFileSize(contentResolver: ContentResolver, uri: Uri): Long {
        return try {
            contentResolver.query(
                uri,
                arrayOf(DocumentsContract.Document.COLUMN_SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else 0L
            } ?: 0L
        } catch (_: Exception) {
            0L
        }
    }

    fun queryTreeDisplayName(contentResolver: ContentResolver, treeUri: Uri): String {
        return try {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            contentResolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (_: Exception) {
            null
        } ?: treeUri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':') ?: "Folder Foto"
    }

    /**
     * Scans immediate child directories as pole ID folders and collects all image files
     * recursively inside each pole folder (mirroring `folder.rglob("*")` in the Python script).
     */
    fun scanPoleFolders(contentResolver: ContentResolver, treeUri: Uri): List<ScannedFolder> {
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val result = ArrayList<ScannedFolder>()
        val rootChildrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, rootDocId)

        contentResolver.query(rootChildrenUri, PROJECTION, null, null, null)?.use { cursor ->
            val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            while (cursor.moveToNext()) {
                val childId = cursor.getString(idIdx) ?: continue
                val childName = cursor.getString(nameIdx) ?: continue
                val mime = cursor.getString(mimeIdx) ?: ""
                if (mime == DIR_MIME) {
                    val photos = ArrayList<ScannedPhoto>()
                    collectPhotosRecursive(contentResolver, treeUri, childId, photos, depth = 0)
                    val folderUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                    result.add(ScannedFolder(name = childName, uri = folderUri, photos = photos))
                }
            }
        }
        result.sortBy { it.name.lowercase() }
        return result
    }

    private fun collectPhotosRecursive(
        contentResolver: ContentResolver,
        treeUri: Uri,
        parentDocId: String,
        outPhotos: MutableList<ScannedPhoto>,
        depth: Int,
    ) {
        if (depth > 5) return
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        try {
            contentResolver.query(childrenUri, PROJECTION, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                while (cursor.moveToNext()) {
                    val childId = cursor.getString(idIdx) ?: continue
                    val name = cursor.getString(nameIdx) ?: continue
                    val mime = cursor.getString(mimeIdx) ?: ""
                    if (mime == DIR_MIME) {
                        collectPhotosRecursive(contentResolver, treeUri, childId, outPhotos, depth + 1)
                    } else {
                        val ext = name.substringAfterLast('.', "").lowercase()
                        if (ext in PoleLogic.SUPPORTED_EXTENSIONS) {
                            val stem = name.substringBeforeLast('.', name)
                            val mod = if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx) else 0L
                            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                            outPhotos.add(
                                ScannedPhoto(
                                    name = name,
                                    stem = stem,
                                    ext = ext,
                                    lastModified = mod,
                                    documentUri = docUri,
                                )
                            )
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // Skip unreadable nested folders cleanly
        }
    }
}
