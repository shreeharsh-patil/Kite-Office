package com.kiteoffice.feature.slides

import androidx.compose.ui.graphics.Color
import com.kiteoffice.engine.office.Slide
import com.kiteoffice.engine.office.SlideBlock
import com.kiteoffice.engine.office.SlideThemes

internal enum class ShapeCategory(val label: String) {
    BASIC("Basic"),
    POLYGON("Polygons"),
    ARROW("Arrows"),
    ACCENT("Accents"),
}

internal data class SlideShapeSpec(
    val id: String,
    val label: String,
    val category: ShapeCategory,
    val defaultWidth: Float = 0.28f,
    val defaultHeight: Float = 0.26f,
)

/**
 * The shapes offered in the picker, by their PowerPoint names.
 */
internal object SlideShapes {
    val all: List<SlideShapeSpec> = listOf(
        SlideShapeSpec("rect", "Rectangle", ShapeCategory.BASIC, 0.30f, 0.24f),
        SlideShapeSpec("roundRect", "Rounded", ShapeCategory.BASIC, 0.30f, 0.24f),
        SlideShapeSpec("ellipse", "Oval", ShapeCategory.BASIC, 0.24f, 0.32f),
        SlideShapeSpec("triangle", "Triangle", ShapeCategory.BASIC, 0.24f, 0.30f),
        SlideShapeSpec("rtTriangle", "Right tri", ShapeCategory.BASIC, 0.24f, 0.28f),
        SlideShapeSpec("line", "Line", ShapeCategory.BASIC, 0.40f, 0f),
        SlideShapeSpec("diamond", "Diamond", ShapeCategory.POLYGON, 0.24f, 0.32f),
        SlideShapeSpec("parallelogram", "Slant", ShapeCategory.POLYGON, 0.32f, 0.22f),
        SlideShapeSpec("trapezoid", "Trapezoid", ShapeCategory.POLYGON, 0.32f, 0.22f),
        SlideShapeSpec("pentagon", "Pentagon", ShapeCategory.POLYGON, 0.24f, 0.32f),
        SlideShapeSpec("hexagon", "Hexagon", ShapeCategory.POLYGON, 0.26f, 0.30f),
        SlideShapeSpec("octagon", "Octagon", ShapeCategory.POLYGON, 0.24f, 0.32f),
        SlideShapeSpec("rightArrow", "Right arrow", ShapeCategory.ARROW, 0.32f, 0.18f),
        SlideShapeSpec("leftArrow", "Left arrow", ShapeCategory.ARROW, 0.32f, 0.18f),
        SlideShapeSpec("upArrow", "Up arrow", ShapeCategory.ARROW, 0.16f, 0.34f),
        SlideShapeSpec("downArrow", "Down arrow", ShapeCategory.ARROW, 0.16f, 0.34f),
        SlideShapeSpec("leftRightArrow", "Two-way", ShapeCategory.ARROW, 0.32f, 0.18f),
        SlideShapeSpec("chevron", "Chevron", ShapeCategory.ARROW, 0.24f, 0.20f),
        SlideShapeSpec("homePlate", "Pointer", ShapeCategory.ARROW, 0.32f, 0.20f),
        SlideShapeSpec("wedgeRoundRectCallout", "Speech", ShapeCategory.ACCENT, 0.32f, 0.24f),
        SlideShapeSpec("heart", "Heart", ShapeCategory.ACCENT, 0.20f, 0.32f),
        SlideShapeSpec("plus", "Plus", ShapeCategory.ACCENT, 0.18f, 0.32f),
        SlideShapeSpec("donut", "Ring", ShapeCategory.ACCENT, 0.20f, 0.36f),
        SlideShapeSpec("star5", "Star", ShapeCategory.ACCENT, 0.22f, 0.32f),
        SlideShapeSpec("cloud", "Cloud", ShapeCategory.ACCENT, 0.34f, 0.26f),
    )

    fun specFor(shapeType: String): SlideShapeSpec =
        all.firstOrNull { it.id == shapeType } ?: all.first()

    fun labelFor(shapeType: String): String =
        all.firstOrNull { it.id == shapeType }?.label ?: "Rectangle"
}

internal enum class SlideLayoutPreset(
    val layoutName: String,
    val label: String,
    val description: String,
) {
    TITLE("Title", "Title", "Centered cover headline and subtitle"),
    TITLE_CONTENT("Title and Content", "Title + Body", "Headline above a spacious content box"),
    TWO_COLUMN("Two Content", "Two Columns", "Compare ideas side by side"),
    SECTION("Section Header", "Section", "Bold divider card with accent bar"),
    BIG_STAT("Big Stat", "Big Stat", "Hero metric callout with context"),
    BLANK("Blank", "Blank", "Clean canvas for freeform layout"),
}

