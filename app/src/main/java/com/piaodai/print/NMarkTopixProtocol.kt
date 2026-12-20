package com.piaodai.print.print

import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/**
 * FD4022-compatible graphics protocol (also known as NMark/TOPIX).
 *
 * This is an independent interoperability implementation based on observed FD4022
 * device behavior; no vendor binaries, decompiled code, or original assets are included.
 *
 * Wire order:
 *   1. TSPL-style page header (SIZE/GAP/SPEED/DENSITY/OFFSET/REFERENCE/RIBBON/CUTTER/
 *      DIRECTION/PEEL/TEAR/CODEPAGE/CLS),
 *   2. one or more `GRAPHEX` commands, each followed by TOPIX-compressed binary image data,
 *   3. a final `PRINT 1,copies` command.
 *
 * The tall 1000 mm strip is sent in 832-row bands matching the behavior of the
 * compatible firmware.  The bitmap is rotated 180 degrees and packed MSB-first with
 * 1 = ink for print direction 0.
 */
object NMarkTopixProtocol : PrintProtocol {
    override val id = "nmark_topix"
    override val label = "FD4022 光栅（TOPIX）"
    override val description =
        "FD4022 兼容图形协议：GRAPHEX + TOPIX 压缩位图，按 832 行分带发送。压缩后每联约 35–45 KB。"

    /**
     * Some FD4022 firmware versions require selecting the Bluetooth interface and
     * querying error status before each print batch; otherwise they ignore the
     * graphics stream.
     */
    override val handshake = (
        "DIAGNOSTIC INTERFACE 401 BLUETH\r\n" +
            "DIAGNOSTIC REPORT 131 ERRSTATUS\r\n"
        ).toByteArray(Charsets.US_ASCII)

    override val handshakeDelayMs = 500L

    /** Original app sends tall labels in 832-row graphics bands. */
    const val BAND_ROWS = 832

    override fun encode(raster: RasterImage, context: PrintContext): ByteArray {
        val out = ByteArrayOutputStream(raster.height * 3 + 4096)
        out.write(pageHeader(context).toByteArray(Charsets.US_ASCII))
        val outRowBytes = (raster.width + 7) / 8
        var bandStart = 0
        while (bandStart < raster.height) {
            val bandRows = minOf(BAND_ROWS, raster.height - bandStart)
            val rawBand = rotatedBand(raster, bandStart, bandRows, outRowBytes)
            val compressed = topixCompress(rawBand, outRowBytes, bandRows)
            out.writeAscii("GRAPHEX 0,0,${outRowBytes * 8},$bandRows,${compressed.size},")
            out.write(compressed)
            out.writeCrlf()
            bandStart += bandRows
        }
        out.writeAscii("PRINT 1,${context.copies.coerceAtLeast(1)}")
        out.writeCrlf()
        return out.toByteArray()
    }

    private fun pageHeader(context: PrintContext): String {
        val widthMm = context.widthMm.roundToInt()
        val heightMm = context.heightMm.roundToInt()
        return buildString {
            append("SIZE ").append(widthMm).append(" mm,").append(heightMm).append(" mm\r\n")
            append("GAP 0 mm,0 mm\r\n")
            append("SPEED 2\r\n")
            append("DENSITY 8\r\n")
            append("OFFSET 0 mm\r\n")
            append("REFERENCE 0,0\r\n")
            append("SET RIBBON OFF\r\n")
            append("SET CUTTER OFF\r\n")
            append("DIRECTION 0,0\r\n")
            append("SET PEEL OFF\r\n")
            append("SET TEAR OFF\r\n")
            append("CODEPAGE 936\r\n")
            append("CLS\r\n")
        }
    }

    /**
     * Builds a band for print direction 0: rows are read from the bottom of the full
     * image upward and columns are reversed (a 180 degree rotation).  `bandStart` is
     * the row offset in that rotated coordinate system.
     */
    internal fun rotatedBand(
        raster: RasterImage,
        bandStart: Int,
        bandRows: Int,
        outRowBytes: Int = (raster.width + 7) / 8
    ): ByteArray {
        require(bandStart >= 0 && bandRows > 0 && bandStart + bandRows <= raster.height)
        val out = ByteArray(outRowBytes * bandRows)
        val srcRowBytes = raster.rowBytes
        for (r in 0 until bandRows) {
            val srcY = raster.height - 1 - (bandStart + r)
            val srcBase = srcY * srcRowBytes
            val dstBase = r * outRowBytes
            for (x in 0 until raster.width) {
                val srcX = raster.width - 1 - x
                val bit = (raster.pixels[srcBase + (srcX ushr 3)].toInt() ushr (7 - (srcX and 7))) and 1
                if (bit != 0) {
                    out[dstBase + (x ushr 3)] =
                        (out[dstBase + (x ushr 3)].toInt() or (0x80 ushr (x and 7))).toByte()
                }
            }
        }
        return out
    }

    /**
     * TOPIX compression (FD4022-compatible variant).
     *
     * Each row is XORed with the row above, then split into 8-byte groups (L3),
     * 64-byte groups (L2) and 512-byte groups (L1).  Mask bytes mark which data
     * bytes changed and are emitted in hierarchy order; zero bytes are omitted.
     * Returns the whole image's concatenated compressed rows (top row first).
     */
    internal fun topixCompress(rawRows: ByteArray, rowBytes: Int, height: Int): ByteArray {
        require(rowBytes > 0 && height > 0)
        require(rawRows.size >= rowBytes * height) { "rawRows too small" }
        val out = ByteArrayOutputStream(rowBytes * height / 2 + 16)
        val row = ByteArray(rowBytes * 3 + 16)
        for (y in 0 until height) {
            var rowLen = 0
            row[rowLen++] = 0
            var cl1 = 0
            var cl2 = 0
            var cl3 = 0
            var idx1 = 0
            var idx2 = 0
            var idx3 = 0
            var cl2Pos = -1
            var cl3Pos = -1
            val base = y * rowBytes
            val prev = (y - 1) * rowBytes
            for (j in 0 until rowBytes) {
                val current = rawRows[base + j].toInt() and 0xFF
                val x = if (y > 0) current xor (rawRows[prev + j].toInt() and 0xFF) else current
                if (x != 0) {
                    if (cl3 == 0) {
                        if (cl2 == 0) {
                            cl2Pos = rowLen
                            row[rowLen++] = 0
                        }
                        cl3Pos = rowLen
                        row[rowLen++] = 0
                    }
                    cl3 = cl3 or (0x80 ushr idx3)
                    cl2 = cl2 or (0x80 ushr idx2)
                    cl1 = cl1 or (0x80 ushr idx1)
                    row[rowLen++] = x.toByte()
                    row[0] = cl1.toByte()
                    row[cl2Pos] = cl2.toByte()
                    row[cl3Pos] = cl3.toByte()
                }
                if (idx3 == 7) {
                    idx3 = 0
                    if (idx2 == 7) {
                        cl2 = 0
                        idx1++
                        idx2 = 0
                    } else {
                        idx2++
                    }
                    cl3 = 0
                } else {
                    idx3++
                }
            }
            out.write(row, 0, rowLen)
        }
        return out.toByteArray()
    }
}
