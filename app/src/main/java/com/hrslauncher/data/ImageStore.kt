package com.hrslauncher.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Copies user-picked pictures into private storage, center-cropped and downscaled. */
object ImageStore {
    private const val TAG = "ImageStore"

    private fun dir(context: Context) = File(context.filesDir, "images").apply { mkdirs() }

    fun delete(path: String?) {
        if (path != null) runCatching { File(path).delete() }
    }

    /** Square image (avatars, custom icons). PNG keeps transparency. */
    suspend fun importSquare(context: Context, uri: Uri, size: Int, prefix: String): String? =
        import(context, uri, size, size, prefix, Bitmap.CompressFormat.PNG)

    /** 16:9 background art. */
    suspend fun importCover(context: Context, uri: Uri, prefix: String): String? =
        import(context, uri, 1920, 1080, prefix, Bitmap.CompressFormat.JPEG)

    private suspend fun import(
        context: Context,
        uri: Uri,
        width: Int,
        height: Int,
        prefix: String,
        format: Bitmap.CompressFormat,
    ): String? = withContext(Dispatchers.IO) {
        try {
            val src = decode(context, uri, max(width, height)) ?: return@withContext null
            val out = centerCrop(src, width, height)
            val ext = if (format == Bitmap.CompressFormat.PNG) "png" else "jpg"
            val file = File(dir(context), "${prefix}_${UUID.randomUUID()}.$ext")
            FileOutputStream(file).use { out.compress(format, if (ext == "png") 100 else 90, it) }
            file.absolutePath
        } catch (e: Exception) {
            Log.e(TAG, "Couldn't import $uri", e)
            null
        }
    }

    private fun decode(context: Context, uri: Uri, target: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= 28) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val minSide = min(info.size.width, info.size.height)
                if (minSide > target * 2) decoder.setTargetSampleSize(minSide / target)
            }
        }
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        val minSide = min(bounds.outWidth, bounds.outHeight)
        while (minSide / (sample * 2) >= target) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
        val orientation = resolver.openInputStream(uri)?.use {
            runCatching {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bmp
        val m = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
    }

    /** Crops to the target aspect ratio around the center, then scales down (never up). */
    private fun centerCrop(src: Bitmap, width: Int, height: Int): Bitmap {
        val scale = max(width.toFloat() / src.width, height.toFloat() / src.height)
        val cropW = min(src.width, (width / scale).roundToInt())
        val cropH = min(src.height, (height / scale).roundToInt())
        val cropped = Bitmap.createBitmap(src, (src.width - cropW) / 2, (src.height - cropH) / 2, cropW, cropH)
        return if (scale >= 1f) cropped else Bitmap.createScaledBitmap(cropped, width, height, true)
    }
}
