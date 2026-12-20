package com.piaodai.print.model

import java.util.UUID

/** User-selectable manual main-font limits in millimetres (0 on a document means auto). */
const val MAX_LEFT_FONT_SIZE_MM = 100f
const val MAX_RIGHT_FONT_SIZE_MM = 80f

/**
 * All shipped fonts are SIL Open Font License 1.1 fonts; no proprietary fonts are bundled.
 * The legacy string ids are kept stable because saved drafts/templates reference them;
 * the labels and asset files identify the actual OFL fonts currently used.
 */
enum class FontChoice(val id: String, val label: String, val asset: String) {
    XINGKAI("xingkai", "马善政楷书", "fonts/MaShanZheng-Regular.ttf"),
    KAITI("kaiti", "志莽行书", "fonts/ZhiMangXing-Regular.ttf"),
    LISHU("lishu", "思源宋体", "fonts/SourceHanSerifCN-Regular.otf"),
    LISHU_TC("lishu_tc", "思源宋体（繁）", "fonts/SourceHanSerifTW-Regular.otf"),
    HEITI("heiti", "思源黑体", "fonts/SourceHanSansCN-Regular.otf"),
    CAOSHU("caoshu", "草书", "fonts/LiuJianMaoCao.ttf");

    companion object {
        fun fromId(id: String?): FontChoice = entries.firstOrNull { it.id == id } ?: XINGKAI
    }
}

enum class BorderKind(val id: String, val label: String) {
    MEANDER("meander", "回纹"),
    DOUBLE("double", "双线"),
    SINGLE("single", "单线"),
    NONE("none", "无花边");

    companion object {
        fun fromId(id: String?): BorderKind = entries.firstOrNull { it.id == id } ?: MEANDER
    }
}

data class BorderStyle(
    val enabled: Boolean = true,
    val kind: BorderKind = BorderKind.MEANDER,
    val widthMm: Float = 5f,
    val marginMm: Float = 5f
) {
    val effectiveKind: BorderKind
        get() = if (enabled) kind else BorderKind.NONE

    fun sanitized(labelWidthMm: Float): BorderStyle {
        val maxBand = (labelWidthMm * 0.16f).coerceAtLeast(2f)
        val w = widthMm.coerceIn(0.5f, maxBand)
        val m = marginMm.coerceIn(0f, (labelWidthMm * 0.12f).coerceAtLeast(0f))
        return copy(widthMm = w, marginMm = m)
    }
}

/** One vertical person-column on the right label. */
data class Member(
    val relation: String = "",
    val name: String = ""
) {
    val isEmpty: Boolean get() = relation.isBlank() && name.isBlank()
}

/**
 * A generation block.  [title] is the small vertical text placed under 孝 (e.g. 孙 or
 * 姻姨侄孙).  Members are ordered by importance: member[0] is printed in the right-most
 * column, which follows the right-to-left column order of traditional vertical text.
 */
data class GenerationGroup(
    val title: String = "",
    val members: List<Member> = emptyList()
)

data class RightContent(
    val lead: String = "孝",
    val groups: List<GenerationGroup> = emptyList(),
    val suffix: String = "敬挽"
)

data class LeftContent(
    val prefix: String = "沉痛悼念",
    val appellation: String = "",
    val honorific: String = "老大人",
    val tail: String = "千古",
    /** Optional whole-sentence override. Blank means compose from the fields above. */
    val custom: String = ""
) {
    fun assembled(): String = (prefix + appellation + honorific + tail).trim()
    fun resolvedTitle(): String = custom.trim().ifEmpty { assembled() }
}

data class BannerDocument(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "未命名",
    val widthMm: Float = 80f,
    val heightMm: Float = 1000f,
    val dpi: Int = 203,
    val copies: Int = 1,
    val left: LeftContent = LeftContent(),
    val right: RightContent = RightContent(),
    val leftFontId: String = FontChoice.XINGKAI.id,
    val rightFontId: String = FontChoice.XINGKAI.id,
    /** 0 = automatic fit; otherwise requested title size in mm (clamped by the layout safety checks). */
    val leftFontSizeMm: Float = 0f,
    /** 0 = automatic fit; otherwise requested name size S in mm (other right styles scale from it). */
    val rightFontSizeMm: Float = 0f,
    val border: BorderStyle = BorderStyle(),
    val swallowtail: Boolean = false,
    val showShop: Boolean = false,
    val shopName: String = "",
    val shopPhone: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val titleText: String get() = left.resolvedTitle()
    val totalStrips: Int get() = copies.coerceIn(1, 99) * 2
    val hasShopFooter: Boolean get() = showShop && (shopName.isNotBlank() || shopPhone.isNotBlank())

    fun normalized(): BannerDocument {
        val width = if (widthMm.isFinite()) widthMm.coerceIn(40f, 200f) else 80f
        val height = if (heightMm.isFinite()) heightMm.coerceIn(200f, 3000f) else 1000f
        return copy(
            widthMm = width,
            heightMm = height,
            dpi = dpi.coerceIn(150, 600),
            copies = copies.coerceIn(1, 50),
            leftFontSizeMm = sanitizeFontSize(leftFontSizeMm, MAX_LEFT_FONT_SIZE_MM),
            rightFontSizeMm = sanitizeFontSize(rightFontSizeMm, MAX_RIGHT_FONT_SIZE_MM),
            border = border.sanitized(width)
        )
    }

    private fun sanitizeFontSize(value: Float, maxMm: Float): Float {
        if (!value.isFinite() || value <= 0f) return 0f
        return value.coerceIn(1f, maxMm)
    }

    companion object {
        fun blank(name: String = "新建模板"): BannerDocument = BannerDocument(
            name = name,
            left = LeftContent(prefix = "沉痛悼念", appellation = "", honorific = "老大人", tail = "千古"),
            right = RightContent(
                lead = "孝",
                groups = listOf(GenerationGroup(title = "", members = listOf(Member("男", ""), Member("媳", "")))),
                suffix = "敬挽"
            )
        )
    }
}

data class BannerTemplate(
    val id: String,
    val name: String,
    val description: String = "",
    val builtIn: Boolean = false,
    val document: BannerDocument,
    val updatedAt: Long = System.currentTimeMillis()
)

data class HistoryEntry(
    val id: String = UUID.randomUUID().toString(),
    val action: String,
    val detail: String = "",
    val document: BannerDocument,
    val createdAt: Long = System.currentTimeMillis()
)

fun BannerDocument.freshCopy(name: String = this.name): BannerDocument = copy(
    id = UUID.randomUUID().toString(),
    name = name,
    createdAt = System.currentTimeMillis(),
    updatedAt = System.currentTimeMillis()
)
