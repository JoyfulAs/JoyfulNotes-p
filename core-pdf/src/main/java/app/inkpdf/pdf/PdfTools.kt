package app.inkpdf.pdf

import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceGray
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.os.ParcelFileDescriptor
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSStream
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.Collections
import java.util.IdentityHashMap
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.roundToInt

/**
 * How one picture is cut and turned before it becomes a page. The edges are fractions of the picture
 * after it has been turned [turns] quarter turns clockwise.
 */
data class ImageEdit(
    val left: Float = 0f, val top: Float = 0f, val right: Float = 1f, val bottom: Float = 1f, val turns: Int = 0,
) {
    val cut get() = left > 0f || top > 0f || right < 1f || bottom < 1f

    /** Rotates the picture and its crop box clockwise without losing the selected area. */
    fun turnedClockwise() = copy(
        left = 1f - bottom,
        top = left,
        right = 1f - top,
        bottom = right,
        turns = (turns + 1) % 4,
    )
}

/** The part of a [width] by [height] picture that is left after cutting, as x, y, width, height; null if none. */
fun cropPixels(width: Int, height: Int, edit: ImageEdit): IntArray? {
    if (width <= 0 || height <= 0 || edit.right <= edit.left || edit.bottom <= edit.top) return null
    val l = (edit.left.coerceIn(0f, 1f) * width).roundToInt().coerceIn(0, width - 1)
    val t = (edit.top.coerceIn(0f, 1f) * height).roundToInt().coerceIn(0, height - 1)
    val r = (edit.right.coerceIn(0f, 1f) * width).roundToInt().coerceIn(l + 1, width)
    val b = (edit.bottom.coerceIn(0f, 1f) * height).roundToInt().coerceIn(t + 1, height)
    return intArrayOf(l, t, r - l, b - t)
}

/** Decodes a picture no larger than [maxSide] on its long edge, the way up the camera meant, on white. */
fun decodeUpright(open: () -> InputStream?, maxSide: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    open()?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSide) sample *= 2
    val raw = open()?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
        ?: return null
    val m = Matrix()
    val orientation = runCatching { open()?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) } }
        .getOrNull() ?: 1
    when (orientation) {
        2 -> m.setScale(-1f, 1f)
        3 -> m.setRotate(180f)
        4 -> m.setScale(1f, -1f)
        5 -> { m.setRotate(90f); m.postScale(-1f, 1f) }
        6 -> m.setRotate(90f)
        7 -> { m.setRotate(270f); m.postScale(-1f, 1f) }
        8 -> m.setRotate(270f)
    }
    val turned = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
    if (turned !== raw) raw.recycle()
    // Photos have no see-through parts, so they need no second copy on white.
    if (!turned.hasAlpha()) return turned
    val out = Bitmap.createBitmap(turned.width, turned.height, Bitmap.Config.ARGB_8888)
    Canvas(out).apply {
        drawColor(Color.WHITE)
        drawBitmap(turned, 0f, 0f, null)
    }
    turned.recycle()
    return out
}

/** A problem that can be explained to the person using the app, in both of its languages. */
class ToolError(val english: String, val arabic: String) : Exception(english)

/** Whole-file PDF tools. Inputs are only read; every result is written to a new file. */
object PdfTools {
    // Mixed keeps small and medium files in memory, which is much faster, and spills big ones to disk.
    private fun memory() = MemoryUsageSetting.setupMixed(48L * 1024 * 1024)
    private fun locked() = ToolError("This PDF is locked. Use Unlock PDF first.", "هذا الملف مقفل. استخدم «فتح قفل PDF» أولاً.")

    private fun load(file: File): PDDocument {
        val doc = try {
            PDDocument.load(file, memory())
        } catch (e: InvalidPasswordException) {
            throw locked()
        }
        if (doc.isEncrypted) {
            doc.close()
            throw locked()
        }
        return doc
    }

    /** Reads "1-3, 5, 8-" style input into zero-based page numbers; null if it is not valid. */
    fun parsePages(text: String, count: Int): List<Int>? {
        val out = sortedSetOf<Int>()
        val parts = text.split(',', '،').map { it.trim() }.filter { it.isNotEmpty() }
        for (part in parts) {
            val match = Regex("""(\d+)\s*(?:(-)\s*(\d+)?)?""").matchEntire(part) ?: return null
            val first = match.groupValues[1].toIntOrNull() ?: return null
            val last = when {
                match.groupValues[2].isEmpty() -> first
                match.groupValues[3].isEmpty() -> count
                else -> match.groupValues[3].toIntOrNull() ?: return null
            }
            if (first < 1 || last > count || first > last) return null
            out.addAll(first - 1 until last)
        }
        return out.toList().ifEmpty { null }
    }