internal fun buildSlideForLayout(
    layout: SlideLayoutPreset,
    theme: SlideThemes.Theme,
    titleSeed: String? = null,
): Slide {
    val bg = theme.backgroundArgb
    val titleColor = theme.titleColorArgb
    val bodyColor = theme.bodyColorArgb
    val accent = theme.accentArgb
    val accentText = contrastingTextArgb(accent)

    val blocks = when (layout) {
        SlideLayoutPreset.TITLE -> listOf(
            SlideBlock(
                text = titleSeed.orEmpty(),
                x = 0.08f, y = 0.25f, width = 0.84f, height = 0.24f,
                fontSizeSp = 54f, bold = true, colorArgb = titleColor,
                placeholderType = "ctrTitle",
            ),
            SlideBlock(
                text = "",
                x = 0.08f, y = 0.52f, width = 0.84f, height = 0.14f,
                fontSizeSp = 26f, colorArgb = bodyColor,
                placeholderType = "subTitle",
            ),
            SlideBlock(
                text = "",
                x = 0.08f, y = 0.72f, width = 0.18f, height = 0.04f,
                shapeType = "roundRect", fillArgb = accent,
            ),
        )
        SlideLayoutPreset.TITLE_CONTENT -> listOf(
            SlideBlock(
                text = titleSeed.orEmpty(),
                x = 0.07f, y = 0.08f, width = 0.86f, height = 0.15f,
                fontSizeSp = 40f, bold = true, colorArgb = titleColor,
                placeholderType = "title",
            ),
            SlideBlock(
                text = "",
                x = 0.07f, y = 0.28f, width = 0.86f, height = 0.58f,
                fontSizeSp = 27f, colorArgb = bodyColor,
                placeholderType = "body",
            ),
        )
        SlideLayoutPreset.TWO_COLUMN -> listOf(
            SlideBlock(
                text = titleSeed.orEmpty(),
                x = 0.07f, y = 0.08f, width = 0.86f, height = 0.14f,
                fontSizeSp = 38f, bold = true, colorArgb = titleColor,
                placeholderType = "title",
            ),
            SlideBlock(
                text = "",
                x = 0.07f, y = 0.27f, width = 0.41f, height = 0.58f,
                fontSizeSp = 24f, colorArgb = bodyColor,
                shapeType = "roundRect", fillArgb = subtleCardFillArgb(bg),
                placeholderType = "body",
            ),
            SlideBlock(
                text = "",
                x = 0.52f, y = 0.27f, width = 0.41f, height = 0.58f,
                fontSizeSp = 24f, colorArgb = bodyColor,
                shapeType = "roundRect", fillArgb = subtleCardFillArgb(bg),
                placeholderType = "body",
            ),
        )
        SlideLayoutPreset.SECTION -> listOf(
            SlideBlock(
                text = "",
                x = 0.0f, y = 0.0f, width = 0.05f, height = 1.0f,
                shapeType = "rect", fillArgb = accent,
            ),
            SlideBlock(
                text = "01",
                x = 0.10f, y = 0.20f, width = 0.12f, height = 0.12f,
                fontSizeSp = 27f, bold = true, colorArgb = accentText,
                shapeType = "roundRect", fillArgb = accent,
            ),
            SlideBlock(
                text = titleSeed.orEmpty(),
                x = 0.10f, y = 0.37f, width = 0.80f, height = 0.24f,
                fontSizeSp = 54f, bold = true, colorArgb = titleColor,
                placeholderType = "title",
            ),
            SlideBlock(
                text = "",
                x = 0.10f, y = 0.64f, width = 0.72f, height = 0.14f,
                fontSizeSp = 26f, colorArgb = bodyColor, italic = true,
                placeholderType = "subTitle",
            ),
        )
        SlideLayoutPreset.BIG_STAT -> listOf(
            SlideBlock(
                text = "KEY METRIC",
                x = 0.08f, y = 0.14f, width = 0.24f, height = 0.09f,
                fontSizeSp = 18f, bold = true, colorArgb = accentText,
                shapeType = "roundRect", fillArgb = accent,
            ),
            SlideBlock(
                text = "84%",
                x = 0.08f, y = 0.28f, width = 0.56f, height = 0.30f,
                fontSizeSp = 92f, bold = true, colorArgb = titleColor,
                placeholderType = "ctrTitle",
            ),
            SlideBlock(
                text = titleSeed.orEmpty(),
                x = 0.08f, y = 0.62f, width = 0.78f, height = 0.20f,
                fontSizeSp = 28f, colorArgb = bodyColor,
                placeholderType = "body",
            ),
        )
        SlideLayoutPreset.BLANK -> emptyList()
    }

    return Slide(
        backgroundArgb = bg,
        layoutName = layout.layoutName,
        blocks = blocks,
    )
}

