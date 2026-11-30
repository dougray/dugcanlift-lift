package com.dugcanlift.macrocalc.data

/**
 * Plain text -- a recipe, a dough -- as the lines of a printed page, and which lines go on which
 * page. Pure, so it can be tested without a PDF writer; `TextPrintDocument` measures and draws.
 *
 * A generalized copy of Coach Android's `PlanPrintout.paginate`: the text's first line is its
 * title, a blank line becomes space above the next line rather than a line of its own, and every
 * other line is body text. Nothing is ever dropped or reordered.
 */
object TextPrintout {

    enum class Style { TITLE, BODY }

    /** One printed line, and the space above it when it is not the first on its page. */
    data class Line(val text: String, val style: Style, val before: Float = 0f)

    /** US Letter in PDF points, with a three-quarter-inch margin, as Coach's week printout. */
    const val PAGE_WIDTH = 612
    const val PAGE_HEIGHT = 792
    const val MARGIN = 54f

    /** Space above a line that followed a blank line, and under the title. */
    const val PARAGRAPH_GAP = 10f

    fun lines(text: String): List<Line> {
        val out = mutableListOf<Line>()
        var gap = 0f
        text.lines().forEach { raw ->
            if (raw.isBlank()) {
                gap = PARAGRAPH_GAP
                return@forEach
            }
            if (out.isEmpty()) {
                out += Line(raw, Style.TITLE)
            } else {
                val after = if (out.size == 1) maxOf(gap, PARAGRAPH_GAP / 2) else gap
                out += Line(raw, Style.BODY, before = after)
            }
            gap = 0f
        }
        return out
    }

    /**
     * Which lines go on which page: a line that does not fit below the last one starts a new
     * page, and the space above a line is dropped at the top of a page. A line taller than a whole
     * page still gets a page of its own rather than an empty one before it.
     *
     * @param heights each line's measured text height, without its space above.
     * @param before each line's space above it.
     * @return the indices of the lines on each page, in order; one empty page when there are none.
     */
    fun paginate(
        heights: List<Float>,
        before: List<Float>,
        pageHeight: Float = PAGE_HEIGHT.toFloat(),
        margin: Float = MARGIN
    ): List<List<Int>> {
        val pages = mutableListOf(mutableListOf<Int>())
        var y = margin
        heights.forEachIndexed { index, height ->
            val space = if (pages.last().isEmpty()) 0f else before.getOrElse(index) { 0f }
            if (pages.last().isNotEmpty() && y + space + height > pageHeight - margin) {
                pages += mutableListOf<Int>()
                y = margin
                pages.last() += index
                y += height
            } else {
                pages.last() += index
                y += space + height
            }
        }
        return pages
    }

    /** The file name Save as PDF offers: the title, with what a file name cannot hold taken out. */
    fun fileName(title: String): String {
        val cleaned = title.replace(Regex("[\\\\/:*?\"<>|\\n\\r\\t]"), " ").replace(Regex(" +"), " ").trim()
        return (cleaned.ifEmpty { "LIFT" }).take(80) + ".pdf"
    }
}
