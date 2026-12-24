package app.inkpdf.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import app.inkpdf.model.Crop
import app.inkpdf.model.ScanLook
import app.inkpdf.model.Scans
import app.inkpdf.model.Sharpness
import java.io.File
import kotlin.math.hypot

/** Reading and cleaning up scanned pictures, all on the phone. All of it blocks. */
object ScanImages {
    /** The picture no larger than [maxSide], cut to its page, turned and cleaned up. */
    fun load(file: File, maxSide: Int, look: ScanLook, turn: Int, crop: Crop = Crop.WHOLE): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val decoded = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return null
        val scale = minOf(1f, maxSide.toFloat() / maxOf(decoded.width, decoded.height))
        // Cameras often store the picture sideways and say so in the file.
        val upright = Matrix().apply {
            postScale(scale, scale)
            postRotate(cameraTurn(file))
        }
        var shaped = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, upright, true)
        if (!crop.isWhole) shaped = flattened(shaped, crop)
        if (turn % 4 != 0) {
            val matrix = Matrix().apply { postRotate(90f * turn) }
            shaped = Bitmap.createBitmap(shaped, 0, 0, shaped.width, shaped.height, matrix, true)
        }
        if (look == ScanLook.ORIGINAL) return shaped
        val pixels = IntArray(shaped.width * shaped.height)
        shaped.getPixels(pixels, 0, shaped.width, 0, 0, shaped.width, shaped.height)
        val done = Scans.apply(pixels, shaped.width, shaped.height, look)
        return Bitmap.createBitmap(done, shaped.width, shaped.height, Bitmap.Config.ARGB_8888)
    }

    /** Where the page seems to be, or the whole picture. */
    fun findPage(file: File): Crop {
        val small = load(file, 500, ScanLook.ORIGINAL, 0) ?: return Crop.WHOLE
        val pixels = IntArray(small.width * small.height)
        small.getPixels(pixels, 0, small.width, 0, 0, small.width, small.height)
        return Crop.find(pixels, small.width, small.height)
    }

    /** True when the page in the picture is too smeared to keep. A picture with nothing to judge passes. */
    fun isBlurred(file: File, crop: Crop): Boolean {
        val page = load(file, 2000, ScanLook.ORIGINAL, 0, crop) ?: return false
        val grey = IntArray(page.width * page.height)
        page.getPixels(grey, 0, page.width, 0, 0, page.width, page.height)
        for (i in grey.indices) grey[i] = grey[i] shr 8 and 255 // green stands in for brightness
        val sharpness = Sharpness.of(grey, page.width, page.height)
        return sharpness != null && sharpness < Sharpness.BLURRED
    }

    private fun cameraTurn(file: File): Float = runCatching {
        when (ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
    }.getOrDefault(0f)

    /** Pulls the four corners out to a straight rectangle. */
    private fun flattened(source: Bitmap, crop: Crop): Bitmap {
        val from = FloatArray(8) { crop.points[it] * if (it % 2 == 0) source.width else source.height }
        fun side(a: Int, b: Int) = hypot(from[a * 2] - from[b * 2], from[a * 2 + 1] - from[b * 2 + 1])
        val width = maxOf(side(0, 1), side(3, 2)).toInt().coerceAtLeast(1)
        val height = maxOf(side(0, 3), side(1, 2)).toInt().coerceAtLeast(1)
        val w = width.toFloat()
        val h = height.toFloat()
        val matrix = Matrix()
        if (!matrix.setPolyToPoly(from, 0, floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h), 0, 4)) return source
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(source, matrix, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        return out
    }
}
