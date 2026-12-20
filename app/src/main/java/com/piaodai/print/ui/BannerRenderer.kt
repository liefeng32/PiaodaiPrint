package com.piaodai.print.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import com.piaodai.print.layout.BannerSide
import com.piaodai.print.layout.PX_PER_MM
import com.piaodai.print.layout.StripPlan
import com.piaodai.print.model.BannerDocument
import com.piaodai.print.model.BorderKind
import kotlin.math.max

/**
 * Draws a [StripPlan] to any target resolution.  The view layer applies a scale matrix,
 * the print rasterizer draws at 1:1 (640 x 8000 for the standard 80 x 1000 mm label).
 * Because both consume the same plan, preview and print stay pixel-consistent.
 */
object BannerRenderer {

    private val paperPaint = Paint().apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }

    private fun inkPaint(): Paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        color = Color.rgb(24, 24, 24)
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.MITER
        strokeCap = Paint.Cap.BUTT
    }

    fun drawStrip(
        canvas: Canvas,
        plan: StripPlan,
        doc: BannerDocument,
        drawPaperBackground: Boolean = true
    ) {
        val w = plan.widthPx
        val h = plan.heightPx
        if (drawPaperBackground) {
            canvas.drawRect(0f, 0f, w, h, paperPaint)
        }
        drawBorder(canvas, doc, w, h)
        if (doc.swallowtail) drawSwallowtailGuide(canvas, w, h)
        for (item in plan.items) {
            if (item.text.isEmpty() || item.text.isBlank()) continue
            val paint = Fonts.paintFor(item.style.fontKey, item.style.sizePx, item.style.strokePx)
            canvas.drawText(item.text, item.leftX, item.baselineY, paint)
        }
    }

    /** Renders the exact 1:1 raster for a strip.  Caller owns (and must recycle) the bitmap. */
    fun renderStripBitmap(plan: StripPlan, doc: BannerDocument): Bitmap {
        val bitmap = Bitmap.createBitmap(
            plan.widthPx.toInt().coerceAtLeast(8),
            plan.heightPx.toInt().coerceAtLeast(8),
            Bitmap.Config.ARGB_8888
        )
        drawStrip(Canvas(bitmap), plan, doc, drawPaperBackground = true)
        return bitmap
    }

    // ------------------------------------------------------------------ borders
    private fun drawBorder(canvas: Canvas, doc: BannerDocument, widthPx: Float, heightPx: Float) {
        val border = doc.border.sanitized(doc.widthMm)
        val kind = border.effectiveKind
        if (kind == BorderKind.NONE) return
        val marginPx = border.marginMm * PX_PER_MM
        val bandPx = border.widthMm * PX_PER_MM
        if (bandPx <= 0f) return
        drawVerticalBand(canvas, kind, bandPx, marginPx, heightPx)
        drawVerticalBand(canvas, kind, bandPx, widthPx - marginPx - bandPx, heightPx)
    }

    private fun drawVerticalBand(
        canvas: Canvas,
        kind: BorderKind,
        bandPx: Float,
        offsetX: Float,
        heightPx: Float
    ) {
        val paint = inkPaint()
        canvas.save()
        canvas.translate(offsetX, 0f)
        when (kind) {
            BorderKind.SINGLE -> {
                paint.strokeWidth = max(2.4f, bandPx * 0.085f)
                canvas.drawLine(bandPx * 0.5f, 0f, bandPx * 0.5f, heightPx, paint)
            }
            BorderKind.DOUBLE -> {
                paint.strokeWidth = max(2.4f, bandPx * 0.085f)
                val x1 = bandPx * 0.20f
                val x2 = bandPx * 0.80f
                canvas.drawLine(x1, 0f, x1, heightPx, paint)
                canvas.drawLine(x2, 0f, x2, heightPx, paint)
            }
            BorderKind.MEANDER -> drawMeanderBand(canvas, bandPx, heightPx, paint)
            BorderKind.NONE -> Unit
        }
        canvas.restore()
    }

    /**
     * A vertical 回纹 (meander) band: two rule lines frame repeated square-spiral motifs.
     * The motif is pure vector so it is crisp at 203 dpi and scales cleanly in preview.
     */
    private fun drawMeanderBand(canvas: Canvas, bandPx: Float, heightPx: Float, paint: Paint) {
        val stroke = max(2.6f, bandPx * 0.088f)
        paint.strokeWidth = stroke
        val inset = stroke * 0.65f
        canvas.drawLine(inset, 0f, inset, heightPx, paint)
        canvas.drawLine(bandPx - inset, 0f, bandPx - inset, heightPx, paint)

        val period = bandPx * 2.05f
        val marginX = stroke * 2.25f
        val left = marginX
        val right = bandPx - marginX
        if (right - left < stroke * 2.5f) return
        val w = right - left
        val path = Path()
        var tileTop = -period * 0.42f
        while (tileTop < heightPx) {
            val padY = stroke * 1.55f
            val top = tileTop + padY
            val h = period - 2f * padY
            val bottom = top + h
            if (bottom > 0f) {
                path.reset()
                // One continuous inward square spiral per tile.
                path.moveTo(left, top)
                path.lineTo(right, top)
                path.lineTo(right, bottom)
                path.lineTo(left, bottom)
                path.lineTo(left, top + h * 0.27f)
                path.lineTo(left + w * 0.66f, top + h * 0.27f)
                path.lineTo(left + w * 0.66f, bottom - h * 0.27f)
                path.lineTo(left + w * 0.32f, bottom - h * 0.27f)
                path.lineTo(left + w * 0.32f, top + h * 0.46f)
                path.lineTo(left + w * 0.48f, top + h * 0.46f)
                canvas.drawPath(path, paint)
            }
            tileTop += period
        }
    }

    /**
     * Cut guide for a swallowtail banner end.  Printing cannot cut paper on a roll, so we
     * print a clear V guide; the layout engine reserves 42 mm at each end when enabled.
     */
    private fun drawSwallowtailGuide(canvas: Canvas, widthPx: Float, heightPx: Float) {
        val paint = inkPaint().apply {
            strokeWidth = 0.65f * PX_PER_MM
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }
        val apex = 28f * PX_PER_MM
        val top = Path().apply {
            moveTo(0f, 0f)
            lineTo(widthPx / 2f, apex)
            lineTo(widthPx, 0f)
        }
        val bottom = Path().apply {
            moveTo(0f, heightPx)
            lineTo(widthPx / 2f, heightPx - apex)
            lineTo(widthPx, heightPx)
        }
        canvas.drawPath(top, paint)
        canvas.drawPath(bottom, paint)
    }
}
