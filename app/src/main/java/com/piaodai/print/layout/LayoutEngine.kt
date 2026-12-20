package com.piaodai.print.layout

import com.piaodai.print.model.BannerDocument
import com.piaodai.print.model.BorderKind
import com.piaodai.print.model.MAX_LEFT_FONT_SIZE_MM
import com.piaodai.print.model.MAX_RIGHT_FONT_SIZE_MM
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Deterministic vertical banner layout engine.
 *
 * All measurements use a supplied [GlyphMeasurer] and are performed at the design
 * resolution of 8 dots/mm.  The screen preview and the 203 dpi print raster share the
 * exact same plan, so a valid plan can never look different from the printed output.
 *
 * Invariants enforced by [validateItems]:
 *  - every glyph ink box (including fake-bold stroke) lies inside its own cell,
 *  - every cell lies inside the safe text rectangle,
 *  - cells are laid out in a non-overlapping grid by construction.
 *
 * Right strip rules: under 孝 the generation blocks are stacked; each block starts with
 * its small generation title, then one or more member bands.  A band prints at most four
 * member columns side by side (member 0 at the far right) so couples stay paired.  More
 * members wrap into additional balanced bands; font sizes shrink only when unavoidable.
 */
class LayoutEngine(private val measurer: GlyphMeasurer) {

    fun layout(document: BannerDocument): BannerLayout {
        val doc = document.normalized()
        val widthPx = roundUpTo8(doc.widthMm * PX_PER_MM).toFloat()
        val heightPx = roundUpTo8(doc.heightMm * PX_PER_MM).toFloat()
        val geometry = buildGeometry(doc, widthPx, heightPx)
        val left = layoutLeft(doc, geometry)
        val right = layoutRight(doc, geometry)
        return alignTopBottom(left, right)
    }

    // ---------------------------------------------------------------------------------
    // Cross-strip vertical alignment
    // ---------------------------------------------------------------------------------

    private data class InkBand(val top: Float, val bottom: Float) {
        val span: Float get() = bottom - top
    }

    private fun inkBand(items: List<PlacedText>): InkBand? {
        val visible = items.filter { it.text.isNotBlank() && (it.ink.width > 0.01f || it.ink.height > 0.01f) }
        if (visible.isEmpty()) return null
        return InkBand(visible.minOf { it.ink.top }, visible.maxOf { it.ink.bottom })
    }

    /**
     * The two strips of a funeral banner are read side by side, with the first character
     * of both strips at the same height and their last characters at the same height.
     * We achieve this by mapping both main text flows onto one common ink band: the
     * taller of the two current ink spans wins, centred inside the common safe area.
     * The shorter flow is stretched by moving baselines/spacing (fonts are never
     * distorted horizontally or vertically), and every box is re-validated.
     *
     * Shop footer text on the left strip is intentionally excluded.
     */
    private fun alignTopBottom(left: StripPlan, right: StripPlan): BannerLayout {
        if (left.hasError || right.hasError) return BannerLayout(left, right, aligned = false)
        val leftMain = left.items.filter { it.role == "title" }
        val rightMain = right.items
        val leftBand = inkBand(leftMain) ?: return BannerLayout(left, right, aligned = false)
        val rightBand = inkBand(rightMain) ?: return BannerLayout(left, right, aligned = false)

        val commonTop = max(left.contentSafe.top, right.contentSafe.top)
        val commonBottom = min(left.contentSafe.bottom, right.contentSafe.bottom)
        val commonHeight = commonBottom - commonTop
        if (commonHeight < 16f) return BannerLayout(left, right, aligned = false)

        val targetSpan = max(leftBand.span, rightBand.span)
        if (targetSpan > commonHeight + 0.01f) return BannerLayout(left, right, aligned = false)
        val center = (commonTop + commonBottom) / 2f
        val targetTop = center - targetSpan / 2f
        val targetBottom = center + targetSpan / 2f

        val transformedLeft = transformMainItems(left.items, "title", targetTop, targetBottom)
            ?: return BannerLayout(left, right, aligned = false)
        val transformedRight = transformMainItems(right.items, null, targetTop, targetBottom)
            ?: return BannerLayout(left, right, aligned = false)

        // Re-validate both strips after stretching; never return an aligned-but-unsafe plan.
        if (validateItems(transformedLeft.filter { it.role == "title" }, left.contentSafe).isNotEmpty()) {
            return BannerLayout(left, right, aligned = false)
        }
        if (validateItems(transformedLeft, left.safe).isNotEmpty()) {
            return BannerLayout(left, right, aligned = false)
        }
        if (validateItems(transformedRight, right.contentSafe).isNotEmpty()) {
            return BannerLayout(left, right, aligned = false)
        }
        val leftBandNew = inkBand(transformedLeft.filter { it.role == "title" })
        val rightBandNew = inkBand(transformedRight)
        if (leftBandNew == null || rightBandNew == null ||
            kotlin.math.abs(leftBandNew.top - targetTop) > 0.6f ||
            kotlin.math.abs(rightBandNew.top - targetTop) > 0.6f ||
            kotlin.math.abs(leftBandNew.bottom - targetBottom) > 0.6f ||
            kotlin.math.abs(rightBandNew.bottom - targetBottom) > 0.6f
        ) {
            return BannerLayout(left, right, aligned = false)
        }
        return BannerLayout(
            left = left.copy(items = transformedLeft),
            right = right.copy(items = transformedRight),
            aligned = true
        )
    }

