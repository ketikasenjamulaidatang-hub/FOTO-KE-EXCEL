package com.example.data

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.ByteArrayOutputStream
import kotlin.math.max

data class ProcessedJpeg(
    val bytes: ByteArray,
    val widthPx: Int,
    val heightPx: Int,
)

object ImageProcessor {
    /**
     * Loads a photo from a SAF Uri, safely subsamples to avoid OOM on large camera images,
     * optionally corrects EXIF rotation, fits proportionally inside (maxW, maxH),
     * and encodes as RGB JPEG with the requested quality (matching Pillow's thumbnail + JPEG save).
     */
    fun processToJpeg(
        contentResolver: ContentResolver,
        uri: Uri,
        maxWidthPx: Int,
        maxHeightPx: Int,
        jpegQuality: Int,
        autoRotateExif: Boolean,
    ): ProcessedJpeg? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        } ?: return null

        val rawW = boundsOpts.outWidth
        val rawH = boundsOpts.outHeight
        if (rawW <= 0 || rawH <= 0) return null

        val rotationDegrees = if (autoRotateExif) readExifRotationDegrees(contentResolver, uri) else 0
        val sampleSize = calculateInSampleSize(rawW, rawH, maxWidthPx, maxHeightPx)

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null

        val oriented = if (rotationDegrees != 0) {
            val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
            val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            if (rotated !== decoded) decoded.recycle()
            rotated
        } else {
            decoded
        }

        val (targetW, targetH) = PoleLogic.fitInside(oriented.width, oriented.height, maxWidthPx, maxHeightPx)
        val scaled = if (oriented.width != targetW || oriented.height != targetH) {
            val s = Bitmap.createScaledBitmap(oriented, targetW, targetH, true)
            if (s !== oriented) oriented.recycle()
            s
        } else {
            oriented
        }

        val baos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(40, 98), baos)
        val finalW = scaled.width
        val finalH = scaled.height
        scaled.recycle()

        return ProcessedJpeg(
            bytes = baos.toByteArray(),
            widthPx = finalW,
            heightPx = finalH,
        )
    }

    private fun readExifRotationDegrees(contentResolver: ContentResolver, uri: Uri): Int =
        try {
            contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            } ?: 0
        } catch (_: Exception) {
            0
        }

    private fun calculateInSampleSize(rawW: Int, rawH: Int, reqW: Int, reqH: Int): Int {
        var inSampleSize = 1
        val safeW = max(1, reqW)
        val safeH = max(1, reqH)
        if (rawH > safeH || rawW > safeW) {
            val halfH = rawH / 2
            val halfW = rawW / 2
            while ((halfH / inSampleSize) >= safeH && (halfW / inSampleSize) >= safeW) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }
}
