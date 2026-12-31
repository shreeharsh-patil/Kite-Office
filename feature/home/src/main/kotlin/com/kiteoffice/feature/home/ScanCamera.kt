package com.kiteoffice.feature.home

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import android.util.Rational
import android.util.Size
import android.view.HapticFeedbackConstants
import android.view.Surface
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ViewPort
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kiteoffice.core.design.KiteButton
import com.kiteoffice.core.design.KiteIconButton
import com.kiteoffice.engine.pdf.PageCorners
import com.kiteoffice.engine.pdf.PageFinder
import com.kiteoffice.engine.pdf.SteadyPage
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.Executors

/** What the camera sees at the moment, worked out off the main thread. */
private data class Seen(val hint: SteadyPage.Hint = SteadyPage.Hint.LOOKING, val outline: PageCorners? = null, val progress: Float = 0f, val dark: Boolean = false)

internal data class Shot(val file: File, val outline: PageCorners?)

/** A small upright grey copy of a picture, which is all the page finder needs. */
internal object PageDetect {
    private const val LONG_SIDE = 240

    fun inBitmap(bitmap: Bitmap): PageCorners? {
        val scale = LONG_SIDE.toFloat() / maxOf(bitmap.width, bitmap.height)
        val w = (bitmap.width * scale).toInt().coerceAtLeast(1); val h = (bitmap.height * scale).toInt().coerceAtLeast(1)
        // Halving in steps averages the pixels, where one big jump would skip most of them.
        var small = bitmap
        while (small.width > w * 2 && small.height > h * 2) {
            val next = Bitmap.createScaledBitmap(small, small.width / 2, small.height / 2, true)
            if (small !== bitmap) small.recycle()
            small = next
        }
        val last = Bitmap.createScaledBitmap(small, w, h, true)
        val px = IntArray(w * h).also { last.getPixels(it, 0, w, 0, 0, w, h) }
        if (last !== small && last !== bitmap) last.recycle()
        if (small !== bitmap) small.recycle()
        for (i in px.indices) { val p = px[i]; px[i] = ((p shr 16 and 255) * 77 + (p shr 8 and 255) * 150 + (p and 255) * 29) shr 8 }
        return PageFinder.find(px, w, h)
    }

    class Grey(val px: IntArray, val w: Int, val h: Int) {
        val mean: Int get() = px.sum() / px.size.coerceAtLeast(1)
        /** Ten by ten averages, to tell one sheet from the next. */
        val coarse: IntArray get() {
            val sum = IntArray(100); val n = IntArray(100)
            for (y in 0 until h) for (x in 0 until w) { val c = y * 10 / h * 10 + x * 10 / w; sum[c] += px[y * w + x]; n[c]++ }
            return IntArray(100) { sum[it] / n[it].coerceAtLeast(1) }
        }
    }

    /** The brightness plane of a camera frame, turned upright. */
    fun grey(image: ImageProxy): Grey {
        val crop = image.cropRect; val plane = image.planes[0]; val data = plane.buffer
        val turn = image.imageInfo.rotationDegrees
        val sideways = turn % 180 != 0
        val fullW = if (sideways) crop.height() else crop.width(); val fullH = if (sideways) crop.width() else crop.height()
        val scale = LONG_SIDE.toFloat() / maxOf(fullW, fullH)
        val w = (fullW * scale).toInt(); val h = (fullH * scale).toInt()
        val row = plane.rowStride; val step = plane.pixelStride
        val out = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            var sum = 0
            for (s in 0..3) {
                val u = (x + .25f + .5f * (s and 1)) / w; val v = (y + .25f + .5f * (s shr 1)) / h
                val sx: Float; val sy: Float
                when (turn) { 90 -> { sx = v; sy = 1 - u }; 180 -> { sx = 1 - u; sy = 1 - v }; 270 -> { sx = 1 - v; sy = u }; else -> { sx = u; sy = v } }
                val px = crop.left + (sx * crop.width()).toInt().coerceIn(0, crop.width() - 1)
                val py = crop.top + (sy * crop.height()).toInt().coerceIn(0, crop.height() - 1)
                sum += data.get(py * row + px * step).toInt() and 255
            }
            out[y * w + x] = sum shr 2
        }
        return Grey(out, w, h)
    }
}

