package com.piaodai.print.print

/**
 * 1-bit raster, one bit per dot, MSB first.  A set bit (1) means black/dot-on.
 * Row [y] occupies [y * rowBytes, (y + 1) * rowBytes).
 */
class RasterImage(
    val width: Int,
    val height: Int,
    val rowBytes: Int = (width + 7) / 8,
    val pixels: ByteArray
) {
    init {
        require(width > 0 && height > 0) { "invalid raster size" }
        require(rowBytes >= (width + 7) / 8) { "rowBytes too small" }
        require(pixels.size == rowBytes * height) { "pixel buffer size mismatch" }
    }

    constructor(width: Int, height: Int, pixels: ByteArray) : this(width, height, (width + 7) / 8, pixels)

    fun cropRows(startRow: Int, rows: Int): RasterImage {
        val from = startRow.coerceIn(0, height)
        val count = rows.coerceAtMost(height - from).coerceAtLeast(0)
        val out = ByteArray(rowBytes * count)
        if (count > 0) System.arraycopy(pixels, from * rowBytes, out, 0, out.size)
        return RasterImage(width, count.coerceAtLeast(1), rowBytes, if (count > 0) out else ByteArray(rowBytes))
    }

    /** Returns row bytes without copying. */
    fun rowRange(startRow: Int, rows: Int): ByteArray {
        val from = startRow.coerceIn(0, height)
        val count = rows.coerceAtMost(height - from).coerceAtLeast(0)
        return if (count == 0) ByteArray(0) else pixels.copyOfRange(from * rowBytes, (from + count) * rowBytes)
    }
}
