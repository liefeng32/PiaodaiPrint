package com.piaodai.print.layout

import com.piaodai.print.model.BannerDocument
import com.piaodai.print.model.BorderStyle
import com.piaodai.print.model.FontChoice
import com.piaodai.print.model.GenerationGroup
import com.piaodai.print.model.LeftContent
import com.piaodai.print.model.Member
import com.piaodai.print.model.RightContent
import com.piaodai.print.data.BuiltInTemplates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

/**
 * Pure-JVM tests for the layout engine.  The fake measurer follows real CJK font
 * metrics closely enough (about 1 em advance and a ~1.1 em line box) to exercise all
 * fit, wrap and border-safety logic without Android.
 */
class LayoutEngineTest {

    private class FakeMeasurer : GlyphMeasurer {
        override fun measure(text: String, style: TextStyle): GlyphMetrics {
            val size = style.sizePx
            val ascii = text.all { it.code < 128 }
            val units = text.codePoints().count().toFloat()
            val width = if (ascii) size * units * 0.6f else size * units
            return GlyphMetrics(
                width = width,
                ascent = -0.86f * size,
                descent = 0.24f * size,
                leading = 0f,
                inkLeft = if (ascii) 0.03f * size else 0.04f * size,
                inkTop = -0.78f * size,
                inkRight = (if (ascii) 0.03f * size else 0.04f * size) + size * units * (if (ascii) 0.6f else 1f) * 0.90f,
                inkBottom = 0.16f * size,
                effectiveFontKey = style.fontKey
            )
        }
    }

    private val engine = LayoutEngine(FakeMeasurer())

    private fun visibleInk(items: List<PlacedText>): Pair<Float, Float>? {
        val visible = items.filter { it.text.isNotBlank() && (it.ink.width > 0.01f || it.ink.height > 0.01f) }
        if (visible.isEmpty()) return null
        return visible.minOf { it.ink.top } to visible.maxOf { it.ink.bottom }
    }

    @Test
    fun allBuiltInTemplatesAlignFirstAndLastGlyph() {
        for (template in BuiltInTemplates.ALL) {
            val layout = engine.layout(template.document)
            assertFalse("${template.name}: left error ${layout.left.diagnostics.error}", layout.left.hasError)
            assertFalse("${template.name}: right error ${layout.right.diagnostics.error}", layout.right.hasError)
            assertTrue("${template.name} should be aligned", layout.aligned)
            val leftBand = visibleInk(layout.left.items.filter { it.role == "title" })
            val rightBand = visibleInk(layout.right.items)
            assertNotNull("${template.name}: left ink", leftBand)
            assertNotNull("${template.name}: right ink", rightBand)
            assertEquals("${template.name}: top glyphs", leftBand!!.first, rightBand!!.first, 0.75f)
            assertEquals("${template.name}: bottom glyphs", leftBand.second, rightBand.second, 0.75f)
            assertPlanIsSafe(layout.left)
            assertPlanIsSafe(layout.right)
            // Left title cells must remain inside the title area even when a shop footer is present.
            for (item in layout.left.items) {
                if (item.role == "title") {
                    assertTrue(
                        "${template.name}: title cell left titleSafe",
                        layout.left.contentSafe.contains(item.cell, eps = 0.3f)
                    )
                }
            }
        }
    }

