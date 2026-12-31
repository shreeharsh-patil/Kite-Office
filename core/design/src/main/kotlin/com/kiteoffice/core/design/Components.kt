package com.kiteoffice.core.design

import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.KeyboardHide
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val KiteMediumBreakpoint: Dp = 600.dp
val KiteExpandedBreakpoint: Dp = 840.dp

@Composable
fun isMediumOrExpandedWidth(): Boolean = LocalConfiguration.current.screenWidthDp >= 600

@Composable
fun isExpandedWidth(): Boolean = LocalConfiguration.current.screenWidthDp >= 840

/** The Kite mark: a kite seen from below, cut into four facets. Drawn in code, original to this app. */
@Composable
fun KiteMark(modifier: Modifier = Modifier, size: Dp = 38.dp, light: Boolean = false) {
    val plate = if (light) Paper else Ink
    val sail = if (light) Ink else Paper
    val signal = Color(0xFFFF5A36)
    Canvas(modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(plate)) {
        val w = this.size.width
        val top = Offset(w * 0.60f, w * 0.17f)
        val right = Offset(w * 0.80f, w * 0.44f)
        val tail = Offset(w * 0.30f, w * 0.83f)
        val left = Offset(w * 0.30f, w * 0.31f)
        val mid = Offset(w * 0.535f, w * 0.385f)
        fun facet(a: Offset, b: Offset, color: Color) = drawPath(
            Path().apply { moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(mid.x, mid.y); close() },
            color,
        )
        facet(left, top, sail)
        facet(top, right, signal)
        facet(right, tail, sail.copy(alpha = 0.62f))
        facet(tail, left, sail.copy(alpha = 0.86f))
    }
}

@Composable
fun KiteTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    background: Color = MaterialTheme.colorScheme.background,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Surface(color = background, modifier = modifier.fillMaxWidth()) {
        Row(
            Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                KiteIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
                Spacer(Modifier.width(6.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) {
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
        }
    }
}

@Composable
fun KiteIconButton(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.onSurface, enabled: Boolean = true) {
    Box(
        modifier = modifier.size(44.dp).clip(CircleShape).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = if (enabled) tint else tint.copy(alpha = 0.35f), modifier = Modifier.size(21.dp))
    }
}

@Composable
fun KiteButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, container: Color = MaterialTheme.colorScheme.primary, content: Color = Color.Unspecified, enabled: Boolean = true, compact: Boolean = false) {
    // White is the usual request for solid fills, but pigments turn pale in dark mode, so resolve it against the fill.
    val solid = container.alpha > 0.9f
    val label = if (content == Color.Unspecified || (solid && content == Color.White)) onTone(container) else content
    val cs = MaterialTheme.colorScheme
    Row(
        modifier
            .kitePressable(CircleShape, pressedScale = 0.96f, enabled = enabled, onClick = onClick)
            .background(if (enabled) container else cs.surfaceVariant)
            .heightIn(min = if (compact) 40.dp else 50.dp)
            .padding(horizontal = if (compact) 16.dp else 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        val tint = if (enabled) label else cs.onSurfaceVariant.copy(alpha = 0.6f)
        if (icon != null) {
            Icon(icon, null, Modifier.size(18.dp), tint = tint)
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, color = tint, maxLines = 1)
    }
}

@Composable
fun KiteCard(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.surface, border: Color = MaterialTheme.colorScheme.outlineVariant, content: @Composable BoxScope.() -> Unit) {
    Surface(modifier = modifier, shape = RoundedCornerShape(22.dp), color = color, border = BorderStroke(1.dp, border)) {
        Box(content = content)
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier, trailing: String? = null, onTrailing: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).then(modifier), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (trailing != null) {
            Text(trailing, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = onTrailing != null) { onTrailing?.invoke() }.padding(horizontal = 6.dp, vertical = 4.dp))
        }
    }
}

