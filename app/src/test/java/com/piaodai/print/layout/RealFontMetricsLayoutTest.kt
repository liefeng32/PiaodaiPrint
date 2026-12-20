package com.piaodai.print.layout

import com.piaodai.print.model.BannerDocument
import com.piaodai.print.model.GenerationGroup
import com.piaodai.print.model.LeftContent
import com.piaodai.print.model.Member
import com.piaodai.print.model.RightContent
import com.piaodai.print.data.BuiltInTemplates
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.Assert.assertEquals

/**
 * Stress-tests the engine with worst-case metrics measured from the four bundled
 * Chinese fonts (see fontTools inspection): line box 1.141 em, widest ink advance
 * 0.992 em, deepest ink descender 0.105 em.  Real Skia metrics differ by at most
 * rounding; passing here is strong evidence that normal labels won't hit the
 * "ink outside cell" rejection path on device.
 */
class RealFontMetricsLayoutTest {

    private fun visibleInk(items: List<PlacedText>): Pair<Float, Float>? {
        val visible = items.filter { it.text.isNotBlank() && (it.ink.width > 0.01f || it.ink.height > 0.01f) }
        if (visible.isEmpty()) return null
        return visible.minOf { it.ink.top } to visible.maxOf { it.ink.bottom }
    }

    private class WorstCaseMetrics : GlyphMeasurer {
        override fun measure(text: String, style: TextStyle): GlyphMetrics {
            val s = style.sizePx
            val units = text.codePoints().count().toFloat()
            return GlyphMetrics(
                width = s * units,
                ascent = -0.859f * s,
                descent = 0.141f * s,
                leading = 0.141f * s,
                inkLeft = 0.016f * s,
                inkTop = -0.824f * s,
                inkRight = 0.992f * s * units,
                inkBottom = 0.105f * s,
                effectiveFontKey = style.fontKey
            )
        }
    }

    private val engine = LayoutEngine(WorstCaseMetrics())

    @Test
    fun allBuiltInTemplatesAlignWithWorstCaseMetrics() {
        for (template in BuiltInTemplates.ALL) {
            val layout = engine.layout(template.document)
            check(layout.left)
            check(layout.right)
            assertTrue("${template.name} should be aligned", layout.aligned)
            val leftBand = visibleInk(layout.left.items.filter { it.role == "title" })
            val rightBand = visibleInk(layout.right.items)
            assertEquals("${template.name}: top glyphs", leftBand!!.first, rightBand!!.first, 0.75f)
            assertEquals("${template.name}: bottom glyphs", leftBand.second, rightBand.second, 0.75f)
        }
    }

    private fun doc(): BannerDocument = BannerDocument(
        left = LeftContent(prefix = "沉痛悼念", appellation = "祖母", honorific = "老大人", tail = "千古"),
        right = RightContent(
            lead = "孝",
            groups = listOf(GenerationGroup("孙", listOf(Member("男", "张三"), Member("媳", "李四")))),
            suffix = "敬挽"
        )
    )

    private fun check(plan: StripPlan) {
        assertFalse(plan.diagnostics.error ?: "", plan.hasError)
        for (item in plan.items) {
            assertTrue("cell outside safe: ${item.role} '${item.text}'", plan.safe.contains(item.cell, eps = 0.3f))
            if (item.text.isNotBlank()) {
                assertTrue("ink outside cell: ${item.role} '${item.text}'", item.cell.contains(item.ink, eps = 1.1f))
            }
        }
    }

    @Test
    fun typicalCoupleLabelPassesWorstCaseMetrics() {
        val layout = engine.layout(doc())
        check(layout.left)
        check(layout.right)
        assertTrue("name font should remain large", layout.right.diagnostics.mainFontPx > 150f)
        assertTrue("title font should remain large", layout.left.diagnostics.mainFontPx > 150f)
    }

    @Test
    fun largeGenerationPassesWorstCaseMetrics() {
        val members = List(40) { i -> Member(if (i % 2 == 0) "男" else "媳", "名字".repeat(2) + i) }
        val d = doc().copy(right = RightContent(groups = listOf(GenerationGroup("姻姨侄孙", members))))
        val layout = engine.layout(d)
        check(layout.left)
        check(layout.right)
    }

    @Test
    fun longTitlePassesWorstCaseMetrics() {
        val d = doc().copy(left = LeftContent(custom = "沉痛悼念".repeat(15) + "千古"))
        val layout = engine.layout(d)
        check(layout.left)
        check(layout.right)
    }

    @Test
    fun shopAndBorderVariantsPassWorstCaseMetrics() {
        val d = doc().copy(
            showShop = true, shopName = "示例白事服务部", shopPhone = "13800000000",
            swallowtail = true,
            right = RightContent(lead = "孝", groups = listOf(GenerationGroup("侄", listOf(Member("女", "赵小云"), Member("婿", "钱宇国")))))
        )
        val layout = engine.layout(d)
        check(layout.left)
        check(layout.right)
    }
}