    @Test
    fun alignmentSurvivesShopFooterAndSwallowtail() {
        val shop = baseDoc().copy(showShop = true, shopName = "示例白事服务部", shopPhone = "13800000000")
        val shopLayout = engine.layout(shop)
        assertPlanIsSafe(shopLayout.left)
        assertPlanIsSafe(shopLayout.right)
        assertTrue("shop footer should still allow alignment", shopLayout.aligned)
        val shopLeft = visibleInk(shopLayout.left.items.filter { it.role == "title" })
        val shopRight = visibleInk(shopLayout.right.items)
        assertEquals("shop: top glyphs", shopLeft!!.first, shopRight!!.first, 0.75f)
        assertEquals("shop: bottom glyphs", shopLeft.second, shopRight.second, 0.75f)

        val swallowtail = baseDoc().copy(swallowtail = true)
        val tailLayout = engine.layout(swallowtail)
        assertPlanIsSafe(tailLayout.left)
        assertPlanIsSafe(tailLayout.right)
        assertTrue("swallowtail should still allow alignment", tailLayout.aligned)
        val tailLeft = visibleInk(tailLayout.left.items.filter { it.role == "title" })
        val tailRight = visibleInk(tailLayout.right.items)
        assertEquals("swallowtail: top glyphs", tailLeft!!.first, tailRight!!.first, 0.75f)
        assertEquals("swallowtail: bottom glyphs", tailLeft.second, tailRight.second, 0.75f)
    }

    @Test
    fun manualMainFontSizesAreUsedAndOversizeIsReducedWithWarning() {
        val sized = engine.layout(baseDoc().copy(leftFontSizeMm = 30f, rightFontSizeMm = 20f))
        assertPlanIsSafe(sized.left)
        assertPlanIsSafe(sized.right)
        assertEquals("manual title size", 30f * PX_PER_MM, sized.left.diagnostics.mainFontPx, 0.75f)
        assertEquals("manual name size", 20f * PX_PER_MM, sized.right.diagnostics.mainFontPx, 0.75f)
        assertFalse(sized.left.diagnostics.warning?.contains("请求") == true)
        assertFalse(sized.right.diagnostics.warning?.contains("请求") == true)

        val oversized = engine.layout(baseDoc().copy(leftFontSizeMm = 70f, rightFontSizeMm = 60f))
        assertPlanIsSafe(oversized.left)
        assertPlanIsSafe(oversized.right)
        assertTrue("title should shrink below request", oversized.left.diagnostics.mainFontPx < 70f * PX_PER_MM)
        assertTrue("name should shrink below request", oversized.right.diagnostics.mainFontPx < 60f * PX_PER_MM)
        assertTrue(oversized.left.diagnostics.warning?.contains("请求") == true)
        assertTrue(oversized.right.diagnostics.warning?.contains("请求") == true)
    }

    @Test
    fun mixedNameLengthsAlignFirstAndLastCharacterRows() {
        val doc = rightDoc(
            groups = listOf(
                GenerationGroup(
                    "孙",
                    listOf(
                        Member("男", "张三"),
                        Member("媳", "李四文"),
                        Member("女", "王丽")
                    )
                )
            )
        )
        val layout = engine.layout(doc)
        assertPlanIsSafe(layout.left)
        assertPlanIsSafe(layout.right)
        val names = layout.right.items.filter { it.role == "name" }
        val columns = names.groupBy { it.cell.centerX.roundToInt() }
        assertEquals("mixed names should create three columns", 3, columns.size)
        val firstTops = columns.values.map { col -> col.minByOrNull { it.cell.top }!!.cell.top }
        val lastBottoms = columns.values.map { col -> col.maxByOrNull { it.cell.bottom }!!.cell.bottom }
        for (top in firstTops) assertEquals("all names should start on the same row", firstTops.first(), top, 0.75f)
        for (bottom in lastBottoms) {
            assertEquals("all names should end on the same row", lastBottoms.first(), bottom, 0.75f)
        }
    }

    private fun baseDoc(): BannerDocument = BannerDocument(
        name = "祖母",
        left = LeftContent(prefix = "沉痛悼念", appellation = "祖母", honorific = "老大人", tail = "千古"),
        right = RightContent(
            lead = "孝",
            groups = listOf(
                GenerationGroup(
                    title = "孙",
                    members = listOf(Member("男", "张三"), Member("媳", "李四"))
                )
            ),
            suffix = "敬挽"
        )
    )