    /**
     * Moves/stretches a strip's main flow to make its topmost and bottommost ink edges hit
     * [targetTop]/[targetBottom].  Baselines and cells are mapped with y' = alpha*y+beta;
     * glyph ink boxes keep their real height (only their baselines move), and alpha >= 1
     * whenever the target span is at least the current ink span.  Because old cells contain
     * their ink and alpha >= 1, mapping whole cells affinely preserves containment and
     * non-overlap.  Returns null when this strip cannot provide two different baselines.
     */
    private fun transformMainItems(
        items: List<PlacedText>,
        roleFilter: String?,
        targetTop: Float,
        targetBottom: Float
    ): List<PlacedText>? {
        val main = if (roleFilter == null) items else items.filter { it.role == roleFilter }
        val visible = main.filter { it.text.isNotBlank() && (it.ink.width > 0.01f || it.ink.height > 0.01f) }
        if (visible.isEmpty()) return null
        val topRef = visible.minByOrNull { it.ink.top } ?: return null
        val bottomRef = visible.maxByOrNull { it.ink.bottom } ?: return null
        val baselineSpan = bottomRef.baselineY - topRef.baselineY
        if (baselineSpan <= 0.01f) return null
        val topRel = topRef.ink.top - topRef.baselineY
        val bottomRel = bottomRef.ink.bottom - bottomRef.baselineY
        val alpha = ((targetBottom - targetTop) - (bottomRel - topRel)) / baselineSpan
        if (!alpha.isFinite() || alpha < 1f - 0.001f) return null
        val beta = targetTop - topRel - alpha * topRef.baselineY

        fun transform(item: PlacedText): PlacedText {
            val newBaseline = alpha * item.baselineY + beta
            val newCell = Box(
                left = item.cell.left,
                top = alpha * item.cell.top + beta,
                right = item.cell.right,
                bottom = alpha * item.cell.bottom + beta
            )
            val newInk = Box(
                left = item.ink.left,
                top = newBaseline + (item.ink.top - item.baselineY),
                right = item.ink.right,
                bottom = newBaseline + (item.ink.bottom - item.baselineY)
            )
            return item.copy(
                baselineY = newBaseline,
                cell = newCell,
                ink = newInk
            )
        }

        return if (roleFilter == null) {
            items.map(::transform)
        } else {
            items.map { if (it.role == roleFilter) transform(it) else it }
        }
    }

    // ---------------------------------------------------------------------------------
    // Geometry
    // ---------------------------------------------------------------------------------

    private data class PageGeometry(
        val widthPx: Float,
        val heightPx: Float,
        /** Inside the decorative border plus a 0.5 mm gutter, or 10 mm when there is no border. */
        val safe: Box,
        /** Left strip vertical-text area (shop footer band removed). */
        val titleSafe: Box,
        val shopArea: Box?
    )

    private fun buildGeometry(doc: BannerDocument, widthPx: Float, heightPx: Float): PageGeometry {
        val border = doc.border
        val hasBorder = border.effectiveKind != BorderKind.NONE
        val borderEdgeMm = if (hasBorder) border.marginMm + border.widthMm else 0f
        // Keep a 0.5 mm gutter inside the border's inner edge (the reference layout nearly
        // touches the lace).  The validator still guarantees every ink box is inside the
        // safe rectangle, so "never cross the lace" is preserved.  No border -> 10 mm.
        val horizontalInsetMm = if (hasBorder) max(8f, borderEdgeMm + 0.5f) else 10f
        val verticalInsetMm = 16f + if (doc.swallowtail) 26f else 0f
        val safe = Box(
            left = horizontalInsetMm * PX_PER_MM,
            top = verticalInsetMm * PX_PER_MM,
            right = widthPx - horizontalInsetMm * PX_PER_MM,
            bottom = heightPx - verticalInsetMm * PX_PER_MM
        )
        val shopHeight = SHOP_AREA_MM * PX_PER_MM
        val shopActive = doc.hasShopFooter
        val titleBottom = if (shopActive) safe.bottom - shopHeight else safe.bottom
        val titleSafe = Box(safe.left, safe.top, safe.right, titleBottom)
        val shopArea = if (shopActive) Box(safe.left, titleBottom, safe.right, safe.bottom) else null
        return PageGeometry(widthPx, heightPx, safe, titleSafe, shopArea)
    }

    // ---------------------------------------------------------------------------------
    // Left strip (title)
    // ---------------------------------------------------------------------------------

    private data class LeftFit(
        val items: List<PlacedText>,
        val fontPx: Float,
        val columns: Int,
        val rows: Int
    )

