package io.legado.lnr.engine.analyzer

/**
 * 正则解析器。
 * 移植自 Legado 的 AnalyzeByRegex。
 */
class AnalyzeByRegex {

    companion object {
        /**
         * 用正则提取匹配结果
         * @param content 源文本
         * @param regex 正则表达式
     * @param replacement 替换模板，$1 $2 为捕获组
         */
        fun getString(content: String, regex: String, replacement: String = ""): String {
            return try {
                val pattern = Regex(regex, RegexOption.DOT_MATCHES_ALL)
                val match = pattern.find(content) ?: return ""
                if (replacement.isEmpty()) {
                    match.groupValues.getOrElse(1) { match.value }
                } else {
                    var result = replacement
                    for (i in 1..match.groupValues.size) {
                        result = result.replace("\$$i", match.groupValues[i])
                    }
                    result
                }
            } catch (_: Exception) { "" }
        }

        /**
         * 获取所有匹配结果
         */
        fun getStringList(content: String, regex: String): List<String> {
            return try {
                val pattern = Regex(regex, RegexOption.DOT_MATCHES_ALL)
                pattern.findAll(content).map { match ->
                    match.groupValues.getOrElse(1) { match.value }
                }.toList()
            } catch (_: Exception) { emptyList() }
        }

        /**
         * 正则替换
         */
        fun replace(content: String, regex: String, replacement: String): String {
            return try {
                content.replace(Regex(regex, RegexOption.DOT_MATCHES_ALL), replacement)
            } catch (_: Exception) { content }
        }
    }
}