    private fun rightDoc(groups: List<GenerationGroup>, title: String = "祖母"): BannerDocument =
        baseDoc().copy(
            left = LeftContent(prefix = "沉痛悼念", appellation = title, honorific = "老大人", tail = "千古"),
            right = RightContent(lead = "孝", groups = groups, suffix = "敬挽")
        )

    private fun assertPlanIsSafe(plan: StripPlan) {
        assertFalse("strip should not report an error", plan.hasError)
        for (item in plan.items) {
            assertTrue("cell finite", item.cell.isFinite)
            assertTrue("ink finite", item.ink.isFinite)
            assertTrue(
                "cell inside safe for ${item.role} '${item.text}': ${item.cell} vs ${plan.safe}",
                plan.safe.contains(item.cell, eps = 0.3f)
            )
            val hasInk = item.text.isNotBlank() && (item.ink.width > 0.01f || item.ink.height > 0.01f)
            if (hasInk) {
                assertTrue(
                    "ink inside cell for ${item.role} '${item.text}': ${item.ink} vs ${item.cell}",
                    item.cell.contains(item.ink, eps = 1.1f)
                )
                assertTrue(
                    "ink inside safe for ${item.role} '${item.text}'",
                    plan.safe.contains(item.ink, eps = 1.1f)
                )
            }
        }
    }

    private fun assertNoCellOverlap(plan: StripPlan) {
        val cells = plan.items.map { it.cell }
        for (i in cells.indices) {
            for (j in i + 1 until cells.size) {
                assertFalse(
                    "cells overlap: ${cells[i]} and ${cells[j]}",
                    cells[i].intersects(cells[j], eps = 0.2f)
                )
            }
        }
    }

    @Test
    fun defaultDocumentProducesValidLayout() {
        val layout = engine.layout(baseDoc())
        assertFalse(layout.hasError)
        assertTrue(layout.left.items.any { it.role == "title" })
        assertTrue(layout.right.items.any { it.role == "lead" && it.text == "孝" })
        assertTrue(layout.right.items.any { it.role == "suffix" })
        assertTrue(layout.right.items.count { it.role == "name" } == 4)
        assertEquals(2, layout.right.diagnostics.columns)
        assertEquals(2, layout.right.diagnostics.rows)
        assertPlanIsSafe(layout.left)
        assertPlanIsSafe(layout.right)
        // Title items live inside the dedicated left title rectangle.
        layout.left.items.filter { it.role == "title" }.forEach {
            assertTrue(layout.left.contentSafe.contains(it.ink, eps = 1.2f))
        }
        assertNoCellOverlap(layout.left)
        assertNoCellOverlap(layout.right)
    }

    @Test
    fun coupleColumnsAreSideBySideWithFirstMemberOnTheRight() {
        val layout = engine.layout(
            rightDoc(listOf(GenerationGroup("孙", listOf(Member("男", "张三"), Member("媳", "李四")))))
        )
        val right = layout.right
        assertFalse(right.hasError)
        val firstRelation = right.items.first { it.role == "relation" && it.text == "男" }
        val secondRelation = right.items.first { it.role == "relation" && it.text == "媳" }
        assertTrue("first/primary member should be on the right", firstRelation.cell.centerX > secondRelation.cell.centerX)

        val firstSurname = right.items.first { it.role == "name" && it.text == "张" }
        val secondSurname = right.items.first { it.role == "name" && it.text == "李" }
        assertTrue("names follow their relations", firstSurname.cell.centerX > secondSurname.cell.centerX)
        val firstGiven = right.items.first { it.role == "name" && it.text == "三" }
        val secondGiven = right.items.first { it.role == "name" && it.text == "四" }
        assertTrue(firstGiven.cell.centerX > secondGiven.cell.centerX)
        // Both relations share a row; both names share a row.
        assertEquals(firstRelation.cell.centerY, secondRelation.cell.centerY, 0.1f)
        assertEquals(firstSurname.cell.centerY, secondSurname.cell.centerY, 0.1f)
    }