    private fun layoutLeft(doc: BannerDocument, geo: PageGeometry): StripPlan {
        val side = BannerSide.LEFT
        val titleGraphemes = verticalGraphemes(doc.left.resolvedTitle())
        val shopItems = buildShopItems(doc, geo)
        if (titleGraphemes.isEmpty()) {
            val err = validateItems(shopItems, geo.safe).firstOrNull()
            return StripPlan(
                side = side, widthPx = geo.widthPx, heightPx = geo.heightPx,
                safe = geo.safe, contentSafe = geo.titleSafe, items = shopItems,
                diagnostics = LayoutDiagnostics(error = err)
            )
        }
        if (geo.titleSafe.width < 24f || geo.titleSafe.height < 24f) {
            return StripPlan(
                side = side, widthPx = geo.widthPx, heightPx = geo.heightPx,
                safe = geo.safe, contentSafe = geo.titleSafe, items = shopItems,
                diagnostics = LayoutDiagnostics(error = "花边或店名占用了过多空间，标题安全区不足")
            )
        }

        val requestedLeftPx = if (doc.leftFontSizeMm > 0f) {
            (doc.leftFontSizeMm * PX_PER_MM).coerceIn(MIN_FONT_PX, MAX_LEFT_FONT_SIZE_MM * PX_PER_MM)
        } else 0f
        val startFont = if (requestedLeftPx > 0f) requestedLeftPx else MAX_TITLE_FONT_PX
        val minFont = MIN_FONT_PX
        var s = floor(startFont)
        while (s >= minFont) {
            val fit = buildLeftAtSize(doc.leftFontId, titleGraphemes, geo.titleSafe, s)
            if (fit != null) {
                val allItems = fit.items + shopItems
                if (validateItems(fit.items, geo.titleSafe).isEmpty() &&
                    validateItems(allItems, geo.safe).isEmpty()
                ) {
                    val warning = joinWarnings(
                        tinyFontWarning(s, "标题"),
                        manualSizeWarning(requestedLeftPx, s, "左联标题")
                    )
                    return StripPlan(
                        side = side, widthPx = geo.widthPx, heightPx = geo.heightPx,
                        safe = geo.safe, contentSafe = geo.titleSafe, items = allItems,
                        diagnostics = LayoutDiagnostics(
                            mainFontPx = fit.fontPx,
                            columns = fit.columns,
                            rows = fit.rows,
                            warning = warning
                        )
                    )
                }
            }
            s -= 1f
        }
        return StripPlan(
            side = side, widthPx = geo.widthPx, heightPx = geo.heightPx,
            safe = geo.safe, contentSafe = geo.titleSafe, items = shopItems,
            diagnostics = LayoutDiagnostics(error = "标题过长，无法在花边安全区内完整排版")
        )
    }

    private fun buildLeftAtSize(
        fontKey: String,
        graphemes: List<String>,
        safe: Box,
        fontPx: Float
    ): LeftFit? {
        val n = graphemes.size
        val gapPx = COLUMN_GAP_PX
        val style = TextStyle(fontKey, fontPx, fontPx * STROKE_FACTOR)
        val sample = measurer.measure("国", style)
        val lineHeight = lineHeightOf(sample)
        val baseRowGap = fontPx * 0.10f
        val rowStepMin = lineHeight + baseRowGap

        // Maximum number of columns that can each hold a glyph plus inter-column gap.
        // Conservative ink estimate (0.90 em) plus a fixed inter-column gap.  The
        // validator still measures every actual glyph; this only chooses how many title
        // columns to try at a given size.
        val maxColsByWidth = floor((safe.width + gapPx) / (fontPx * 0.90f + gapPx)).toInt().coerceAtLeast(1)
        val cols = min(n, maxColsByWidth)
        val rows = ceil(n.toFloat() / cols).toInt()

        val baseTop = fontPx * 1.2f
        val baseBottom = fontPx * 1.2f
        val baseHeight = rows * rowStepMin + baseTop + baseBottom
        if (baseHeight > safe.height + 0.01f) return null

        val extra = safe.height - baseHeight
        val rowCap = if (rows > 1) rows * 2.0f * fontPx else 0f
        val caps = listOf(rowCap, 5f * fontPx, 5f * fontPx)
        val (alloc, leftover) = allocateExtras(extra, caps)
        val rowStep = rowStepMin + if (rows > 0) alloc[0] / rows else 0f
        val topMargin = baseTop + alloc[1] + leftover / 2f
        val bottomMargin = baseBottom + alloc[2] + leftover / 2f

        val slot = safe.width / cols
        val cellWidth = if (cols > 1) (slot - gapPx).coerceAtLeast(1f) else safe.width
        val cellPad = (slot - cellWidth) / 2f
        val top = safe.top + topMargin
        val tallCols = if (n % cols == 0) cols else n % cols

        val items = ArrayList<PlacedText>(n)
        var index = 0
        for (col in 0 until cols) {
            val count = if (col < tallCols) rows else rows - 1
            val centerX = safe.right - slot * (col + 0.5f)
            for (row in 0 until count) {
                if (index >= n) break
                val cell = Box(
                    left = centerX - slot / 2f + cellPad,
                    top = top + row * rowStep,
                    right = centerX + slot / 2f - cellPad,
                    bottom = top + (row + 1) * rowStep
                )
                items.add(makeGlyph(graphemes[index], centerX, cell, style, "title"))
                index++
            }
        }
        if (index != n) return null
        // Exact bottom fit sanity check (topMargin + rows*rowStep + bottomMargin == safe.height).
        val bottom = top + rows * rowStep
        if (bottom > safe.bottom - bottomMargin + 0.5f) return null
        return LeftFit(items, fontPx, cols, rows)
    }

    // ---------------------------------------------------------------------------------
    // Right strip (孝 + generation blocks + names + 敬挽)
    // ---------------------------------------------------------------------------------

    private data class RawMember(val relation: List<String>, val name: List<String>)
    private data class RawGroup(val title: List<String>, val members: List<RawMember>)
    private data class RawRight(val lead: List<String>, val suffix: List<String>, val groups: List<RawGroup>)

    private data class VBand(
        val members: List<RawMember>,
        val headerRows: Int,
        val maxNameRows: Int
    )

    private data class VGroup(val title: List<String>, val bands: List<VBand>)

    private data class RightStyles(
        val name: TextStyle,
        val relation: TextStyle,
        val generation: TextStyle,
        val lead: TextStyle,
        val suffix: TextStyle,
        val nameLH: Float,
        val relationLH: Float,
        val generationLH: Float,
        val leadLH: Float,
        val suffixLH: Float
    )

