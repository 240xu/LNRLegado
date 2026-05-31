package io.legado.lnr.engine.analyzer

/**
 * 通用规则切分处理器。
 * 移植自 Legado 的 RuleAnalyzer，移除 Android 依赖。
 * 负责将 Legado 规则字符串拆分为可执行的规则段。
 */
class RuleAnalyzer(private var queue: String) {

    private var pos = 0
    private var start = 0
    private var startX = 0
    private var step = 0
    var elementsType = ""

    fun trim() {
        if (pos < queue.length && (queue[pos] == '@' || queue[pos] < '!')) {
            pos++
            while (pos < queue.length && (queue[pos] == '@' || queue[pos] < '!')) pos++
            start = pos
            startX = pos
        }
    }

    fun reSetPos() { pos = 0; startX = 0 }

    private fun consumeTo(seq: String): Boolean {
        start = pos
        val offset = queue.indexOf(seq, pos)
        return if (offset != -1) { pos = offset; true } else false
    }

    private fun consumeToAny(vararg seq: String): Boolean {
        var p = pos
        while (p != queue.length) {
            for (s in seq) {
                if (queue.regionMatches(p, s, 0, s.length)) {
                    step = s.length
                    this.pos = p
                    return true
                }
            }
            p++
        }
        return false
    }

    private fun chompCodeBalanced(open: Char, close: Char): Boolean {
        var p = pos; var depth = 0; var inSingle = false; var inDouble = false
        while (p < queue.length) {
            val c = queue[p]
            when {
                c == '\'' && !inDouble -> inSingle = !inSingle
                c == '"' && !inSingle -> inDouble = !inDouble
                !inSingle && !inDouble && c == open -> depth++
                !inSingle && !inDouble && c == close -> { depth--; if (depth < 0) { pos = p; return true } }
            }
            p++
        }
        return false
    }

    /**
     * 拆分规则为列表，支持 "|" 分隔
     */
    fun splitRule(): List<String> {
        val rules = mutableListOf<String>()
        reSetPos()
        while (pos < queue.length) {
            start = pos
            var found = false
            while (pos < queue.length) {
                when {
                    queue[pos] == '\\' -> { pos += 2; found = true }
                    queue[pos] == '|' -> { rules.add(queue.substring(start, pos)); pos++; start = pos; found = true }
                    else -> { pos++; found = true }
                }
            }
            if (found || start < pos) rules.add(queue.substring(start, pos))
        }
        return rules
    }

    /**
     * 判断规则类型前缀
     */
    companion object {
        const val RULE_XPATH = "@XPath:"
        const val RULE_JSON = "@Json:"
        const val RULE_REGEX = ":"
        const val RULE_DEFAULT = "@@"

        fun getRuleType(rule: String): Pair<String, String> {
            val trimmed = rule.trimStart()
            return when {
                trimmed.startsWith("@XPath:", ignoreCase = true) -> Pair("xpath", trimmed.removePrefix("@XPath:").trimStart())
                trimmed.startsWith("@Json:", ignoreCase = true) -> Pair("json", trimmed.removePrefix("@Json:").trimStart())
                trimmed.startsWith("$.") -> Pair("json", trimmed)
                trimmed.startsWith("//") || trimmed.startsWith("/") -> Pair("xpath", trimmed)
                trimmed.startsWith(":") -> Pair("regex", trimmed.removePrefix(":"))
                else -> Pair("default", trimmed)
            }
        }
    }
}
