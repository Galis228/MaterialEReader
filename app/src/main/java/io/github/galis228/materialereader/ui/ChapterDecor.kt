package io.github.galis228.materialereader.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.sp
import io.github.galis228.materialereader.data.ChapterDecor

/**
 * Draws the ornament under a heading, centred at [centerX], inside the room the heading keeps for it
 * ([top] … [top] + [height]). Measuring stays the same with or without it: the room is part of the heading's spacing.
 */
fun DrawScope.drawChapterDecor(decor: ChapterDecor, measurer: TextMeasurer, centerX: Float, top: Float, height: Float, fontSize: Float, color: Color) {
    if (decor == ChapterDecor.NONE || height <= 0f) return
    val cy = top + height * 0.45f
    val ink = color.copy(alpha = 0.55f)
    if (decor == ChapterDecor.LINE) {
        // a thin rule with a small diamond in the middle
        val half = (size.width * 0.16f).coerceAtMost(120f * density)
        val d = fontSize * 0.22f * density
        val stroke = (0.8f * density).coerceAtLeast(1f)
        drawLine(ink, Offset(centerX - half, cy), Offset(centerX - d * 1.8f, cy), stroke)
        drawLine(ink, Offset(centerX + d * 1.8f, cy), Offset(centerX + half, cy), stroke)
        drawPath(Path().apply {
            moveTo(centerX, cy - d); lineTo(centerX + d, cy); lineTo(centerX, cy + d); lineTo(centerX - d, cy); close()
        }, ink)
        return
    }
    val layout = measurer.measure(decor.glyph, TextStyle(color = ink, fontSize = (fontSize * if (decor == ChapterDecor.FLEURON) 1.3f else 0.9f).sp))
    drawText(layout, topLeft = Offset(centerX - layout.size.width / 2f, cy - layout.size.height / 2f))
}