    fun merge(inputs: List<File>, target: File) {
        if (inputs.size < 2) throw ToolError("Choose at least two PDFs.", "اختر ملفين على الأقل.")
        inputs.forEach { load(it).close() }
        val merger = PDFMergerUtility()
        inputs.forEach { merger.addSource(it) }
        merger.destinationFileName = target.path
        merger.mergeDocuments(memory())
    }

    fun extractPages(input: File, pages: String, target: File) = copyPages(input, target) { count ->
        parsePages(pages, count) ?: throw badPages(count)
    }

    fun removePages(input: File, pages: String, target: File) = copyPages(input, target) { count ->
        val gone = (parsePages(pages, count) ?: throw badPages(count)).toSet()
        (0 until count).filter { it !in gone }.ifEmpty {
            throw ToolError("At least one page has to stay.", "يجب أن تبقى صفحة واحدة على الأقل.")
        }
    }

    private fun badPages(count: Int) = ToolError(
        "Enter pages between 1 and $count, for example 1-3, 5.", "أدخل صفحات بين 1 و$count، مثلاً 1-3, 5.",
    )

    private fun copyPages(input: File, target: File, choose: (Int) -> List<Int>) {
        load(input).use { source ->
            val keep = choose(source.numberOfPages)
            PDDocument().use { out ->
                keep.forEach { index ->
                    val from = source.getPage(index)
                    val box = from.mediaBox
                    val crop = from.cropBox
                    val resources = from.resources
                    val rotation = from.rotation
                    // Links and form fields point at other pages, which would carry those pages
                    // (including removed ones) into the new file.
                    from.annotations = from.annotations.filter { it.subtype != "Link" }.onEach {
                        it.cosObject.removeItem(COSName.PARENT)
                        it.cosObject.removeItem(COSName.P)
                        it.cosObject.removeItem(COSName.getPDFName("Popup"))
                        it.cosObject.removeItem(COSName.getPDFName("IRT"))
                    }
                    from.cosObject.removeItem(COSName.getPDFName("B"))
                    from.cosObject.removeItem(COSName.getPDFName("AA"))
                    val page = out.importPage(from)
                    page.mediaBox = box
                    page.cropBox = crop
                    resources?.let { page.resources = it }
                    page.rotation = rotation
                }
                out.save(target)
            }
        }
    }

    /** Turns the pages named (all of them when [pages] is blank) by [degrees] clockwise. */
    fun rotate(input: File, pages: String, degrees: Int, target: File) {
        load(input).use { doc ->
            val count = doc.numberOfPages
            val chosen = if (pages.isBlank()) (0 until count).toList() else parsePages(pages, count) ?: throw badPages(count)
            chosen.forEach {
                val page = doc.getPage(it)
                // Saved ink is placed by how the page stood, so on a turned page it stays as drawn.
                forgetInk(page)
                page.rotation = ((page.rotation + degrees) % 360 + 360) % 360
            }
            doc.save(target)
        }
    }

    /**
     * Puts a picture on page [page] with its top left at ([x], [y]), [width] wide, all as fractions of
     * the page's width as shown. With [ownPage] it goes, centred, on a new page after that one instead.
     */
    fun addImage(input: File, picture: File, page: Int, x: Float, y: Float, width: Float, ownPage: Boolean, target: File) {
        load(input).use { doc ->
            val bitmap = pictureToPlace(picture)
            val ratio = bitmap.height.toFloat() / bitmap.width
            val image = try {
                if (bitmap.hasAlpha()) LosslessFactory.createFromImage(doc, bitmap) else JPEGFactory.createFromImage(doc, bitmap, 0.9f)
            } finally {
                bitmap.recycle()
            }
            val near = doc.getPage(page.coerceIn(0, doc.numberOfPages - 1))
            val frame = Frame(near)
            if (ownPage) {
                val added = PDPage(PDRectangle(frame.width, frame.height))
                doc.pages.insertAfter(added, near)
                val margin = frame.width * 0.05f
                val w = minOf(frame.width - 2 * margin, (frame.height - 2 * margin) / ratio)
                PDPageContentStream(doc, added).use {
                    it.drawImage(image, (frame.width - w) / 2, (frame.height - w * ratio) / 2, w, w * ratio)
                }
            } else {
                val bottom = y + width * ratio
                val origin = frame.map(x, bottom)
                val right = frame.map(x + width, bottom)
                val up = frame.map(x, y)
                PDPageContentStream(doc, near, PDPageContentStream.AppendMode.APPEND, true, true).use {
                    it.drawImage(
                        image,
                        com.tom_roush.pdfbox.util.Matrix(right.x - origin.x, right.y - origin.y, up.x - origin.x, up.y - origin.y, origin.x, origin.y),
                    )
                }
            }
            doc.save(target)
        }
    }