    private data class RightStructure(
        val raw: RawRight,
        val groups: List<VGroup>,
        val styles: RightStyles,
        val maxColumns: Int,
        val maxNameRows: Int,
        val bandCount: Int,
        val counts: FlowCounts
    )

    private data class FlowCounts(
        val leadRows: Int,
        val suffixRows: Int,
        val titleRows: Int,
        val totalNameRows: Int,
        val totalRelRows: Int,
        val groups: Int,
        val bands: Int,
        val leadToNext: Int,
        val genToBand: Int,
        val relToName: Int,
        val bandBetween: Int,
        val groupBetween: Int,
        val beforeSuffix: Int
    )

    private data class RightGaps(
        val topBase: Float,
        val topCap: Float,
        val bottomBase: Float,
        val bottomCap: Float,
        val leadRowsCp: Float,
        val titleRowsCp: Float,
        val nameRowsCp: Float,
        val relRowsCp: Float,
        val suffixRowsCp: Float,
        val leadBetweenBase: Float,
        val leadBetweenCap: Float,
        val genToBandBase: Float,
        val genToBandCap: Float,
        val relToNameBase: Float,
        val relToNameCap: Float,
        val bandBetweenBase: Float,
        val bandBetweenCap: Float,
        val groupBetweenBase: Float,
        val groupBetweenCap: Float,
        val beforeSuffixBase: Float,
        val beforeSuffixCap: Float,
        val nameBaseGap: Float,
        val nameRowCap: Float,
        val relBaseGap: Float,
        val relRowCap: Float,
        val genBaseGap: Float,
        val genRowCap: Float,
        val leadBaseGap: Float,
        val leadRowCap: Float,
        val suffixBaseGap: Float,
        val suffixRowCap: Float
    )

    private fun prepareRight(doc: BannerDocument): RawRight {
        val lead = verticalGraphemes(doc.right.lead)
        val suffix = verticalGraphemes(doc.right.suffix)
        val groups = doc.right.groups.mapNotNull { group ->
            val title = verticalGraphemes(group.title)
            val members = group.members.mapNotNull { m ->
                val relation = verticalGraphemes(m.relation)
                val name = verticalGraphemes(m.name)
                if (relation.isEmpty() && name.isEmpty()) null else RawMember(relation, name)
            }
            if (title.isEmpty() && members.isEmpty()) null else RawGroup(title, members)
        }
        return RawRight(lead, suffix, groups)
    }

    /** Splits a generation's members into balanced bands of at most [MAX_MEMBERS_PER_BAND]. */
    private fun buildBands(members: List<RawMember>): List<VBand> {
        if (members.isEmpty()) return emptyList()
        val bands = ceil(members.size.toFloat() / MAX_MEMBERS_PER_BAND).toInt()
        val base = members.size / bands
        val rem = members.size % bands
        var cursor = 0
        return List(bands) { b ->
            val count = base + if (b < rem) 1 else 0
            val slice = members.subList(cursor, cursor + count)
            cursor += count
            VBand(
                members = slice,
                headerRows = slice.maxOf { it.relation.size },
                maxNameRows = slice.maxOf { it.name.size }
            )
        }
    }

    private fun buildRightStructure(raw: RawRight, doc: BannerDocument, fontPx: Float): RightStructure {
        val fontKey = doc.rightFontId
        val stroke = fontPx * STROKE_FACTOR
        val nameStyle = TextStyle(fontKey, fontPx, stroke)
        val relStyle = TextStyle(fontKey, fontPx * 0.78f, stroke * 0.78f)
        val genStyle = TextStyle(fontKey, fontPx * 0.95f, stroke * 0.95f)
        val leadStyle = TextStyle(fontKey, fontPx * 1.45f, stroke * 1.45f)
        val suffixStyle = TextStyle(fontKey, fontPx * 1.32f, stroke * 1.32f)
        fun lh(style: TextStyle) = lineHeightOf(measurer.measure("国", style))
        val styles = RightStyles(
            name = nameStyle, relation = relStyle, generation = genStyle,
            lead = leadStyle, suffix = suffixStyle,
            nameLH = lh(nameStyle), relationLH = lh(relStyle), generationLH = lh(genStyle),
            leadLH = lh(leadStyle), suffixLH = lh(suffixStyle)
        )
        val groups = raw.groups.map { VGroup(it.title, buildBands(it.members)) }
        val allBands = groups.flatMap { it.bands }
        val counts = FlowCounts(
            leadRows = raw.lead.size,
            suffixRows = raw.suffix.size,
            titleRows = groups.sumOf { it.title.size },
            totalNameRows = allBands.sumOf { it.maxNameRows },
            totalRelRows = allBands.sumOf { it.headerRows },
            groups = groups.size,
            bands = allBands.size,
            leadToNext = if (raw.lead.isNotEmpty() && groups.isNotEmpty()) 1 else 0,
            genToBand = groups.count { it.title.isNotEmpty() && it.bands.isNotEmpty() },
            relToName = allBands.count { it.headerRows > 0 && it.maxNameRows > 0 },
            bandBetween = groups.sumOf { max(0, it.bands.size - 1) },
            groupBetween = max(0, groups.size - 1),
            beforeSuffix = if (raw.suffix.isNotEmpty() && (raw.lead.isNotEmpty() || groups.isNotEmpty())) 1 else 0
        )
        return RightStructure(
            raw = raw, groups = groups, styles = styles,
            maxColumns = allBands.maxOfOrNull { it.members.size } ?: 0,
            maxNameRows = allBands.maxOfOrNull { it.maxNameRows } ?: 0,
            bandCount = allBands.size,
            counts = counts
        )
    }