/** Kite's own scanner: finds the page, waits until the phone is steady and takes the picture by itself. */
@Composable
internal fun ScanCamera(
    pageCount: Int,
    single: Boolean,
    newFile: () -> File,
    onPage: (Shot) -> Unit,
    onCard: (List<Shot>) -> Unit,
    onPhotos: () -> Unit,
    onDone: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var refused by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it; refused = !it }
    LaunchedEffect(Unit) { if (!allowed) ask.launch(Manifest.permission.CAMERA) }
    BackHandler(onBack = if (pageCount > 0) onDone else onClose)

    Box(Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) { detectTapGestures { } }) {
        if (allowed) {
            Finder(pageCount, single, newFile, onPage, onCard, onPhotos, onDone, onClose)
        } else {
            Column(Modifier.align(Alignment.Center).padding(horizontal = 40.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("Kite needs the camera to scan", style = MaterialTheme.typography.headlineSmall, color = Color.White, textAlign = TextAlign.Center)
                Text("Pictures stay on this phone.", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = .7f), textAlign = TextAlign.Center)
                KiteButton(if (refused) "Open settings" else "Allow camera", {
                    if (refused) context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                    else ask.launch(Manifest.permission.CAMERA)
                }, container = Color.White, content = Color.Black)
                KiteButton("Choose photos instead", onPhotos, container = Color.White.copy(alpha = .14f), content = Color.White)
            }
            KiteIconButton(Icons.Rounded.Close, "Close", onClose, tint = Color.White, modifier = Modifier.statusBarsPadding().padding(8.dp))
        }
    }
    // Coming back from Settings with the switch turned on.
    if (!allowed) androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) allowed = true
        onPauseOrDispose { }
    }
}