    /** A picture to lay on a page. A PNG keeps what is see-through in it, such as round a signature. */
    private fun pictureToPlace(file: File): Bitmap {
        val unreadable = ToolError("That picture cannot be read.", "لا يمكن قراءة هذه الصورة.")
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outMimeType != "image/png") return decodeUpright({ file.inputStream() }, PICTURE_SIDE) ?: throw unreadable
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > PICTURE_SIDE) sample *= 2
        return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: throw unreadable
    }

    fun protect(input: File, password: String, target: File) {
        if (password.isEmpty()) throw ToolError("Enter a password.", "أدخل كلمة مرور.")
        load(input).use { doc ->
            val policy = StandardProtectionPolicy(UUID.randomUUID().toString(), password, AccessPermission())
            policy.encryptionKeyLength = 256
            policy.isPreferAES = true
            doc.protect(policy)
            doc.save(target)
        }
    }

    fun unlock(input: File, password: String, target: File) {
        val doc = try {
            PDDocument.load(input, password, memory())
        } catch (e: InvalidPasswordException) {
            throw ToolError("That password is not right.", "كلمة المرور غير صحيحة.")
        }
        doc.use {
            if (!it.isEncrypted) throw ToolError("This PDF is not locked.", "هذا الملف غير مقفل.")
            it.isAllSecurityToBeRemoved = true
            it.save(target)
        }
    }

    /** A picture inside a PDF and every place that shows it. */
    private class Slot(val image: PDImageXObject) {
        val places = ArrayList<Pair<PDResources, COSName>>()
    }

    /** One picture ready to be squeezed: its JPEG bytes as stored, or a bitmap already made smaller. */
    private class Job(val slot: Slot, val jpeg: ByteArray?, val bitmap: Bitmap?, val original: Long) {
        val weight: Long get() = jpeg?.size?.toLong() ?: (bitmap?.byteCount ?: 0).toLong()
    }

    private val JPEG_FILTERS = listOf(COSName.DCT_DECODE.name, COSName.DCT_DECODE_ABBREVIATION.name)
    private val PICTURE_SPACES = setOf("DeviceRGB", "DeviceGray", "ICCBased", "CalRGB", "CalGray", "Indexed")
    private const val RAW_PIXEL_LIMIT = 40_000_000L
    private const val BATCH_BYTES = 32L * 1024 * 1024

    /**
     * Makes the file smaller. Up to SMALLEST only the large pictures inside are re-encoded at a lower size
     * and quality; text, fonts and vector drawing are left exactly as they are, so no words are lost.
     * MAXIMUM also turns picture-heavy pages into pictures (see [CompressLevel]).
     */
    fun compress(
        input: File, target: File, level: CompressLevel = CompressLevel.RECOMMENDED,
        /** Told how much is done, from 0 to 1. */
        progress: (Float) -> Unit = {},
    ): CompressReport {
        val report = if (level.rasterizes) compressPages(input, target, level, progress)
        else compressPictures(input, target, level, progress)
        if (target.length() >= input.length()) {
            target.delete()
            throw ToolError("This PDF is already about as small as it can get.", "هذا الملف صغير بالفعل ولا يمكن ضغطه أكثر.")
        }
        // The text is untouched by design; this only confirms that the new file opens with every page.
        val intact = runCatching { load(target).use { it.numberOfPages == report.pages } }.getOrDefault(false)
        if (!intact) {
            target.delete()
            throw ToolError(
                "Compressing did not work for this file. Your original is unchanged.",
                "لم ينجح الضغط لهذا الملف. الملف الأصلي لم يتغير.",
            )
        }
        return report
    }

    private class Squeezed(val found: Int, val shrunk: Int, val skipped: Int)

    /** Re-encodes the large pictures on several threads at once; transparent pictures keep their transparency. */
    private fun squeezePictures(doc: PDDocument, level: CompressLevel, progress: (Float) -> Unit): Squeezed {
        var shrunk = 0
        // Maximum also goes after the smaller pictures.
        val all = findPictures(doc, if (level.rasterizes) 40_000 else 200_000)
        val slots = all.slots
        val found = slots.size + all.rejected
        var skipped = all.rejected
        val workers = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors().coerceIn(2, 4))
        try {
            var next = 0
            while (next < slots.size) {
                // Pictures are handled in batches so that their bytes never fill the memory.
                val jobs = ArrayList<Job>()
                var weight = 0L
                while (next < slots.size && jobs.size < 24 && weight < BATCH_BYTES) {
                    val job = prepare(slots[next++], level)
                    if (job == null) {
                        skipped++
                        continue
                    }
                    jobs += job
                    weight += job.weight
                }
                if (jobs.isEmpty()) continue
                val running = jobs.map { job -> workers.submit(Callable<ByteArray?> { squeeze(job, level) }) }
                val results = running.mapIndexed { i, future ->
                    val made = runCatching { future.get() }.getOrNull()
                    progress((next - jobs.size + i + 1f) / slots.size)
                    made
                }
                // One picture that cannot be swapped is simply left as it was.
                jobs.forEachIndexed { i, job ->
                    val bytes = results[i]
                    if (bytes != null && runCatching { replace(doc, job.slot, bytes) }.isSuccess) shrunk++ else skipped++
                }
            }
        } finally {
            workers.shutdownNow()
        }
        return Squeezed(found, shrunk, skipped)
    }

    private fun compressPictures(input: File, target: File, level: CompressLevel, progress: (Float) -> Unit): CompressReport =
        load(input).use { doc ->
            progress(0.1f)
            val done = squeezePictures(doc, level) { progress(0.1f + it * 0.75f) }
            progress(0.85f)
            doc.save(target)
            progress(1f)
            CompressReport(done.found, done.shrunk, done.skipped, 0, doc.numberOfPages)
        }

    private class Shot(val bitmap: Bitmap, val width: Float, val height: Float)

    private class Pending(val index: Int, val budget: Long, val picture: Future<PagePicture>)

    /** Pages lighter than this are never worth turning into a picture. */
    private const val LIGHT_PAGE = 40_000L

    /** The long edge for black-and-white pages: more pixels than a colour page, and still smaller. */
    private const val BILEVEL_SIDE = 1650

    /**
     * MAXIMUM, in two steps. First every picture is squeezed and hidden leftovers are dropped; that file
     * keeps all its text. Then each heavy page is drawn once, and the drawing replaces the page only when
     * it is clearly smaller. Pages are changed in place, so the contents list survives. Pages with form
     * fields or comments are left alone. The smaller of the two files is the result.
     */
    private fun compressPages(input: File, target: File, level: CompressLevel, progress: (Float) -> Unit): CompressReport {
        val plain = File(target.path + ".plain")
        val workers = Executors.newFixedThreadPool(2)
        try {
            val squeezed = load(input).use { doc ->
                progress(0.05f)
                val done = squeezePictures(doc, level) { progress(0.05f + it * 0.35f) }
                dropLeftovers(doc)
                doc.save(plain)
                done
            }
            var pictured = 0
            var total = 0
            load(plain).use { doc ->
                total = doc.numberOfPages
                val budgets = pageWeights(doc)
                ParcelFileDescriptor.open(input, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                    PdfRenderer(fd).use { renderer ->
                        val queue = ArrayDeque<Pending>()
                        fun settle() {
                            val next = queue.removeFirst()
                            val picture = try {
                                next.picture.get()
                            } catch (e: ExecutionException) {
                                throw e.cause ?: e
                            }
                            if (picture.bytes.size < next.budget * 0.85) {
                                putPicture(doc, doc.getPage(next.index), picture)
                                pictured++
                            }
                        }
                        for (i in 0 until total) {
                            progress(0.45f + 0.45f * i / total)
                            if (budgets[i] < LIGHT_PAGE || !onlyLinks(doc.getPage(i))) continue
                            val shot = renderPage(renderer, i, BILEVEL_SIDE)
                            queue.addLast(Pending(i, budgets[i], workers.submit(Callable { encodePage(shot, level) })))
                            if (queue.size > 2) settle()
                        }
                        while (queue.isNotEmpty()) settle()
                    }
                }
                progress(0.9f)
                if (pictured > 0) doc.save(target)
            }
            if (pictured == 0 || target.length() >= plain.length()) {
                plain.copyTo(target, overwrite = true)
                pictured = 0
            }
            return CompressReport(squeezed.found, squeezed.shrunk, squeezed.skipped, pictured, total)
        } finally {
            workers.shutdownNow()
            plain.delete()
        }
    }

    /** Thumbnails, editing data and description blocks that nobody sees, and uncompressed page text. */
    private fun dropLeftovers(doc: PDDocument) {
        val names = listOf("PieceInfo", "Metadata", "Thumb").map(COSName::getPDFName)
        names.forEach { doc.documentCatalog.cosObject.removeItem(it) }
        doc.pages.forEach { page ->
            names.forEach { page.cosObject.removeItem(it) }
            page.contentStreams.forEach { content ->
                val stream = content.cosObject
                if (stream.filters == null) {
                    val bytes = stream.createRawInputStream().use { it.readBytes() }
                    stream.createOutputStream(COSName.FLATE_DECODE).use { it.write(bytes) }
                }
            }
        }
    }

    /** What each page costs to store: its drawing commands plus its share of the pictures it shows. */
    private fun pageWeights(doc: PDDocument): LongArray {
        val pictures = (0 until doc.numberOfPages).map { picturesOn(doc.getPage(it)) }
        val uses = IdentityHashMap<COSStream, Int>()
        pictures.forEach { list -> list.forEach { uses[it] = (uses[it] ?: 0) + 1 } }
        return LongArray(doc.numberOfPages) { i ->
            var sum = pictures[i].sumOf { it.length / uses.getValue(it) }
            doc.getPage(i).contentStreams.forEach { sum += it.cosObject.length }
            sum
        }
    }

    private fun onlyLinks(page: PDPage) = runCatching { page.annotations.all { it.subtype == "Link" } }.getOrDefault(false)

    /** Swaps everything on a page for one picture of it. */
    private fun putPicture(doc: PDDocument, page: PDPage, picture: PagePicture) {
        // Links stay only where the page keeps the same shape, or they would point at the wrong place.
        val old = page.cropBox
        val same = page.rotation == 0 && old.lowerLeftX == 0f && old.lowerLeftY == 0f
        page.annotations = if (same) page.annotations else emptyList()
        // Resources inherited from higher up would keep the old pictures in the file.
        var parent = page.cosObject.getDictionaryObject(COSName.PARENT) as? COSDictionary
        val others = doc.pages.filter { it.cosObject !== page.cosObject }
        if (parent?.containsKey(COSName.RESOURCES) == true) {
            others.forEach { other -> other.resources?.let { other.resources = it } }
            while (parent != null) {
                parent.removeItem(COSName.RESOURCES)
                parent = parent.getDictionaryObject(COSName.PARENT) as? COSDictionary
            }
        }
        val box = PDRectangle(picture.width, picture.height)
        page.mediaBox = box
        page.cropBox = box
        page.rotation = 0
        page.resources = PDResources()
        val image = if (picture.bilevel) {
            PDImageXObject(
                doc, ByteArrayInputStream(picture.bytes), COSName.FLATE_DECODE,
                picture.pixelsWide, picture.pixelsHigh, 1, PDDeviceGray.INSTANCE,
            )
        } else {
            JPEGFactory.createFromStream(doc, ByteArrayInputStream(picture.bytes))
        }
        PDPageContentStream(doc, page).use { it.drawImage(image, 0f, 0f, picture.width, picture.height) }
    }

    private fun renderPage(renderer: PdfRenderer, index: Int, side: Int): Shot =
        renderer.openPage(index).use { page ->
            val scale = minOf(side.toFloat() / maxOf(page.width, page.height), 3f)
            val bitmap = Bitmap.createBitmap(
                (page.width * scale).roundToInt().coerceAtLeast(1),
                (page.height * scale).roundToInt().coerceAtLeast(1),
                Bitmap.Config.ARGB_8888,
            )
            bitmap.eraseColor(Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            Shot(bitmap, page.width.toFloat(), page.height.toFloat())
        }

    private fun encodePage(shot: Shot, level: CompressLevel): PagePicture {
        val full = shot.bitmap
        try {
            val size = fitLongSide(full.width, full.height, level.pageSide)
            val small = if (size[0] != full.width) Bitmap.createScaledBitmap(full, size[0], size[1], true) else full
            val jpeg = ByteArrayOutputStream()
            small.compress(Bitmap.CompressFormat.JPEG, level.quality, jpeg)
            if (small !== full) small.recycle()
            val bits = oneBit(full)
            // One bit per pixel is much sharper on text, so it wins even when it is a little larger.
            return if (bits != null && bits.size < jpeg.size() * 1.3) {
                PagePicture(bits, shot.width, shot.height, true, full.width, full.height)
            } else {
                PagePicture(jpeg.toByteArray(), shot.width, shot.height)
            }
        } finally {
            full.recycle()
        }
    }

    /** The page packed at one bit per pixel, or null when it has colour or shades of grey to lose. */
    internal fun oneBit(bitmap: Bitmap): ByteArray? {
        val width = bitmap.width
        val height = bitmap.height
        val line = IntArray(width)
        val stride = (width + 7) / 8
        val packed = ByteArray(stride * height)
        var colored = 0
        var middle = 0
        for (y in 0 until height) {
            bitmap.getPixels(line, 0, width, 0, y, width, 1)
            for (x in 0 until width) {
                val p = line[x]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                if (maxOf(r, g, b) - minOf(r, g, b) > 48) colored++
                val light = (r * 3 + g * 6 + b) / 10
                if (light in 70..185) middle++
                if (light > 150) packed[y * stride + x / 8] = (packed[y * stride + x / 8].toInt() or (0x80 ushr (x % 8))).toByte()
            }
        }
        val all = width.toLong() * height
        if (colored > all / 100 || middle > all * 8 / 100) return null
        val deflater = Deflater(Deflater.BEST_COMPRESSION)
        try {
            deflater.setInput(packed)
            deflater.finish()
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            while (!deflater.finished()) out.write(buffer, 0, deflater.deflate(buffer))
            return out.toByteArray()
        } finally {
            deflater.end()
        }
    }

    /** The pictures a page shows, each listed once. */
    private fun picturesOn(page: PDPage): List<COSStream> {
        val seen = Collections.newSetFromMap(IdentityHashMap<Any, Boolean>())
        val found = ArrayList<COSStream>()
        fun walk(resources: PDResources?) {
            if (resources == null || !seen.add(resources.cosObject)) return
            for (name in resources.xObjectNames.toList()) {
                when (val x = runCatching { resources.getXObject(name) }.getOrNull()) {
                    is PDFormXObject -> walk(x.resources)
                    is PDImageXObject -> if (seen.add(x.cosObject)) found.add(x.cosObject)
                    else -> Unit
                }
            }
        }
        walk(page.resources)
        return found
    }

    /** Every picture worth squeezing, once each, with the places that show it. */
    private class Found(val slots: List<Slot>, val rejected: Int)

    private fun findPictures(doc: PDDocument, smallest: Int): Found {
        val known = IdentityHashMap<COSStream, Slot>()
        val ordered = ArrayList<Slot>()
        val visited = Collections.newSetFromMap(IdentityHashMap<Any, Boolean>())
        val refused = Collections.newSetFromMap(IdentityHashMap<Any, Boolean>())
        var rejected = 0
        fun walk(resources: PDResources?) {
            if (resources == null || !visited.add(resources.cosObject)) return
            for (name in resources.xObjectNames.toList()) {
                when (val x = runCatching { resources.getXObject(name) }.getOrNull()) {
                    is PDFormXObject -> walk(x.resources)
                    is PDImageXObject -> if (worthSqueezing(x, smallest)) {
                        val slot = known.getOrPut(x.cosObject) { Slot(x).also { ordered.add(it) } }
                        slot.places.add(resources to name)
                    } else if (refused.add(x.cosObject)) {
                        rejected++
                    }
                    else -> Unit
                }
            }
        }
        doc.pages.forEach { walk(it.resources) }
        return Found(ordered, rejected)
    }

    private fun worthSqueezing(image: PDImageXObject, smallest: Int): Boolean = runCatching {
        val cos = image.cosObject
        if (image.isStencil || image.bitsPerComponent != 8) return@runCatching false
        // A colour-key mask names exact colours, which a lossy copy would no longer match.
        if (cos.containsKey(COSName.DECODE) || cos.getDictionaryObject(COSName.MASK) is COSArray) return@runCatching false
        val space = image.colorSpace
        if (space.name !in PICTURE_SPACES) return@runCatching false
        val parts = space.numberOfComponents
        if (parts != 1 && parts != 3) return@runCatching false
        image.width.toLong() * image.height >= smallest
    }.getOrDefault(false)

    /** Reads what a worker thread needs, so that only the main thread ever touches the PDF. */
    private fun prepare(slot: Slot, level: CompressLevel): Job? = runCatching {
        val image = slot.image
        val original = image.cosObject.length
        if (image.suffix == "jpg") {
            // A stored JPEG is decoded straight at the smaller size, which is far faster and lighter.
            val jpeg = image.createInputStream(JPEG_FILTERS).use { it.readBytes() }
            return@runCatching Job(slot, jpeg, null, original)
        }
        if (image.width.toLong() * image.height > RAW_PIXEL_LIMIT) return@runCatching null
        val decoded = image.image
        val size = fitLongSide(decoded.width, decoded.height, level.longSide)
        val bitmap = if (size[0] != decoded.width) Bitmap.createScaledBitmap(decoded, size[0], size[1], true) else decoded
        if (bitmap !== decoded) decoded.recycle()
        Job(slot, null, bitmap, original)
    }.getOrNull()

    /** The new JPEG bytes, or null when they would not be smaller than what is already in the file. */
    private fun squeeze(job: Job, level: CompressLevel): ByteArray? {
        val bitmap = job.bitmap ?: job.jpeg?.let { decodeReduced(it, level) } ?: return null
        try {
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, level.quality, out)
            return if (out.size() >= job.original) null else out.toByteArray()
        } finally {
            bitmap.recycle()
        }
    }

    private fun decodeReduced(jpeg: ByteArray, level: CompressLevel): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val size = fitLongSide(bounds.outWidth, bounds.outHeight, level.longSide)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= size[0] && bounds.outHeight / (sample * 2) >= size[1]) sample *= 2
        val decoded = BitmapFactory.decodeByteArray(
            jpeg, 0, jpeg.size, BitmapFactory.Options().apply { inSampleSize = sample },
        ) ?: return null
        if (decoded.width == size[0] && decoded.height == size[1]) return decoded
        val scaled = Bitmap.createScaledBitmap(decoded, size[0], size[1], true)
        if (scaled !== decoded) decoded.recycle()
        return scaled
    }

    private fun replace(doc: PDDocument, slot: Slot, bytes: ByteArray) {
        val old = slot.image.cosObject
        val fresh = JPEGFactory.createFromStream(doc, ByteArrayInputStream(bytes))
        // Transparency belongs to the picture, so it moves over unchanged.
        for (key in listOf(COSName.SMASK, COSName.MASK)) {
            old.getDictionaryObject(key)?.let { fresh.cosObject.setItem(key, it) }
        }
        slot.places.forEach { (resources, name) -> resources.put(name, fresh) }
    }

    private const val PICTURE_SIDE = 2200
    private const val PICTURE_QUALITY = 82

    /** One finished page: the picture as JPEG and the page size in points. */
    private class PagePicture(
        val bytes: ByteArray, val width: Float, val height: Float,
        val bilevel: Boolean = false, val pixelsWide: Int = 0, val pixelsHigh: Int = 0,
    )

    /** Pictures are decoded and encoded on two threads while the PDF is assembled in order on this one. */
    fun imagesToPdf(
        images: List<File>, target: File, edits: List<ImageEdit> = emptyList(), progress: (Float) -> Unit = {},
    ) {
        if (images.isEmpty()) throw ToolError("Choose at least one picture.", "اختر صورة واحدة على الأقل.")
        val workers = Executors.newFixedThreadPool(2)
        try {
            val queue = ArrayDeque<Future<PagePicture>>()
            var next = 0
            fun fill() {
                while (next < images.size && queue.size < 4) {
                    val index = next++
                    queue.addLast(workers.submit(Callable { pagePicture(images[index], edits.getOrNull(index) ?: ImageEdit()) }))
                }
            }
            PDDocument(memory()).use { doc ->
                fill()
                while (queue.isNotEmpty()) {
                    val picture = try {
                        queue.removeFirst().get()
                    } catch (e: ExecutionException) {
                        throw e.cause ?: e
                    }
                    fill()
                    val page = PDPage(PDRectangle(picture.width, picture.height))
                    doc.addPage(page)
                    val image = JPEGFactory.createFromStream(doc, ByteArrayInputStream(picture.bytes))
                    PDPageContentStream(doc, page).use { it.drawImage(image, 0f, 0f, picture.width, picture.height) }
                    progress(0.95f * doc.numberOfPages / images.size)
                }
                doc.save(target)
            }
        } finally {
            workers.shutdownNow()
        }
    }

    private fun pagePicture(file: File, edit: ImageEdit): PagePicture {
        val decoded = decodeUpright({ file.inputStream() }, PICTURE_SIDE)
            ?: throw ToolError("One of those files is not a picture this phone can read.", "أحد الملفات ليس صورة يمكن للهاتف قراءتها.")
        val bitmap = shaped(decoded, edit)
        try {
            val bytes = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, PICTURE_QUALITY, bytes)
            val scale = 842f / maxOf(bitmap.width, bitmap.height)
            return PagePicture(bytes.toByteArray(), bitmap.width * scale, bitmap.height * scale)
        } finally {
            bitmap.recycle()
        }
    }

    /** Turns the picture, then cuts it; the original bitmap is recycled. */
    private fun shaped(source: Bitmap, edit: ImageEdit): Bitmap {
        var bitmap = source
        val turns = ((edit.turns % 4) + 4) % 4
        if (turns != 0) {
            val turned = Bitmap.createBitmap(
                bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { setRotate(90f * turns) }, true,
            )
            if (turned !== bitmap) bitmap.recycle()
            bitmap = turned
        }
        val box = cropPixels(bitmap.width, bitmap.height, edit)
        if (box != null && (box[2] != bitmap.width || box[3] != bitmap.height)) {
            val cut = Bitmap.createBitmap(bitmap, box[0], box[1], box[2], box[3])
            if (cut !== bitmap) bitmap.recycle()
            bitmap = cut
        }
        return bitmap
    }

    /** One JPEG per page, in a zip. The next page is drawn while the last one is being saved. */
    fun pdfToImages(input: File, target: File, progress: (Float) -> Unit = {}) {
        load(input).close()
        val writer = Executors.newSingleThreadExecutor()
        try {
            ParcelFileDescriptor.open(input, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                PdfRenderer(fd).use { renderer ->
                    ZipOutputStream(target.outputStream().buffered(1 shl 16)).use { zip ->
                        // JPEG pictures are already packed; storing them is faster and just as small.
                        zip.setLevel(Deflater.NO_COMPRESSION)
                        var pending: Future<*>? = null
                        fun finish() {
                            try {
                                pending?.get()
                            } catch (e: ExecutionException) {
                                throw e.cause ?: e
                            }
                            pending = null
                        }
                        try {
                            for (i in 0 until renderer.pageCount) {
                                val bitmap = renderer.openPage(i).use { page ->
                                    val scale = minOf(2f, 2480f / maxOf(page.width, page.height))
                                    val drawn = Bitmap.createBitmap(
                                        (page.width * scale).toInt().coerceAtLeast(1), (page.height * scale).toInt().coerceAtLeast(1),
                                        Bitmap.Config.ARGB_8888,
                                    )
                                    drawn.eraseColor(Color.WHITE)
                                    page.render(drawn, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                                    drawn
                                }
                                finish() // at most two pages are held at once
                                progress(i.toFloat() / renderer.pageCount)
                                pending = writer.submit(Runnable {
                                    zip.putNextEntry(ZipEntry("page-%03d.jpg".format(java.util.Locale.ROOT, i + 1)))
                                    bitmap.compress(Bitmap.CompressFormat.JPEG, 90, zip)
                                    zip.closeEntry()
                                    bitmap.recycle()
                                })
                            }
                            finish()
                        } finally {
                            writer.shutdown()
                            writer.awaitTermination(2, TimeUnit.MINUTES)
                        }
                    }
                }
            }
        } finally {
            writer.shutdownNow()
        }
    }

    /** True for a plain JPEG that can be copied out exactly as it is stored. */
    private fun storedAsJpeg(image: PDImageXObject): Boolean = runCatching {
        image.suffix == "jpg" && !image.cosObject.containsKey(COSName.DECODE) &&
            image.colorSpace.numberOfComponents.let { it == 1 || it == 3 }
    }.getOrDefault(false)

    /** The pictures stored inside the PDF, each once, in a zip. JPEGs are copied as they are; the rest become PNG. */
    fun extractImages(input: File, target: File, progress: (Float) -> Unit = {}) {
        var count = 0
        load(input).use { doc ->
            val seen = Collections.newSetFromMap(IdentityHashMap<Any, Boolean>())
            ZipOutputStream(target.outputStream().buffered(1 shl 16)).use { zip ->
                zip.setLevel(Deflater.NO_COMPRESSION)
                fun walk(resources: PDResources?) {
                    if (resources == null || !seen.add(resources.cosObject)) return
                    for (name in resources.xObjectNames) {
                        when (val x = runCatching { resources.getXObject(name) }.getOrNull()) {
                            is PDFormXObject -> walk(x.resources)
                            is PDImageXObject -> if (seen.add(x.cosObject) && !x.isStencil) {
                                val stored = if (storedAsJpeg(x)) {
                                    runCatching { x.createInputStream(JPEG_FILTERS).use { it.readBytes() } }.getOrNull()
                                } else null
                                if (stored != null && stored.isNotEmpty()) {
                                    count++
                                    zip.putNextEntry(ZipEntry("image-%03d.jpg".format(java.util.Locale.ROOT, count)))
                                    zip.write(stored)
                                    zip.closeEntry()
                                } else {
                                    val bitmap = runCatching { x.image }.getOrNull() ?: continue
                                    try {
                                        count++
                                        zip.putNextEntry(ZipEntry("image-%03d.png".format(java.util.Locale.ROOT, count)))
                                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, zip)
                                        zip.closeEntry()
                                    } finally {
                                        if (!bitmap.isRecycled) bitmap.recycle()
                                    }
                                }
                            }
                            else -> Unit
                        }
                    }
                }
                val pages = doc.numberOfPages
                doc.pages.forEachIndexed { i, page ->
                    walk(page.resources)
                    progress((i + 1f) / pages)
                }
            }
        }
        if (count == 0) {
            target.delete()
            throw ToolError("There are no pictures inside this PDF.", "لا توجد صور داخل هذا الملف.")
        }
    }
}