    private fun gapsFor(fontPx: Float): RightGaps = RightGaps(
        topBase = 1.2f * fontPx, topCap = 5.0f * fontPx,
        bottomBase = 1.2f * fontPx, bottomCap = 5.0f * fontPx,
        leadRowsCp = 0.80f * fontPx, titleRowsCp = 1.00f * fontPx,
        nameRowsCp = 1.65f * fontPx, relRowsCp = 0.55f * fontPx,
        suffixRowsCp = 0.80f * fontPx,
        leadBetweenBase = 0.35f * fontPx, leadBetweenCap = 2.2f * fontPx,
        genToBandBase = 0.15f * fontPx, genToBandCap = 2.0f * fontPx,
        relToNameBase = 0.08f * fontPx, relToNameCap = 1.2f * fontPx,
        bandBetweenBase = 0.35f * fontPx, bandBetweenCap = 2.4f * fontPx,
        groupBetweenBase = 0.45f * fontPx, groupBetweenCap = 2.8f * fontPx,
        beforeSuffixBase = 0.45f * fontPx, beforeSuffixCap = 2.3f * fontPx,
        nameBaseGap = 0.10f * fontPx, nameRowCap = 1.65f * fontPx,
        relBaseGap = 0.06f * fontPx, relRowCap = 0.55f * fontPx,
        genBaseGap = 0.08f * fontPx, genRowCap = 1.00f * fontPx,
        leadBaseGap = 0.08f * fontPx, leadRowCap = 0.80f * fontPx,
        suffixBaseGap = 0.08f * fontPx, suffixRowCap = 0.80f * fontPx
    )

    private fun baseHeight(st: RightStructure, g: RightGaps): Float {
        val counts = st.counts
        var h = g.topBase + g.bottomBase
        h += counts.leadRows * (st.styles.leadLH + g.leadBaseGap)
        h += counts.suffixRows * (st.styles.suffixLH + g.suffixBaseGap)
        st.groups.forEach { group ->
            h += group.title.size * (st.styles.generationLH + g.genBaseGap)
            group.bands.forEach { band ->
                h += band.headerRows * (st.styles.relationLH + g.relBaseGap)
                h += band.maxNameRows * (st.styles.nameLH + g.nameBaseGap)
            }
        }
        h += counts.leadToNext * g.leadBetweenBase
        h += counts.genToBand * g.genToBandBase
        h += counts.relToName * g.relToNameBase
        h += counts.bandBetween * g.bandBetweenBase
        h += counts.groupBetween * g.groupBetweenBase
        h += counts.beforeSuffix * g.beforeSuffixBase
        return h
    }

    private fun layoutRight(doc: BannerDocument, geo: PageGeometry): StripPlan {
        val side = BannerSide.RIGHT
        val raw = prepareRight(doc)
        val hasAny = raw.lead.isNotEmpty() || raw.suffix.isNotEmpty() ||
            raw.groups.any { it.title.isNotEmpty() || it.members.isNotEmpty() }
        if (!hasAny) {
            return StripPlan(
                side, geo.widthPx, geo.heightPx, geo.safe, geo.safe, emptyList(),
                LayoutDiagnostics(warning = null)
            )
        }
        if (geo.safe.width < 24f || geo.safe.height < 24f) {
            return StripPlan(
                side, geo.widthPx, geo.heightPx, geo.safe, geo.safe, emptyList(),
                LayoutDiagnostics(error = "花边占用了过多空间，右联安全区不足")
            )
        }

        // Start at the absolute cap.  The first size whose base height fits is validated
        // against real glyph ink; the size walks down until every cell is safe.
        val requestedRightPx = if (doc.rightFontSizeMm > 0f) {
            (doc.rightFontSizeMm * PX_PER_MM).coerceIn(MIN_FONT_PX, MAX_RIGHT_FONT_SIZE_MM * PX_PER_MM)
        } else 0f
        var s = floor(if (requestedRightPx > 0f) requestedRightPx else MAX_NAME_FONT_PX)
        val minFont = MIN_FONT_PX

        while (s >= minFont) {
            val st = buildRightStructure(raw, doc, s)
            val gaps = gapsFor(s)
            val base = baseHeight(st, gaps)
            if (base <= geo.safe.height + 0.01f) {
                val plan = buildRightPlan(geo, st, gaps, base, requestedRightPx)
                if (plan != null) return plan
            }
            s -= 1f
        }
        return StripPlan(
            side, geo.widthPx, geo.heightPx, geo.safe, geo.safe, emptyList(),
            LayoutDiagnostics(error = "右联内容过多，无法在花边安全区内完整排版")
        )
    }

