package com.piaodai.print.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Procedural rice-paper texture for the warm, slightly fibrous banner background.
 * Generated once per process; no external bitmap asset is required.
 */
object PaperTexture {
    @Volatile
    private var cached: ImageBitmap? = null

    fun get(): ImageBitmap = cached ?: synchronized(this) {
        cached ?: create().also { cached = it }
    }

    fun brush(): ShaderBrush {
        val image = get()
        return ShaderBrush(ImageShader(image, TileMode.Repeated, TileMode.Repeated))
    }

    private fun create(): ImageBitmap {
        val size = 640
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(223, 217, 206))
        // Soft warm/cool light variation like handmade paper.
        val wash = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, size.toFloat(), size.toFloat(),
                intArrayOf(
                    Color.argb(40, 255, 252, 243),
                    Color.argb(8, 255, 255, 255),
                    Color.argb(38, 184, 174, 158)
                ),
                floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), wash)

        val random = Random(20260119)
        val fiber = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        repeat(1750) {
            val x = random.nextFloat() * size
            val y = random.nextFloat() * size
            val angle = random.nextFloat() * Math.PI.toFloat()
            val length = 3f + random.nextFloat() * 24f
            val dark = random.nextBoolean()
            val alpha = 9 + random.nextInt(18)
            fiber.color = if (dark) Color.argb(alpha, 88, 79, 65)
            else Color.argb(alpha + 6, 255, 252, 244)
            fiber.strokeWidth = 0.4f + random.nextFloat() * 1.3f
            val dx = cos(angle) * length
            val dy = sin(angle) * length
            canvas.drawLine(x, y, x + dx, y + dy, fiber)
        }
        val dot = Paint(Paint.ANTI_ALIAS_FLAG)
        repeat(950) {
            val x = random.nextFloat() * size
            val y = random.nextFloat() * size
            val dark = random.nextBoolean()
            dot.color = if (dark) Color.argb(8 + random.nextInt(16), 80, 72, 60)
            else Color.argb(10 + random.nextInt(14), 255, 251, 240)
            canvas.drawCircle(x, y, 0.4f + random.nextFloat() * 1.3f, dot)
        }
        return bitmap.asImageBitmap()
    }
}
