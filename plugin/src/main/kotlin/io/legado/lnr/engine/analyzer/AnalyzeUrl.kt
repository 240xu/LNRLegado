package io.legado.lnr.engine.analyzer

import io.legado.lnr.engine.model.BookSource
import io.legado.lnr.engine.rhino.JsExtensions
import io.legado.lnr.engine.rhino.RhinoScriptEngine
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

/**
 * URL 解析与请求执行器。
 * 移植自 Legado 的 AnalyzeUrl，处理搜索 URL、发现 URL 模板的参数替换和 JS 执行。
 */
class AnalyzeUrl(
    private val ruleUrl: String,
    private val key: String = "",
    private val page: Int? = 1,
    private val baseUrl: String = "",
    private val source: BookSource? = null,
    private val jsExtensions: JsExtensions,
    private val client: OkHttpClient,
) {
    private var url: String = ""
    private var headers: Map<String, String> = emptyMap()
    private var body: String? = null
    private var method: String = "GET"

    init {
        buildUrl()
    }

    private fun buildUrl() {
        var result = ruleUrl.trim()

        // 处理 JS 生成的 URL
        if (RhinoScriptEngine.isJsRule(result)) {
            val js = RhinoScriptEngine.extractJs(result)
            val engine = RhinoScriptEngine(jsExtensions, source?.jsLib ?: "")
            engine.initScope(source)
            val bindings = mapOf("key" to key, "page" to (page ?: 1), "baseUrl" to baseUrl)
            val evalResult = engine.evalAsString(js, bindings)
            result = evalResult
        }

        // 替换模板变量
        result = result
            .replace("{{key}}", key)
            .replace("{{page}}", (page ?: 1).toString())
            .replace("{{page-1}}", ((page ?: 1) - 1).toString())

        // 处理多行 URL（取第一行有效 URL）
        val lines = result.split("\n").map { it.trim() }.filter { it.isNotBlank() }
        for (line in lines) {
            when {
                line.startsWith("http://") || line.startsWith("https://") -> {
                    url = line; break
                }
                line.startsWith("{") -> {
                    // JSON 格式的请求配置
                    try {
                        val config = emptyMap<String, Any>()
                        @Suppress("UNCHECKED_CAST")
                        url = config["url"]?.toString() ?: ""
                        @Suppress("UNCHECKED_CAST")
                        headers = (config["headers"] as? Map<String, String>) ?: emptyMap()
                        body = config["body"]?.toString()
                        method = config["method"]?.toString() ?: "GET"
                    } catch (_: Exception) {}
                    break
                }
                else -> {
                    url = line; break
                }
            }
        }

        // 处理 {{...}} 模板中剩余的规则
        if (url.contains("{{") && url.contains("}}")) {
            val ruleAnalyzer = AnalyzeRule(source, jsExtensions, client)
            ruleAnalyzer.setContent("")
            // 简单模板替换
            url = url.replace(Regex("\\{\\{([^}]+)\\}\\}")) { match ->
                val inner = match.groupValues[1].trim()
                when {
                    inner == "key" -> key
                    inner == "page" -> (page ?: 1).toString()
                    inner.startsWith("page") -> ((page ?: 1) - 1).toString()
                    else -> ""
                }
            }
        }
    }

    /**
     * 执行请求并返回响应
     */
    fun execute(): StrResponse {
        val requestBuilder = Request.Builder().url(url)
        headers.forEach { (k, v) -> requestBuilder.addHeader(k, v) }
        source?.header?.let {
            if (it.isNotBlank()) {
                try {
                    @Suppress("UNCHECKED_CAST")
                    val h = try { kotlinx.serialization.json.Json{isLenient=true;ignoreUnknownKeys=true}.decodeFromString<Map<String,String>>(it) } catch (_: Exception) { null }
                    h?.forEach { (k, v) -> requestBuilder.addHeader(k, v) }
                } catch (_: Exception) {}
            }
        }
        if (method == "POST" && body != null) {
            val reqBody = body!!.toRequestBody("application/json".toMediaType())
            requestBuilder.post(reqBody)
        }
        val response = client.newCall(requestBuilder.build()).execute()
        return StrResponse(response)
    }

    fun getUrl(): String = url
}

/**
 * 封装 HTTP 响应
 */
class StrResponse(private val response: Response) {
    fun code(): Int = response.code
    fun url(): String = response.request.url.toString()
    fun body(): String = response.body?.string() ?: ""
    fun header(name: String): String? = response.header(name)
    fun isSuccessful(): Boolean = response.isSuccessful
}