    private fun buildRightPlan(
        geo: PageGeometry,
        st: RightStructure,
        gaps: RightGaps,
        baseHeight: Float,
        requestedNamePx: Float
    ): StripPlan? {
        val safe = geo.safe
        val count = st.counts
        val extra = safe.height - baseHeight
        val caps = listOf(
            gaps.topCap,
            gaps.bottomCap,
            if (count.leadRows > 1) count.leadRows * gaps.leadRowsCp else 0f,
            if (count.titleRows > 1) count.titleRows * gaps.titleRowsCp else 0f,
            if (count.totalNameRows > 1) count.totalNameRows * gaps.nameRowsCp else 0f,
            if (count.totalRelRows > 1) count.totalRelRows * gaps.relRowsCp else 0f,
            if (count.suffixRows > 1) count.suffixRows * gaps.suffixRowsCp else 0f,
            count.leadToNext * gaps.leadBetweenCap,
            count.genToBand * gaps.genToBandCap,
            count.relToName * gaps.relToNameCap,
            count.bandBetween * gaps.bandBetweenCap,
            count.groupBetween * gaps.groupBetweenCap,
            count.beforeSuffix * gaps.beforeSuffixCap
        )
        val (alloc, leftover) = allocateExtras(extra, caps)

        val topMargin = gaps.topBase + alloc[0] + leftover / 2f
        val bottomMargin = gaps.bottomBase + alloc[1] + leftover / 2f
        val leadRowStep = st.styles.leadLH + gaps.leadBaseGap +
            if (count.leadRows > 0) alloc[2] / count.leadRows else 0f
        val titleRowStep = st.styles.generationLH + gaps.genBaseGap +
            if (count.titleRows > 0) alloc[3] / count.titleRows else 0f
        val nameRowStep = st.styles.nameLH + gaps.nameBaseGap +
            if (count.totalNameRows > 0) alloc[4] / count.totalNameRows else 0f
        val relRowStep = st.styles.relationLH + gaps.relBaseGap +
            if (count.totalRelRows > 0) alloc[5] / count.totalRelRows else 0f
        val suffixRowStep = st.styles.suffixLH + gaps.suffixBaseGap +
            if (count.suffixRows > 0) alloc[6] / count.suffixRows else 0f
        val leadBetween = gaps.leadBetweenBase + if (count.leadToNext > 0) alloc[7] / count.leadToNext else 0f
        val genToBand = gaps.genToBandBase + if (count.genToBand > 0) alloc[8] / count.genToBand else 0f
        val relToName = gaps.relToNameBase + if (count.relToName > 0) alloc[9] / count.relToName else 0f
        val bandBetween = gaps.bandBetweenBase + if (count.bandBetween > 0) alloc[10] / count.bandBetween else 0f
        val groupBetween = gaps.groupBetweenBase + if (count.groupBetween > 0) alloc[11] / count.groupBetween else 0f
        val beforeSuffix = gaps.beforeSuffixBase + if (count.beforeSuffix > 0) alloc[12] / count.beforeSuffix else 0f

        val styles = st.styles
        val items = ArrayList<PlacedText>()
        var y = safe.top + topMargin

        fun placeSingleColumn(glyphs: List<String>, style: TextStyle, rowStep: Float, role: String) {
            for (g in glyphs) {
                val cell = Box(safe.left, y, safe.right, y + rowStep)
                items.add(makeGlyph(g, safe.centerX, cell, style, role))
                y += rowStep
            }
        }

        if (count.leadRows > 0) {
            placeSingleColumn(st.raw.lead, styles.lead, leadRowStep, "lead")
            if (count.leadToNext > 0) y += leadBetween
        }

        st.groups.forEachIndexed { gi, group ->
            if (group.title.isNotEmpty()) {
                placeSingleColumn(group.title, styles.generation, titleRowStep, "generation")
                if (group.bands.isNotEmpty()) y += genToBand
            }
            group.bands.forEachIndexed { bi, band ->
                val cols = band.members.size
                val slot = safe.width / cols
                val cellWidth = if (cols > 1) (slot - COLUMN_GAP_PX).coerceAtLeast(1f) else safe.width
                val cellPad = (slot - cellWidth) / 2f
                fun columnCenter(index: Int): Float = safe.right - slot * (index + 0.5f)

                if (band.headerRows > 0) {
                    val headerTop = y
                    band.members.forEachIndexed { j, member ->
                        val centerX = columnCenter(j)
                        val offset = (band.headerRows - member.relation.size) / 2f * relRowStep
                        member.relation.forEachIndexed { r, ch ->
                            val rowTop = headerTop + offset + r * relRowStep
                            val cell = Box(
                                centerX - slot / 2f + cellPad, rowTop,
                                centerX + slot / 2f - cellPad, rowTop + relRowStep
                            )
                            items.add(makeGlyph(ch, centerX, cell, styles.relation, "relation"))
                        }
                    }
                    y += band.headerRows * relRowStep
                    if (band.maxNameRows > 0) y += relToName
                }
                if (band.maxNameRows > 0) {
                    val nameTop = y
                    band.members.forEachIndexed { j, member ->
                        val centerX = columnCenter(j)
                        val nameCount = member.name.size
                        member.name.forEachIndexed { r, ch ->
                            // A band may contain two-character and three-character
                            // names side by side.  Keep the first glyph on the top row
                            // and the last glyph on the bottom row of the band's name
                            // block, spreading intermediate glyphs evenly.  Names of the
                            // same length keep the normal row grid unchanged.
                            val rowIndex = if (band.maxNameRows > 1 && nameCount > 1) {
                                r.toFloat() * (band.maxNameRows - 1) / (nameCount - 1).toFloat()
                            } else {
                                r.toFloat()
                            }
                            val rowTop = nameTop + rowIndex * nameRowStep
                            val cell = Box(
                                centerX - slot / 2f + cellPad, rowTop,
                                centerX + slot / 2f - cellPad, rowTop + nameRowStep
                            )
                            items.add(makeGlyph(ch, centerX, cell, styles.name, "name"))
                        }
                    }
                    y += band.maxNameRows * nameRowStep
                }
                if (bi < group.bands.lastIndex) y += bandBetween
            }
            if (gi < st.groups.lastIndex) y += groupBetween
        }

        if (count.beforeSuffix > 0) y += beforeSuffix
        if (count.suffixRows > 0) {
            placeSingleColumn(st.raw.suffix, styles.suffix, suffixRowStep, "suffix")
        }

        if (validateItems(items, safe).isNotEmpty()) return null
        // Ensure the final cursor stays in the safe area (strict numeric guard).
        // The bottom margin computed from the stretch distribution must match the space
        // left after placing the suffix; a mismatch means our height model is wrong, so
        // reject this candidate instead of silently letting content into the margin.
        if (kotlin.math.abs((y + bottomMargin) - safe.bottom) > 2f) return null
        if (y > safe.bottom + 0.5f) return null
        val warning = joinWarnings(
            tinyFontWarning(st.styles.name.sizePx, "落款姓名"),
            manualSizeWarning(requestedNamePx, st.styles.name.sizePx, "右联姓名")
        )
        return StripPlan(
            side = BannerSide.RIGHT,
            widthPx = geo.widthPx, heightPx = geo.heightPx,
            safe = geo.safe, contentSafe = geo.safe, items = items,
            diagnostics = LayoutDiagnostics(
                mainFontPx = st.styles.name.sizePx,
                columns = st.maxColumns,
                rows = st.maxNameRows,
                leadFontPx = st.styles.lead.sizePx,
                relationFontPx = st.styles.relation.sizePx,
                generationFontPx = st.styles.generation.sizePx,
                groupCount = st.counts.groups,
                bandCount = st.bandCount,
                warning = warning
            )
        )
    }

