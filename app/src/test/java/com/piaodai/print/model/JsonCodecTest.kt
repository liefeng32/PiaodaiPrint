package com.piaodai.print.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JsonCodecTest {

    @Test
    fun documentRoundTripKeepsEveryField() {
        val doc = BannerDocument(
            name = "祖父·测试",
            copies = 3,
            left = LeftContent(prefix = "沉痛悼念", appellation = "祖父", honorific = "老大人", tail = "千古", custom = ""),
            right = RightContent(
                lead = "孝",
                groups = listOf(
                    GenerationGroup("孙", listOf(Member("男", "张三"), Member("媳", "李四"))),
                    GenerationGroup("姻姨侄孙", listOf(Member("侄媳", "欧阳娜娜")))
                ),
                suffix = "敬挽"
            ),
            leftFontId = FontChoice.LISHU.id,
            rightFontId = FontChoice.KAITI.id,
            leftFontSizeMm = 40f,
            rightFontSizeMm = 30f,
            border = BorderStyle(enabled = true, kind = BorderKind.DOUBLE, widthMm = 4.5f, marginMm = 4f),
            swallowtail = true,
            showShop = true,
            shopName = "白事服务部",
            shopPhone = "13800000000"
        )
        val restored = JsonCodec.documentFromJsonString(JsonCodec.documentToJsonString(doc))
        assertNotNull(restored)
        restored!!
        assertEquals(doc.name, restored.name)
        assertEquals(doc.copies, restored.copies)
        assertEquals(doc.left, restored.left)
        assertEquals(doc.right, restored.right)
        assertEquals(doc.leftFontId, restored.leftFontId)
        assertEquals(doc.rightFontId, restored.rightFontId)
        assertEquals(doc.leftFontSizeMm, restored.leftFontSizeMm, 0.001f)
        assertEquals(doc.rightFontSizeMm, restored.rightFontSizeMm, 0.001f)
        assertEquals(doc.border.enabled, restored.border.enabled)
        assertEquals(doc.border.kind, restored.border.kind)
        assertEquals(doc.border.widthMm, restored.border.widthMm, 0.001f)
        assertEquals(doc.border.marginMm, restored.border.marginMm, 0.001f)
        assertEquals(doc.swallowtail, restored.swallowtail)
        assertEquals(doc.showShop, restored.showShop)
        assertEquals(doc.shopName, restored.shopName)
        assertEquals(doc.shopPhone, restored.shopPhone)
    }

    @Test
    fun customTemplateRoundTripKeepsDocumentAndMetadata() {
        val doc = BannerDocument.blank("自定义一").copy(left = LeftContent(custom = "测试整句"))
        val t = BannerTemplate(
            id = "custom-1", name = "自定义一", description = "summary", builtIn = false,
            document = doc, updatedAt = 123456789L
        )
        val restored = JsonCodec.templatesFromJsonString(JsonCodec.templatesToJsonString(listOf(t)))
        assertEquals(1, restored.size)
        val r = restored.first()
        assertEquals(t.id, r.id)
        assertEquals(t.name, r.name)
        assertEquals(t.description, r.description)
        assertEquals(t.updatedAt, r.updatedAt)
        assertEquals(t.document.left, r.document.left)
        assertEquals(t.document.name, r.document.name)
    }

    @Test
    fun historyRoundTripKeepsSnapshots() {
        val doc = BannerDocument.blank("历史")
        val entries = listOf(
            HistoryEntry(id = "h1", action = "打印完成", detail = "设备", document = doc, createdAt = 5L),
            HistoryEntry(id = "h2", action = "打印失败", detail = "超时", document = doc.copy(name = "第二次"), createdAt = 6L)
        )
        val restored = JsonCodec.historyFromJsonString(JsonCodec.historyToJsonString(entries))
        assertEquals(entries.map { it.id }, restored.map { it.id })
        assertEquals(entries.map { it.action }, restored.map { it.action })
        assertEquals("第二次", restored[1].document.name)
    }

    @Test
    fun brokenJsonReturnsNullOrEmptyInsteadOfCrashing() {
        assertEquals(null, JsonCodec.documentFromJsonString("not-json"))
        assertTrue(JsonCodec.templatesFromJsonString("{bad").isEmpty())
        assertTrue(JsonCodec.historyFromJsonString("[1,2,").isEmpty())
        assertEquals(null, JsonCodec.documentFromJsonString(null))
    }

    @Test
    fun cursiveFontChoiceRoundTrips() {
        val doc = BannerDocument.blank("草书测试").copy(
            leftFontId = FontChoice.CAOSHU.id,
            rightFontId = FontChoice.CAOSHU.id
        )
        val restored = JsonCodec.documentFromJsonString(JsonCodec.documentToJsonString(doc))!!
        assertEquals(FontChoice.CAOSHU.id, restored.leftFontId)
        assertEquals(FontChoice.CAOSHU.id, restored.rightFontId)
        assertEquals("草书", FontChoice.fromId(restored.leftFontId).label)
        assertEquals("fonts/LiuJianMaoCao.ttf", FontChoice.CAOSHU.asset)
    }
}
