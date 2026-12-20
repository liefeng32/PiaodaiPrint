package com.piaodai.print.print

import java.io.ByteArrayOutputStream

/**
 * Parameters shared by all protocol encoders.  Each strip is encoded as its own label
 * document; the queue sends left and right strips as separate labels.
 */
data class PrintContext(
    val widthMm: Float,
    val heightMm: Float,
    val widthPx: Int,
    val heightPx: Int,
    val dpi: Int = 203,
    val copies: Int = 1
)

/**
 * Pluggable printer command layer.  The default [NMarkTopixProtocol] implements the
 * GRAPHEX/TOPIX raster path used by FD4022-compatible devices; other implementations
 * remain available for diagnostics and different printer families.
 */
interface PrintProtocol {
    val id: String
    val label: String
    val description: String

    /** Optional diagnostic bytes sent once after SPP connects, before label payloads. */
    val handshake: ByteArray get() = ByteArray(0)

    /** Time to let the printer process [handshake] before the graphics stream starts. */
    val handshakeDelayMs: Long get() = 0L

    /** Encodes one complete label (one strip) into bytes ready for the SPP socket. */
    fun encode(raster: RasterImage, context: PrintContext): ByteArray
}

object ProtocolRegistry {
    const val DEFAULT_ID = "nmark_topix"

    val all: List<PrintProtocol> = listOf(
        NMarkTopixProtocol,
        CpclEgProtocol,
        EscPosRasterProtocol,
        TsplBitmapProtocol
    )

    fun byId(id: String?): PrintProtocol = all.firstOrNull { it.id == id } ?: NMarkTopixProtocol
}

internal fun ByteArrayOutputStream.writeAscii(text: String) {
    write(text.toByteArray(Charsets.US_ASCII))
}

internal fun ByteArrayOutputStream.writeCrlf() {
    write('\r'.code)
    write('\n'.code)
}

internal fun ByteArrayOutputStream.writeHexByte(value: Int) {
    val v = value and 0xFF
    val digits = "0123456789ABCDEF"
    write(digits[(v ushr 4) and 0x0F].code)
    write(digits[v and 0x0F].code)
}

/** CPCL Expanded Graphics (EG). The raster width in EG is bytes-per-row (not dots). */
object CpclEgProtocol : PrintProtocol {
    override val id = "cpcl_eg"
    override val label = "CPCL 光栅（EG）"
    override val description = "备用：兼容 CPCL 标签打印机；每个像素行用两位十六进制 ASCII 发送，数据量约 1.28 MB/联。FD4022 兼容路径不使用此协议。"
    const val BAND_ROWS = 128

    override fun encode(raster: RasterImage, context: PrintContext): ByteArray {
        val out = ByteArrayOutputStream(raster.pixels.size * 2 + 512)
        out.writeAscii("! 0 ${context.dpi} ${context.dpi} ${raster.height} ${context.copies.coerceAtLeast(1)}")
        out.writeCrlf()
        var y = 0
        while (y < raster.height) {
            val rows = minOf(BAND_ROWS, raster.height - y)
            out.writeAscii("EG ${raster.rowBytes} $rows 0 $y ")
            val start = y * raster.rowBytes
            val end = start + rows * raster.rowBytes
            for (i in start until end) out.writeHexByte(raster.pixels[i].toInt())
            out.writeCrlf()
            y += rows
        }
        out.writeAscii("FORM")
        out.writeCrlf()
        out.writeAscii("PRINT")
        out.writeCrlf()
        return out.toByteArray()
    }
}

/** Experimental ESC/POS raster fallback (GS v 0). */
object EscPosRasterProtocol : PrintProtocol {
    override val id = "escpos_raster"
    override val label = "ESC/POS 光栅（实验）"
    override val description = "备用方案：GS v 0 光栅指令，适合支持 ESC/POS 位图打印的机型。需实机确认后再使用。"
    const val BAND_ROWS = 256

    override fun encode(raster: RasterImage, context: PrintContext): ByteArray {
        val out = ByteArrayOutputStream(raster.pixels.size + 256)
        // ESC @ initialize
        out.write(byteArrayOf(0x1B, 0x40))
        repeat(context.copies.coerceAtLeast(1)) {
            var y = 0
            while (y < raster.height) {
                val rows = minOf(BAND_ROWS, raster.height - y)
                out.write(byteArrayOf(0x1D, 0x76, 0x30, 0x00))
                val w = raster.rowBytes
                out.write(w and 0xFF)
                out.write((w ushr 8) and 0xFF)
                out.write(rows and 0xFF)
                out.write((rows ushr 8) and 0xFF)
                out.write(raster.pixels, y * raster.rowBytes, rows * raster.rowBytes)
                y += rows
            }
            out.write(byteArrayOf(0x1B, 0x64, 0x03)) // ESC d 3: feed 3 lines
        }
        return out.toByteArray()
    }
}

/** Experimental TSPL/TSPL2 bitmap fallback. */
object TsplBitmapProtocol : PrintProtocol {
    override val id = "tspl_bitmap"
    override val label = "TSPL 位图（实验）"
    override val description = "备用方案：SIZE/GAP/BITMAP/PRINT，适合支持 TSPL2 的机型。需实机确认后再使用。"

    override fun encode(raster: RasterImage, context: PrintContext): ByteArray {
        val out = ByteArrayOutputStream(raster.pixels.size + 256)
        out.writeAscii("SIZE ${"%.1f".format(java.util.Locale.US, context.widthMm)} mm,${"%.1f".format(java.util.Locale.US, context.heightMm)} mm")
        out.writeCrlf()
        out.writeAscii("GAP 0 mm,0 mm")
        out.writeCrlf()
        out.writeAscii("DIRECTION 1")
        out.writeCrlf()
        out.writeAscii("CLS")
        out.writeCrlf()
        out.writeAscii("BITMAP 0,0,${raster.width},${raster.height},0,")
        out.write(raster.pixels)
        out.writeCrlf()
        out.writeAscii("PRINT 1,${context.copies.coerceAtLeast(1)}")
        out.writeCrlf()
        return out.toByteArray()
    }
}