    // ---------------------------------------------------------------------------------
    // Shop footer (horizontal text at the bottom of the left strip)
    // ---------------------------------------------------------------------------------

    private fun buildShopItems(doc: BannerDocument, geo: PageGeometry): List<PlacedText> {
        val area = geo.shopArea ?: return emptyList()
        val name = horizontalText(doc.shopName, 40)
        val phone = horizontalText(doc.shopPhone, 24)
        if (name.isEmpty() && phone.isEmpty()) return emptyList()
        if (area.width < 24f || area.height < 24f) return emptyList()

        val lines = ArrayList<Pair<String, Pair<Float, String>>>()
        if (name.isNotEmpty()) lines.add(name to (48f to "shopName"))
        if (phone.isNotEmpty()) lines.add(phone to (32f to "shopPhone"))

        // First build lines at nominal sizes; if the block is taller than the reserved
        // band, scale down until it fits.  Width fitting happens in makeHorizontalLine.
        var scale = 1f
        val lineGap = 8f
        repeat(6) {
            val temp = ArrayList<Pair<PlacedText, Float>>()
            var total = 0f
            lines.forEach { (text, spec) ->
                val line = makeHorizontalLine(
                    text = text, fontKey = doc.leftFontId,
                    preferredSize = spec.first * scale,
                    maxWidth = area.width - 4f,
                    centerX = area.centerX, top = 0f, role = spec.second
                )
                if (line != null) {
                    temp.add(line.first to line.second)
                    total += line.second
                }
            }
            if (temp.isNotEmpty()) {
                total += lineGap * (temp.size - 1)
                if (total <= area.height + 0.5f) {
                    val startY = area.top + (area.height - total) / 2f
                    var y = startY
                    val out = ArrayList<PlacedText>()
                    temp.forEach { (item, h) ->
                        out.add(item.copy(
                            baselineY = item.baselineY - 0f + (y - 0f),
                            cell = item.cell.copy(top = y, bottom = y + h),
                            ink = item.ink.copy(
                                top = item.ink.top + (y - 0f),
                                bottom = item.ink.bottom + (y - 0f)
                            )
                        ))
                        y += h + lineGap
                    }
                    return out
                }
            }
            scale *= 0.75f
            if (scale < 0.08f) return emptyList()
        }
        return emptyList()
    }

    /**
     * Builds an anti-aliased horizontal line centered at [centerX].  The returned height
     * is the full cell height (with a small vertical padding).  The item's cell is
     * temporarily positioned at [top]; width is verified by the engine validator later.
     */
    private fun makeHorizontalLine(
        text: String,
        fontKey: String,
        preferredSize: Float,
        maxWidth: Float,
        centerX: Float,
        top: Float,
        role: String
    ): Pair<PlacedText, Float>? {
        if (text.isEmpty()) return null
        var size = preferredSize.coerceAtLeast(4f)
        var style = TextStyle(fontKey, size, size * 0.010f)
        var m = measurer.measure(text, style)
        val hPad = 4f
        val vPad = 4f

        if (m.width + 2 * hPad > maxWidth) {
            val factor = ((maxWidth - 2 * hPad) / max(1f, m.width)).coerceIn(0.02f, 1f)
            size = max(4f, size * factor)
            style = style.copy(sizePx = size, strokePx = size * 0.010f)
            m = measurer.measure(text, style)
        }
        val lineH = lineHeightOf(m) + style.strokePx
        val cellW = m.width + 2 * hPad
        val cellH = lineH + 2 * vPad
        val left = centerX - cellW / 2f
        val cell = Box(left, top, left + cellW, top + cellH)
        val textLeft = centerX - m.width / 2f
        val baseline = cell.centerY - (m.ascent + m.descent) / 2f
        val pad = style.strokePx / 2f
        val ink = if (m.width <= 0f) Box(textLeft, baseline, textLeft, baseline) else Box(
            textLeft + m.inkLeft - pad, baseline + m.inkTop - pad,
            textLeft + m.inkRight + pad, baseline + m.inkBottom + pad
        )
        val effStyle = style.copy(fontKey = m.effectiveFontKey.ifBlank { style.fontKey })
        return PlacedText(
            text = text, leftX = textLeft, baselineY = baseline, style = effStyle,
            cell = cell, ink = ink, role = role, horizontal = true
        ) to cellH
    }

