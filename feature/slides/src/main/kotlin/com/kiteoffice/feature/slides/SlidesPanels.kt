package com.kiteoffice.feature.slides

import com.kiteoffice.core.design.onTone
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.SpeakerNotes
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FirstPage
import androidx.compose.material.icons.rounded.FlipToBack
import androidx.compose.material.icons.rounded.FlipToFront
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kiteoffice.core.common.TextFormats
import com.kiteoffice.core.design.DarkSurface
import com.kiteoffice.core.design.EditorDrawerTabHeader
import com.kiteoffice.core.design.EditorSheetFooter
import com.kiteoffice.core.design.EditorSheetMenuRow
import com.kiteoffice.core.design.KiteBadge
import com.kiteoffice.core.design.KiteButton
import com.kiteoffice.core.design.KiteChip
import com.kiteoffice.core.design.KiteIconButton
import com.kiteoffice.core.design.ReadingSettingsPanel
import com.kiteoffice.core.design.SlidesOrange
import com.kiteoffice.core.design.SlidesOrangeSoft
import com.kiteoffice.core.document.EngineCapability
import com.kiteoffice.engine.office.SlideThemes
import kotlin.math.roundToInt

// ---- Slide Thumbnail Rail (tablet vertical filmstrip) ------------------------------------

@Composable
internal fun SlideThumbnailRailVertical(
    state: SlidesEditorState,
    onAddSlide: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val slides = state.deck.slides
    val selIdx = state.selectedSlideIndex
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.surface)
            .padding(vertical = 10.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "SLIDES · ${slides.size}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Surface(
                onClick = onAddSlide,
                shape = CircleShape,
                color = SlidesOrangeSoft,
                contentColor = SlidesOrange,
            ) {
                Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Add, "Add slide", Modifier.size(18.dp))
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            itemsIndexed(slides, key = { _, slide -> slide.id }) { index, slide ->
                val active = index == selIdx
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "${index + 1}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active) SlidesOrange else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(16.dp),
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .border(
                                    width = if (active) 2.5.dp else 1.dp,
                                    color = if (active) SlidesOrange else MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(10.dp),
                                )
                                .clickable { state.selectSlide(index) }
                                .padding(2.dp),
                        ) {
                            SlidePreviewSurface(
                                deck = state.deck,
                                slide = slide,
                                defaultBackgroundArgb = state.activeTheme.backgroundArgb,
                                cornerRadius = 8.dp,
                            )
                            if (slide.notes.isNotBlank()) {
                                Box(
                                    Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(SlidesOrange),
                                )
                            }
                        }
                    }
                    if (active) {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MiniSlideAction(Icons.Rounded.KeyboardArrowUp, "Move up", enabled = index > 0) { state.moveSlide(index, -1) }
                            MiniSlideAction(Icons.Rounded.KeyboardArrowDown, "Move down", enabled = index < slides.lastIndex) { state.moveSlide(index, 1) }
                            MiniSlideAction(Icons.Rounded.ContentCopy, "Duplicate") { state.duplicateSlide(index) }
                            MiniSlideAction(
                                Icons.Rounded.DeleteOutline,
                                "Delete",
                                tint = MaterialTheme.colorScheme.error,
                                enabled = slides.size > 1,
                            ) { state.deleteSlide(index) }
                        }
                    }
                }
            }
            item(key = "add-slide-vertical-tile") {
                Surface(
                    onClick = onAddSlide,
                    shape = RoundedCornerShape(10.dp),
                    color = SlidesOrangeSoft.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, SlidesOrange.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth().padding(start = 22.dp).aspectRatio(state.deck.aspectRatio),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Add, "New slide", Modifier.size(18.dp), tint = SlidesOrange)
                        Spacer(Modifier.width(4.dp))
                        Text("New slide", style = MaterialTheme.typography.labelSmall, color = SlidesOrange)
                    }
                }
            }
        }
    }
}

