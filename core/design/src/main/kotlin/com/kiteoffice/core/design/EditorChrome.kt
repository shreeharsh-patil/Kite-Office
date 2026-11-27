package com.kiteoffice.core.design

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.ui.draw.shadow
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.BrightnessLow
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

data class FileTabItem(
    val id: String,
    val displayName: String,
    val extension: String,
)

/** Crisp rounded-square `[N]` open-tabs counter button matching the viewer/editor top bar. */
@Composable
fun EditorTabCountIcon(
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface,
) {
    val clamped = count.coerceIn(1, 99)
    val label = clamped.toString()
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = "$clamped open tabs" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .border(1.5.dp, tint, RoundedCornerShape(4.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = TextStyle(
                    fontFamily = Manrope,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (clamped >= 10) 9.sp else 10.sp,
                    lineHeight = 10.sp,
                    fontFeatureSettings = "tnum",
                    color = tint,
                ),
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/** Compact 50dp top bar for document read mode: Edit left, optional GridView, `[N]` tabs, Close right. */
@Composable
fun EditorReadTopBar(
    onEdit: () -> Unit,
    tabCount: Int,
    onOpenTabs: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    editLabel: String = "Edit",
    onThumbnails: (() -> Unit)? = null,
    barColor: Color = DarkSurface,
) {
    val onBar = if (barColor.luminance() < 0.5f) Color(0xFFF1F1EE) else Ink
    Surface(
        color = barColor,
        contentColor = onBar,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .fillMaxWidth()
                    .height(50.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onEdit)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = editLabel,
                        fontFamily = Manrope,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = onBar,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.weight(1f))
                if (onThumbnails != null) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onThumbnails),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GridView,
                            contentDescription = "Thumbnails",
                            tint = onBar,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                }
                EditorTabCountIcon(count = tabCount, onClick = onOpenTabs, tint = onBar)
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = onBar,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = onBar.copy(alpha = 0.08f))
        }
    }
}

