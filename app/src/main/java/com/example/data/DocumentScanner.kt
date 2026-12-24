package com.example.data

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import com.example.model.ScannedFolder
import com.example.model.ScannedPhoto

data class IndexedFolderScan(
    val folderName: String,
    val folders: List<ScannedFolder>,
    val allPhotos: List<ScannedPhoto>,
)

/**
 * Fast zero-permission SAF directory traversal using DocumentsContract directly.
 * Indexes ALL image files recursively (both inside subfolders AND directly in root),
 * mirroring Python `index_photos(root)`.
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
     * Scans immediate child folders AND recursively indexes every photo (including loose photos
     * directly inside the root folder) so `normId` matching works for any folder structure.
     */
    fun scanAndIndexTree(contentResolver: ContentResolver, treeUri: Uri): IndexedFolderScan {
        val rootName = queryTreeDisplayName(contentResolver, treeUri)
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val folders = ArrayList<ScannedFolder>()
        val allPhotos = ArrayList<ScannedPhoto>()

        val rootChildrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, rootDocId)
        contentResolver.query(rootChildrenUri, PROJECTION, null, null, null)?.use { cursor ->
            val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

            while (cursor.moveToNext()) {
                val childId = cursor.getString(idIdx) ?: continue
                val childName = cursor.getString(nameIdx) ?: continue
                val mime = cursor.getString(mimeIdx) ?: ""
                if (mime == DIR_MIME) {
                    val subPhotos = ArrayList<ScannedPhoto>()
                    collectPhotosRecursive(contentResolver, treeUri, childId, childName, subPhotos, depth = 0)
                    val folderUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                    folders.add(ScannedFolder(name = childName, uri = folderUri, photos = subPhotos))
                    allPhotos.addAll(subPhotos)
                } else {
                    val ext = childName.substringAfterLast('.', "").lowercase()
                    if (ext in PoleLogic.SUPPORTED_EXTENSIONS) {
                        val stem = childName.substringBeforeLast('.', childName)
                        val mod = if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx) else 0L
                        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                        allPhotos.add(
                            ScannedPhoto(
                                name = childName,
                                stem = stem,
                                ext = ext,
                                parentName = rootName,
                                parentNorm = PoleLogic.normId(rootName),
                                stemNorm = PoleLogic.normId(stem),
                                stemLower = stem.lowercase(),
                                lastModified = mod,
                                documentUri = docUri,
                            )
                        )
                    }
                }
            }
        }
        folders.sortBy { it.name.lowercase() }
        return IndexedFolderScan(folderName = rootName, folders = folders, allPhotos = allPhotos)
    }

    private fun collectPhotosRecursive(
        contentResolver: ContentResolver,
        treeUri: Uri,
        parentDocId: String,
        parentName: String,
        outPhotos: MutableList<ScannedPhoto>,
        depth: Int,
    ) {
        if (depth > 6) return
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
                        collectPhotosRecursive(contentResolver, treeUri, childId, name, outPhotos, depth + 1)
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
                                    parentName = parentName,
                                    parentNorm = PoleLogic.normId(parentName),
                                    stemNorm = PoleLogic.normId(stem),
                                    stemLower = stem.lowercase(),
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
