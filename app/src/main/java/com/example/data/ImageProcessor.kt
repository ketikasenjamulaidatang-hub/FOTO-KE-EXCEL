package com.example.data

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import com.example.model.FitMode
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class ProcessedJpeg(
    val file: File?,
    val bytesSize: Int,
    val displayWidthPx: Int,
    val displayHeightPx: Int,
    val bytes: ByteArray = ByteArray(0),
)

sealed interface ImageDecodeResult {
    data class Success(val jpeg: ProcessedJpeg) : ImageDecodeResult
    data class Failure(val reason: String) : ImageDecodeResult
}

object ImageProcessor {
    /**
     * Resilient single-read image decoder & auto-compressor:
     * - Reads the SAF URI ONCE into memory (`openInputStream` with `openFileDescriptor` fallback)
     *   so providers that reject multiple stream opens never return null!
     * - Uses `ImageDecoder` on Android 9+ (API 28+) to support JPEG, PNG, WebP, **HEIC/HEIF**,
     *   progressive JPEGs, and automatic EXIF rotation reliably.
     * - Falls back to `BitmapFactory.decodeByteArray` + manual EXIF rotation on older devices
     *   or unusual image headers.
     * - Writes the final compressed JPEG directly to [outputFile] when provided (keeping peak RAM
     *   tiny even for 1,500+ IDs / 6,000+ photos!).
     */
    fun processToJpeg(
        contentResolver: ContentResolver,
        uri: Uri,
        boxWidthPx: Int,
        boxHeightPx: Int,
        fitMode: FitMode,
        jpegQuality: Int,
        maxBytes: Int,
        autoRotateExif: Boolean,
        outputFile: File? = null,
    ): ImageDecodeResult {
        val safeBoxW = max(1, boxWidthPx)
        val safeBoxH = max(1, boxHeightPx)

        val rawBytes = try {
            readAllBytesOnce(contentResolver, uri)
        } catch (e: Throwable) {
            return ImageDecodeResult.Failure("gagal baca file (${e.javaClass.simpleName}: ${e.message ?: "akses ditolak"})")
        }

        if (rawBytes == null || rawBytes.isEmpty()) {
            return ImageDecodeResult.Failure("file kosong / stream null")
        }

        val oriented: Bitmap = try {
            decodeOrientedBitmap(rawBytes, safeBoxW, safeBoxH, autoRotateExif)
        } catch (e: Throwable) {
            return ImageDecodeResult.Failure("gagal decode (${e.javaClass.simpleName}: ${e.message ?: "format tidak didukung"})")
        } ?: return ImageDecodeResult.Failure("format gambar tidak didukung (${rawBytes.size} B)")

        return try {
            val (displayW, displayH) = when (fitMode) {
                FitMode.FILL_CROP -> safeBoxW to safeBoxH
                FitMode.FIT -> PoleLogic.fitInside(oriented.width, oriented.height, safeBoxW, safeBoxH)
            }

            var working = when (fitMode) {
                FitMode.FILL_CROP -> centerCropAndScale(oriented, safeBoxW, safeBoxH)
                FitMode.FIT -> {
                    if (oriented.width != displayW || oriented.height != displayH) {
                        val s = Bitmap.createScaledBitmap(oriented, displayW, displayH, true)
                        if (s !== oriented) oriented.recycle()
                        s
                    } else {
                        oriented
                    }
                }
            }

            val startQ = jpegQuality.coerceIn(40, 95)
            val minQ = 45
            val targetMaxBytes = max(15_000, maxBytes)
            var q = startQ
            var finalBytes: ByteArray

            while (true) {
                val baos = ByteArrayOutputStream()
                working.compress(Bitmap.CompressFormat.JPEG, q, baos)
                finalBytes = baos.toByteArray()

                if (finalBytes.size <= targetMaxBytes) break
                if (q > minQ) {
                    q = max(minQ, q - 6)
                    continue
                }
                if (working.width <= 1 && working.height <= 1) break

                val scale = min(0.85, sqrt(targetMaxBytes.toDouble() / finalBytes.size.toDouble()) * 0.9)
                var nextW = max(1, (working.width * scale).toInt())
                var nextH = max(1, (working.height * scale).toInt())
                if (nextW == working.width && nextH == working.height) {
                    nextW = max(1, working.width - 1)
                    nextH = max(1, working.height - 1)
                }
                val resized = Bitmap.createScaledBitmap(working, nextW, nextH, true)
                if (resized !== working) working.recycle()
                working = resized
                q = startQ
            }

            working.recycle()

            if (outputFile != null) {
                outputFile.parentFile?.mkdirs()
                FileOutputStream(outputFile).use { it.write(finalBytes) }
                ImageDecodeResult.Success(
                    ProcessedJpeg(
                        file = outputFile,
                        bytesSize = finalBytes.size,
                        displayWidthPx = displayW,
                        displayHeightPx = displayH,
                    )
                )
            } else {
                ImageDecodeResult.Success(
                    ProcessedJpeg(
                        file = null,
                        bytesSize = finalBytes.size,
                        displayWidthPx = displayW,
                        displayHeightPx = displayH,
                        bytes = finalBytes,
                    )
                )
            }
        } catch (e: Throwable) {
            try {
                if (!oriented.isRecycled) oriented.recycle()
            } catch (_: Throwable) {
            }
            ImageDecodeResult.Failure("gagal kompres (${e.javaClass.simpleName}: ${e.message})")
        }
    }

