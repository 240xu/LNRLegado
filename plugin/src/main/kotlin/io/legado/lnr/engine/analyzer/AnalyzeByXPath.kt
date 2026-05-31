package io.legado.lnr.engine.analyzer

/**
 * XPath 解析器。
 * 基于 JSoup 的 HTML DOM，将常见 XPath 表达式转为 CSS 选择器使用。
 */
class AnalyzeByXPath(private val doc: org.jsoup.nodes.Document) {

    constructor(html: String) : this(org.jsoup.Jsoup.parse(html))

    fun getElements(rule: String): List<org.jsoup.nodes.Element> {
        val css = xpathToCss(rule) ?: return emptyList()
        return try { doc.select(css) } catch (_: Exception) { emptyList() }
    }

    fun getString(rule: String): String {
        return try { getElements(rule).firstOrNull()?.text() ?: "" } catch (_: Exception) { "" }
    }

    companion object {
        fun xpathToCss(xpath: String): String? {
            var s = xpath.trim()
            if (s.isEmpty()) return null
            s = s.replace(Regex("^/+" ), "")
            s = s.replace(Regex("""\[@(\w+)='([^']*)'\]"""), ".$2")
            s = s.replace(Regex("""\[@(\w+)="([^"]*)"\]"""), ".$2")
            s = s.replace(Regex("""\[contains\(@(\w+),\s*'([^']*)'\)\]"""), "[*=$2]")
            s = s.replace(Regex("""\[position\(\)=(\d+)\]"""), ":eq($1)")
            s = s.replace(Regex("""/@(\w+)"""), "[$1]")
            s = s.replace(Regex("""/text\(\)"""), "")
            s = s.replace("/", " ")
            return s.ifEmpty { null }
        }

        fun extractAttr(rule: String): Pair<String, String?> {
            val attrMatch = Regex("""/@(\w+)$""").find(rule)
            return if (attrMatch != null) {
                Pair(rule.removeRange(attrMatch.range), attrMatch.groupValues[1])
            } else {
                Pair(rule, null)
            }
        }
    }
}