package com.piaodai.print.layout

import kotlin.math.max
import kotlin.math.min

/** Design resolution used by the layout engine: 8 dots per millimetre (~203 dpi). */
const val PX_PER_MM = 8f

enum class BannerSide { LEFT, RIGHT }

/** Immutable rectangle in layout pixels. Pure Kotlin so the engine is JVM-testable. */
data class Box(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f

    val isFinite: Boolean
        get() = left.isFinite() && top.isFinite() && right.isFinite() && bottom.isFinite()

    fun contains(inner: Box, eps: Float = 0.5f): Boolean =
        inner.left >= left - eps && inner.top >= top - eps &&
            inner.right <= right + eps && inner.bottom <= bottom + eps

    fun containsPoint(x: Float, y: Float, eps: Float = 0f): Boolean =
        x >= left - eps && x <= right + eps && y >= top - eps && y <= bottom + eps

    fun intersects(other: Box, eps: Float = 0.25f): Boolean =
        left < other.right - eps && right > other.left + eps &&
            top < other.bottom - eps && bottom > other.top + eps

    fun sameAs(other: Box, eps: Float = 0.01f): Boolean =
        kotlin.math.abs(left - other.left) <= eps && kotlin.math.abs(top - other.top) <= eps &&
            kotlin.math.abs(right - other.right) <= eps && kotlin.math.abs(bottom - other.bottom) <= eps
}

data class TextStyle(
    val fontKey: String,
    val sizePx: Float,
    val strokePx: Float = 0f
)

/**
 * Metrics for one grapheme (or one horizontal line).  [ascent] is negative and
 * [descent] positive, following android.graphics.Paint.FontMetrics.
 */
data class GlyphMetrics(
    val width: Float,
    val ascent: Float,
    val descent: Float,
    val leading: Float,
    val inkLeft: Float,
    val inkTop: Float,
    val inkRight: Float,
    val inkBottom: Float,
    val effectiveFontKey: String = ""
)

interface GlyphMeasurer {
    fun measure(text: String, style: TextStyle): GlyphMetrics
}

/**
 * A single painted text run.  Vertical text is stored as one item per grapheme;
 * horizontal text (shop footer) is stored as one item per line.  In both cases the
 * painter aligns text to the left edge at [leftX], baseline [baselineY], exactly like
 * the engine measured it (Paint.Align.LEFT).
 *
 * [cell] is the cell reserved by the layout and [ink] is the stroke-expanded ink box.
 * Validation guarantees ink inside cell inside the safe rectangle, and the cells never
 * intersect by construction, so glyphs can never overlap or cross the border.
 */
data class PlacedText(
    val text: String,
    val leftX: Float,
    val baselineY: Float,
    val style: TextStyle,
    val cell: Box,
    val ink: Box,
    val role: String,
    val horizontal: Boolean = false
)

data class LayoutDiagnostics(
    /** Main content font: title font for the left strip, name font for the right. */
    val mainFontPx: Float = 0f,
    val columns: Int = 0,
    val rows: Int = 0,
    val leadFontPx: Float = 0f,
    val relationFontPx: Float = 0f,
    val generationFontPx: Float = 0f,
    val groupCount: Int = 0,
    val bandCount: Int = 0,
    val warning: String? = null,
    val error: String? = null
) {
    val mainFontMm: Float get() = mainFontPx / PX_PER_MM
}

data class StripPlan(
    val side: BannerSide,
    val widthPx: Float,
    val heightPx: Float,
    /** Complete safe rectangle inside the border. */
    val safe: Box,
    /** Area reserved for vertical text (left strip excludes the shop footer band). */
    val contentSafe: Box,
    val items: List<PlacedText>,
    val diagnostics: LayoutDiagnostics
) {
    val hasError: Boolean get() = diagnostics.error != null
}

data class BannerLayout(
    val left: StripPlan,
    val right: StripPlan,
    /** True when the two strips' first and last glyph ink boxes share the same top/bottom heights. */
    val aligned: Boolean = false
) {
    val hasError: Boolean get() = left.hasError || right.hasError
}

/** Splits text into user-perceived characters. Good enough for CJK, surrogate pairs and emoji. */
fun splitGraphemes(text: String): List<String> {
    if (text.isEmpty()) return emptyList()
    val out = ArrayList<String>(text.length)
    var i = 0
    while (i < text.length) {
        val start = i
        var cp = text.codePointAt(i)
        i += Character.charCount(cp)
        // regional indicator pairs (flags) stay together
        if (isRegionalIndicator(cp) && i < text.length) {
            val next = text.codePointAt(i)
            if (isRegionalIndicator(next)) i += Character.charCount(next)
        }
        while (i < text.length) {
            val next = text.codePointAt(i)
            if (isExtender(next) || next == 0x200D) {
                i += Character.charCount(next)
                if (next == 0x200D && i < text.length) {
                    val afterZwj = text.codePointAt(i)
                    i += Character.charCount(afterZwj)
                }
            } else {
                break
            }
        }
        out.add(text.substring(start, i))
    }
    return out
}

private fun isRegionalIndicator(cp: Int): Boolean = cp in 0x1F1E6..0x1F1FF

private fun isExtender(cp: Int): Boolean {
    if (cp in 0xFE00..0xFE0F || cp in 0xE0100..0xE01EF) return true
    if (cp in 0x1F3FB..0x1F3FF) return true
    if (cp == 0x20E3) return true
    return when (Character.getType(cp)) {
        Character.NON_SPACING_MARK.toInt(),
        Character.COMBINING_SPACING_MARK.toInt(),
        Character.ENCLOSING_MARK.toInt() -> true
        else -> false
    }
}

/** Vertical Chinese text never benefits from whitespace or control characters. */
fun verticalGraphemes(text: String): List<String> {
    val cleaned = buildString(text.length) {
        for (ch in text) {
            if (!ch.isWhitespace() && ch.code >= 0x20 && ch != '\u007f') append(ch)
        }
    }
    return splitGraphemes(cleaned)
}

/** Normalises a horizontal line (shop name / phone) and caps its length defensively. */
fun horizontalText(text: String, maxGraphemes: Int): String {
    val cleaned = buildString(text.length) {
        var lastSpace = false
        for (ch in text) {
            if (ch == '\n' || ch == '\r' || ch == '\t') {
                if (!lastSpace) append(' ')
                lastSpace = true
            } else if (ch.code >= 0x20 && ch != '\u007f') {
                append(ch)
                lastSpace = ch.isWhitespace()
            }
        }
    }.trim()
    val graphemes = if (cleaned.any { it.isSurrogate() }) splitGraphemes(cleaned) else cleaned.map { it.toString() }
    if (graphemes.size <= maxGraphemes) return cleaned
    return graphemes.take(maxGraphemes).joinToString("")
}

internal fun roundUpTo8(value: Float): Int {
    val i = kotlin.math.ceil(value.coerceAtLeast(8f)).toInt()
    return ((i + 7) / 8) * 8
}

internal fun lineHeightOf(metrics: GlyphMetrics): Float =
    (metrics.descent - metrics.ascent + metrics.leading).coerceAtLeast(1f)

internal fun minOrMax(value: Float, low: Float, high: Float): Float = min(max(value, low), high)
