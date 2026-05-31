package io.legado.lnr.engine.analyzer

import io.legado.lnr.engine.model.BookSource
import io.legado.lnr.engine.rhino.JsExtensions
import io.legado.lnr.engine.rhino.RhinoScriptEngine
import okhttp3.OkHttpClient
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/**
 * Legado 规则解析器。
 * 移植自 Legado 的 AnalyzeRule，是规则执行的总调度器。
 * 负责根据规则类型（CSS/XPath/JSONPath/Regex/JS）分发到对应的解析器。
 */
class AnalyzeRule(
    private val source: BookSource?,
    private val jsExtensions: JsExtensions,
    private val client: OkHttpClient,
) {
    private var content: Any? = null
    private var baseUrl: String = ""
    private var isJSON: Boolean = false
    private var document: Document? = null
    private var jsonAnalyzer: AnalyzeByJSonPath? = null
    private var rhinoEngine: RhinoScriptEngine? = null

    /** 获取或创建 Rhino 引擎 */
    private fun getEngine(): RhinoScriptEngine {
        return rhinoEngine ?: RhinoScriptEngine(
            jsExtensions,
            source?.jsLib ?: ""
        ).also { it.initScope(source); rhinoEngine = it }
    }

    /**
     * 设置待解析的内容
     */
    fun setContent(content: Any?, baseUrl: String? = null): AnalyzeRule {
        this.content = content
        baseUrl?.let { this.baseUrl = it }
        this.isJSON = when (content) {
            is Element -> false
            is Document -> false
            else -> {
                val str = content.toString().trimStart()
                str.startsWith("{") || str.startsWith("[")
            }
        }
        this.document = null
        this.jsonAnalyzer = null
        return this
    }

    // ============ 公开解析接口 ============

    /**
     * 获取元素列表
     */
    fun getElements(ruleStr: String): List<Any> {
        if (ruleStr.isBlank()) return emptyList()
        val result = parseRule(ruleStr)
        return when (result) {
            is List<*> -> result.filterNotNull()
            else -> listOfNotNull(result)
        }
    }

    /**
     * 获取字符串
     */
    fun getString(ruleStr: String): String {
        if (ruleStr.isBlank()) return ""
        return getString(ruleStr, isUrl = false)
    }

    /**
     * 获取字符串（可能含 URL 拼接）
     */
    fun getString(ruleStr: String, isUrl: Boolean): String {
        if (ruleStr.isBlank()) return ""
        val result = parseRule(ruleStr)
        val str = resultToString(result)
        return if (isUrl && str.isNotBlank()) {
            resolveUrl(str)
        } else {
            str
        }
    }

    /**
     * 获取字符串列表
     */
    fun getStringList(ruleStr: String): List<String> {
        if (ruleStr.isBlank()) return emptyList()
        val result = parseRule(ruleStr)
        return when (result) {
            is List<*> -> result.map { it?.toString() ?: "" }
            else -> listOf(result?.toString() ?: "")
        }
    }

    // ============ 内部解析逻辑 ============

    private fun parseRule(ruleStr: String): Any? {
        // 处理 {{...}} 模板中的规则
        if (ruleStr.contains("{{") && ruleStr.contains("}}")) {
            return processTemplate(ruleStr)
        }

        // 处理 JS 规则
        if (RhinoScriptEngine.isJsRule(ruleStr)) {
            val js = RhinoScriptEngine.extractJs(ruleStr)
            return evalJs(js)
        }

        // 处理 ## 分隔的规则+替换
        val parts = ruleStr.split("##", limit = 2)
        val rule = parts[0].trim()
        val replaceRegex = if (parts.size > 1) parts[1] else null

        // 判断规则类型
        val (type, actualRule) = RuleAnalyzer.getRuleType(rule)

        val rawResult = when (type) {
            "json" -> parseJson(actualRule)
            "xpath" -> parseXPath(actualRule)
            "regex" -> parseRegex(actualRule)
            else -> parseDefault(actualRule)
        }

        // 应用替换
        return if (replaceRegex != null && rawResult != null) {
            applyReplace(rawResult, replaceRegex)
        } else {
            rawResult
        }
    }

    /**
     * 处理 {{...}} 模板
     */
    private fun processTemplate(template: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < template.length) {
            val start = template.indexOf("{{", i)
            if (start == -1) {
                sb.append(template, i, template.length)
                break
            }
            sb.append(template, i, start)
            val end = template.indexOf("}}", start + 2)
            if (end == -1) {
                sb.append(template, start, template.length)
                break
            }
            val innerRule = template.substring(start + 2, end)
            sb.append(getString(innerRule))
            i = end + 2
        }
        return sb.toString()
    }

    /**
     * 应用 ## 替换规则
     */
    private fun applyReplace(result: Any, replaceRule: String): Any {
        val str = resultToString(result)
        if (str.isBlank()) return str
        return try {
            val replaceParts = replaceRule.split("|")
            var s = str
            for (part in replaceParts) {
                if (part.startsWith("@css:", ignoreCase = true)) continue
                val regexParts = part.split("->", limit = 2)
                val regex = regexParts[0]
                val replacement = if (regexParts.size > 1) regexParts[1] else ""
                s = s.replace(Regex(regex), replacement)
            }
            s
        } catch (_: Exception) { str }
    }

    // ============ 解析器分发 ============

    private fun parseDefault(rule: String): Any? {
        // 尝试 JS
        if (RhinoScriptEngine.isJsRule(rule)) {
            return evalJs(RhinoScriptEngine.extractJs(rule))
        }
        // 默认用 CSS 选择器
        val doc = getDocument() ?: return null
        val css = AnalyzeByXPath.xpathToCss(rule) ?: rule
        return try {
            doc.select(css)
        } catch (_: Exception) {
            // 尝试作为 JSONPath
            parseJson(rule)
        }
    }

    private fun parseJson(rule: String): Any? {
        val json = getContentAsString() ?: return null
        if (jsonAnalyzer == null) {
            jsonAnalyzer = AnalyzeByJSonPath(json)
        }
        return if (rule.contains("*") || rule.contains("[?(")) {
            jsonAnalyzer?.getObjectList(rule) ?: emptyList<Map<String, Any?>>()
        } else {
            jsonAnalyzer?.getString(rule) ?: ""
        }
    }

    private fun parseXPath(rule: String): Any? {
        val doc = getDocument() ?: return null
        return try {
            val analyzer = AnalyzeByXPath(doc)
            analyzer.getElements(rule)
        } catch (_: Exception) { null }
    }

    private fun parseRegex(rule: String): Any? {
        val contentStr = getContentAsString() ?: return null
        return AnalyzeByRegex.getStringList(contentStr, rule)
    }

    private fun evalJs(script: String): Any? {
        return try {
            val bindings = mutableMapOf<String, Any?>(
                "result" to getContentAsString(),
                "baseUrl" to baseUrl,
            )
            getEngine().eval(script, bindings)
        } catch (e: Exception) {
            ""
        }
    }

    // ============ 工具方法 ============

    private fun getDocument(): Document? {
        if (document != null) return document
        val c = content ?: return null
        return when (c) {
            is Document -> c
            is Element -> c.ownerDocument()
            else -> {
                if (!isJSON) {
                    try { Jsoup.parse(c.toString()) } catch (_: Exception) { null }
                } else null
            }
        }.also { document = it }
    }

    private fun getContentAsString(): String? {
        return when (val c = content) {
            is Element -> c.html()
            is Document -> c.html()
            else -> c?.toString()
        }
    }

    private fun resultToString(result: Any?): String {
        return when (result) {
            null -> ""
            is String -> result
            is List<*> -> result.firstOrNull()?.toString() ?: ""
            is Element -> result.text()
            is Map<*, *> -> result.toString()
            else -> result.toString()
        }
    }

    private fun resolveUrl(url: String): String {
        if (url.startsWith("http://") || url.startsWith("https://")) return url
        if (baseUrl.isBlank()) return url
        return try {
            java.net.URL(java.net.URL(baseUrl), url).toString()
        } catch (_: Exception) {
            baseUrl.trimEnd('/') + "/" + url.trimStart('/')
        }
    }
}
