package com.kiteoffice.feature.slides

import androidx.compose.material3.TextButton
import com.kiteoffice.core.design.LinkDialog
import com.kiteoffice.core.design.Links
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Adjust
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Path
import android.app.Activity
import android.view.WindowManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.automirrored.rounded.SpeakerNotes
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kiteoffice.core.design.SlidesOrange
import com.kiteoffice.engine.office.Deck
import kotlinx.coroutines.delay

@Composable
internal fun PresentationModeOverlay(
    deck: Deck,
    initialIndex: Int,
    defaultBackgroundArgb: Int,
    transition: PresentationSlideTransition,
    autoPlaySeconds: Int? = null,
    initialShowNotes: Boolean = false,
    onAutoPlayChange: (Int?) -> Unit = {},
    onTransitionChange: (PresentationSlideTransition) -> Unit,
    onExit: (Int) -> Unit,
) {
    val slides = deck.slides
    if (slides.isEmpty()) {
        onExit(0)
        return
    }

    var currentIndex by remember { mutableIntStateOf(initialIndex.coerceIn(0, slides.lastIndex)) }
    var showChrome by remember { mutableStateOf(true) }
    var showNotes by remember { mutableStateOf(initialShowNotes) }
    var tool by remember { mutableStateOf<ShowTool?>(null) }
    val ink = remember { mutableStateMapOf<Int, List<List<Offset>>>() }
    var spot by remember { mutableStateOf<Offset?>(null) }
    var seconds by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1000); seconds++ } }
    var dragAccum by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(currentIndex, autoPlaySeconds, slides.size) {
        val secs = autoPlaySeconds ?: return@LaunchedEffect
        if (currentIndex < slides.lastIndex) {
            delay(secs * 1000L)
            currentIndex = (currentIndex + 1).coerceAtMost(slides.lastIndex)
        } else {
            delay(secs * 1000L)
            onAutoPlayChange(null)
        }
    }

    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    val goPrev = {
        if (currentIndex > 0) currentIndex--
    }
    val goNext = {
        if (currentIndex < slides.lastIndex) currentIndex++
    }

    Dialog(
        onDismissRequest = { onExit(currentIndex) },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0B0D09))
                .pointerInput(slides.size) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragAccum = 0f },
                        onHorizontalDrag = { _, dragAmount -> dragAccum += dragAmount },
                        onDragEnd = {
                            if (dragAccum < -80f) goNext()
                            else if (dragAccum > 80f) goPrev()
                            dragAccum = 0f
                        },
                        onDragCancel = { dragAccum = 0f },
                    )
                }
                .pointerInput(slides.size) {
                    detectTapGestures { offset ->
                        when {
                            offset.x < size.width * 0.25f -> goPrev()
                            offset.x > size.width * 0.75f -> goNext()
                            else -> showChrome = !showChrome
                        }
                    }
                },
        ) {
            // Centered 16:9 dark-bezel slide stage with animated transition
            Box(
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(
                    targetState = currentIndex,
                    transitionSpec = {
                        val forward = targetState >= initialState
                        when (transition) {
                            PresentationSlideTransition.FADE ->
                                fadeIn(tween(260)) togetherWith fadeOut(tween(200))
                            PresentationSlideTransition.SLIDE ->
                                (slideInHorizontally(tween(300)) { full -> if (forward) full else -full } + fadeIn(tween(220))) togetherWith
                                    (slideOutHorizontally(tween(260)) { full -> if (forward) -full / 2 else full / 2 } + fadeOut(tween(200)))
                            PresentationSlideTransition.ZOOM ->
                                (scaleIn(initialScale = if (forward) 0.92f else 1.06f, animationSpec = tween(280)) + fadeIn(tween(220))) togetherWith
                                    (scaleOut(targetScale = if (forward) 1.05f else 0.94f, animationSpec = tween(240)) + fadeOut(tween(180)))
                        }
                    },
                    label = "slide-presentation-transition",
                ) { idx ->
                    val slide = slides[idx.coerceIn(0, slides.lastIndex)]
                    Box(Modifier.fillMaxWidth().widthIn(max = 1200.dp)) {
                        SlidePreviewSurface(
                            deck = deck,
                            slide = slide,
                            defaultBackgroundArgb = defaultBackgroundArgb,
                            cornerRadius = 12.dp,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Canvas(
                            Modifier.matchParentSize().then(if (tool == null) Modifier else Modifier.pointerInput(tool, idx) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(); down.consume()
                                    fun at(p: Offset) = Offset(p.x / size.width, p.y / size.height)
                                    if (tool == ShowTool.PEN) ink[idx] = ink[idx].orEmpty() + listOf(listOf(at(down.position))) else spot = at(down.position)
                                    while (true) {
                                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                        change.consume()
                                        if (!change.pressed) break
                                        if (tool == ShowTool.PEN) ink[idx] = ink[idx].orEmpty().let { it.dropLast(1) + listOf(it.last() + at(change.position)) } else spot = at(change.position)
                                    }
                                    spot = null
                                }
                            }),
                        ) {
                            fun on(p: Offset) = Offset(p.x * size.width, p.y * size.height)
                            for (line in ink[idx].orEmpty()) {
                                if (line.size == 1) drawCircle(PenRed, 2.dp.toPx(), on(line[0]))
                                else drawPath(Path().apply { line.forEachIndexed { i, p -> on(p).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } } }, PenRed, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                            }
                            spot?.let { drawCircle(PenRed.copy(alpha = .28f), 15.dp.toPx(), on(it)); drawCircle(PenRed, 6.dp.toPx(), on(it)) }
                        }
                    }
                }
            }

            // Addresses written on the slide
            val urls = remember(currentIndex, slides) {
                slides[currentIndex].blocks.flatMap { b -> Links.find(b.text).map { it.second } }.distinct().take(3)
            }
            var asking by remember { mutableStateOf<String?>(null) }
            asking?.let { LinkDialog(it) { asking = null } }
            if (showChrome && !showNotes && urls.isNotEmpty()) Column(
                Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 76.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                urls.forEach { url -> TextButton({ asking = url }) { Text(url.removePrefix("https://").removePrefix("mailto:"), color = SlidesOrange, maxLines = 1) } }
            }

            // Optional speaker notes peek drawer
            AnimatedVisibility(
                visible = showNotes,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 72.dp, start = 16.dp, end = 16.dp),
            ) {
                val noteText = slides[currentIndex].notes.trim()
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFF1B1F17).copy(alpha = 0.95f),
                    contentColor = Color(0xFFE9E6DB),
                    modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp),
                ) {
                    Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState())) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Notes for slide ${currentIndex + 1}", style = MaterialTheme.typography.labelSmall, color = SlidesOrange)
                            Icon(
                                Icons.Rounded.Close,
                                "Hide notes",
                                tint = Color(0xFFC9C7BA),
                                modifier = Modifier.size(18.dp).clickable { showNotes = false },
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (noteText.isNotEmpty()) noteText else "No speaker notes for this slide.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (noteText.isNotEmpty()) Color(0xFFE9E6DB) else Color(0xFF8E9184),
                        )
                    }
                }
            }

            // Top HUD bar
            AnimatedVisibility(
                visible = showChrome,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(14.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Surface(shape = RoundedCornerShape(50), color = Color(0xFF1E221A).copy(alpha = 0.88f)) {
                        Text(
                            "${currentIndex + 1} / ${slides.size}   ${seconds / 60}:${"%02d".format(seconds % 60)}",
                            color = Color(0xFFF3EFE6),
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            onClick = {
                                val next = when (autoPlaySeconds) {
                                    null -> 3
                                    3 -> 5
                                    else -> null
                                }
                                onAutoPlayChange(next)
                            },
                            shape = RoundedCornerShape(50),
                            color = if (autoPlaySeconds != null) SlidesOrange else Color(0xFF1E221A).copy(alpha = 0.88f),
                            contentColor = if (autoPlaySeconds != null) Color.White else Color(0xFFF3EFE6),
                        ) {
                            Row(
                                Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(
                                    if (autoPlaySeconds != null) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    "Auto play",
                                    Modifier.size(15.dp),
                                )
                                Text(
                                    autoPlaySeconds?.let { "${it}s" } ?: "Auto",
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                        Surface(
                            onClick = {
                                val entries = PresentationSlideTransition.entries
                                val next = entries[(transition.ordinal + 1) % entries.size]
                                onTransitionChange(next)
                            },
                            shape = RoundedCornerShape(50),
                            color = Color(0xFF1E221A).copy(alpha = 0.88f),
                        ) {
                            Text(
                                transition.label,
                                color = SlidesOrange,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                        Surface(
                            onClick = { showNotes = !showNotes },
                            shape = CircleShape,
                            color = if (showNotes) SlidesOrange else Color(0xFF1E221A).copy(alpha = 0.88f),
                            contentColor = if (showNotes) Color.White else Color(0xFFF3EFE6),
                        ) {
                            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                                Icon(Icons.AutoMirrored.Rounded.SpeakerNotes, "Speaker notes", Modifier.size(19.dp))
                            }
                        }
                        Surface(
                            onClick = { onExit(currentIndex) },
                            shape = CircleShape,
                            color = Color(0xFF1E221A).copy(alpha = 0.88f),
                            contentColor = Color(0xFFF3EFE6),
                        ) {
                            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Close, "Exit presentation", Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }

            // Bottom navigation & progress bar
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AnimatedVisibility(visible = showChrome, enter = fadeIn(), exit = fadeOut()) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(shape = RoundedCornerShape(50), color = Color(0xFF1E221A).copy(alpha = 0.88f)) {
                            Row(
                                Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                PresenterCircleButton(
                                    icon = Icons.AutoMirrored.Rounded.NavigateBefore,
                                    description = "Previous slide",
                                    enabled = currentIndex > 0,
                                    onClick = goPrev,
                                )
                                ShowToolButton(Icons.Rounded.Draw, "Draw on the slide", tool == ShowTool.PEN) { tool = if (tool == ShowTool.PEN) null else ShowTool.PEN }
                                ShowToolButton(Icons.Rounded.Adjust, "Pointer", tool == ShowTool.POINTER) { tool = if (tool == ShowTool.POINTER) null else ShowTool.POINTER }
                                if (!ink[currentIndex].isNullOrEmpty()) ShowToolButton(Icons.AutoMirrored.Rounded.Undo, "Take back the last line", false) { ink[currentIndex] = ink[currentIndex].orEmpty().dropLast(1) }
                                PresenterCircleButton(
                                    icon = Icons.AutoMirrored.Rounded.NavigateNext,
                                    description = "Next slide",
                                    enabled = currentIndex < slides.lastIndex,
                                    onClick = goNext,
                                )
                            }
                        }
                    }
                }
                LinearProgressIndicator(
                    progress = { (currentIndex + 1f) / slides.size.toFloat() },
                    modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(50)),
                    color = SlidesOrange,
                    trackColor = Color.White.copy(alpha = 0.16f),
                )
            }
        }
    }
}

private enum class ShowTool { PEN, POINTER }

private val PenRed = Color(0xFFE5391C)

@Composable
private fun ShowToolButton(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, on: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(38.dp).clip(CircleShape).background(if (on) SlidesOrange else Color.Transparent).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, description, tint = Color(0xFFF3EFE6), modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun PresenterCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            description,
            tint = if (enabled) Color(0xFFF3EFE6) else Color(0xFF5D6056),
            modifier = Modifier.size(22.dp),
        )
    }
}