/** Reading dock: Tools, the primary action, Share and one trailing action on a floating plate. */
@Composable
fun EditorReadBottomBar(
    onTools: () -> Unit,
    onPrimary: () -> Unit,
    primaryIcon: ImageVector,
    primaryLabel: String,
    onShare: () -> Unit,
    onTrailing: () -> Unit,
    trailingIcon: ImageVector,
    trailingLabel: String,
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    barColor: Color = DarkSurface,
) {
    val onBar = if (barColor.luminance() < 0.5f) Color(0xFFF1F1EE) else Ink
    val muted = onBar.copy(alpha = 0.7f)
    val plate = RoundedCornerShape(26.dp)
    Box(
        modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 10.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .shadow(14.dp, plate, ambientColor = Color.Black.copy(alpha = 0.22f), spotColor = Color.Black.copy(alpha = 0.22f))
                .clip(plate)
                .background(barColor)
                .border(1.dp, onBar.copy(alpha = 0.1f), plate)
                .height(64.dp)
                .padding(horizontal = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ReadBarSlot(Icons.Rounded.Tune, "Tools", onBar, muted, onTools, Modifier.weight(1f))
            ReadBarSlot(Icons.Rounded.Share, "Share", onBar, muted, onShare, Modifier.weight(1f))
            ReadBarSlot(trailingIcon, trailingLabel, onBar, muted, onTrailing, Modifier.weight(1f))
            Row(
                Modifier
                    .weight(1.45f)
                    .kitePressable(CircleShape, pressedScale = 0.95f, onClick = onPrimary)
                    .background(accentColor)
                    .height(48.dp)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
            ) {
                Icon(primaryIcon, null, Modifier.size(19.dp), tint = onTone(accentColor))
                Text(primaryLabel, style = MaterialTheme.typography.labelLarge, color = onTone(accentColor), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun ReadBarSlot(
    icon: ImageVector,
    label: String,
    iconTint: Color,
    labelTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            fontFamily = Manrope,
            fontSize = 11.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.Medium,
            color = labelTint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Tool panel header: grab handle to collapse, then pill tabs. */
@Composable
fun EditorDrawerTabHeader(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onCollapse: () -> Unit,
    accentColor: Color = SlidesOrange,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth().background(cs.surface)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEachIndexed { index, title -> EditorPillTab(title, index == selectedIndex, accentColor) { onSelect(index) } }
            }
            KiteIconButton(Icons.Rounded.KeyboardArrowDown, "Collapse", onCollapse, tint = cs.onSurfaceVariant)
        }
        HorizontalDivider(thickness = 1.dp, color = cs.outlineVariant)
    }
}

/** Hairline-separated 52dp action row used inside editor tool drawers and share sheets. */
@Composable
fun EditorSheetMenuRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    trailingText: String? = null,
    badgeText: String? = null,
    badgeColor: Color = KiteSignal,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val hairline = MaterialTheme.colorScheme.outlineVariant

    Column(modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .alpha(if (enabled) 1f else 0.42f)
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = onSurface, modifier = Modifier.size(21.dp))
            Spacer(Modifier.width(14.dp))
            Text(
                text = label,
                fontFamily = Manrope,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Medium,
                color = onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!badgeText.isNullOrBlank()) {
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(badgeColor)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = badgeText,
                        fontFamily = Manrope,
                        fontSize = 9.sp,
                        lineHeight = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            if (trailingContent != null) {
                trailingContent()
            } else if (!trailingText.isNullOrBlank()) {
                Text(
                    text = trailingText,
                    fontFamily = Manrope,
                    fontSize = 12.5.sp,
                    color = muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        HorizontalDivider(
            modifier = Modifier.padding(start = 53.dp, end = 18.dp),
            thickness = 0.5.dp,
            color = hairline.copy(alpha = 0.7f),
        )
    }
}

/** Quiet end cap for editor sheets. */
@Composable
fun EditorSheetFooter(modifier: Modifier = Modifier) {
    Spacer(modifier.height(18.dp))
}

/** Top-anchored full-width overlay showing open document tabs plus Home and Create new rows. */
@Composable
fun FileTabsOverlay(
    tabs: List<FileTabItem>,
    activeId: String,
    accentColor: Color,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onHome: () -> Unit,
    onCreateNew: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetBg = MaterialTheme.colorScheme.surface
    val onSurface = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val hairline = MaterialTheme.colorScheme.outlineVariant

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.56f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
            contentAlignment = Alignment.TopCenter,
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
                shape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp),
                color = sheetBg,
                contentColor = onSurface,
                shadowElevation = 8.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .padding(start = 18.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Open files",
                            fontFamily = Manrope,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = onSurface,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${tabs.size}",
                            fontFamily = Manrope,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = muted,
                        )
                        Spacer(Modifier.weight(1f))
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onDismiss),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close tabs", tint = onSurface, modifier = Modifier.size(21.dp))
                        }
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = hairline)
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp),
                    ) {
                        items(tabs, key = { it.id }) { tab ->
                            val isActive = tab.id == activeId
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .background(if (isActive) accentColor.copy(alpha = 0.08f) else Color.Transparent)
                                    .clickable { onSelectTab(tab.id) }
                                    .padding(end = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(28.dp)
                                        .clip(RoundedCornerShape(topEnd = 3.dp, bottomEnd = 3.dp))
                                        .background(if (isActive) accentColor else Color.Transparent),
                                )
                                Spacer(Modifier.width(15.dp))
                                KiteFileTile(extension = tab.extension, size = 26.dp)
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = tab.displayName,
                                    fontFamily = Manrope,
                                    fontSize = 14.sp,
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isActive) onSurface else onSurface.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (!isActive) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .clickable { onCloseTab(tab.id) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Close ${tab.displayName}",
                                            tint = muted,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = hairline)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .clickable(onClick = onHome)
                            .padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Home, contentDescription = null, tint = onSurface, modifier = Modifier.size(17.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Text("Home", fontFamily = Manrope, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = onSurface)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .clickable(onClick = onCreateNew)
                            .padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = onSurface, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Text("Create new", fontFamily = Manrope, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = onSurface)
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
    }
}

/** Reading Settings section: manual/auto brightness slider and Screen Always On switch. */
@Composable
fun ReadingSettingsPanel(
    brightness: Float?,
    onBrightnessChange: (Float?) -> Unit,
    keepScreenOn: Boolean,
    onKeepScreenOnChange: (Boolean) -> Unit,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val hairline = MaterialTheme.colorScheme.outlineVariant
    val isAuto = brightness == null

    Column(modifier.fillMaxWidth()) {
        Text(
            text = "Reading",
            fontFamily = Manrope,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = muted,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.BrightnessLow, contentDescription = "Dim", tint = muted, modifier = Modifier.size(19.dp))
            Slider(
                value = brightness ?: 0.5f,
                onValueChange = { onBrightnessChange(it.coerceIn(0.05f, 1f)) },
                valueRange = 0.05f..1f,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
                colors = SliderDefaults.colors(
                    thumbColor = accentColor,
                    activeTrackColor = accentColor,
                    inactiveTrackColor = hairline,
                ),
            )
            Icon(Icons.Rounded.BrightnessHigh, contentDescription = "Bright", tint = muted, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(10.dp))
            val pillShape = RoundedCornerShape(50)
            Box(
                modifier = Modifier
                    .clip(pillShape)
                    .background(if (isAuto) accentColor.copy(alpha = 0.16f) else Color.Transparent)
                    .border(
                        width = 1.dp,
                        color = if (isAuto) accentColor.copy(alpha = 0.5f) else hairline,
                        shape = pillShape,
                    )
                    .clickable { onBrightnessChange(if (isAuto) 0.5f else null) }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Auto",
                    fontFamily = Manrope,
                    fontSize = 12.sp,
                    fontWeight = if (isAuto) FontWeight.Bold else FontWeight.Medium,
                    color = if (isAuto) accentColor else muted,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        EditorSheetMenuRow(
            icon = Icons.Rounded.LightMode,
            label = "Keep screen on",
            onClick = { onKeepScreenOnChange(!keepScreenOn) },
            trailingContent = {
                Switch(
                    checked = keepScreenOn,
                    onCheckedChange = onKeepScreenOnChange,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = onTone(accentColor),
                        checkedTrackColor = accentColor,
                    ),
                )
            },
        )
    }
}

