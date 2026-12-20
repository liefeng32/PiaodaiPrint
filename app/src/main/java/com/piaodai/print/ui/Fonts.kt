package com.piaodai.print.ui

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import com.piaodai.print.layout.GlyphMeasurer
import com.piaodai.print.layout.GlyphMetrics
import com.piaodai.print.layout.TextStyle
import com.piaodai.print.model.FontChoice
import java.util.concurrent.ConcurrentHashMap

/**
 * Shared typeface / Paint cache.  Paints are created once and treated as immutable so
 * the UI thread can draw previews while a background worker renders a print bitmap.
 */
object Fonts {
    const val FALLBACK_KEY = "fallback_serif"

    @Volatile
    private var appContext: Context? = null
    private val typefaceCache = ConcurrentHashMap<String, Typeface>()
    private val paintCache = ConcurrentHashMap<PaintKey, Paint>()

    private data class PaintKey(val fontKey: String, val sizePx: Float, val strokePx: Float)

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    /** Loads bundled typefaces once. Asset failures degrade gracefully to system serif. */
    fun typefaceFor(fontKey: String): Typeface {
        if (fontKey == FALLBACK_KEY) return Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        return typefaceCache.getOrPut(fontKey) {
            val choice = FontChoice.fromId(fontKey)
            val ctx = appContext
            if (ctx == null) {
                Typeface.create(Typeface.SERIF, Typeface.NORMAL)
            } else {
                try {
                    Typeface.createFromAsset(ctx.assets, choice.asset)
                } catch (_: Throwable) {
                    // Missing/corrupt asset: fall back rather than crashing a print job.
                    Typeface.create(Typeface.SERIF, Typeface.NORMAL)
                }
            }
        }
    }

    /**
     * Returns a cached Paint with Paint.Align.LEFT.  The layout engine always measures
     * with stroke 0 and draws with item.style.strokePx.
     */
    fun paintFor(fontKey: String, sizePx: Float, strokePx: Float): Paint {
        val safeSize = sizePx.coerceAtLeast(1f)
        val key = PaintKey(fontKey, safeSize, strokePx)
        return paintCache.getOrPut(key) {
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                typeface = typefaceFor(fontKey)
                textSize = safeSize
                textAlign = Paint.Align.LEFT
                if (strokePx > 0.001f) {
                    style = Paint.Style.FILL_AND_STROKE
                    strokeWidth = strokePx
                    strokeJoin = Paint.Join.ROUND
                    strokeCap = Paint.Cap.ROUND
                } else {
                    style = Paint.Style.FILL
                }
                isDither = true
            }
        }
    }

    /** True when the primary font (or its intentional fallback) has all glyphs. */
    fun hasGlyph(fontKey: String, text: String): Boolean {
        if (text.isEmpty()) return true
        return try {
            paintFor(fontKey, 48f, 0f).hasGlyph(text)
        } catch (_: Throwable) {
            false
        }
    }
}

/** Android implementation of the engine's text measurement port. */
class AndroidGlyphMeasurer : GlyphMeasurer {
    override fun measure(text: String, style: TextStyle): GlyphMetrics {
        var fontKey = style.fontKey
        var paint = Fonts.paintFor(fontKey, style.sizePx, 0f)
        if (text.isNotEmpty() && !paint.hasGlyph(text)) {
            fontKey = Fonts.FALLBACK_KEY
            paint = Fonts.paintFor(fontKey, style.sizePx, 0f)
        }
        val width = paint.measureText(text)
        val fm = paint.fontMetrics
        val bounds = android.graphics.Rect()
        paint.getTextBounds(text, 0, text.length, bounds)
        return GlyphMetrics(
            width = width,
            ascent = fm.ascent,
            descent = fm.descent,
            leading = fm.leading,
            inkLeft = bounds.left.toFloat(),
            inkTop = bounds.top.toFloat(),
            inkRight = bounds.right.toFloat(),
            inkBottom = bounds.bottom.toFloat(),
            effectiveFontKey = fontKey
        )
    }
}
