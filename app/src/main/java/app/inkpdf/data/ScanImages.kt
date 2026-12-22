package app.inkpdf.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import app.inkpdf.model.ScanLook
import app.inkpdf.model.Scans
import app.inkpdf.pdf.ScanWord
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import java.util.concurrent.TimeUnit

/** Reading, cleaning up and recognising scanned pictures. All of it blocks. */
object ScanImages {
    /** The picture no larger than [maxSide], turned and cleaned up. */
    fun load(file: File, maxSide: Int, look: ScanLook, turn: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val decoded = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return null
        val scale = minOf(1f, maxSide.toFloat() / maxOf(decoded.width, decoded.height))
        val matrix = Matrix().apply {
            postScale(scale, scale)
            postRotate(90f * turn)
        }
        val shaped = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        if (look == ScanLook.ORIGINAL) return shaped
        val pixels = IntArray(shaped.width * shaped.height)
        shaped.getPixels(pixels, 0, shaped.width, 0, 0, shaped.width, shaped.height)
        val done = Scans.apply(pixels, shaped.width, shaped.height, look)
        return Bitmap.createBitmap(done, shaped.width, shaped.height, Bitmap.Config.ARGB_8888)
    }

    /** The words on a picture with where they are. Throws while the reader is still downloading. */
    fun read(bitmap: Bitmap): List<ScanWord> {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val found = Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap, 0)), 30, TimeUnit.SECONDS)
            val width = bitmap.width.toFloat()
            val height = bitmap.height.toFloat()
            return found.textBlocks.flatMap { it.lines }.flatMap { it.elements }.mapNotNull { element ->
                val box = element.boundingBox ?: return@mapNotNull null
                ScanWord(element.text, box.left / width, box.top / height, box.width() / width, box.height() / height)
            }
        } finally {
            recognizer.close()
        }
    }
}