// ---- Slide Filmstrip (phone horizontal) --------------------------------------------------

@Composable
internal fun SlideThumbnailStripHorizontal(
    state: SlidesEditorState,
    onAddSlide: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val slides = state.deck.slides
    val selIdx = state.selectedSlideIndex
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Slide ${selIdx + 1} / ${slides.size} · ${state.currentSlide.layoutName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                MiniSlideAction(Icons.AutoMirrored.Rounded.ArrowBack, "Move slide left", enabled = selIdx > 0) { state.moveSlide(selIdx, -1) }
                MiniSlideAction(Icons.AutoMirrored.Rounded.ArrowForward, "Move slide right", enabled = selIdx < slides.lastIndex) { state.moveSlide(selIdx, 1) }
                MiniSlideAction(Icons.Rounded.ContentCopy, "Duplicate slide") { state.duplicateSlide(selIdx) }
                MiniSlideAction(
                    Icons.Rounded.DeleteOutline,
                    "Delete slide",
                    tint = MaterialTheme.colorScheme.error,
                    enabled = slides.size > 1,
                ) { state.deleteSlide(selIdx) }
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                itemsIndexed(slides, key = { _, slide -> slide.id }) { index, slide ->
                    val active = index == selIdx
                    Box(
                        modifier = Modifier
                            .width(92.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(
                                width = if (active) 2.5.dp else 1.dp,
                                color = if (active) SlidesOrange else MaterialTheme.colorScheme.outlineVariant,
                                shape = RoundedCornerShape(10.dp),
                            )
                            .clickable { state.selectSlide(index) }
                            .padding(2.dp),
                    ) {
                        SlidePreviewSurface(
                            deck = state.deck,
                            slide = slide,
                            defaultBackgroundArgb = state.activeTheme.backgroundArgb,
                            cornerRadius = 8.dp,
                        )
                        Box(
                            Modifier
                                .align(Alignment.BottomStart)
                                .padding(3.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(if (active) SlidesOrange else Color.Black.copy(alpha = 0.58f))
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        ) {
                            Text(
                                "${index + 1}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = Color.White,
                            )
                        }
                        if (slide.notes.isNotBlank()) {
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(SlidesOrange),
                            )
                        }
                    }
                }
                item(key = "add-slide-btn") {
                    Surface(
                        onClick = onAddSlide,
                        shape = RoundedCornerShape(10.dp),
                        color = SlidesOrangeSoft.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, SlidesOrange.copy(alpha = 0.45f)),
                        modifier = Modifier.width(66.dp).aspectRatio(state.deck.aspectRatio),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(Icons.Rounded.Add, "New slide", Modifier.size(18.dp), tint = SlidesOrange)
                            Text("New", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = SlidesOrange)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun MiniSlideAction(
    icon: ImageVector,
    description: String,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, Modifier.size(17.dp), tint = if (enabled) tint else tint.copy(alpha = 0.3f))
    }
}

@Composable
internal fun MiniLabeledChip(label: String, icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (enabled) 0.72f else 0.35f),
    ) {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(icon, label, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.35f))
            Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.35f))
        }
    }
}

@Composable
internal fun StylePill(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) SlidesOrange else MaterialTheme.colorScheme.surfaceVariant,
        contentColor = if (selected) onTone(SlidesOrange) else MaterialTheme.colorScheme.onSurface,
    ) {
        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
            Icon(icon, label, Modifier.size(18.dp))
        }
    }
}

