package app.inkpdf.ui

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

private const val STEADY_FRAMES = 8

/** The furthest any corner moved between two outlines. */
private fun moved(a: Crop, b: Crop) = a.points.indices.maxOf { abs(a.points[it] - b.points[it]) }

/** The page outline in one camera frame, turned upright, with the frame's width over height. */
private fun outline(frame: ImageProxy): Pair<Crop, Float> {
    val plane = frame.planes[0]
    val buffer = plane.buffer
    val step = maxOf(1, maxOf(frame.width, frame.height) / 240)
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
    return upright to shape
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
    var steady by remember { mutableStateOf(0) }
    // The page just taken: not taken again until the phone has moved on.
    var taken by remember { mutableStateOf<Crop?>(null) }
    var camera by remember { mutableStateOf<Camera?>(null) }

    val view = remember { PreviewView(context).apply {
        scaleType = PreviewView.ScaleType.FIT_CENTER
        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
    } }
    val shape43 = remember {
        ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY).build()
    }
    val capture = remember { ImageCapture.Builder().setResolutionSelector(shape43).build() }
    val analysis = remember {
        ImageAnalysis.Builder().setResolutionSelector(shape43)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
    }
    val worker = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) { onDispose { worker.shutdown() } }

    fun shoot() {
        if (taking || camera == null) return
        taking = true
        taken = page
        val file = File.createTempFile("shot", ".jpg", context.cacheDir)
        capture.takePicture(
            ImageCapture.OutputFileOptions.Builder(file).build(),
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(results: ImageCapture.OutputFileResults) {
                    model.scanned(listOf(Uri.fromFile(file))) {
                        file.delete()
                        taking = false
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
                        val (next, wide) = frame.use { outline(it) }
                        main.execute {
                            steady = if (!next.isWhole && !page.isWhole && moved(next, page) < 0.03f) steady + 1 else 0
                            page = next
                            shape = wide
                            val last = taken
                            if (last != null && !taking && (next.isWhole != last.isWhole || (!next.isWhole && moved(next, last) > 0.15f))) {
                                taken = null
                            }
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
    LaunchedEffect(steady, auto) {
        if (auto && steady >= STEADY_FRAMES && taken == null) shoot()
    }
    LaunchedEffect(light, camera) { camera?.cameraControl?.enableTorch(light) }
    BackHandler { model.scanning = false }

    val count = model.scan?.pages?.size ?: 0
    val accent = MaterialTheme.colorScheme.primary
    Surface(Modifier.fillMaxSize(), color = Color.Black) {
        Column(Modifier.safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                IconButton(onClick = { model.scanning = false }) {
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
                    page.isWhole -> tr("Looking for the page…", "جارٍ البحث عن الصفحة…")
                    auto && taken == null -> tr("Hold still…", "ثبّت الهاتف…")
                    auto -> tr("Turn to the next page", "انتقل للصفحة التالية")
                    else -> tr("Page found", "تم العثور على الصفحة")
                },
                Modifier.align(Alignment.CenterHorizontally).padding(8.dp), color = Color.White, fontSize = 14.sp,
            )
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (count > 0) "$count " + tr("pages", "صفحة") else "", Modifier.weight(1f), color = Color.White)
                val name = tr("Take picture", "التقاط صورة")
                Box(
                    Modifier.size(72.dp).border(4.dp, Color.White, CircleShape).padding(8.dp)
                        .background(if (taking) Color.Gray else Color.White, CircleShape)
                        .clickable(enabled = !taking) { shoot() }.semantics { contentDescription = name },
                )
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    if (count > 0) TextButton({ model.scanning = false }, enabled = !taking) { Text(tr("Done", "تم")) }
                }
            }
        }
    }
}
