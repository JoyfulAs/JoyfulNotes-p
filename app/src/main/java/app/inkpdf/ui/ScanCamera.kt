package app.inkpdf.ui

import app.inkpdf.model.ScanLook
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.produceState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Image
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.core.FocusMeteringAction
import android.util.Size
import android.os.SystemClock
import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import app.inkpdf.data.ScanImages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.inkpdf.AppViewModel
import app.inkpdf.model.Crop
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.abs

/** How long the phone and the page must be still before a picture is taken. */
private const val STILL_MS = 1400L
private const val GIVE_UP_MS = 3500L
private const val MOVING = 6f

/** The furthest any corner moved between two outlines. */
private fun moved(a: Crop, b: Crop) = a.points.indices.maxOf { abs(a.points[it] - b.points[it]) }

private class Seen(val page: Crop, val shape: Float, val glance: IntArray)

/** How much two frames differ, ignoring the camera getting lighter or darker. */
private fun difference(a: IntArray, b: IntArray): Float {
    val shift = (a.sum() - b.sum()) / a.size
    return a.indices.sumOf { abs(a[it] - b[it] - shift) }.toFloat() / a.size
}

/** The page outline in one camera frame, turned upright, with the frame's width over height. */
private fun outline(frame: ImageProxy): Seen {
    val plane = frame.planes[0]
    val buffer = plane.buffer
    val step = maxOf(1, maxOf(frame.width, frame.height) / 640)
    val width = frame.width / step
    val height = frame.height / step
    val pixels = IntArray(width * height) {
        val v = buffer.get((it / width) * step * plane.rowStride + (it % width) * step * plane.pixelStride).toInt() and 255
        (v shl 16) or (v shl 8) or v
    }
    val turns = frame.imageInfo.rotationDegrees / 90
    val found = Crop.find(pixels, width, height)
    val upright = if (found.isWhole) found else {
        val points = (0..3).map { Crop.turned(found.x(it), found.y(it), turns) }
        val first = points.indices.minBy { points[it].first + points[it].second }
        Crop((0..3).flatMap { points[(first + it) % 4].toList() })
    }
    val shape = if (turns % 2 == 0) width.toFloat() / height else height.toFloat() / width
    val glance = IntArray(32 * 32) { pixels[(it / 32) * height / 32 * width + (it % 32) * width / 32] and 255 }
    return Seen(upright, shape, glance)
}

/**
 * The viewfinder: outlines the page as the phone is aimed and takes the picture by itself once
 * the outline holds still. Several pages can be taken one after another.
 */