internal enum class PresentationSlideTransition(val label: String) {
    FADE("Fade"),
    SLIDE("Slide"),
    ZOOM("Zoom"),
}

internal object SlidesPalettes {
    val backgrounds: List<Pair<String, Int>> = listOf(
        "Porcelain" to 0xFFFCF9F3.toInt(),
        "Paper" to 0xFFF3EFE6.toInt(),
        "Night" to 0xFF151812.toInt(),
        "Slate" to 0xFF1F2A33.toInt(),
        "Lime" to 0xFFDBF58D.toInt(),
        "Sky" to 0xFFD8EEF9.toInt(),
        "Blush" to 0xFFFDE6DE.toInt(),
        "Sage" to 0xFFE3ECDD.toInt(),
        "Sand" to 0xFFEFE3CE.toInt(),
        "White" to 0xFFFFFFFF.toInt(),
    )

    val textColors: List<Pair<String, Int?>> = listOf(
        "Auto" to null,
        "Ink" to 0xFF1A1D16.toInt(),
        "Cream" to 0xFFF3EFE6.toInt(),
        "Stone" to 0xFF56574D.toInt(),
        "Coral" to 0xFFFF6B4A.toInt(),
        "Moss" to 0xFF41552F.toInt(),
        "Ocean" to 0xFF1A6B94.toInt(),
        "Plum" to 0xFF6B3F7A.toInt(),
        "Amber" to 0xFFB87414.toInt(),
        "Lime" to 0xFFCBEF6B.toInt(),
    )

    val shapeFills: List<Pair<String, Int?>> = listOf(
        "None" to null,
        "Lime" to 0xFFCBEF6B.toInt(),
        "Coral" to 0xFFFF6B4A.toInt(),
        "Sky" to 0xFF8BD3F7.toInt(),
        "Ink" to 0xFF1A1D16.toInt(),
        "Moss" to 0xFF41552F.toInt(),
        "Sand" to 0xFFE9E2D6.toInt(),
        "Butter" to 0xFFF7E28B.toInt(),
        "Lilac" to 0xFFD9C7F2.toInt(),
        "White" to 0xFFFFFFFF.toInt(),
    )

    val strokeColors: List<Pair<String, Int?>> = listOf(
        "None" to null,
        "Ink" to 0xFF1A1D16.toInt(),
        "Stone" to 0xFF77766D.toInt(),
        "Coral" to 0xFFFF6B4A.toInt(),
        "Moss" to 0xFF41552F.toInt(),
        "Ocean" to 0xFF1A6B94.toInt(),
        "Lime" to 0xFFCBEF6B.toInt(),
        "Cream" to 0xFFF3EFE6.toInt(),
    )

    val fontSizePresets: List<Float> = listOf(12f, 16f, 18f, 20f, 24f, 28f, 32f, 40f, 48f, 60f, 72f, 96f)
}

internal fun isDarkColor(argb: Int): Boolean {
    val r = ((argb shr 16) and 0xFF) / 255f
    val g = ((argb shr 8) and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    val luma = 0.2126f * r + 0.7152f * g + 0.0722f * b
    return luma < 0.45f
}

internal fun contrastingTextArgb(surfaceArgb: Int): Int =
    if (isDarkColor(surfaceArgb)) 0xFFF3EFE6.toInt() else 0xFF1A1D16.toInt()

internal fun subtleCardFillArgb(backgroundArgb: Int): Int =
    if (isDarkColor(backgroundArgb)) 0xFF23281E.toInt() else 0xFFF0EAE0.toInt()

internal fun resolveBlockTextColor(block: SlideBlock, slideBackgroundArgb: Int): Color {
    val explicit = block.colorArgb
    if (explicit != null) return Color(explicit)
    val surface = block.fillArgb ?: slideBackgroundArgb
    return Color(contrastingTextArgb(surface))
}
