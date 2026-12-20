package com.piaodai.print.print

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PrintProtocolTest {

    private fun raster16x2(): RasterImage = RasterImage(
        width = 16, height = 2,
        pixels = byteArrayOf(
            0xFF.toByte(), 0x00,
            0x0F, 0xF0.toByte()
        )
    )

    private fun ctx(copies: Int = 1, dpi: Int = 203) = PrintContext(
        widthMm = 80f, heightMm = 1000f, widthPx = 640, heightPx = 8000,
        dpi = dpi, copies = copies
    )

    @Test
    fun cpclEgEncodesHeaderBandsHexAndFormPrint() {
        val bytes = CpclEgProtocol.encode(raster16x2(), ctx(copies = 2))
        val text = String(bytes, Charsets.US_ASCII)
        assertEquals(
            "! 0 203 203 2 2\r\nEG 2 2 0 0 FF000FF0\r\nFORM\r\nPRINT\r\n",
            text
        )
    }

    @Test
    fun cpclEgSplitsTallImagesIntoBands() {
        // 300 rows -> bands of 128 + 128 + 44, with y offsets 0, 128, 256.
        val rowBytes = 2
        val pixels = ByteArray(rowBytes * 300) { 0x55 }
        val bytes = CpclEgProtocol.encode(RasterImage(16, 300, pixels), ctx())
        val lines = String(bytes, Charsets.US_ASCII).split("\r\n")
        assertTrue(lines[0].startsWith("! 0 203 203 300 1"))
        val egLines = lines.filter { it.startsWith("EG ") }
        assertEquals(3, egLines.size)
        assertTrue(egLines[0].startsWith("EG 2 128 0 0 "))
        assertTrue(egLines[1].startsWith("EG 2 128 0 128 "))
        assertTrue(egLines[2].startsWith("EG 2 44 0 256 "))
        // Each row is 2 bytes = 4 ASCII hex chars; 300 rows in total = 1200 chars.
        val hexChars = egLines.sumOf { it.substringAfter("EG 2 ").substringAfter(" ").substringAfter(" ").substringAfter(" ").length }
        assertEquals(300 * 4, hexChars)
    }

    @Test
    fun cpclEgUsesContextDpiInPrinterHeader() {
        val text = String(CpclEgProtocol.encode(raster16x2(), ctx(dpi = 200)), Charsets.US_ASCII)
        assertTrue(text.startsWith("! 0 200 200 2 1\r\n"))
    }

    @Test
    fun rasRowRangeAndCropCopyTheRightRows() {
        val raster = RasterImage(16, 3, 2, byteArrayOf(1, 2, 3, 4, 5, 6))
        assertArrayEquals(byteArrayOf(3, 4, 5, 6), raster.rowRange(1, 2))
        assertArrayEquals(byteArrayOf(5, 6), raster.rowRange(2, 99))
        assertArrayEquals(byteArrayOf(), raster.rowRange(5, 2))
        assertArrayEquals(byteArrayOf(3, 4), raster.cropRows(1, 1).pixels)
    }

    @Test
    fun escPosStartsWithInitAndGsV0Bands() {
        val bytes = EscPosRasterProtocol.encode(raster16x2(), ctx(copies = 2))
        // ESC @ then, for each copy, GS v 0 0, xL, xH, yL, yH + data, then ESC d 3.
        assertEquals(0x1B, bytes[0].toInt() and 0xFF)
        assertEquals(0x40, bytes[1].toInt() and 0xFF)
        var cursor = 2
        var seenGs = 0
        repeat(2) {
            assertEquals(0x1D, bytes[cursor].toInt() and 0xFF)
            assertEquals(0x76, bytes[cursor + 1].toInt() and 0xFF)
            assertEquals(0x30, bytes[cursor + 2].toInt() and 0xFF)
            assertEquals(0x00, bytes[cursor + 3].toInt() and 0xFF)
            val rowBytes = bytes[cursor + 4].toInt() and 0xFF
            assertEquals(2, rowBytes)
            val rows = bytes[cursor + 6].toInt() and 0xFF
            assertEquals(2, rows)
            cursor += 8 + 4
            seenGs++
            assertEquals(0x1B, bytes[cursor].toInt() and 0xFF)
            assertEquals(0x64, bytes[cursor + 1].toInt() and 0xFF)
            cursor += 3
        }
        assertEquals(2, seenGs)
        assertEquals(bytes.size, cursor)
    }

    @Test
    fun tsplContainsSizeGapBitmapAndPrintCopies() {
        val bytes = TsplBitmapProtocol.encode(raster16x2(), ctx(copies = 3))
        val text = String(bytes, Charsets.ISO_8859_1)
        assertTrue(text.startsWith("SIZE 80.0 mm,1000.0 mm\r\nGAP 0 mm,0 mm\r\nDIRECTION 1\r\nCLS\r\n"))
        assertTrue(text.contains("BITMAP 0,0,16,2,0,"))
        assertTrue(text.endsWith("\r\nPRINT 1,3\r\n"))
        // The raw bitmap bytes are embedded between the BITMAP header and the next CRLF.
        val marker = "BITMAP 0,0,16,2,0,".toByteArray(Charsets.US_ASCII)
        val start = indexOfBytes(bytes, marker) + marker.size
        assertArrayEquals(raster16x2().pixels, bytes.copyOfRange(start, start + 4))
    }

    @Test
    fun registryFallsBackToNMark() {
        assertEquals("nmark_topix", ProtocolRegistry.byId(null).id)
        assertEquals("nmark_topix", ProtocolRegistry.byId("does-not-exist").id)
        assertEquals(4, ProtocolRegistry.all.size)
    }

    @Test
    fun nmarkTopixMatchesExpectedProtocolBytes() {
        // 16x4 raster, 1 = ink.  Expected bytes for the 180-degree rotation +
        // TOPIX encoder used by the FD4022-compatible path.
        val raster = RasterImage(
            width = 16, height = 4,
            pixels = byteArrayOf(
                0xAA.toByte(), 0x55,
                0xF0.toByte(), 0x0F,
                0x80.toByte(), 0x01,
                0x00, 0x00
            )
        )
        val actual = NMarkTopixProtocol.encode(raster, ctx())

        val expectedHeader =
            "SIZE 80 mm,1000 mm\r\n" +
                "GAP 0 mm,0 mm\r\n" +
                "SPEED 2\r\n" +
                "DENSITY 8\r\n" +
                "OFFSET 0 mm\r\n" +
                "REFERENCE 0,0\r\n" +
                "SET RIBBON OFF\r\n" +
                "SET CUTTER OFF\r\n" +
                "DIRECTION 0,0\r\n" +
                "SET PEEL OFF\r\n" +
                "SET TEAR OFF\r\n" +
                "CODEPAGE 936\r\n" +
                "CLS\r\n"
        val expectedCompressed = "008080c080018080c0700e8080c05a5a"
        val expected = expectedHeader.toByteArray(Charsets.US_ASCII) +
            "GRAPHEX 0,0,16,4,16,".toByteArray(Charsets.US_ASCII) +
            bytesFromHex(expectedCompressed) +
            "\r\nPRINT 1,1\r\n".toByteArray(Charsets.US_ASCII)
        assertArrayEquals(expected, actual)
    }

    @Test
    fun nmarkTopixSplitsTallImageInto832RowBands() {
        val heights = mutableListOf<Int>()
        val bytes = NMarkTopixProtocol.encode(RasterImage(16, 1700, ByteArray(1700 * 2)), ctx())
        val headerEnd = String(bytes, Charsets.ISO_8859_1)
            .indexOf("CLS\r\n").let { if (it < 0) -1 else it + 5 }
        assertTrue(headerEnd > 0)
        var pos = headerEnd
        while (pos < bytes.size && bytes[pos] != 'P'.code.toByte()) {
            val marker = "GRAPHEX 0,0,16,".toByteArray(Charsets.US_ASCII)
            for (i in marker.indices) assertEquals(marker[i], bytes[pos + i])
            pos += marker.size
            val comma = bytes.indexOfByte(','.code.toByte(), pos)
            heights.add(String(bytes, pos, comma - pos, Charsets.US_ASCII).toInt())
            val sizeComma = bytes.indexOfByte(','.code.toByte(), comma + 1)
            val size = String(bytes, comma + 1, sizeComma - comma - 1, Charsets.US_ASCII).toInt()
            pos = sizeComma + 1 + size + 2 // skip data and CRLF
        }
        assertEquals(listOf(832, 832, 36), heights)
        assertTrue(String(bytes, pos, bytes.size - pos, Charsets.US_ASCII).startsWith("PRINT 1,1\r\n"))
    }

    @Test
    fun nmarkHandshakeSelectsBluetoothInterfaceAndQueriesStatus() {
        assertEquals(
            "DIAGNOSTIC INTERFACE 401 BLUETH\r\nDIAGNOSTIC REPORT 131 ERRSTATUS\r\n",
            String(NMarkTopixProtocol.handshake, Charsets.US_ASCII)
        )
        assertTrue(NMarkTopixProtocol.handshakeDelayMs > 0)
    }

    private fun bytesFromHex(hex: String): ByteArray =
        ByteArray(hex.length / 2) { i ->
            hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }

    private fun ByteArray.indexOfByte(value: Byte, fromIndex: Int): Int {
        for (i in fromIndex until size) if (this[i] == value) return i
        return -1
    }

    private fun indexOfBytes(haystack: ByteArray, needle: ByteArray): Int {
        if (needle.isEmpty()) return 0
        outer@ for (i in 0..haystack.size - needle.size) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }
}
