package com.piaodai.print.print

import android.graphics.Bitmap

/** Converts an anti-aliased ARGB rendering into the 1-bit raster consumed by protocols. */
object BitmapRasterizer {
    const val DEFAULT_THRESHOLD = 140

    fun pack(bitmap: Bitmap, threshold: Int = DEFAULT_THRESHOLD): RasterImage {
        val width = bitmap.width
        val height = bitmap.height
        val rowBytes = (width + 7) / 8
        val out = ByteArray(rowBytes * height)
        val row = IntArray(width)
        for (y in 0 until height) {
            bitmap.getPixels(row, 0, width, 0, y, width, 1)
            val base = y * rowBytes
            for (x in 0 until width) {
                val c = row[x]
                val a = (c ushr 24) and 0xFF
                if (a < 128) continue
                val r = (c ushr 16) and 0xFF
                val g = (c ushr 8) and 0xFF
                val b = c and 0xFF
                // Integer luminance close to Rec.601; pure black text becomes <= threshold.
                val lum = (r * 77 + g * 150 + b * 29) ushr 8
                if (lum <= threshold) {
                    val index = base + (x ushr 3)
                    out[index] = (out[index].toInt() or (0x80 ushr (x and 7))).toByte()
                }
            }
        }
        return RasterImage(width, height, rowBytes, out)
    }
}