@Composable
fun ScanCamera(model: AppViewModel) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val rotation = LocalConfiguration.current.orientation
    fun granted() = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    var allowed by remember { mutableStateOf(granted()) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    LaunchedEffect(Unit) { if (!allowed) ask.launch(Manifest.permission.CAMERA) }

    var page by remember { mutableStateOf(Crop.WHOLE) }
    var shape by remember { mutableFloatStateOf(0.75f) }
    var auto by remember { mutableStateOf(true) }
    var light by remember { mutableStateOf(false) }
    var taking by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    val motion = remember { object { var glance: IntArray? = null; var since = 0L; var focused = false; var sharp = false; var asked = 0L; var blurred = 0 } }
    // The page just taken: not taken again until the phone has moved on.
    var taken by remember { mutableStateOf<Crop?>(null) }
    var blurry by remember { mutableStateOf(false) }
    // Done was tapped while a picture was still being saved.
    var closing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var camera by remember { mutableStateOf<Camera?>(null) }

    val view = remember { PreviewView(context).apply {
        scaleType = PreviewView.ScaleType.FIT_CENTER
        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
    } }
    val shape43 = remember {
        ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY).build()
    }
    val capture = remember {
        ImageCapture.Builder().setResolutionSelector(shape43)
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build()
    }
    val analysis = remember {
        // Frames large enough for the faint edge of paper on a light table.
        val sharper = ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            .setResolutionStrategy(ResolutionStrategy(Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
            .build()
        ImageAnalysis.Builder().setResolutionSelector(sharper)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
    }
    val worker = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) { onDispose { worker.shutdown() } }

    // A blink and a tap in the hand, so it is clear a picture was taken without reading anything.
    val flash = remember { Animatable(0f) }
    val haptics = LocalHapticFeedback.current

    fun shoot() {
        if (taking || closing || camera == null) return
        taking = true
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            flash.snapTo(0.75f)
            flash.animateTo(0f, tween(220, easing = EaseOut))
        }
        taken = page
        ready = false
        val seen = page
        val file = File.createTempFile("shot", ".jpg", context.cacheDir)
        capture.takePicture(
            ImageCapture.OutputFileOptions.Builder(file).build(),
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(results: ImageCapture.OutputFileResults) {
                    scope.launch {
                        val (found, soft) = withContext(Dispatchers.IO) {
                            val found = ScanImages.findPage(file).takeUnless { it.isWhole } ?: seen
                            found to ScanImages.isBlurred(file, found)
                        }
                        // Twice is enough: a page that is soft by nature must not be impossible to scan.
                        if (soft && motion.blurred < 2 && !closing) {
                            motion.blurred++
                            blurry = true
                            file.delete()
                            taken = null
                            motion.focused = false
                            motion.sharp = false
                            motion.since = SystemClock.elapsedRealtime()
                            taking = false
                        } else {
                            motion.blurred = 0
                            blurry = false
                            if (soft) model.message = "Kept, but it looks blurred. Check it before saving." to
                                "حُفظت، لكنها تبدو غير واضحة. راجعها قبل الحفظ."
                            model.scanned(listOf(Uri.fromFile(file)), found, known = true) {
                                file.delete()
                                taking = false
                                if (closing) model.scanning = false
                            }
                        }
                    }
                }

                override fun onError(e: ImageCaptureException) {
                    file.delete()
                    taking = false
                    model.message = "The picture could not be taken." to "تعذر التقاط الصورة."
                }
            },
        )
    }

    DisposableEffect(allowed, owner) {
        var provider: ProcessCameraProvider? = null
        var gone = false
        if (allowed) {
            val future = ProcessCameraProvider.getInstance(context)
            val main = ContextCompat.getMainExecutor(context)
            future.addListener({
                if (!gone) runCatching {
                    val found = future.get()
                    provider = found
                    val preview = Preview.Builder().setResolutionSelector(shape43).build()
                    preview.setSurfaceProvider(view.surfaceProvider)
                    analysis.setAnalyzer(worker) { frame ->
                        val now = frame.use { outline(it) }
                        main.execute {
                            val time = SystemClock.elapsedRealtime()
                            val before = motion.glance
                            motion.glance = now.glance
                            val shaking = before == null || difference(now.glance, before) > MOVING
                            val next = now.page
                            val held = !shaking && !next.isWhole && !page.isWhole && moved(next, page) < 0.02f
                            if (!held) {
                                motion.since = time
                                motion.focused = false
                                motion.sharp = false
                            }
                            // Focus on the page as soon as it settles, so it is sharp when the time is up.
                            if (held && !motion.focused && time - motion.since > 250) {
                                motion.focused = true
                                val x = (0..3).sumOf { next.x(it).toDouble() }.toFloat() / 4
                                val y = (0..3).sumOf { next.y(it).toDouble() }.toFloat() / 4
                                val w = minOf(view.width.toFloat(), view.height * now.shape)
                                val h = w / now.shape
                                val point = view.meteringPointFactory.createPoint((view.width - w) / 2 + x * w, (view.height - h) / 2 + y * h)
                                motion.asked = time
                                val asked = time
                                val focusing = camera?.cameraControl?.startFocusAndMetering(FocusMeteringAction.Builder(point).build())
                                // A later request cancels this one, so only the latest one counts.
                                focusing?.addListener({ if (motion.asked == asked) motion.sharp = true }, main)
                            }
                            // The picture waits for the lens; a phone that never answers is not waited for for ever.
                            ready = held && time - motion.since >= STILL_MS && (motion.sharp || time - motion.since >= GIVE_UP_MS)
                            page = next
                            shape = now.shape
                            // Another page is expected once something has moved.
                            val last = taken
                            if (last != null && !taking && (shaking || next.isWhole || moved(next, last) > 0.15f)) taken = null
                        }
                    }
                    found.unbindAll()
                    camera = found.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture, analysis)
                }.onFailure { model.message = "The camera could not be opened." to "تعذر فتح الكاميرا." }
            }, main)
        }
        onDispose {
            gone = true
            analysis.clearAnalyzer()
            provider?.unbindAll()
            camera = null
        }
    }
    LaunchedEffect(rotation, camera) {
        view.display?.rotation?.let {
            capture.targetRotation = it
            analysis.targetRotation = it
        }
    }
    LaunchedEffect(ready, auto, taken) {
        if (auto && ready && taken == null) shoot()
    }
    LaunchedEffect(light, camera) { camera?.cameraControl?.enableTorch(light) }
    fun leave() {
        model.scan?.retake = null
        model.scanning = false
    }
    BackHandler { leave() }

    val count = model.scan?.pages?.size ?: 0
    val accent = MaterialTheme.colorScheme.primary
    Surface(Modifier.fillMaxSize(), color = Color.Black) {
        Column(Modifier.safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                IconButton(onClick = { leave() }) {
                    Icon(InkIcons.Close, tr("Close camera", "إغلاق الكاميرا"), tint = Color.White)
                }
                Box(Modifier.weight(1f))
                FilterChip(auto, { auto = !auto }, { Text(tr("Auto", "تلقائي"), color = if (auto) Color.Unspecified else Color.White) })
                FilterChip(light, { light = !light }, { Text(tr("Light", "الإضاءة"), color = if (light) Color.Unspecified else Color.White) })
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (allowed) {
                    AndroidView({ view }, Modifier.fillMaxSize())
                    Canvas(Modifier.fillMaxSize()) {
                        if (page.isWhole) return@Canvas
                        // Where the camera picture sits inside the view.
                        val w = minOf(size.width, size.height * shape)
                        val h = w / shape
                        val corners = (0..3).map {
                            Offset((size.width - w) / 2 + page.x(it) * w, (size.height - h) / 2 + page.y(it) * h)
                        }
                        val path = Path().apply {
                            moveTo(corners[0].x, corners[0].y)
                            corners.drop(1).forEach { lineTo(it.x, it.y) }
                            close()
                        }
                        drawPath(path, accent.copy(alpha = 0.18f))
                        drawPath(path, accent, style = Stroke(3.dp.toPx()))
                        corners.forEach { drawCircle(accent, 7.dp.toPx(), it) }
                    }
                    // Read while drawing, so the blink does not recompose the camera screen.
                    Canvas(Modifier.fillMaxSize()) { if (flash.value > 0f) drawRect(Color.White, alpha = flash.value) }
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(tr("Allow the camera to scan pages.", "اسمح باستخدام الكاميرا لمسح الصفحات."), color = Color.White)
                        TextButton({ ask.launch(Manifest.permission.CAMERA) }) { Text(tr("Allow", "سماح")) }
                    }
                }
            }
            Text(
                when {
                    taking -> tr("Saving…", "جارٍ الحفظ…")
                    blurry -> tr("That one was blurred. Hold steadier.", "كانت الصورة غير واضحة. ثبّت الهاتف أكثر.")
                    page.isWhole -> tr("Looking for the page…", "جارٍ البحث عن الصفحة…")
                    auto && taken == null -> tr("Hold still…", "ثبّت الهاتف…")
                    auto -> tr("Turn to the next page", "انتقل للصفحة التالية")
                    else -> tr("Page found", "تم العثور على الصفحة")
                },
                Modifier.align(Alignment.CenterHorizontally).padding(8.dp), color = Color.White, fontSize = 14.sp,
            )
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                // The page just taken, to see that it came out; a tap goes to look over them all.
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    val latest = model.scan?.pages?.lastOrNull()
                    val small by produceState<ImageBitmap?>(null, latest) {
                        value = latest?.let {
                            withContext(Dispatchers.IO) { ScanImages.load(it.file, 160, ScanLook.ORIGINAL, it.turn, it.crop)?.asImageBitmap() }
                        }
                    }
                    small?.let {
                        val look = tr("Look over the pages", "راجع الصفحات")
                        Image(
                            it, look,
                            Modifier.padding(end = 8.dp).size(48.dp, 64.dp).clip(RoundedCornerShape(6.dp))
                                .border(2.dp, Color.White, RoundedCornerShape(6.dp))
                                .clickable(enabled = !taking) { leave() },
                            contentScale = ContentScale.Crop,
                        )
                    }
                    if (count > 0) Text("$count " + tr("pages", "صفحة"), color = Color.White)
                }
                val name = tr("Take picture", "التقاط صورة")
                Box(
                    Modifier.size(72.dp).border(4.dp, Color.White, CircleShape).padding(8.dp)
                        .background(if (taking) Color.Gray else Color.White, CircleShape)
                        .clickable(enabled = !taking) { shoot() }.semantics { contentDescription = name },
                )
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    if (count > 0) TextButton({ if (taking) closing = true else leave() }) { Text(tr("Done", "تم")) }
                }
            }
        }
    }
}
