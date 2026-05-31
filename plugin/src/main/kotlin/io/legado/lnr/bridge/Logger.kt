package io.legado.lnr.bridge

/**
 * 可注入的日志接口。
 * 替换 android.util.Log，由宿主（LNR）实现。
 */
interface Logger {
    fun d(tag: String, msg: String)
    fun i(tag: String, msg: String)
    fun w(tag: String, msg: String)
    fun e(tag: String, msg: String, throwable: Throwable? = null)
}

/**
 * 默认日志实现（使用 android.util.Log）
 */
class DefaultLogger : Logger {
    override fun d(tag: String, msg: String) { android.util.Log.d(tag, msg) }
    override fun i(tag: String, msg: String) { android.util.Log.i(tag, msg) }
    override fun w(tag: String, msg: String) { android.util.Log.w(tag, msg) }
    override fun e(tag: String, msg: String, throwable: Throwable?) {
        if (throwable != null) android.util.Log.e(tag, msg, throwable) else android.util.Log.e(tag, msg)
    }
}

/**
 * 书源面板唤起回调接口。
 * 实现被动唤起：引擎检测到需要登录时，通过此接口通知 UI 层打开面板。
 */
interface LoginUiCallback {
    /** 引擎检测到需要登录/用户干预时回调 */
    fun onLoginRequired(sourceKey: String, loginUi: String, loginUrl: String)

    /** 引擎检测到需要显示书源设置面板时回调 */
    fun onSourceSettingRequired(sourceKey: String, loginUi: String, loginUrl: String)
}