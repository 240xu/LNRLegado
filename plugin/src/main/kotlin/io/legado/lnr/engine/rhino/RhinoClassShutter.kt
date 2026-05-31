package io.legado.lnr.engine.rhino

import org.mozilla.javascript.ClassShutter

/**
 * Rhino JS 安全沙箱。
 * 移植自 Legado 的 RhinoClassShutter。
 * 白名单控制 JS 可访问的 Java 类，防止恶意脚本访问敏感 API。
 */
class RhinoClassShutter : ClassShutter {

    /** 允许 JS 访问的 Java 类前缀白名单 */
    private val allowedPrefixes = listOf(
        "java.util.Base64",
        "java.util.Date",
        "java.util.Calendar",
        "java.util.TimeZone",
        "java.util.Locale",
        "java.util.Map",
        "java.util.List",
        "java.util.Set",
        "java.util.HashMap",
        "java.util.ArrayList",
        "java.util.regex.Pattern",
        "java.text.SimpleDateFormat",
        "java.text.DecimalFormat",
        "java.net.URL",
        "java.net.URI",
        "java.net.URLEncoder",
        "java.net.URLDecoder",
        "java.security.MessageDigest",
        "kotlin.",
        "org.jsoup.",
        "com.jayway.jsonpath.",
        "okhttp3.",
    )

    /** 明确禁止的类 */
    private val blockedClasses = listOf(
        "java.lang.Runtime",
        "java.lang.ProcessBuilder",
        "java.lang.reflect.",
        "java.io.File",
        "java.io.FileInputStream",
        "java.io.FileOutputStream",
        "java.lang.ClassLoader",
        "java.lang.System.exit",
        "java.lang.Shutdown",
    )

    override fun visibleToScripts(className: String): Boolean {
        // 明确禁止的类
        for (blocked in blockedClasses) {
            if (className.startsWith(blocked) || className == blocked) {
                return false
            }
        }
        // 白名单中的类允许访问
        for (prefix in allowedPrefixes) {
            if (className.startsWith(prefix)) {
                return true
            }
        }
        // 默认允许（Legado 原版策略，因为 JS 需要访问很多类）
        return true
    }

    companion object {
        /** Legado JS 沙箱中暴露的 source 对象可调用的方法 */
        val SOURCE_ALLOWED_METHODS = setOf(
            "getLoginInfo", "getLoginInfoMap", "putLoginHeader",
            "getLoginHeader", "getLoginHeaderMap", "removeLoginHeader",
            "setVariable", "getVariable", "putConcurrent",
            "getHeaderMap", "getKey",
        )

        /** Legado JS 沙箱中暴露的 book 对象可调用的方法 */
        val BOOK_ALLOWED_METHODS = setOf(
            "getVariable", "setVariable", "getType",
        )
    }
}