/** Safely applies and restores per-screen window brightness and FLAG_KEEP_SCREEN_ON. */
@Composable
fun ApplyWindowReadingSettings(brightness: Float?, keepScreenOn: Boolean) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    DisposableEffect(activity) {
        val window = activity?.window
        val originalBrightness = window?.attributes?.screenBrightness
            ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        val hadKeepScreenOn = if (window != null) {
            (window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0
        } else {
            false
        }
        onDispose {
            if (window != null) {
                val lp = window.attributes
                lp.screenBrightness = originalBrightness
                window.attributes = lp
                if (hadKeepScreenOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
        }
    }
    DisposableEffect(activity, brightness, keepScreenOn) {
        val window = activity?.window
        if (window != null) {
            val lp = window.attributes
            lp.screenBrightness = brightness?.coerceIn(0.05f, 1f)
                ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            window.attributes = lp
            if (keepScreenOn) {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
        onDispose {}
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** Bottom sheet with honest Android share-chooser actions, format exports, and print. */
@Composable
fun ShareAsOptionsSheet(
    fileName: String,
    formatExtension: String,
    onShareFile: () -> Unit,
    onDismiss: () -> Unit,
    onExportImages: (() -> Unit)? = null,
    onExportPdf: (() -> Unit)? = null,
    onExportAlternate: (() -> Unit)? = null,
    alternateLabel: String? = null,
    onPrint: (() -> Unit)? = null,
) {
    val sheetBg = MaterialTheme.colorScheme.surface
    val onSurface = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val hairline = MaterialTheme.colorScheme.outlineVariant
    val hasMore = onExportImages != null || onExportPdf != null || onExportAlternate != null || onPrint != null

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.56f))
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
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = sheetBg,
                contentColor = onSurface,
                shadowElevation = 10.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .padding(start = 4.dp, end = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onDismiss),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Close", tint = onSurface, modifier = Modifier.size(24.dp))
                        }
                        Box(Modifier.width(1.dp).height(20.dp).background(hairline))
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "Share",
                            fontFamily = Manrope,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = onSurface,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = hairline)
                    Text(
                        text = "$fileName.${formatExtension.lowercase()}",
                        fontFamily = Manrope,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 10.dp),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        ShareQuickTarget(Icons.Rounded.Share, "Share file", onSurface, onShareFile, Modifier.weight(1f))
                        ShareQuickTarget(Icons.Rounded.Email, "Mail", onSurface, onShareFile, Modifier.weight(1f))
                        ShareQuickTarget(Icons.Rounded.MoreHoriz, "More apps", onSurface, onShareFile, Modifier.weight(1f))
                    }
                    if (hasMore) {
                        Spacer(Modifier.height(6.dp))
                        HorizontalDivider(thickness = 0.5.dp, color = hairline)
                        Text(
                            text = "Export as",
                            fontFamily = Manrope,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = muted,
                            modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 4.dp),
                        )
                        if (onExportImages != null) {
                            EditorSheetMenuRow(Icons.Rounded.Image, "Images", onExportImages)
                        }
                        if (onExportPdf != null) {
                            EditorSheetMenuRow(Icons.Rounded.PictureAsPdf, "PDF document", onExportPdf)
                        }
                        if (onExportAlternate != null) {
                            EditorSheetMenuRow(Icons.Rounded.SwapHoriz, alternateLabel ?: "Export Alternate Format", onExportAlternate)
                        }
                        if (onPrint != null) {
                            EditorSheetMenuRow(Icons.Rounded.Print, "Print", onPrint)
                        }
                    }
                    EditorSheetFooter()
                }
            }
        }
    }
}

@Composable
private fun ShareQuickTarget(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            fontFamily = Manrope,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = onSurface,
            maxLines = 1,
            textAlign = TextAlign.Center,
        )
    }
}