@Composable
private fun Finder(
    pageCount: Int, single: Boolean, newFile: () -> File, onPage: (Shot) -> Unit, onCard: (List<Shot>) -> Unit,
    onPhotos: () -> Unit, onDone: () -> Unit, onClose: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("kite_scan", Context.MODE_PRIVATE) }
    var auto by remember { mutableStateOf(prefs.getBoolean("auto", true)) }
    var card by rememberSaveable { mutableStateOf(false) }
    var front by remember { mutableStateOf<Shot?>(null) }
    var light by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    var seen by remember { mutableStateOf(Seen()) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    val blink = remember { Animatable(0f) }
    val took = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    val upright = LocalConfiguration.current.let { it.screenHeightDp >= it.screenWidthDp }
    val shape = if (upright) 3f / 4f else 4f / 3f

    val preview = remember { PreviewView(context).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE; scaleType = PreviewView.ScaleType.FIT_CENTER } }
    val photo = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).setJpegQuality(94)
            .setResolutionSelector(ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                .setResolutionStrategy(ResolutionStrategy(Size(3264, 2448), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build())
            .build()
    }

    val take by rememberUpdatedState<() -> Unit> {
        if (!busy && camera != null) {
            busy = true
            val outline = seen.outline
            val file = newFile()
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            photo.takePicture(ImageCapture.OutputFileOptions.Builder(file).build(), ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                    took.set(true); busy = false; problem = null
                    scope.launch { blink.snapTo(.7f); blink.animateTo(0f, tween(260)) }
                    val shot = Shot(file, outline)
                    if (!card) onPage(shot) else front?.let { first -> front = null; onCard(listOf(first, shot)) } ?: run { front = shot }
                }
                override fun onError(e: ImageCaptureException) { busy = false; file.delete(); problem = "The picture could not be taken. Try again." }
            })
        }
    }
    val wantsAuto by rememberUpdatedState(auto)

    DisposableEffect(owner) {
        val worker = Executors.newSingleThreadExecutor()
        val steady = SteadyPage()
        var closed = false; var provider: ProcessCameraProvider? = null
        view.keepScreenOn = true
        val turn = view.display?.rotation ?: Surface.ROTATION_0
        val four3 = AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
        val finder = Preview.Builder().setTargetRotation(turn).setResolutionSelector(ResolutionSelector.Builder().setAspectRatioStrategy(four3).build()).build().also { it.surfaceProvider = preview.surfaceProvider }
        photo.targetRotation = turn
        val watch = ImageAnalysis.Builder().setTargetRotation(turn).setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setResolutionSelector(ResolutionSelector.Builder().setAspectRatioStrategy(four3).setResolutionStrategy(ResolutionStrategy(Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build()).build()
        watch.setAnalyzer(worker) { image ->
            val grey = image.use { PageDetect.grey(it) }
            val coarse = grey.coarse
            if (took.getAndSet(false)) steady.taken(coarse)
            val hint = steady.see(PageFinder.find(grey.px, grey.w, grey.h), coarse, System.currentTimeMillis())
            view.post {
                if (closed) return@post
                seen = Seen(hint, steady.outline, steady.progress, grey.mean < 38)
                if (hint == SteadyPage.Hint.TAKE && wantsAuto) take()
            }
        }
        val waiting = ProcessCameraProvider.getInstance(context)
        waiting.addListener({
            if (closed) return@addListener
            runCatching {
                val p = waiting.get(); provider = p; p.unbindAll()
                val back = if (p.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
                val frame = ViewPort.Builder(if (upright) Rational(3, 4) else Rational(4, 3), turn).build()
                camera = p.bindToLifecycle(owner, back, UseCaseGroup.Builder().setViewPort(frame).addUseCase(finder).addUseCase(watch).addUseCase(photo).build())
            }.onFailure { problem = "The camera could not be started. Close other camera apps and try again." }
        }, ContextCompat.getMainExecutor(context))
        onDispose { closed = true; view.keepScreenOn = false; watch.clearAnalyzer(); provider?.unbind(finder, watch, photo); worker.shutdown() }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            KiteIconButton(Icons.Rounded.Close, "Close the camera", if (pageCount > 0) onDone else onClose, tint = Color.White)
            Spacer(Modifier.weight(1f))
            Choice("Auto", auto) { auto = true; prefs.edit().putBoolean("auto", true).apply() }
            Choice("Manual", !auto) { auto = false; prefs.edit().putBoolean("auto", false).apply() }
            Spacer(Modifier.weight(1f))
            KiteIconButton(if (light) Icons.Outlined.FlashOn else Icons.Outlined.FlashOff, if (light) "Turn the light off" else "Turn the light on", {
                light = !light; camera?.cameraControl?.enableTorch(light)
            }, tint = Color.White, enabled = camera?.cameraInfo?.hasFlashUnit() == true)
        }

        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(Modifier.aspectRatio(shape, matchHeightConstraintsFirst = !upright).clip(RoundedCornerShape(12.dp))) {
                AndroidView({ preview }, Modifier.fillMaxSize())
                Outline(seen, Modifier.fillMaxSize().pointerInput(camera) {
                    detectTapGestures { at ->
                        val spot = preview.meteringPointFactory.createPoint(at.x, at.y)
                        camera?.cameraControl?.startFocusAndMetering(FocusMeteringAction.Builder(spot).build())
                    }
                })
                if (blink.value > 0f) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = blink.value)))
                val message = problem ?: when {
                    busy -> "Taking the picture"
                    seen.dark && !light -> "Too dark. Turn on the light."
                    card && front == null && seen.outline == null -> "Place the front of the card in view"
                    card && front != null && seen.hint != SteadyPage.Hint.HOLD -> "Now turn the card over"
                    seen.hint == SteadyPage.Hint.CLOSER -> "Move closer"
                    seen.hint == SteadyPage.Hint.NEXT -> if (card) "Now turn the card over" else "Page added. Show the next one."
                    seen.outline == null -> "Looking for a page"
                    auto -> "Hold still"
                    else -> "Page found. Press the button."
                }
                Text(message, style = MaterialTheme.typography.labelLarge, color = Color.White, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp).clip(CircleShape).background(Color.Black.copy(alpha = .62f)).padding(horizontal = 16.dp, vertical = 9.dp))
                if (camera == null && problem == null) CircularProgressIndicator(Modifier.align(Alignment.Center).size(30.dp), color = Color.White, strokeWidth = 2.5.dp)
            }
        }

        if (!single) Row(Modifier.padding(top = 10.dp)) {
            Choice("Document", !card) { card = false; front = null }
            Choice("ID card", card) { card = true; front = null }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 30.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(84.dp), contentAlignment = Alignment.CenterStart) {
                if (!single) KiteIconButton(Icons.Outlined.PhotoLibrary, "Choose photos", onPhotos, tint = Color.White)
            }
            Spacer(Modifier.weight(1f))
            Canvas(Modifier.size(76.dp).clip(CircleShape).clickable(enabled = !busy && camera != null, role = Role.Button) { take() }.semantics { contentDescription = "Take the picture" }) {
                drawCircle(Color.White.copy(alpha = if (busy) .4f else 1f), size.minDimension * .39f)
                drawCircle(Color.White.copy(alpha = .35f), size.minDimension * .47f, style = Stroke(3.dp.toPx()))
                if (auto && !busy && seen.progress > 0f) {
                    val inset = size.minDimension * .03f
                    drawArc(Found, -90f, 360f * seen.progress, false, Offset(inset, inset), androidx.compose.ui.geometry.Size(size.width - inset * 2, size.height - inset * 2), style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
                }
            }
            Spacer(Modifier.weight(1f))
            Box(Modifier.width(84.dp), contentAlignment = Alignment.CenterEnd) {
                if (pageCount > 0 && !single) KiteButton("Done · $pageCount", onDone, container = Color.White, content = Color.Black, compact = true)
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

private val Found = Color(0xFFE2562F)

@Composable
private fun Choice(label: String, chosen: Boolean, onClick: () -> Unit) {
    Text(
        label, style = MaterialTheme.typography.labelLarge, color = if (chosen) Color.Black else Color.White.copy(alpha = .8f),
        modifier = Modifier.padding(horizontal = 3.dp).clip(CircleShape).background(if (chosen) Color.White else Color.Transparent)
            .clickable(role = Role.Tab, onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
    )
}

/** The found page with everything around it dimmed. It glides along between two camera frames. */
@Composable
private fun Outline(seen: Seen, modifier: Modifier) {
    val target by rememberUpdatedState(seen.outline)
    var shown by remember { mutableStateOf<PageCorners?>(null) }
    LaunchedEffect(seen.outline == null) {
        if (seen.outline == null) { shown = null; return@LaunchedEffect }
        while (true) withFrameNanos {
            val to = target ?: return@withFrameNanos
            val from = shown
            if (from == null || from.farthest(to) > .3f) shown = to else if (from.farthest(to) > .0005f) shown = from.towards(to, .35f)
        }
    }
    Canvas(modifier) {
        val c = shown ?: return@Canvas
        val page = Path().apply {
            for (i in 0..3) if (i == 0) moveTo(c.x[0] * size.width, c.y[0] * size.height) else lineTo(c.x[i] * size.width, c.y[i] * size.height)
            close()
        }
        val all = Path().apply { addRect(androidx.compose.ui.geometry.Rect(Offset.Zero, size)) }
        drawPath(Path().apply { op(all, page, PathOperation.Difference) }, Color.Black.copy(alpha = .38f))
        drawPath(page, if (seen.hint == SteadyPage.Hint.NEXT) Color.White else Found, style = Stroke(3.dp.toPx(), join = StrokeJoin.Round))
    }
}
