package io.legado.lnr.engine.analyzer

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/**
 * JSoup CSS 选择器解析器。
 * 移植自 Legado 的 AnalyzeByJSoup。
 */
class AnalyzeByJSoup(private val doc: Document) {

    constructor(html: String) : this(Jsoup.parse(html))

    /**
     * 获取元素列表
     */
    fun getElements(rule: String): List<Element> {
        return try {
            doc.select(rule)
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * 获取单个元素的文本
     */
    fun getString(rule: String): String {
        return try {
            val el = doc.selectFirst(rule) ?: return ""
            el.text()
        } catch (_: Exception) { "" }
    }

    /**
     * 获取元素的属性值
     */
    fun getAttribute(rule: String, attr: String): String {
        return try {
            val el = doc.selectFirst(rule) ?: return ""
            el.attr(attr)
        } catch (_: Exception) { "" }
    }

    companion object {
        /** 在已有元素上应用 CSS 选择器 */
        fun Element.getElements(rule: String): List<Element> = try { this.select(rule) } catch (_: Exception) { emptyList() }
        fun Element.getString(rule: String): String = try { this.selectFirst(rule)?.text() ?: "" } catch (_: Exception) { "" }
        fun Element.getAttribute(rule: String, attr: String): String = try { this.selectFirst(rule)?.attr(attr) ?: "" } catch (_: Exception) { "" }
        fun Element.src(): String = attr("src").ifEmpty { attr("data-src") }
    }
}
