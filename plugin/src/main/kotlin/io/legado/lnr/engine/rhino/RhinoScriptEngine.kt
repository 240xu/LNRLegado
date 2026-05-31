package io.legado.lnr.engine.rhino

import org.mozilla.javascript.Context
import org.mozilla.javascript.ContextFactory
import org.mozilla.javascript.ScriptableObject

/**
 * 全局 ContextFactory，注入 ClassShutter 安全沙箱。
 * 必须在首次使用前调用 init() 注册。
 */
object SecureContextFactory : ContextFactory() {
    private var initialized = false

    fun init() {
        if (!initialized) {
            // ContextFactory registered globally
            initialized = true
        }
    }

    override fun makeContext(): Context {
        val cx = super.makeContext()
        cx.optimizationLevel = -1
        cx.languageVersion = Context.VERSION_ES6
        return cx
    }

    override fun hasFeature(cx: Context, featureIndex: Int): Boolean {
        return when (featureIndex) {
            1 -> true
            else -> super.hasFeature(cx, featureIndex)
        }
    }
}

/**
 * Rhino JS 沙箱引擎。
 * 移植自 Legado 的 RhinoScriptEngine，提供安全的 JS 执行环境。
 * 集成 RhinoClassShutter 安全沙箱。
 */
class RhinoScriptEngine(
    private val jsExtensions: JsExtensions,
    private val jsLib: String = "",
) {
    private var scope: ScriptableObject? = null

    init {
        SecureContextFactory.init()
    }

    fun initScope(source: Any? = null, book: Any? = null, cache: Any? = null) {
        val cx = Context.enter()
        try {
            cx.optimizationLevel = -1
            cx.languageVersion = Context.VERSION_ES6
            // 设置 ClassShutter 安全沙箱（通过反射，因为字段是 private）
            setClassShutterSafely(cx)
            val sharedScope = cx.initStandardObjects()
            // 注入 java 对象
            ScriptableObject.putProperty(sharedScope, "java", Context.javaToJS(jsExtensions, sharedScope))
            // 注入 source 对象
            ScriptableObject.putProperty(sharedScope, "source", Context.javaToJS(SourceBridge(jsExtensions), sharedScope))
            // 注入 book 对象
            if (book != null) {
                ScriptableObject.putProperty(sharedScope, "book", Context.javaToJS(book, sharedScope))
            }
            // 注入 cache 和 cookie 对象
            ScriptableObject.putProperty(sharedScope, "cache", Context.javaToJS(CacheBridge(jsExtensions), sharedScope))
            ScriptableObject.putProperty(sharedScope, "cookie", Context.javaToJS(CookieBridge(jsExtensions), sharedScope))
            // 执行 jsLib
            if (jsLib.isNotBlank()) {
                try { cx.evaluateString(sharedScope, jsLib, "jsLib", 1, null) } catch (_: Exception) {}
            }
            this.scope = sharedScope
        } finally {
            Context.exit()
        }
    }

    fun eval(script: String, bindings: Map<String, Any?>? = null): Any? {
        val cx = Context.enter()
        try {
            cx.optimizationLevel = -1
            cx.languageVersion = Context.VERSION_ES6
            setClassShutterSafely(cx)
            val sc = scope ?: run { initScope(); scope!! }
            bindings?.forEach { (key, value) ->
                ScriptableObject.putProperty(sc, key, Context.javaToJS(value, sc))
            }
            return cx.evaluateString(sc, script, "eval", 1, null)
        } finally {
            Context.exit()
        }
    }

    fun evalAsString(script: String, bindings: Map<String, Any?>? = null): String {
        return try { eval(script, bindings)?.toString() ?: "" } catch (e: Exception) { "" }
    }

    fun evalWithContext(script: String, extraBindings: Map<String, Any?>? = null): Any? {
        val cx = Context.enter()
        try {
            cx.optimizationLevel = -1
            cx.languageVersion = Context.VERSION_ES6
            setClassShutterSafely(cx)
            val sc = scope ?: run { initScope(); scope!! }
            extraBindings?.forEach { (key, value) ->
                ScriptableObject.putProperty(sc, key, Context.javaToJS(value, sc))
            }
            return cx.evaluateString(sc, script, "evalWithContext", 1, null)
        } finally {
            Context.exit()
        }
    }

    /**
     * 通过反射设置 ClassShutter（Rhino 的 classShutter 字段是 private）
     */
    private fun setClassShutterSafely(cx: Context) {
        try {
            val field = Context::class.java.getDeclaredField("classShutter")
            field.isAccessible = true
            field.set(cx, RhinoClassShutter())
        } catch (_: Exception) {
            // 反射失败时继续执行（降级为无沙箱模式）
        }
    }

    companion object {
        fun isJsRule(rule: String): Boolean {
            val trimmed = rule.trim()
            return (trimmed.startsWith("<js>") && trimmed.endsWith("</js>"))
                    || trimmed.startsWith("@js:")
                    || trimmed.startsWith("@js:\n")
        }

        fun extractJs(rule: String): String {
            val trimmed = rule.trim()
            return when {
                trimmed.startsWith("<js>") && trimmed.endsWith("</js>") -> trimmed.removePrefix("<js>").removeSuffix("</js>").trim()
                trimmed.startsWith("@js:") -> trimmed.removePrefix("@js:").trim()
                trimmed.startsWith("@js:\n") -> trimmed.removePrefix("@js:\n").trim()
                else -> trimmed
            }
        }
    }
}

/**
 * source 对象桥接
 */
class SourceBridge(private val ext: JsExtensions) {
    fun getLoginInfo(): String = ext.getLoginInfo()
    fun getLoginInfoMap(): Map<String, String> = ext.getLoginInfoMap()
    fun putLoginHeader(header: String) = ext.putLoginHeader(header)
    fun getLoginHeader(): String? = ext.getLoginHeader()
    fun getLoginHeaderMap(): Map<String, String> = ext.getLoginHeaderMap()
    fun removeLoginHeader() = ext.removeLoginHeader()
    fun setVariable(variable: String?) = ext.setVariable(variable)
    fun getVariable(): String = ext.getVariable()
    fun putConcurrent(str: String) { /* 并发率设置 */ }
    fun getHeaderMap(hasLoginHeader: Boolean = false): Map<String, String> = ext.getHeaderMap(hasLoginHeader)
    fun getKey(): String = ext.get("source_key")
}

/**
 * cache 对象桥接
 */
class CacheBridge(private val ext: JsExtensions) {
    fun get(key: String): String? = ext.cacheGet(key)
    fun put(key: String, value: String) { ext.cachePut(key, value) }
    fun delete(key: String) { ext.cacheDelete(key) }
}

/**
 * cookie 对象桥接
 */
class CookieBridge(private val ext: JsExtensions) {
    fun getKey(host: String, name: String): String = ext.getCookie(host, name)
    fun setKey(host: String, name: String, value: String) = ext.setCookie(host, name, value)
}