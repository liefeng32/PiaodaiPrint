package com.piaodai.print.ui

import android.graphics.Paint as AndroidPaint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.piaodai.print.layout.BannerLayout
import com.piaodai.print.layout.BannerSide
import com.piaodai.print.layout.PX_PER_MM
import com.piaodai.print.model.BannerDocument
import kotlin.math.max
import kotlin.math.min

/** Zoom/pan state shared between the canvas and the bottom toolbar zoom buttons. */
class BannerZoomState {
    var zoom by mutableStateOf(1f)
    var pan by mutableStateOf(Offset.Zero)

    fun reset() {
        zoom = 1f
        pan = Offset.Zero
    }

    fun zoomBy(factor: Float) {
        zoom = (zoom * factor).coerceIn(1f, 8f)
        pan = Offset.Zero
    }
}

/**
 * Interactive dual-strip canvas.  Renders directly from the print layout plan at the
 * current zoom, so text and border match the printed result and stay crisp at every zoom.
 * Tapping a strip selects it; pinch zooms; one-finger drag pans when zoomed in.
 */
@Composable
fun BannerCanvas(
    document: BannerDocument,
    layout: BannerLayout,
    selectedSide: BannerSide?,
    showSelection: Boolean,
    rightReservedPx: Float,
    zoomState: BannerZoomState,
    onSelectSide: (BannerSide) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val left = layout.left
    val right = layout.right
    val pageW = max(left.widthPx, right.widthPx)
    val pageH = max(left.heightPx, right.heightPx)
    val gap = 20f * PX_PER_MM
    val groupW = pageW * 2f + gap
    val groupH = pageH
    val leftX = -groupW / 2f
    val rightX = groupW / 2f - pageW
    val topY = -groupH / 2f
    val padPx = with(density) { 10.dp.toPx() }
    val outlineWidthPx = with(density) { 2.dp.toPx() }

    fun fitScale(viewW: Float, viewH: Float): Float {
        val availW = (viewW - rightReservedPx).coerceAtLeast(1f)
        return min(
            (availW - 2f * padPx) / groupW,
            (viewH - 2f * padPx) / groupH
        ).coerceAtLeast(0.0001f)
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .semantics { contentDescription = "左联和右联飘带预览" }
            .pointerInput(groupW, groupH, rightReservedPx) {
                detectTransformGestures { centroid, pan, zoomChange, _ ->
                    val w = size.width.toFloat()
                    val h = size.height.toFloat()
                    val availW = (w - rightReservedPx).coerceAtLeast(1f)
                    val fit = fitScale(w, h)
                    val oldZoom = zoomState.zoom
                    val newZoom = (oldZoom * zoomChange).coerceIn(1f, 8f)
                    if (zoomChange == 1f && pan == Offset.Zero && newZoom == oldZoom) return@detectTransformGestures
                    val factor = newZoom / oldZoom
                    val center = Offset(availW / 2f, h / 2f)
                    val focus = centroid - center
                    var newPan = zoomState.pan + pan + (focus - zoomState.pan) * (1f - factor)
                    if (newZoom <= 1.0001f) {
                        newPan = Offset.Zero
                    } else {
                        val contentW = groupW * fit * newZoom
                        val contentH = groupH * fit * newZoom
                        val maxX = max(0f, (contentW - availW) / 2f)
                        val maxY = max(0f, (contentH - h) / 2f)
                        newPan = Offset(newPan.x.coerceIn(-maxX, maxX), newPan.y.coerceIn(-maxY, maxY))
                    }
                    zoomState.zoom = newZoom
                    zoomState.pan = newPan
                }
            }
            .pointerInput(showSelection, groupW, groupH, rightReservedPx, pageW, pageH) {
                detectTapGestures { position ->
                    if (!showSelection) return@detectTapGestures
                    val w = size.width.toFloat()
                    val h = size.height.toFloat()
                    val availW = (w - rightReservedPx).coerceAtLeast(1f)
                    val fit = fitScale(w, h)
                    val scale = fit * zoomState.zoom
                    val center = Offset(availW / 2f + zoomState.pan.x, h / 2f + zoomState.pan.y)
                    val dx = (position.x - center.x) / scale
                    val dy = (position.y - center.y) / scale
                    if (dy < topY || dy > topY + pageH) return@detectTapGestures
                    when {
                        dx >= leftX && dx <= leftX + left.widthPx -> onSelectSide(BannerSide.LEFT)
                        dx >= rightX && dx <= rightX + right.widthPx -> onSelectSide(BannerSide.RIGHT)
                    }
                }
            }
    ) {
        val viewW = size.width
        val viewH = size.height
        val availW = (viewW - rightReservedPx).coerceAtLeast(1f)
        val fit = fitScale(viewW, viewH)
        val scale = fit * zoomState.zoom
        val centerX = availW / 2f
        val centerY = viewH / 2f
        val native = drawContext.canvas.nativeCanvas
        val shadowPaint = AndroidPaint().apply {
            color = 0x2A000000
            style = AndroidPaint.Style.FILL
        }
        val shadowDeep = AndroidPaint().apply {
            color = 0x1C000000
            style = AndroidPaint.Style.FILL
        }

        native.save()
        native.clipRect(0f, 0f, availW, viewH)
        native.translate(centerX + zoomState.pan.x, centerY + zoomState.pan.y)
        native.scale(scale, scale)

        // Soft layered shadows under both strips (screen-consistent because drawn in design space).
        drawIntoGroup(native, leftX, topY, left.widthPx, left.heightPx, shadowDeep, shadowPaint)
        drawIntoGroup(native, rightX, topY, right.widthPx, right.heightPx, shadowDeep, shadowPaint)

        native.save()
        native.translate(leftX, topY)
        BannerRenderer.drawStrip(native, left, document, drawPaperBackground = true)
        native.restore()
        native.save()
        native.translate(rightX, topY)
        BannerRenderer.drawStrip(native, right, document, drawPaperBackground = true)
        native.restore()
        native.restore()

        // Cyan selection frame is drawn in screen space so its width stays crisp.
        if (showSelection && selectedSide != null) {
            val plan = if (selectedSide == BannerSide.LEFT) left else right
            val stripX = if (selectedSide == BannerSide.LEFT) leftX else rightX
            val x1 = centerX + zoomState.pan.x + stripX * scale
            val x2 = centerX + zoomState.pan.x + (stripX + plan.widthPx) * scale
            val y1 = centerY + zoomState.pan.y + topY * scale
            val y2 = centerY + zoomState.pan.y + (topY + plan.heightPx) * scale
            val margin = outlineWidthPx * 2.0f
            val frame = AndroidPaint().apply {
                color = AccentCyan.toArgb()
                style = AndroidPaint.Style.STROKE
                strokeWidth = outlineWidthPx
                isAntiAlias = true
            }
            native.save()
            native.clipRect(0f, 0f, availW, viewH)
            native.drawRect(x1 - margin, y1 - margin, x2 + margin, y2 + margin, frame)
            native.restore()
        }
    }
}

private fun drawIntoGroup(
    canvas: android.graphics.Canvas,
    x: Float, y: Float, w: Float, h: Float,
    soft: AndroidPaint,
    deeper: AndroidPaint
) {
    // Two offset rounded layers emulate a soft drop shadow without requiring a blur pass.
    canvas.drawRect(x - 10f, y + 2f, x + w + 18f, y + h + 24f, soft)
    canvas.drawRect(x - 2f, y + 4f, x + w + 10f, y + h + 16f, deeper)
}