@Composable
fun KiteChip(text: String, selected: Boolean = false, dot: Color? = null, onClick: (() -> Unit)? = null) {
    val cs = MaterialTheme.colorScheme
    Surface(
        onClick = { onClick?.invoke() },
        enabled = onClick != null,
        shape = RoundedCornerShape(50),
        color = if (selected) cs.primary else cs.surface,
        contentColor = if (selected) cs.onPrimary else cs.onSurface,
        border = BorderStroke(1.dp, if (selected) cs.primary else cs.outlineVariant),
    ) {
        Row(Modifier.heightIn(min = 36.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (dot != null) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
                Spacer(Modifier.width(7.dp))
            }
            Text(text, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

@Composable
fun KiteBadge(text: String, color: Color = MaterialTheme.colorScheme.primaryContainer, contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer) {
    Box(Modifier.clip(RoundedCornerShape(8.dp)).background(color).padding(horizontal = 7.dp, vertical = 3.dp)) {
        Text(text, style = MaterialTheme.typography.labelSmall, color = contentColor, letterSpacing = 0.2.sp)
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, message: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Column(modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(width = 104.dp, height = 84.dp)) {
            val cs = MaterialTheme.colorScheme
            val sheet = RoundedCornerShape(12.dp)
            Box(Modifier.size(52.dp, 64.dp).offset(x = (-15).dp).rotate(-9f).clip(sheet).background(cs.surfaceVariant).border(1.dp, cs.outlineVariant, sheet))
            Box(Modifier.size(52.dp, 64.dp).offset(x = 15.dp).rotate(8f).clip(sheet).background(cs.surfaceVariant).border(1.dp, cs.outlineVariant, sheet))
            Box(Modifier.size(56.dp, 68.dp).clip(sheet).background(cs.surface).border(1.dp, cs.outlineVariant, sheet), contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(24.dp), tint = cs.onSurface)
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (action != null) {
            Spacer(Modifier.height(18.dp))
            action()
        }
    }
}

/** Editor action dock: a floating plate with the tools toggle, scrollable quick actions and keyboard dismiss. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditorBottomDock(
    toolsActive: Boolean,
    onToggleTools: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    onDismissKeyboard: (() -> Unit)? = null,
    quickActions: @Composable RowScope.() -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val plate = RoundedCornerShape(24.dp)
    Box(
        modifier
            .fillMaxWidth()
            .background(cs.background)
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
            .padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 8.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(58.dp)
                .clip(plate)
                .background(cs.surface)
                .border(1.dp, cs.outlineVariant, plate)
                .padding(horizontal = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val fill by animateColorAsState(if (toolsActive) accentColor else cs.surfaceVariant, label = "toolsFill")
            Row(
                Modifier
                    .kitePressable(CircleShape, pressedScale = 0.95f, onClick = onToggleTools)
                    .background(fill)
                    .height(44.dp)
                    .padding(horizontal = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                val tint = if (toolsActive) onTone(accentColor) else cs.onSurface
                Icon(Icons.Rounded.Tune, null, Modifier.size(18.dp), tint = tint)
                Text("Tools", style = MaterialTheme.typography.labelLarge, color = tint, maxLines = 1)
            }
            Spacer(Modifier.width(4.dp))
            Box(Modifier.weight(1f).height(48.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .horizontalScroll(rememberScrollState())
                        .padding(end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    content = quickActions,
                )
                Box(
                    Modifier
                        .align(Alignment.CenterEnd)
                        .width(12.dp)
                        .fillMaxHeight()
                        .background(Brush.horizontalGradient(listOf(Color.Transparent, cs.surface))),
                )
            }
            // Only there while a keyboard is open.
            if (onDismissKeyboard != null && WindowInsets.isImeVisible) {
                Box(Modifier.width(1.dp).height(24.dp).background(cs.outlineVariant))
                KiteIconButton(Icons.Rounded.KeyboardHide, "Hide keyboard", onDismissKeyboard, tint = cs.onSurfaceVariant)
            }
        }
    }
}

/** Scrollable pill tabs used inside expanded editor tool panels. */
@Composable
fun EditorToolTabBar(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(cs.surface)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        tabs.forEachIndexed { index, title -> EditorPillTab(title, index == selectedIndex, accentColor) { onSelect(index) } }
    }
}

@Composable
internal fun EditorPillTab(title: String, selected: Boolean, accentColor: Color, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val fill by animateColorAsState(if (selected) accentColor else Color.Transparent, label = "tabFill")
    Box(
        Modifier
            .clip(CircleShape)
            .background(fill)
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { this.selected = selected }
            .height(38.dp)
            .padding(horizontal = 15.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = if (selected) onTone(accentColor) else cs.onSurfaceVariant, maxLines = 1)
    }
}

/** Compact icon+label toggle button for editor docks and tool panels. */
@Composable
fun EditorToolToggle(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    val fill by animateColorAsState(if (selected) accentColor.copy(alpha = 0.13f) else Color.Transparent, label = "toggleFill")
    val tint = if (selected) accentColor else cs.onSurface

    Column(
        modifier = modifier
            .sizeIn(minWidth = 46.dp, minHeight = 46.dp)
            .alpha(if (enabled) 1f else 0.38f)
            .clip(shape)
            .background(fill)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, lineHeight = 12.sp),
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) accentColor else cs.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Subtle save-status indicator dot: pulsing amber (saving), amber (dirty), green (saved). */
@Composable
fun EditorSaveDot(isSaving: Boolean, isDirty: Boolean, modifier: Modifier = Modifier) {
    val description = when {
        isSaving -> "Saving"
        isDirty -> "Unsaved changes"
        else -> "Saved"
    }
    val dotColor = when {
        isSaving -> SlidesOrange
        isDirty -> KiteSignal
        else -> SheetGreen
    }
    val dotAlpha = if (isSaving) {
        val transition = rememberInfiniteTransition(label = "saveDotPulse")
        val animated by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 650),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "saveDotAlpha",
        )
        animated
    } else {
        1f
    }

    Box(
        modifier = modifier
            .size(8.dp)
            .alpha(dotAlpha)
            .clip(CircleShape)
            .background(dotColor)
            .semantics { contentDescription = description },
    )
}

@Composable
fun KitePage(modifier: Modifier = Modifier, bottomInset: Boolean = true, content: @Composable () -> Unit) {
    Column(
        modifier.fillMaxWidth().then(if (bottomInset) Modifier.windowInsetsPadding(WindowInsets.navigationBars) else Modifier),
        content = { content() },
    )
}

@Composable
fun BitmapImage(bitmap: Bitmap, modifier: Modifier = Modifier, contentDescription: String? = null) {
    Image(bitmap = bitmap.asImageBitmap(), contentDescription = contentDescription, modifier = modifier)
}
