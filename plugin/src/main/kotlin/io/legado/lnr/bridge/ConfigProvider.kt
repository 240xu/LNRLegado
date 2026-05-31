package io.legado.lnr.bridge

import android.content.Context
import android.content.SharedPreferences
import java.util.concurrent.ConcurrentHashMap

/**
 * 配置持久化提供器。
 * 以"书源标识+配置项名"为键进行隔离存储，不同书源的相同配置项互不影响。
 */
class ConfigProvider(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences(
        "legado_lnr_config", Context.MODE_PRIVATE
    )

    /** 内存缓存 */
    private val cache = ConcurrentHashMap<String, String?>()

    /**
     * 获取配置值
     * @param sourceKey 书源标识
     * @param key 配置项名
     */
    fun getValue(sourceKey: String, key: String): String? {
        val cacheKey = "$sourceKey::$key"
        return cache.getOrPut(cacheKey) {
            prefs.getString(cacheKey, null)
        }
    }

    /**
     * 设置配置值
     */
    fun setValue(sourceKey: String, key: String, value: String?) {
        val cacheKey = "$sourceKey::$key"
        cache[cacheKey] = value
        prefs.edit().putString(cacheKey, value).apply()
    }

    /**
     * 获取书源的登录信息
     */
    fun getLoginInfo(sourceKey: String): Map<String, String> {
        val result = mutableMapOf<String, String>()
        val prefix = "${sourceKey}::login_"
        for ((key, value) in prefs.all) {
            if (key.startsWith(prefix) && value is String) {
                result[key.removePrefix(prefix)] = value
            }
        }
        return result
    }

    /**
     * 设置书源的登录信息
     */
    fun setLoginInfo(sourceKey: String, key: String, value: String) {
        setValue(sourceKey, "login_$key", value)
    }

    /**
     * 获取书源的 Cookie
     */
    fun getCookie(sourceKey: String): String? {
        return getValue(sourceKey, "cookie")
    }

    /**
     * 设置书源的 Cookie
     */
    fun setCookie(sourceKey: String, cookie: String) {
        setValue(sourceKey, "cookie", cookie)
    }

    /**
     * 获取书源的变量
     */
    fun getVariable(sourceKey: String): String? {
        return getValue(sourceKey, "variable")
    }

    /**
     * 设置书源的变量
     */
    fun setVariable(sourceKey: String, variable: String) {
        setValue(sourceKey, "variable", variable)
    }
}
