package com.piaodai.print.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect

/** Small hand-drawn vector icons used instead of a heavy Material icons dependency. */
enum class UiIcon {
    NEW, TRASH, EYE, PRINTER, ZOOM_IN, ZOOM_OUT, SAVE, MENU, CHEVRON_LEFT, CHEVRON_RIGHT,
    CHEVRON_UP, PLUS, CLOSE, CHECK, SEARCH, BLUETOOTH
}

@Composable
fun UiIconView(icon: UiIcon, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val unit = minOf(w, h)
        val sw = (unit * 0.085f).coerceAtLeast(1.15f)
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun x(v: Float) = v * w
        fun y(v: Float) = v * h
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
            drawLine(color, Offset(x(x1), y(y1)), Offset(x(x2), y(y2)), strokeWidth = sw, cap = StrokeCap.Round)
        }
        fun path(block: Path.() -> Unit) {
            val p = Path().apply(block)
            drawPath(p, color, style = stroke)
        }

        clipRect {
            when (icon) {
                UiIcon.NEW -> {
                    drawRoundRect(
                        color, Offset(x(0.20f), y(0.20f)),
                        Size(w * 0.60f, h * 0.60f), CornerRadius(unit * 0.09f), style = stroke
                    )
                    line(0.50f, 0.35f, 0.50f, 0.65f)
                    line(0.35f, 0.50f, 0.65f, 0.50f)
                }
                UiIcon.TRASH -> {
                    line(0.24f, 0.30f, 0.76f, 0.30f)
                    line(0.40f, 0.21f, 0.60f, 0.21f)
                    path {
                        moveTo(x(0.30f), y(0.31f))
                        lineTo(x(0.35f), y(0.80f))
                        lineTo(x(0.65f), y(0.80f))
                        lineTo(x(0.70f), y(0.31f))
                    }
                    line(0.43f, 0.43f, 0.45f, 0.68f)
                    line(0.57f, 0.43f, 0.55f, 0.68f)
                }
                UiIcon.EYE -> {
                    path {
                        moveTo(x(0.10f), y(0.50f))
                        quadraticBezierTo(x(0.30f), y(0.20f), x(0.50f), y(0.20f))
                        quadraticBezierTo(x(0.70f), y(0.20f), x(0.90f), y(0.50f))
                        quadraticBezierTo(x(0.70f), y(0.80f), x(0.50f), y(0.80f))
                        quadraticBezierTo(x(0.30f), y(0.80f), x(0.10f), y(0.50f))
                    }
                    drawCircle(color, radius = unit * 0.125f, center = Offset(x(0.50f), y(0.50f)), style = stroke)
                    drawCircle(color, radius = unit * 0.045f, center = Offset(x(0.50f), y(0.50f)))
                }
                UiIcon.PRINTER -> {
                    drawRoundRect(
                        color, Offset(x(0.18f), y(0.41f)),
                        Size(w * 0.64f, h * 0.30f), CornerRadius(unit * 0.06f), style = stroke
                    )
                    drawRoundRect(
                        color, Offset(x(0.32f), y(0.18f)),
                        Size(w * 0.36f, h * 0.23f), CornerRadius(unit * 0.02f), style = stroke
                    )
                    drawRoundRect(
                        color, Offset(x(0.32f), y(0.62f)),
                        Size(w * 0.36f, h * 0.21f), CornerRadius(unit * 0.02f), style = stroke
                    )
                    drawCircle(color, radius = unit * 0.028f, center = Offset(x(0.72f), y(0.51f)))
                }
                UiIcon.ZOOM_IN, UiIcon.ZOOM_OUT, UiIcon.SEARCH -> {
                    drawCircle(color, radius = unit * 0.235f, center = Offset(x(0.43f), y(0.43f)), style = stroke)
                    line(0.60f, 0.60f, 0.82f, 0.82f)
                    if (icon == UiIcon.ZOOM_IN) {
                        line(0.33f, 0.43f, 0.53f, 0.43f)
                        line(0.43f, 0.33f, 0.43f, 0.53f)
                    } else if (icon == UiIcon.ZOOM_OUT) {
                        line(0.33f, 0.43f, 0.53f, 0.43f)
                    }
                }
                UiIcon.SAVE -> {
                    path {
                        moveTo(x(0.20f), y(0.20f))
                        lineTo(x(0.66f), y(0.20f))
                        lineTo(x(0.80f), y(0.34f))
                        lineTo(x(0.80f), y(0.80f))
                        lineTo(x(0.20f), y(0.80f))
                        close()
                    }
                    drawRoundRect(
                        color, Offset(x(0.33f), y(0.20f)),
                        Size(w * 0.28f, h * 0.17f), CornerRadius(unit * 0.015f), style = stroke
                    )
                    drawRoundRect(
                        color, Offset(x(0.32f), y(0.54f)),
                        Size(w * 0.36f, h * 0.26f), CornerRadius(unit * 0.015f), style = stroke
                    )
                }
                UiIcon.MENU -> {
                    line(0.18f, 0.30f, 0.82f, 0.30f)
                    line(0.18f, 0.50f, 0.82f, 0.50f)
                    line(0.18f, 0.70f, 0.82f, 0.70f)
                }
                UiIcon.CHEVRON_LEFT -> path {
                    moveTo(x(0.62f), y(0.20f)); lineTo(x(0.34f), y(0.50f)); lineTo(x(0.62f), y(0.80f))
                }
                UiIcon.CHEVRON_RIGHT -> path {
                    moveTo(x(0.38f), y(0.20f)); lineTo(x(0.66f), y(0.50f)); lineTo(x(0.38f), y(0.80f))
                }
                UiIcon.CHEVRON_UP -> path {
                    moveTo(x(0.20f), y(0.62f)); lineTo(x(0.50f), y(0.34f)); lineTo(x(0.80f), y(0.62f))
                }
                UiIcon.PLUS -> {
                    line(0.50f, 0.22f, 0.50f, 0.78f)
                    line(0.22f, 0.50f, 0.78f, 0.50f)
                }
                UiIcon.CLOSE -> {
                    line(0.24f, 0.24f, 0.76f, 0.76f)
                    line(0.76f, 0.24f, 0.24f, 0.76f)
                }
                UiIcon.CHECK -> path {
                    moveTo(x(0.18f), y(0.53f)); lineTo(x(0.41f), y(0.74f)); lineTo(x(0.83f), y(0.27f))
                }
                UiIcon.BLUETOOTH -> {
                    line(0.50f, 0.16f, 0.50f, 0.84f)
                    line(0.50f, 0.16f, 0.68f, 0.33f)
                    line(0.68f, 0.33f, 0.30f, 0.65f)
                    line(0.50f, 0.84f, 0.68f, 0.67f)
                    line(0.68f, 0.67f, 0.30f, 0.35f)
                }
            }
        }
    }
}
