package dev.garden.reader.data

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode

data class NativeSpan(val text: String, val bold: Boolean = false, val italic: Boolean = false,
    val code: Boolean = false, val link: String? = null)
data class NativeCell(val spans: List<NativeSpan>, val header: Boolean, val columns: Int)
data class NativeTableRow(val cells: List<NativeCell>, val widths: List<Float>, val first: Boolean, val last: Boolean)
data class NativeBlock(val kind: String, val spans: List<NativeSpan> = emptyList(),
    val level: Int = 0, val source: String? = null, val caption: String = "", val language: String = "",
    val anchor: String? = null, val tableRow: NativeTableRow? = null) {
    val text: String get() = spans.joinToString("") { it.text }
}

/** HTML is only a transport format. No browser, script engine or Android web widget is used. */
object NativeDocument {
    fun parse(html: String): List<NativeBlock> {
        val result = mutableListOf<NativeBlock>()
        val pending = mutableListOf<NativeSpan>()
        var pendingAnchor: String? = null
        fun flush(kind: String = "paragraph", level: Int = 0) {
            if (pending.any { it.text.isNotBlank() }) {
                result += NativeBlock(kind, pending.toList(), level, anchor = pendingAnchor)
                pendingAnchor = null
            }
            pending.clear()
        }
        fun walk(node: Node, bold: Boolean = false, italic: Boolean = false, code: Boolean = false, link: String? = null) {
            if (node is TextNode) {
                pending += NativeSpan(node.text(), bold, italic, code, link); return
            }
            if (node !is Element) return
            val tag = node.normalName()
            when {
                tag in setOf("script", "style", "iframe", "video", "audio", "form") -> return
                tag == "img" -> {
                    flush()
                    ContentParser.safeWebUrl(node.attr("src"))?.takeIf { it.startsWith("https://") }?.let {
                        result += NativeBlock("image", source = it, caption = node.attr("alt"))
                    }
                }
                tag == "pre" -> {
                    val classes = (node.classNames() + node.selectFirst("code")?.classNames().orEmpty())
                    val language = classes.firstOrNull { it.startsWith("language-") || it.startsWith("lang-") }
                        ?.substringAfter('-')?.take(30).orEmpty()
                    flush(); result += NativeBlock("code", listOf(NativeSpan(node.wholeText(), code = true)), language = language)
                }
                tag == "table" -> {
                    flush()
                    val rows = node.select("tr").toList().filter { it.closest("table") == node }.map { row ->
                        row.children().toList().filter { it.normalName() in setOf("th", "td") }.map { cell ->
                            val spans = mutableListOf<NativeSpan>()
                            fun inline(n: Node, styled: NativeSpan) {
                                if (n is TextNode) { spans += styled.copy(text = n.text()); return }
                                if (n !is Element || n.normalName() in setOf("script", "style", "table")) return
                                val t = n.normalName()
                                if (t == "br") spans += styled.copy(text = "\n")
                                val style = styled.copy(bold = styled.bold || t in setOf("strong", "b"),
                                    italic = styled.italic || t in setOf("em", "i"), code = styled.code || t == "code",
                                    link = if (t == "a") n.attr("href").let { href ->
                                        href.takeIf { it.startsWith("#") && it.length > 1 } ?: ContentParser.safeWebUrl(href)
                                    } else styled.link)
                                n.childNodes().forEach { inline(it, style) }
                            }
                            cell.childNodes().forEach { inline(it, NativeSpan("")) }
                            NativeCell(spans, cell.normalName() == "th", cell.attr("colspan").toIntOrNull()?.coerceIn(1, 32) ?: 1)
                        }
                    }.filter { it.isNotEmpty() }
                    val widths = MutableList(rows.maxOfOrNull { row -> row.sumOf { it.columns } } ?: 0) { 1f }
                    rows.forEach { row ->
                        var start = 0
                        row.forEach { cell ->
                            if (cell.columns == 1) widths[start] = maxOf(widths[start],
                                (cell.spans.sumOf { it.text.length } / 10f).coerceIn(1f, 3.5f))
                            start += cell.columns
                        }
                    }
                    rows.forEachIndexed { index, cells ->
                        val spans = cells.flatMapIndexed { i, cell -> (if (i == 0) emptyList() else listOf(NativeSpan("    │    "))) + cell.spans }
                        result += NativeBlock("table", spans, anchor = node.id().takeIf { index == 0 && it.isNotBlank() },
                            tableRow = NativeTableRow(cells, widths, index == 0, index == rows.lastIndex))
                    }
                }
                tag == "hr" -> { flush(); result += NativeBlock("rule") }
                tag == "br" -> pending.add(NativeSpan("\n"))
                else -> {
                    val heading = tag.matches(Regex("h[1-6]"))
                    val block = heading || tag in setOf("p", "div", "section", "article", "ul", "ol", "li", "blockquote", "figure", "figcaption")
                    if (block) flush()
                    if (tag == "li") pending += NativeSpan("•  ")
                    node.id().ifBlank { node.attr("name") }.takeIf { it.isNotBlank() && pendingAnchor == null }?.let { pendingAnchor = it }
                    val href = node.attr("href")
                    val nextLink = if (tag == "a") href.takeIf { it.startsWith("#") && it.length > 1 }
                        ?: ContentParser.safeWebUrl(href) else link
                    node.childNodes().forEach { walk(it, bold || tag in setOf("b", "strong"),
                        italic || tag in setOf("i", "em"), code || tag == "code", nextLink) }
                    if (block) flush(if (heading) "heading" else if (tag == "blockquote") "quote" else "paragraph",
                        if (heading) tag.last().digitToInt() else 0)
                }
            }
        }
        Jsoup.parseBodyFragment(html).body().childNodes().forEach { walk(it) }
        flush()
        return result
    }
}