@Composable
internal fun PaletteSwatch(label: String, color: Color, selected: Boolean, isNone: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable(onClick = onClick)) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(color)
                .border(
                    width = if (selected) 2.5.dp else 1.dp,
                    color = if (selected) SlidesOrange else MaterialTheme.colorScheme.outlineVariant,
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (isNone) Icon(Icons.Rounded.Close, label, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(3.dp))
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

// ---- Theme, Background, Layout & Transition (Design tab) ---------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SlideDesignPanel(
    state: SlidesEditorState,
    modifier: Modifier = Modifier,
) {
    var applyAll by remember { mutableStateOf(true) }
    val bgArgb = state.currentSlideBackgroundArgb

    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Apply to all slides", style = MaterialTheme.typography.labelLarge)
            Switch(
                checked = applyAll,
                onCheckedChange = { applyAll = it },
                colors = SwitchDefaults.colors(checkedTrackColor = SlidesOrange, checkedThumbColor = onTone(SlidesOrange)),
            )
        }

        Text("Deck themes", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SlideThemes.themes.forEach { theme ->
                val selected = theme.name.equals(state.deck.themeName, ignoreCase = true)
                Surface(
                    onClick = { state.applyTheme(theme, applyAll) },
                    shape = RoundedCornerShape(14.dp),
                    color = Color(theme.backgroundArgb),
                    border = BorderStroke(if (selected) 2.5.dp else 1.dp, if (selected) SlidesOrange else MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.width(136.dp),
                ) {
                    Column(Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(Color(theme.accentArgb)))
                            Text(
                                "Aa",
                                fontWeight = FontWeight.Bold,
                                color = Color(theme.titleColorArgb),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        Text(theme.name, style = MaterialTheme.typography.labelMedium, color = Color(theme.bodyColorArgb), maxLines = 1)
                    }
                }
            }
        }

        Text("Background color", style = MaterialTheme.typography.titleSmall)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SlidesPalettes.backgrounds.forEach { (name, argb) ->
                PaletteSwatch(
                    label = name,
                    color = Color(argb),
                    selected = bgArgb == argb,
                    isNone = false,
                ) { state.setSlideBackground(argb, applyAll) }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Text("Slide layout", style = MaterialTheme.typography.titleSmall)
        Text("Your text, pictures and notes stay on the slide.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SlideLayoutPreset.entries.forEach { preset ->
                val isCurrent = state.currentSlide.layoutName.equals(preset.layoutName, ignoreCase = true)
                KiteChip(preset.label, selected = isCurrent, onClick = { state.applyLayoutToCurrentSlide(preset) })
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Text("Presenter transition", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PresentationSlideTransition.entries.forEach { mode ->
                KiteChip(mode.label, selected = state.presentationTransition == mode, onClick = { state.setTransition(mode) })
            }
        }
    }
}

// ---- Speaker Notes Panel (Notes tab) -----------------------------------------------------

@Composable
internal fun SpeakerNotesPanel(
    state: SlidesEditorState,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val notes = state.currentSlide.notes
    Column(
        modifier = modifier.padding(if (compact) 12.dp else 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.AutoMirrored.Rounded.SpeakerNotes, null, Modifier.size(18.dp), tint = SlidesOrange)
            Text("Speaker notes · Slide ${state.selectedSlideIndex + 1}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text("${notes.length} chars", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        OutlinedTextField(
            value = notes,
            onValueChange = state::updateNotes,
            placeholder = { Text("Add talking points, timing cues, or references…") },
            minLines = if (compact) 3 else 6,
            maxLines = if (compact) 6 else 18,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

// ---- File Panel (docked File tab) --------------------------------------------------------

@Composable
internal fun SlidesFilePanel(
    state: SlidesEditorState,
    onSave: () -> Unit,
    onExportShare: (String) -> Unit,
    onExportSaf: (String) -> Unit,
    onOpenConflict: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val totalElements = state.deck.slides.sumOf { it.blocks.size }
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Presentation file", style = MaterialTheme.typography.titleSmall)
                val savedNote = state.lastSavedAt?.let { "Last saved ${TextFormats.relativeTime(it)}" } ?: state.saveStatus.label
                Text(savedNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            KiteButton(
                "Save",
                icon = Icons.Rounded.Save,
                container = SlidesOrange,
                content = Color.White,
                onClick = if (state.activeConflict != null) onOpenConflict else onSave,
                compact = true,
            )
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                FileStatItem("Slides", "${state.deck.slides.size}")
                FileStatItem("Elements", "$totalElements")
                FileStatItem("Theme", state.activeTheme.name)
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Text("Export and share", style = MaterialTheme.typography.titleSmall)
        state.exportCapabilities.forEach { cap ->
            val ext = cap.format.lowercase()
            val title = when (ext) {
                "pptx" -> "PowerPoint (.pptx)"
                "odp" -> "OpenDocument (.odp)"
                else -> "Presentation (.$ext)"
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
            ) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleSmall)
                        Text(cap.fidelity, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    KiteIconButton(Icons.Rounded.SaveAlt, "Save .$ext", { onExportSaf(ext) })
                    KiteIconButton(Icons.Rounded.Share, "Share .$ext", { onExportShare(ext) })
                }
            }
        }
    }
}

@Composable
private fun FileStatItem(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleSmall, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ---- Modals & Sheets ---------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AddSlideLayoutSheet(
    onPickLayout: (SlideLayoutPreset) -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("New slide layout", style = MaterialTheme.typography.titleLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SlideLayoutPreset.entries.forEach { preset ->
                Surface(
                    onClick = { onPickLayout(preset) },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.width(156.dp),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(preset.label, style = MaterialTheme.typography.titleSmall)
                        Text(preset.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
internal fun SlidesReorderSheet(
    state: SlidesEditorState,
    onDismiss: () -> Unit,
) {
    val slides = state.deck.slides
    Column(
        Modifier.fillMaxWidth().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Reorder slides", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            KiteIconButton(Icons.Rounded.Close, "Close", onDismiss)
        }
        LazyColumn(
            modifier = Modifier.fillMaxWidth().height((slides.size * 72).coerceIn(120, 380).dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(slides, key = { _, s -> s.id }) { idx, slide ->
                val active = idx == state.selectedSlideIndex
                Surface(
                    onClick = { state.selectSlide(idx) },
                    shape = RoundedCornerShape(14.dp),
                    color = if (active) SlidesOrangeSoft.copy(alpha = 0.65f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, if (active) SlidesOrange else MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("${idx + 1}", style = MaterialTheme.typography.labelLarge, color = if (active) SlidesOrange else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(20.dp))
                        Box(Modifier.width(64.dp)) {
                            SlidePreviewSurface(
                                deck = state.deck,
                                slide = slide,
                                defaultBackgroundArgb = state.activeTheme.backgroundArgb,
                                cornerRadius = 6.dp,
                            )
                        }
                        Text(
                            slide.layoutName,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        MiniSlideAction(Icons.Rounded.KeyboardArrowUp, "Move up", enabled = idx > 0) { state.moveSlide(idx, -1) }
                        MiniSlideAction(Icons.Rounded.KeyboardArrowDown, "Move down", enabled = idx < slides.lastIndex) { state.moveSlide(idx, 1) }
                        MiniSlideAction(Icons.Rounded.ContentCopy, "Duplicate") { state.duplicateSlide(idx) }
                        MiniSlideAction(Icons.Rounded.DeleteOutline, "Delete", tint = MaterialTheme.colorScheme.error, enabled = slides.size > 1) { state.deleteSlide(idx) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SlidesExportSheet(
    capabilities: List<EngineCapability>,
    onExportShare: (String) -> Unit,
    onExportSaf: (String) -> Unit,
    onExportImages: (() -> Unit)? = null,
    onPrint: (() -> Unit)? = null,
    onExportPdf: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Export and share", style = MaterialTheme.typography.titleLarge)
        Text("Save a copy via the system picker or share directly.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        capabilities.forEach { cap ->
            val ext = cap.format.lowercase()
            val title = when (ext) {
                "pptx" -> "PowerPoint (.pptx)"
                "odp" -> "OpenDocument Presentation (.odp)"
                else -> "Presentation (.$ext)"
            }
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            ) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleSmall)
                        Text(cap.fidelity, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    KiteIconButton(Icons.Rounded.SaveAlt, "Save .$ext", { onDismiss(); onExportSaf(ext) })
                    KiteIconButton(Icons.Rounded.Share, "Share .$ext", { onDismiss(); onExportShare(ext) })
                }
            }
        }
        Surface(
            onClick = { onDismiss(); onExportPdf() },
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        ) {
            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("PDF (.pdf)", style = MaterialTheme.typography.titleSmall)
                    Text("One page for each slide", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Rounded.Share, null, modifier = Modifier.size(19.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (onExportImages != null) {
            Surface(
                onClick = { onDismiss(); onExportImages() },
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            ) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Rounded.Image, null, tint = SlidesOrange, modifier = Modifier.size(22.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Pictures (.png)", style = MaterialTheme.typography.titleSmall)
                        Text("A full-size picture of every slide", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Rounded.Share, null, modifier = Modifier.size(19.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (onPrint != null) {
            Surface(
                onClick = { onDismiss(); onPrint() },
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            ) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Rounded.Print, null, tint = SlidesOrange, modifier = Modifier.size(22.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Print / Save as PDF", style = MaterialTheme.typography.titleSmall)
                        Text("Landscape multi-page deck via Android Print", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

// ---- Read-mode Tools Drawer (File | Play | View) -----------------------------------------

private val ReadDrawerTabs = listOf("File", "Play", "View")

@Composable
internal fun SlidesReadToolsDrawer(
    state: SlidesEditorState,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    onSave: () -> Unit,
    onSaveAsSaf: () -> Unit,
    onOpenShareOptions: () -> Unit,
    onExportImages: () -> Unit,
    onPrint: () -> Unit,
    onOpenFileInfo: () -> Unit,
    onPlayFromCurrent: () -> Unit,
    onPlayFromFirst: () -> Unit,
    onOpenThumbnailGrid: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val sheetBg = MaterialTheme.colorScheme.surface
    val autoLabel = state.autoPlaySeconds?.let { "${it}s" } ?: "Off"

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.52f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
                shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
                color = sheetBg,
                shadowElevation = 10.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars),
                ) {
                    EditorDrawerTabHeader(
                        tabs = ReadDrawerTabs,
                        selectedIndex = selectedTab,
                        onSelect = onSelectTab,
                        onCollapse = onDismiss,
                        accentColor = SlidesOrange,
                    )
                    when (selectedTab) {
                        0 -> {
                            EditorSheetMenuRow(
                                icon = Icons.Rounded.Save,
                                label = "Save",
                                enabled = state.hasDirtyChanges || state.activeConflict != null,
                                trailingText = state.saveStatus.label,
                                onClick = { onDismiss(); onSave() },
                            )
                            EditorSheetMenuRow(
                                icon = Icons.Rounded.SaveAlt,
                                label = "Save as",
                                trailingText = ".${state.extension.lowercase().ifBlank { "pptx" }}",
                                onClick = { onDismiss(); onSaveAsSaf() },
                            )
                            EditorSheetMenuRow(
                                icon = Icons.Rounded.Share,
                                label = "Share",
                                onClick = { onDismiss(); onOpenShareOptions() },
                            )
                            EditorSheetMenuRow(
                                icon = Icons.Rounded.Image,
                                label = "Save as pictures",
                                trailingText = "PNG",
                                onClick = { onDismiss(); onExportImages() },
                            )
                            EditorSheetMenuRow(
                                icon = Icons.Rounded.Print,
                                label = "Print",
                                trailingText = "PDF",
                                onClick = { onDismiss(); onPrint() },
                            )
                            EditorSheetMenuRow(
                                icon = Icons.Rounded.Info,
                                label = "Details",
                                trailingText = TextFormats.bytes(state.fileSizeBytes),
                                onClick = { onDismiss(); onOpenFileInfo() },
                            )
                        }
                        1 -> {
                            EditorSheetMenuRow(
                                icon = Icons.Rounded.PlayArrow,
                                label = "From this slide",
                                trailingText = "Slide ${state.selectedSlideIndex + 1}",
                                onClick = { onDismiss(); onPlayFromCurrent() },
                            )
                            EditorSheetMenuRow(
                                icon = Icons.Rounded.FirstPage,
                                label = "From the first slide",
                                trailingText = "Slide 1",
                                onClick = { onDismiss(); onPlayFromFirst() },
                            )
                            EditorSheetMenuRow(
                                icon = Icons.Rounded.Timer,
                                label = "Auto play",
                                onClick = state::cycleAutoPlay,
                                trailingContent = {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (state.autoPlaySeconds != null) SlidesOrangeSoft else MaterialTheme.colorScheme.surfaceVariant,
                                    ) {
                                        Text(
                                            autoLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (state.autoPlaySeconds != null) SlidesOrange else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        )
                                    }
                                },
                            )
                            EditorSheetMenuRow(
                                icon = Icons.AutoMirrored.Rounded.SpeakerNotes,
                                label = "Speaker notes",
                                onClick = { state.showNotesInPresenter = !state.showNotesInPresenter },
                                trailingContent = {
                                    Switch(
                                        checked = state.showNotesInPresenter,
                                        onCheckedChange = { state.showNotesInPresenter = it },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = onTone(SlidesOrange),
                                            checkedTrackColor = SlidesOrange,
                                        ),
                                    )
                                },
                            )
                            EditorSheetMenuRow(
                                icon = Icons.Rounded.Palette,
                                label = "Transition",
                                trailingText = state.presentationTransition.label,
                                onClick = {
                                    val entries = PresentationSlideTransition.entries
                                    val next = entries[(state.presentationTransition.ordinal + 1) % entries.size]
                                    state.setTransition(next)
                                },
                            )
                        }
                        else -> {
                            val slideCount = state.deck.slides.size
                            EditorSheetMenuRow(
                                icon = Icons.Rounded.GridView,
                                label = "Thumbnail",
                                trailingText = if (slideCount == 1) "1 slide" else "$slideCount slides",
                                onClick = { onDismiss(); onOpenThumbnailGrid() },
                            )
                            ReadingSettingsPanel(
                                brightness = state.readingBrightness,
                                onBrightnessChange = { state.readingBrightness = it },
                                keepScreenOn = state.keepScreenOn,
                                onKeepScreenOnChange = { state.keepScreenOn = it },
                                accentColor = SlidesOrange,
                            )
                        }
                    }
                    EditorSheetFooter()
                }
            }
        }
    }
}

// ---- Multi-column Slide Thumbnail Grid Overlay -------------------------------------------

@Composable
internal fun SlidesThumbnailGridOverlay(
    state: SlidesEditorState,
    onJumpToSlide: (Int) -> Unit,
    onAddSlide: () -> Unit,
    onDismiss: () -> Unit,
) {
    val slides = state.deck.slides
    val selIdx = state.selectedSlideIndex
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val bg = MaterialTheme.colorScheme.background
    val barBg = MaterialTheme.colorScheme.surface
    val onBar = MaterialTheme.colorScheme.onSurface

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(bg),
        ) {
            Surface(color = barBg, contentColor = onBar, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .fillMaxWidth()
                        .height(52.dp)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Thumbnails · ${slides.size}",
                        style = MaterialTheme.typography.titleMedium,
                        color = onBar,
                        modifier = Modifier.padding(start = 10.dp).weight(1f),
                    )
                    Surface(
                        onClick = onAddSlide,
                        shape = RoundedCornerShape(50),
                        color = SlidesOrangeSoft,
                        contentColor = SlidesOrange,
                    ) {
                        Row(
                            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(Icons.Rounded.Add, null, Modifier.size(16.dp))
                            Text("New", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    Spacer(Modifier.width(4.dp))
                    KiteIconButton(Icons.Rounded.Close, "Close thumbnails", onDismiss, tint = onBar)
                }
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 148.dp),
                contentPadding = PaddingValues(14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                gridItemsIndexed(slides, key = { _, slide -> slide.id }) { idx, slide ->
                    val active = idx == selIdx
                    Column(
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.clickable {
                            onJumpToSlide(idx)
                            onDismiss()
                        },
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .border(
                                    width = if (active) 2.5.dp else 1.dp,
                                    color = if (active) SlidesOrange else MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(10.dp),
                                )
                                .padding(2.dp),
                        ) {
                            SlidePreviewSurface(
                                deck = state.deck,
                                slide = slide,
                                defaultBackgroundArgb = state.activeTheme.backgroundArgb,
                                cornerRadius = 8.dp,
                            )
                            Box(
                                Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(5.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (active) SlidesOrange else Color.Black.copy(alpha = 0.62f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Text("${idx + 1}", style = MaterialTheme.typography.labelSmall, color = Color.White)
                            }
                            if (slide.notes.isNotBlank()) {
                                Box(
                                    Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(SlidesOrange),
                                )
                            }
                        }
                        Text(
                            slide.layoutName,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active) SlidesOrange else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Surface(color = barBg, contentColor = onBar, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MiniLabeledChip("Move left", Icons.AutoMirrored.Rounded.ArrowBack, enabled = selIdx > 0) {
                        state.moveSlide(selIdx, -1)
                    }
                    MiniLabeledChip("Move right", Icons.AutoMirrored.Rounded.ArrowForward, enabled = selIdx < slides.lastIndex) {
                        state.moveSlide(selIdx, 1)
                    }
                    MiniLabeledChip("Duplicate", Icons.Rounded.ContentCopy, enabled = true) {
                        state.duplicateSlide(selIdx)
                    }
                    MiniLabeledChip("Delete", Icons.Rounded.DeleteOutline, enabled = slides.size > 1) {
                        state.deleteSlide(selIdx)
                    }
                }
            }
        }
    }
}

// ---- File Info Dialog --------------------------------------------------------------------

@Composable
internal fun SlidesFileInfoDialog(
    state: SlidesEditorState,
    onDismiss: () -> Unit,
) {
    val totalElements = state.deck.slides.sumOf { it.blocks.size }
    val slidesWithNotes = state.deck.slides.count { it.notes.isNotBlank() }
    val modified = state.fileModifiedAt?.let { TextFormats.relativeTime(it) } ?: "Unknown"

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Info, null, tint = SlidesOrange) },
        title = { Text("File info") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                InfoRow("Name", state.displayName)
                InfoRow("File", state.file.name)
                InfoRow("Format", state.extension.uppercase().ifBlank { "PPTX" })
                InfoRow("Size", TextFormats.bytes(state.fileSizeBytes))
                InfoRow("Slides", "${state.deck.slides.size}")
                InfoRow("Elements", "$totalElements")
                InfoRow("Speaker notes", "$slidesWithNotes slide${if (slidesWithNotes == 1) "" else "s"}")
                InfoRow("Theme", state.activeTheme.name)
                InfoRow("Modified", modified)
                InfoRow("Location", "On this phone")
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        },
    )
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun SlidesConflictDialog(
    onReload: () -> Unit,
    onOverwrite: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.WarningAmber, null, tint = SlidesOrange) },
        title = { Text("File changed on disk") },
        text = {
            Text("Another change modified this presentation after you opened it. Reload the disk copy to avoid losing external edits, or overwrite it with your current slides.")
        },
        confirmButton = {
            TextButton(onClick = { onDismiss(); onOverwrite() }) { Text("Overwrite") }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                TextButton(onClick = { onDismiss(); onReload() }) { Text("Reload") }
            }
        },
    )
}
