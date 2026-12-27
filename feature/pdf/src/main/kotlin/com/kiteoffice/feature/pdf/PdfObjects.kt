package com.kiteoffice.feature.pdf

import androidx.compose.ui.geometry.Offset
import com.kiteoffice.core.design.Pose
import com.kiteoffice.engine.pdf.PdfAnnotationDraft
import com.kiteoffice.engine.pdf.PdfCoordinateMapper
import com.kiteoffice.engine.pdf.PdfNormalizedRect
import com.kiteoffice.engine.pdf.PdfPageInfo
import com.kiteoffice.engine.pdf.PdfPoint
import kotlin.math.hypot

internal val PdfAnnotationDraft.canTurn get() = this is PdfAnnotationDraft.SignatureStamp || this is PdfAnnotationDraft.InkStroke
internal val PdfAnnotationDraft.canResize get() = this !is PdfAnnotationDraft.TextNote

/** Where markup lies on a page that is shown [w] by [h] large. */
internal fun PdfAnnotationDraft.pose(w: Float, h: Float, page: PdfPageInfo): Pose? = when (this) {
    is PdfAnnotationDraft.Highlight -> Pose.of(rect.left * w, rect.top * h, rect.width * w, rect.height * h)
    is PdfAnnotationDraft.SignatureStamp -> Pose.of(rect.left * w, rect.top * h, rect.width * w, rect.height * h, rotation)
    is PdfAnnotationDraft.InkStroke -> if (points.isEmpty()) null else { val l = points.minOf { it.x } * w; val t = points.minOf { it.y } * h; Pose.of(l, t, (points.maxOf { it.x } * w - l).coerceAtLeast(1f), (points.maxOf { it.y } * h - t).coerceAtLeast(1f)) }
    is PdfAnnotationDraft.TextNote -> { val b = PdfCoordinateMapper.noteBox(this, page.widthPt, page.heightPt); val k = w / page.widthPt; Pose.of(b[0] * k, b[1] * k, b[2] * k, b[3] * k) }
}

/** This markup after its frame went [from] one place [to] another. */
internal fun PdfAnnotationDraft.placed(from: Pose, to: Pose, w: Float, h: Float): PdfAnnotationDraft {
    // The middle stays on the page, so it can always be caught again.
    val p = to.copy(cx = to.cx.coerceIn(0f, w), cy = to.cy.coerceIn(0f, h))
    val rect = PdfNormalizedRect(p.left / w, p.top / h, (p.left + p.w) / w, (p.top + p.h) / h)
    return when (this) {
        is PdfAnnotationDraft.Highlight -> copy(rect = rect)
        is PdfAnnotationDraft.SignatureStamp -> copy(rect = rect, rotation = p.angle)
        is PdfAnnotationDraft.TextNote -> copy(anchor = PdfPoint((p.left / w).coerceIn(0f, 1f), (p.top / h).coerceIn(0f, 1f)))
        is PdfAnnotationDraft.InkStroke -> copy(points = points.map { pt -> val l = from.local(Offset(pt.x * w, pt.y * h)); p.at(l.x * p.w / from.w, l.y * p.h / from.h).let { PdfPoint(it.x / w, it.y / h) } })
    }
}

/** Whether a finger at [at] touches this markup. Strokes are thin, so they get some room. */
internal fun PdfAnnotationDraft.touched(at: Offset, w: Float, h: Float, page: PdfPageInfo, slack: Float): Boolean {
    if (this !is PdfAnnotationDraft.InkStroke) return pose(w, h, page)?.contains(at, slack) == true
    return points.zipWithNext().any { (a, b) ->
        val ax = a.x * w; val ay = a.y * h; val dx = b.x * w - ax; val dy = b.y * h - ay
        val t = if (dx == 0f && dy == 0f) 0f else (((at.x - ax) * dx + (at.y - ay) * dy) / (dx * dx + dy * dy)).coerceIn(0f, 1f)
        hypot(at.x - ax - t * dx, at.y - ay - t * dy) < slack
    }
}
