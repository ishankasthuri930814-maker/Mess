package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import android.util.LruCache
import java.io.ByteArrayOutputStream
import kotlin.math.min

object ProfilePhotoUtils {

    private const val TARGET_SIZE_PX = 160
    private const val MAX_PHOTO_BYTES = 28_000

    private val bitmapCache = object : LruCache<Int, Bitmap>(64) {}

    fun decodeUriToCompressedBase64(
        context: Context,
        uri: Uri,
        targetSizePx: Int = TARGET_SIZE_PX,
        maxBytes: Int = MAX_PHOTO_BYTES
    ): String? {
        return try {
            val resolver = context.contentResolver
            val orientation = resolver.openInputStream(uri)?.use { stream ->
                try {
                    val exif = ExifInterface(stream)
                    exif.getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                } catch (_: Exception) {
                    ExifInterface.ORIENTATION_NORMAL
                }
            } ?: ExifInterface.ORIENTATION_NORMAL

            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            val rawW = boundsOpts.outWidth
            val rawH = boundsOpts.outHeight
            if (rawW <= 0 || rawH <= 0) return null

            var inSample = 1
            val minSide = min(rawW, rawH)
            while (minSide / inSample >= targetSizePx * 2) {
                inSample *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = inSample.coerceAtLeast(1)
            }
            val decoded = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null

            val rotationDegrees = when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }

            val rotated = if (rotationDegrees != 0f) {
                val matrix = Matrix().apply { postRotate(rotationDegrees) }
                Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
                    if (it !== decoded) decoded.recycle()
                }
            } else {
                decoded
            }

            val side = min(rotated.width, rotated.height)
            val startX = (rotated.width - side) / 2
            val startY = (rotated.height - side) / 2
            val squared = Bitmap.createBitmap(rotated, startX, startY, side, side).also {
                if (it !== rotated) rotated.recycle()
            }

            val scaled = if (squared.width != targetSizePx) {
                Bitmap.createScaledBitmap(squared, targetSizePx, targetSizePx, true).also {
                    if (it !== squared) squared.recycle()
                }
            } else {
                squared
            }

            var encodedBytes: ByteArray? = null
            for (quality in intArrayOf(82, 72, 60, 48, 36)) {
                val baos = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                val bytes = baos.toByteArray()
                encodedBytes = bytes
                if (bytes.size <= maxBytes) break
            }
            scaled.recycle()

            encodedBytes?.let { Base64.encodeToString(it, Base64.NO_WRAP) }
        } catch (_: Exception) {
            null
        }
    }

    fun decodeBase64ToBitmap(base64: String?): Bitmap? {
        val clean = base64?.trim().orEmpty()
        if (clean.isBlank()) return null
        val key = clean.hashCode()
        bitmapCache.get(key)?.let { cached ->
            if (!cached.isRecycled) return cached
        }
        return try {
            val raw = Base64.decode(clean, Base64.DEFAULT)
            val bmp = BitmapFactory.decodeByteArray(raw, 0, raw.size)
            if (bmp != null) {
                bitmapCache.put(key, bmp)
            }
            bmp
        } catch (_: Exception) {
            null
        }
    }

    fun decodeBase64ToCircularBitmap(base64: String?): Bitmap? {
        val src = decodeBase64ToBitmap(base64) ?: return null
        return try {
            val size = min(src.width, src.height).coerceAtLeast(1)
            val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val rect = Rect(0, 0, size, size)
            canvas.drawARGB(0, 0, 0, 0)
            canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
            paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            val srcX = (src.width - size) / 2
            val srcY = (src.height - size) / 2
            canvas.drawBitmap(src, Rect(srcX, srcY, srcX + size, srcY + size), rect, paint)
            out
        } catch (_: Exception) {
            null
        }
    }
}
