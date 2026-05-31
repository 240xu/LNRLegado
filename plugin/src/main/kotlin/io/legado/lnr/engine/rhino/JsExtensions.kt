package io.legado.lnr.engine.rhino

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap

/**
 * Legado JS 扩展接口。
 * 在 JS 沙箱中暴露 java.* / source.* / book.* / cookie.* / cache.* API。
 * 移植自 Legado 的 JsExtensions + Source 扩展，确保书源 JS 可调用全部原版方法。
 */
class JsExtensions(
    private val client: OkHttpClient,
    private val cacheManager: CacheManager,
) {
    private val variables = ConcurrentHashMap<String, String>()
    private val loginInfoMap = ConcurrentHashMap<String, String>()
    private var loginHeader: String? = null
    private var logger: ((String, String) -> Unit)? = null

    fun setLogger(logFn: (tag: String, msg: String) -> Unit) { logger = logFn }

    // ============ java.ajax ============
    @Suppress("unused")
    fun ajax(urlOrConfig: String): String {
        return try {
            val parts = urlOrConfig.split(", {", limit = 2)
            val url = parts[0].trim().trimEnd(',')
            val requestBuilder = Request.Builder().url(url)
            if (parts.size > 1) {
                try {
                    val configStr = "{${parts[1]}"
                    val json = kotlinx.serialization.json.Json { isLenient = true; ignoreUnknownKeys = true }
                    val obj = json.decodeFromString<kotlinx.serialization.json.JsonObject>(configStr)
                    obj["headers"]?.let { headersEl ->
                        if (headersEl is kotlinx.serialization.json.JsonObject) {
                            headersEl.forEach { (k, v) ->
                                requestBuilder.addHeader(k, v.toString().trim('"'))
                            }
                        }
                    }
                    obj["body"]?.let { bodyEl ->
                        val bodyStr = bodyEl.toString().trim('"')
                        val mediaType = "application/json; charset=utf-8".toMediaType()
                        requestBuilder.post(okhttp3.RequestBody.create(mediaType, bodyStr))
                    }
                    obj["method"]?.let { methodEl ->
                        val method = methodEl.toString().trim('"').uppercase()
                        if (method == "POST" && parts.size <= 1) {
                            requestBuilder.post(okhttp3.RequestBody.create(null, ByteArray(0)))
                        }
                    }
                } catch (_: Exception) {}
            }
            // 注入登录 Cookie
            val host = try { java.net.URL(url).host } catch (_: Exception) { "" }
            val cookies = getCookieForHost(host)
            if (cookies.isNotBlank()) requestBuilder.addHeader("Cookie", cookies)
            val response = client.newCall(requestBuilder.build()).execute()
            response.body?.string() ?: ""
        } catch (e: Exception) { "" }
    }

    // ============ 编码解码 ============
    @Suppress("unused") fun base64Encode(str: String): String = Base64.getEncoder().encodeToString(str.toByteArray())
    @Suppress("unused") fun base64Decode(str: String): String = try { String(Base64.getDecoder().decode(str)) } catch (_: Exception) { "" }
    @Suppress("unused") fun base64Encode(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)
    @Suppress("unused") fun base64DecodeToBytes(str: String): ByteArray = try { Base64.getDecoder().decode(str) } catch (_: Exception) { ByteArray(0) }
    @Suppress("unused") fun hexDecodeToString(hex: String): String = try { hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray().let { String(it) } } catch (_: Exception) { "" }
    @Suppress("unused") fun md5Encode16(str: String): String = md5Encode(str).take(16)
    @Suppress("unused") fun md5Encode(str: String): String = java.security.MessageDigest.getInstance("MD5").digest(str.toByteArray()).joinToString("") { "%02x".format(it) }
    @Suppress("unused") fun encodeURI(str: String): String = java.net.URLEncoder.encode(str, "UTF-8")
    @Suppress("unused") fun decodeURI(str: String): String = java.net.URLDecoder.decode(str, "UTF-8")

    // ============ 时间格式化 ============
    @Suppress("unused") fun timeFormat(timestamp: Long, pattern: String): String = try { java.text.SimpleDateFormat(pattern, java.util.Locale.getDefault()).format(java.util.Date(timestamp)) } catch (_: Exception) { "" }
    @Suppress("unused") fun timeFormatUTC(timestamp: Long, pattern: String, offsetMs: Long): String = try { java.text.SimpleDateFormat(pattern, java.util.Locale.getDefault()).apply { timeZone = java.util.TimeZone.getTimeZone("GMT") }.format(java.util.Date(timestamp + offsetMs)) } catch (_: Exception) { "" }
    @Suppress("unused") fun timeFormatUTC(ts: String, pattern: String, offsetHours: Int): String = try { timeFormatUTC(ts.toLong(), pattern, offsetHours * 3600000L) } catch (_: Exception) { "" }

    // ============ 变量存取 ============
    @Suppress("unused") fun put(key: String, value: String): String { variables[key] = value; return value }
    @Suppress("unused") fun get(key: String): String = variables[key] ?: ""
    @Suppress("unused") fun putString(key: String, value: String) { put(key, value) }
    @Suppress("unused") fun getString(key: String): String = get(key)

    // ============ 缓存 ============
    @Suppress("unused") fun cacheGet(key: String): String? = cacheManager.get(key)
    @Suppress("unused") fun cachePut(key: String, value: String) { cacheManager.put(key, value) }
    @Suppress("unused") fun cacheDelete(key: String) { cacheManager.delete(key) }

    // ============ 日志 ============
    @Suppress("unused") fun log(msg: String) { logger?.invoke("LegadoEngine", msg) ?: android.util.Log.d("LegadoEngine", msg) }

    // ============ 脚本导入 ============
    @Suppress("unused") fun importScript(url: String): String = try { client.newCall(Request.Builder().url(url).build()).execute().body?.string() ?: "" } catch (_: Exception) { "" }

    // ============ 字符串工具 ============
    @Suppress("unused") fun getString(jsonPath: String, content: String): String = try { com.jayway.jsonpath.JsonPath.parse(content).read<Any>(jsonPath)?.toString() ?: "" } catch (_: Exception) { "" }
    @Suppress("unused") fun toast(msg: String) { logger?.invoke("Toast", msg) }
    @Suppress("unused") fun open(type: String, url: String, title: String) { logger?.invoke("Open", "type=$type, url=$url, title=$title") }
    @Suppress("unused") fun upLoginData() { /* 由桥接层重写 */ }

    // ============ source 对象方法（注入到 JS 沙箱） ============
    @Suppress("unused") fun getHeaderMap(hasLoginHeader: Boolean = false): Map<String, String> {
        val map = mutableMapOf<String, String>()
        loginHeader?.let { map["Authorization"] = it }
        return map
    }
    @Suppress("unused") fun getLoginHeader(): String? = loginHeader
    @Suppress("unused") fun getLoginHeaderMap(): Map<String, String> {
        val map = mutableMapOf<String, String>()
        loginHeader?.let { map["Authorization"] = it }
        return map
    }
    @Suppress("unused") fun putLoginHeader(header: String) { loginHeader = header }
    @Suppress("unused") fun removeLoginHeader() { loginHeader = null }
    @Suppress("unused") fun getLoginInfo(): String = loginInfoMap.entries.joinToString("\n") { "${it.key}=${it.value}" }
    @Suppress("unused") fun getLoginInfoMap(): Map<String, String> = loginInfoMap.toMap()
    @Suppress("unused") fun setLoginInfo(key: String, value: String) { loginInfoMap[key] = value }
    @Suppress("unused") fun setVariable(variable: String?) { variable?.let { put("source_variable", it) } }
    @Suppress("unused") fun getVariable(): String = get("source_variable")

    // ============ Cookie 管理 ============
    private val cookieStore = ConcurrentHashMap<String, ConcurrentHashMap<String, String>>()

    @Suppress("unused")
    fun setCookie(host: String, name: String, value: String) {
        cookieStore.getOrPut(host) { ConcurrentHashMap() }[name] = value
    }

    @Suppress("unused")
    fun getCookie(host: String, name: String): String = cookieStore[host]?.get(name) ?: ""

    fun getCookieForHost(host: String): String {
        return cookieStore[host]?.entries?.joinToString("; ") { "${it.key}=${it.value}" } ?: ""
    }

    /** 从 Set-Cookie 响应头同步 Cookie */
    fun syncCookiesFromResponse(url: String, setCookieHeaders: List<String>) {
        val host = try { java.net.URL(url).host } catch (_: Exception) { return }
        for (header in setCookieHeaders) {
            val parts = header.split(";")[0].split("=", limit = 2)
            if (parts.size == 2) {
                setCookie(host, parts[0].trim(), parts[1].trim())
            }
        }
    }
}

/**
 * 简单缓存管理器
 */
class CacheManager {
    private val cache = ConcurrentHashMap<String, CacheEntry>()
    fun get(key: String): String? {
        val entry = cache[key] ?: return null
        if (entry.expireAt > 0 && System.currentTimeMillis() > entry.expireAt) { cache.remove(key); return null }
        return entry.value
    }
    fun put(key: String, value: String, ttlMs: Long = 0) { cache[key] = CacheEntry(value, if (ttlMs > 0) System.currentTimeMillis() + ttlMs else 0) }
    fun delete(key: String) { cache.remove(key) }
    private data class CacheEntry(val value: String, val expireAt: Long)
}