    @Test
    fun manyNamesAlwaysFitWithoutOverflow() {
        for (count in listOf(1, 2, 3, 4, 5, 6, 8, 12, 20, 40, 80, 150)) {
            val members = List(count) { i ->
                Member(
                    relation = when (i % 4) { 0 -> "男"; 1 -> "媳"; 2 -> "女"; else -> "婿" },
                    name = "名" + "字".repeat((i % 4) + 1) + i
                )
            }
            val layout = engine.layout(rightDoc(listOf(GenerationGroup("孙", members))))
            val right = layout.right
            assertFalse("count=$count error=${right.diagnostics.error}", right.hasError)
            assertTrue("count=$count should have content", right.items.any { it.role == "name" })
            assertTrue(
                "count=$count columns should stay in 1..${LayoutEngine.MAX_MEMBERS_PER_BAND}",
                right.diagnostics.columns in 1..LayoutEngine.MAX_MEMBERS_PER_BAND
            )
            assertPlanIsSafe(right)
            if (count <= 20) assertNoCellOverlap(right)
        }
    }

    @Test
    fun namesWithMixedLengthsAndTwoCharacterRelationsStayAligned() {
        val groups = listOf(
            GenerationGroup(
                title = "姻姨侄孙",
                members = listOf(
                    Member("侄媳", "欧阳娜娜"),
                    Member("男", "王"),
                    Member("女", "司马相如"),
                    Member("婿", "李四"),
                    Member("侄", "诸葛")
                )
            )
        )
        val layout = engine.layout(rightDoc(groups))
        val right = layout.right
        assertFalse(right.hasError)
        assertPlanIsSafe(right)
        assertNoCellOverlap(right)
        val relationItems = right.items.filter { it.role == "relation" }
        assertTrue(relationItems.any { it.text == "侄" })
        assertTrue(relationItems.any { it.text == "媳" })
        // The four-character generation title must be four stacked glyphs and one band set.
        assertEquals(4, right.items.count { it.role == "generation" })
        assertEquals(4, right.diagnostics.rows) // 欧阳娜娜 / 司马相如 are four characters long
    }

    @Test
    fun longTitlesShrinkAndWrapIntoMultipleColumns() {
        val titles = listOf(
            "祖母",
            "沉痛悼念祖母老大人千古",
            "沉痛悼念".repeat(4) + "千古",
            "沉痛悼念".repeat(8) + "千古",
            "哀".repeat(200)
        )
        for (title in titles) {
            val doc = baseDoc().copy(left = LeftContent(custom = title))
            val plan = engine.layout(doc).left
            assertFalse("title length=${title.length} error=${plan.diagnostics.error}", plan.hasError)
            assertTrue(plan.items.any { it.role == "title" })
            assertPlanIsSafe(plan)
            plan.items.filter { it.role == "title" }.forEach {
                assertTrue(plan.contentSafe.contains(it.ink, eps = 1.2f))
            }
            val glyphs = title.replace(Regex("\\s+"), "").map { it.toString() }
            assertEquals(glyphs.size, plan.items.count { it.role == "title" })
            if (title.length > 30) {
                assertTrue("long titles should use multiple columns", plan.diagnostics.columns > 1)
            }
        }
    }