    private fun readAllBytesOnce(contentResolver: ContentResolver, uri: Uri): ByteArray? {
        try {
            contentResolver.openInputStream(uri)?.use { input ->
                val data = input.readBytes()
                if (data.isNotEmpty()) return data
            }
        } catch (_: Exception) {
            // Fall through to FileDescriptor fallback
        }
        return contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
            FileInputStream(pfd.fileDescriptor).use { fis ->
                fis.readBytes()
            }
        }
    }

    private fun decodeOrientedBitmap(
        rawBytes: ByteArray,
        boxW: Int,
        boxH: Int,
        autoRotateExif: Boolean,
    ): Bitmap? {
        var imageDecoderError: String? = null
        // Preferred on Android 9+ (supports HEIC/HEIF, progressive JPEG, WebP, auto-EXIF)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                val source = ImageDecoder.createSource(java.nio.ByteBuffer.wrap(rawBytes))
                val targetMaxW = max(1, boxW * 2)
                val targetMaxH = max(1, boxH * 2)
                return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val w = info.size.width
                    val h = info.size.height
                    if (w > targetMaxW || h > targetMaxH) {
                        val scale = min(targetMaxW.toFloat() / w, targetMaxH.toFloat() / h)
                        decoder.setTargetSize(max(1, (w * scale).roundToInt()), max(1, (h * scale).roundToInt()))
                    }
                }
            } catch (e: Throwable) {
                imageDecoderError = "${e.javaClass.simpleName}: ${e.message}"
                // Fall back to BitmapFactory below
            }
        }

        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)
        val rawW = boundsOpts.outWidth
        val rawH = boundsOpts.outHeight
        if (rawW <= 0 || rawH <= 0) {
            if (imageDecoderError != null) {
                throw IllegalStateException("ImageDecoder gagal ($imageDecoderError) & BitmapFactory null")
            }
            return null
        }

        val rotationDegrees = if (autoRotateExif) readExifRotationDegrees(rawBytes) else 0
        val orientedRawW = if (rotationDegrees == 90 || rotationDegrees == 270) rawH else rawW
        val orientedRawH = if (rotationDegrees == 90 || rotationDegrees == 270) rawW else rawH

        val sampleSize = calculateInSampleSize(orientedRawW, orientedRawH, boxW * 2, boxH * 2)
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts) ?: return null

        return if (rotationDegrees != 0) {
            val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
            val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            if (rotated !== decoded) decoded.recycle()
            rotated
        } else {
            decoded
        }
    }

    private fun centerCropAndScale(source: Bitmap, targetW: Int, targetH: Int): Bitmap {
        val srcW = source.width
        val srcH = source.height
        val targetRatio = targetW.toFloat() / targetH.toFloat()
        val srcRatio = srcW.toFloat() / srcH.toFloat()

        val cropW: Int
        val cropH: Int
        val cropX: Int
        val cropY: Int
        if (srcRatio > targetRatio) {
            cropH = srcH
            cropW = (srcH * targetRatio).roundToInt().coerceIn(1, srcW)
            cropX = (srcW - cropW) / 2
            cropY = 0
        } else {
            cropW = srcW
            cropH = (srcW / targetRatio).roundToInt().coerceIn(1, srcH)
            cropX = 0
            cropY = (srcH - cropH) / 2
        }

        val cropped = Bitmap.createBitmap(source, cropX, cropY, cropW, cropH)
        if (cropped !== source) source.recycle()
        return if (cropped.width != targetW || cropped.height != targetH) {
            val scaled = Bitmap.createScaledBitmap(cropped, targetW, targetH, true)
            if (scaled !== cropped) cropped.recycle()
            scaled
        } else {
            cropped
        }
    }

    private fun readExifRotationDegrees(bytes: ByteArray): Int =
        try {
            ByteArrayInputStream(bytes).use { stream ->
                val exif = ExifInterface(stream)
                when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            }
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
