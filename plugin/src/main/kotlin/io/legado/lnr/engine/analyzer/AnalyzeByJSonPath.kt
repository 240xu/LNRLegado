package io.legado.lnr.engine.analyzer

import com.jayway.jsonpath.Configuration
import com.jayway.jsonpath.JsonPath
import com.jayway.jsonpath.Option

/**
 * JSONPath 解析器。
 * 移植自 Legado 的 AnalyzeByJSonPath。
 */
class AnalyzeByJSonPath(json: String) {

    private val document: Any = try {
        val conf = Configuration.defaultConfiguration().addOptions(Option.SUPPRESS_EXCEPTIONS)
        JsonPath.using(conf).parse(json).json()
    } catch (_: Exception) { emptyMap<String, Any>() }

    /**
     * 获取字符串列表
     */
    fun getStringList(rule: String): List<String> {
        return try {
            val conf = Configuration.defaultConfiguration().addOptions(Option.SUPPRESS_EXCEPTIONS)
            val res = JsonPath.using(conf).parse(document).read<List<Any>>(rule)
            res.map { it.toString() }
        } catch (_: Exception) { emptyList() }
    }

    /**
     * 获取单个字符串
     */
    fun getString(rule: String): String {
        return try {
            val conf = Configuration.defaultConfiguration().addOptions(Option.SUPPRESS_EXCEPTIONS)
            val res = JsonPath.using(conf).parse(document).read<Any>(rule)
            res?.toString() ?: ""
        } catch (_: Exception) { "" }
    }

    /**
     * 获取对象列表（Map 形式）
     */
    fun getObjectList(rule: String): List<Map<String, Any?>> {
        return try {
            val conf = Configuration.defaultConfiguration().addOptions(Option.SUPPRESS_EXCEPTIONS)
            val res = JsonPath.using(conf).parse(document).read<List<Map<String, Any?>>>(rule)
            res
        } catch (_: Exception) { emptyList() }
    }
}
