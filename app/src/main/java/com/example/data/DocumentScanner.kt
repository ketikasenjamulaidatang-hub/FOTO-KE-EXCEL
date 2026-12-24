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
 * Preserves the FULL relative folder path (e.g. `BLA-W1-060001/Aksesoris`) on every
 * indexed photo so nested subfolders never lose their parent asset ID.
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
                val childId = if (idIdx >= 0) cursor.getString(idIdx) else null
                val childName = if (nameIdx >= 0) cursor.getString(nameIdx) else null
                if (childId.isNullOrEmpty() || childName.isNullOrEmpty()) continue
                val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) ?: "" else ""

                if (mime == DIR_MIME) {
                    val subPhotos = ArrayList<ScannedPhoto>()
                    collectPhotosRecursive(
                        contentResolver = contentResolver,
                        treeUri = treeUri,
                        parentDocId = childId,
                        relativePath = childName,
                        outPhotos = subPhotos,
                        depth = 0,
                    )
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
        relativePath: String,
        outPhotos: MutableList<ScannedPhoto>,
        depth: Int,
    ) {
        if (depth > 8) return
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        try {
            contentResolver.query(childrenUri, PROJECTION, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                while (cursor.moveToNext()) {
                    val childId = if (idIdx >= 0) cursor.getString(idIdx) else null
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx) else null
                    if (childId.isNullOrEmpty() || name.isNullOrEmpty()) continue
                    val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) ?: "" else ""

                    if (mime == DIR_MIME) {
                        val nextPath = "$relativePath/$name"
                        collectPhotosRecursive(
                            contentResolver = contentResolver,
                            treeUri = treeUri,
                            parentDocId = childId,
                            relativePath = nextPath,
                            outPhotos = outPhotos,
                            depth = depth + 1,
                        )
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
                                    parentName = relativePath,
                                    parentNorm = PoleLogic.normId(relativePath),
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