    @Test
    fun multipleGenerationGroupsKeepTheirOrderAndRelations() {
        val groups = listOf(
            GenerationGroup("男", listOf(Member("男", "王大"), Member("媳", "李氏"))),
            GenerationGroup("孙", listOf(Member("长孙", "王小明"), Member("次孙", "王小红"))),
            GenerationGroup("曾孙", listOf(Member("曾孙", "王小小")))
        )
        val layout = engine.layout(rightDoc(groups))
        val right = layout.right
        assertFalse(right.hasError)
        assertPlanIsSafe(right)
        assertNoCellOverlap(right)
        assertEquals(3, right.diagnostics.groupCount)
        val lead = right.items.first { it.role == "lead" }
        val firstTitle = right.items.first { it.role == "generation" && it.text == "男" }
        val lastSuffix = right.items.first { it.role == "suffix" && it.text == "敬" }
        assertTrue(lead.cell.centerY < firstTitle.cell.centerY)
        assertTrue(firstTitle.cell.centerY < lastSuffix.cell.centerY)
        assertTrue(right.items.any { it.role == "relation" && it.text == "长" })
        assertTrue(right.items.any { it.role == "name" && it.text == "小" })
    }

    @Test
    fun emptyContentDoesNotCrashOrCreateInk() {
        val doc = BannerDocument(
            left = LeftContent(prefix = "", appellation = "", honorific = "", tail = "", custom = ""),
            right = RightContent(lead = "", groups = listOf(GenerationGroup("", listOf(Member("", "")))), suffix = "")
        )
        val layout = engine.layout(doc)
        assertFalse(layout.hasError)
        assertTrue(layout.left.items.isEmpty())
        assertTrue(layout.right.items.isEmpty())
    }

    @Test
    fun shopFooterAndSwallowtailStayInsideSafeArea() {
        val doc = baseDoc().copy(
            showShop = true,
            shopName = "示例白事服务部",
            shopPhone = "13800000000",
            swallowtail = true
        )
        val layout = engine.layout(doc)
        assertFalse(layout.hasError)
        assertPlanIsSafe(layout.left)
        assertPlanIsSafe(layout.right)
        assertNoCellOverlap(layout.left)
        // Title never enters the reserved shop band.
        layout.left.items.filter { it.role == "title" }.forEach {
            assertTrue(it.cell.bottom <= layout.left.contentSafe.bottom + 0.5f)
        }
        val shopItems = layout.left.items.filter { it.role.startsWith("shop") }
        assertEquals(2, shopItems.size)
        shopItems.forEach {
            assertTrue("shop text stays inside the shop band", it.cell.top >= layout.left.contentSafe.bottom - 0.5f)
        }
        // Swallowtail reserves 26 mm extra at both ends compared with a normal label.
        val plain = engine.layout(baseDoc().copy(showShop = true, shopName = "x"))
        assertTrue(layout.right.contentSafe.top > plain.right.contentSafe.top + 20f * PX_PER_MM)
    }

    @Test
    fun borderOffUsesLargerSafeAreaButStillNoOverflow() {
        val doc = baseDoc().copy(border = BorderStyle(enabled = false))
        val layout = engine.layout(doc)
        assertFalse(layout.hasError)
        assertPlanIsSafe(layout.left)
        assertPlanIsSafe(layout.right)
        val wideBorder = engine.layout(
            baseDoc().copy(border = BorderStyle(enabled = true, widthMm = 8f, marginMm = 6f))
        )
        assertFalse(wideBorder.hasError)
        assertPlanIsSafe(wideBorder.left)
        assertPlanIsSafe(wideBorder.right)
        // A thicker border plus wider outer margin shrinks the safe area.
        assertTrue(layout.right.safe.width > wideBorder.right.safe.width)
    }

    @Test
    fun diagnosticsReportUsableFontSizes() {
        val layout = engine.layout(baseDoc())
        val right = layout.right
        assertTrue(right.diagnostics.mainFontPx > 100f)
        assertTrue(right.diagnostics.leadFontPx > right.diagnostics.mainFontPx)
        assertTrue(right.diagnostics.relationFontPx < right.diagnostics.mainFontPx)
        assertTrue(right.diagnostics.generationFontPx < right.diagnostics.mainFontPx)
        assertNotNull(layout.left.diagnostics.mainFontPx)
        assertTrue(layout.left.diagnostics.mainFontPx > 100f)
    }
}
