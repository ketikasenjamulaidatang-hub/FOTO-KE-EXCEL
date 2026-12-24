package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

object ExcelShareHelper {
    const val XLSX_MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

    fun saveToCache(context: Context, subDir: String, fileName: String, bytes: ByteArray): File {
        val dir = File(context.cacheDir, subDir).apply { mkdirs() }
        val safeName = fileName.replace(Regex("[^A-Za-z0-9._ -]"), "_")
        val file = File(dir, safeName)
        file.writeBytes(bytes)
        return file
    }

    fun uriForFile(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    fun shareXlsx(context: Context, file: File) {
        val uri = uriForFile(context, file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = XLSX_MIME
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Bagikan ${file.name}"))
    }

    fun openXlsx(context: Context, file: File): Boolean {
        val uri = uriForFile(context, file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, XLSX_MIME)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return try {
            context.startActivity(Intent.createChooser(intent, "Buka dengan…"))
            true
        } catch (_: Exception) {
            false
        }
    }

    fun copyFileToUri(context: Context, source: File, destinationUri: Uri) {
        context.contentResolver.openOutputStream(destinationUri)?.use { out ->
            source.inputStream().use { input ->
                input.copyTo(out)
            }
        } ?: throw IllegalStateException("Tidak dapat membuka lokasi tujuan penyimpanan.")
    }
}
