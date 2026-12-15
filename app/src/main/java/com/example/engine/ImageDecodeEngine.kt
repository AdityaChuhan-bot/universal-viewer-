package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

data class DecodedImageResult(
    val bitmap: Bitmap,
    val originalWidth: Int,
    val originalHeight: Int,
    val decodedWidth: Int,
    val decodedHeight: Int,
    val memoryBytes: Long,
)

/**
 * Memory-bounded native image decoder supporting JPG, JPEG, PNG, WEBP, HEIC, and HEIF.
 * Uses Android ImageDecoder (API 28+) with EXIF rotation & target-size downsampling,
 * and BitmapFactory inSampleSize fallback on API 24-27.
 */
object ImageDecodeEngine {

    private const val MAX_DECODE_DIMENSION = 2048

    suspend fun decode(
        context: Context,
        uriString: String?,
        localFilePath: String?,
        extension: String,
    ): DecodedImageResult = withContext(Dispatchers.IO) {
        val extUpper = extension.uppercase()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P && (extUpper == "HEIC" || extUpper == "HEIF")) {
            throw IOException("HEIC/HEIF image decoding requires Android 9 (API 28) or higher on this device.")
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            decodeWithImageDecoder(context, uriString, localFilePath)
        } else {
            decodeWithBitmapFactory(context, uriString, localFilePath)
        }
    }

    private fun decodeWithImageDecoder(
        context: Context,
        uriString: String?,
        localFilePath: String?,
    ): DecodedImageResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            throw IOException("ImageDecoder requires API 28+.")
        }
        val source = when {
            uriString != null -> {
                val uri = Uri.parse(uriString)
                if (uri.scheme.equals("file", ignoreCase = true)) {
                    val file = File(uri.path ?: throw IOException("Invalid image file URI."))
                    if (!file.exists() || !file.canRead()) throw IOException("Image file was moved or deleted.")
                    ImageDecoder.createSource(file)
                } else {
                    ImageDecoder.createSource(context.contentResolver, uri)
                }
            }
            localFilePath != null -> {
                val file = File(localFilePath)
                if (!file.exists() || !file.canRead()) throw IOException("Image file was moved or deleted.")
                ImageDecoder.createSource(file)
            }
            else -> throw IOException("No valid image source provided.")
        }

        var origW = 0
        var origH = 0
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            origW = info.size.width
            origH = info.size.height
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val longest = max(origW, origH)
            if (longest > MAX_DECODE_DIMENSION && longest > 0) {
                val scale = MAX_DECODE_DIMENSION.toFloat() / longest.toFloat()
                val targetW = (origW * scale).roundToInt().coerceAtLeast(1)
                val targetH = (origH * scale).roundToInt().coerceAtLeast(1)
                decoder.setTargetSize(targetW, targetH)
            }
        }

        return DecodedImageResult(
            bitmap = bitmap,
            originalWidth = origW.takeIf { it > 0 } ?: bitmap.width,
            originalHeight = origH.takeIf { it > 0 } ?: bitmap.height,
            decodedWidth = bitmap.width,
            decodedHeight = bitmap.height,
            memoryBytes = bitmap.allocationByteCount.toLong(),
        )
    }

    private fun decodeWithBitmapFactory(
        context: Context,
        uriString: String?,
        localFilePath: String?,
    ): DecodedImageResult {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        SafeArchiveSupport.openReadOnlyStream(context, uriString, localFilePath).use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw IOException("Unsupported or corrupted image format.")
        }

        var sampleSize = 1
        val longest = max(bounds.outWidth, bounds.outHeight)
        while (longest / sampleSize > MAX_DECODE_DIMENSION) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = SafeArchiveSupport.openReadOnlyStream(context, uriString, localFilePath).use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: throw IOException("Failed to decode image.")

        return DecodedImageResult(
            bitmap = bitmap,
            originalWidth = bounds.outWidth,
            originalHeight = bounds.outHeight,
            decodedWidth = bitmap.width,
            decodedHeight = bitmap.height,
            memoryBytes = bitmap.allocationByteCount.toLong(),
        )
    }
}