    // ---------------------------------------------------------------------------------
    // Shared helpers
    // ---------------------------------------------------------------------------------

    private fun makeGlyph(
        text: String,
        centerX: Float,
        cell: Box,
        style: TextStyle,
        role: String
    ): PlacedText {
        val m = measurer.measure(text, style)
        val x = centerX - m.width / 2f
        val baseline = cell.centerY - (m.ascent + m.descent) / 2f
        val pad = style.strokePx / 2f
        var ink = if (text.isBlank() || m.width <= 0f) {
            Box(x, baseline, x, baseline)
        } else {
            Box(
                x + m.inkLeft - pad, baseline + m.inkTop - pad,
                x + m.inkRight + pad, baseline + m.inkBottom + pad
            )
        }
        // Some fonts (notably brush/cursive faces) have real ink that extends
        // slightly outside the ascent/descent line box.  Centring by line metrics
        // would push one edge outside the cell and make the fit loop shrink the whole
        // strip to a microscopic size.  Move the baseline just enough to keep the
        // actual ink inside its cell; fonts whose ink already fits are unchanged.
        var baselineFix = baseline
        if (text.isNotBlank() && m.width > 0f) {
            val inkHeight = ink.bottom - ink.top
            if (inkHeight <= cell.height - 0.02f) {
                val shift = when {
                    ink.top < cell.top -> cell.top - ink.top
                    ink.bottom > cell.bottom -> cell.bottom - ink.bottom
                    else -> 0f
                }
                baselineFix += shift
                ink = Box(ink.left, ink.top + shift, ink.right, ink.bottom + shift)
            } else {
                // Even the ink itself is taller than the cell.  Centre the ink so
                // validation still rejects it and the fit loop reduces the font.
                val shift = cell.centerY - (ink.top + ink.bottom) / 2f
                baselineFix += shift
                ink = Box(ink.left, ink.top + shift, ink.right, ink.bottom + shift)
            }
        }
        return PlacedText(
            text = text, leftX = x, baselineY = baselineFix,
            style = style.copy(fontKey = m.effectiveFontKey.ifBlank { style.fontKey }),
            cell = cell, ink = ink, role = role, horizontal = false
        )
    }

    private fun validateItems(items: List<PlacedText>, safe: Box): List<String> {
        val errors = ArrayList<String>()
        for (item in items) {
            if (!item.cell.isFinite || !item.ink.isFinite) {
                errors.add("non-finite bounds for ${item.role}")
                continue
            }
            if (!safe.contains(item.cell, eps = 0.25f)) {
                errors.add("cell outside safe area for ${item.role} '${item.text}'")
            }
            val inkWidth = item.ink.width
            val inkHeight = item.ink.height
            val hasInk = item.text.isNotBlank() && (inkWidth > 0.01f || inkHeight > 0.01f)
            if (hasInk) {
                if (!item.cell.contains(item.ink, eps = 1.0f)) {
                    errors.add("ink outside cell for ${item.role} '${item.text}'")
                }
                if (!safe.contains(item.ink, eps = 1.0f)) {
                    errors.add("ink outside safe area for ${item.role} '${item.text}'")
                }
            }
        }
        return errors
    }

    /**
     * Distributes [extra] proportionally to capacity.  If extra exceeds total capacity,
     * every bucket is filled and the remainder is returned for the caller to put into
     * top/bottom margins, so the final layout still fills the safe area exactly.
     */
    private fun allocateExtras(extra: Float, caps: List<Float>): Pair<List<Float>, Float> {
        if (extra <= 0f) return caps.map { 0f } to 0f
        val total = caps.sum()
        if (total <= 0f) return caps.map { 0f } to extra
        if (extra <= total) {
            return caps.map { extra * it / total } to 0f
        }
        return caps.toList() to (extra - total)
    }

    private fun tinyFontWarning(fontPx: Float, label: String): String? {
        if (fontPx >= MIN_READABLE_FONT_PX) return null
        val mm = fontPx / PX_PER_MM
        return "${label}字号已缩小到 ${"%.1f".format(java.util.Locale.US, mm)} mm，请确认打印后可辨认"
    }

    private fun manualSizeWarning(requestedPx: Float, actualPx: Float, label: String): String? {
        if (requestedPx <= 0f || actualPx >= requestedPx - 1f) return null
        val requestedMm = requestedPx / PX_PER_MM
        val actualMm = actualPx / PX_PER_MM
        return "${label}请求 ${"%.1f".format(java.util.Locale.US, requestedMm)} mm，" +
            "受安全区/列宽限制已按 ${"%.1f".format(java.util.Locale.US, actualMm)} mm 排版"
    }

    private fun joinWarnings(vararg warnings: String?): String? =
        warnings.filterNotNull().filter { it.isNotBlank() }.joinToString("；").ifBlank { null }

    companion object {
        const val MAX_MEMBERS_PER_BAND = 4
        const val MAX_TITLE_FONT_PX = 448f    // 56 mm, close to the reference's large brush title
        const val MAX_NAME_FONT_PX = 360f     // 45 mm cap; column ink validation shrinks couples
        const val MIN_FONT_PX = 8f            // 1 mm hard floor, layout still verified
        const val MIN_READABLE_FONT_PX = 20f  // 2.5 mm
        const val STROKE_FACTOR = 0.016f
        /** Fixed gap between adjacent member columns (independent of font size). */
        const val COLUMN_GAP_PX = 4f          // 0.5 mm at 8 px/mm
        const val SHOP_AREA_MM = 30f
    }
}
