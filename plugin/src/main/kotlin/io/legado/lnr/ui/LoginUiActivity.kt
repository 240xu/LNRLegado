package io.legado.lnr.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.webkit.*
import android.widget.LinearLayout
import android.widget.Toast
import io.legado.lnr.bridge.ConfigProvider
import io.legado.lnr.engine.model.BookSource

/**
 * loginUi WebView 面板。
 * 完整支持 Legado loginUi 的所有交互类型：
 * - text/password 输入框
 * - button 按钮（支持 JS action 和 URL 跳转）
 * - toggle 开关
 * - select 下拉选择
 * - 登录成功后 Cookie 同步
 * - 配置变更实时生效
 * - 支持主动唤起和被动唤起
 */
class LoginUiActivity : Activity() {

    private lateinit var webView: WebView
    private lateinit var configProvider: ConfigProvider
    private var sourceKey: String = ""
    private var loginUiHtml: String = ""
    private var loginUrl: String = ""

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sourceKey = intent.getStringExtra(EXTRA_SOURCE_KEY) ?: ""
        loginUiHtml = intent.getStringExtra(EXTRA_LOGIN_UI) ?: ""
        loginUrl = intent.getStringExtra(EXTRA_LOGIN_URL) ?: ""
        if (sourceKey.isBlank()) { finish(); return }
        configProvider = ConfigProvider(applicationContext)
        webView = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
        }
        setContentView(webView)
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        }
        webView.addJavascriptInterface(LoginJsBridge(), "java")
        val html = buildHtmlContent(loginUiHtml, loginUrl)
        webView.loadDataWithBaseURL(sourceKey, html, "text/html", "utf-8", null)
    }

    private fun buildHtmlContent(loginUi: String, loginUrl: String): String {
        val trimmed = loginUi.trim()
        return when {
            // JSON 数组格式（标准 loginUi 控件定义）
            trimmed.startsWith("[") -> buildJsonFormHtml(trimmed, loginUrl)
            // HTML 格式（直接渲染）
            trimmed.startsWith("<") -> injectBridge(trimmed)
            // 空或未知格式 → 尝试用 loginUrl 构建简单登录表单
            loginUrl.isNotBlank() -> buildSimpleLoginHtml(loginUrl)
            else -> "<html><body><p>此书源没有可配置的面板</p></body></html>"
        }
    }

    /**
     * 将 Legado loginUi JSON 数组转为完整 HTML 表单
     * 支持所有控件类型：text, password, button, toggle, select
     */
    private fun buildJsonFormHtml(json: String, loginUrl: String): String {
        return """
<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<style>
  *{box-sizing:border-box;margin:0;padding:0}
  body{font-family:-apple-system,sans-serif;background:#f5f5f5;padding:16px}
  .form-group{margin-bottom:12px;background:#fff;border-radius:12px;padding:14px 16px;box-shadow:0 1px 3px rgba(0,0,0,0.08)}
  label{display:block;font-size:14px;color:#333;margin-bottom:8px;font-weight:500}
  input[type="text"],input[type="password"]{width:100%;padding:12px;border:1px solid #e0e0e0;border-radius:8px;font-size:16px;outline:none;transition:border-color 0.2s}
  input:focus{border-color:#2196F3}
  .toggle-row{display:flex;align-items:center;justify-content:space-between}
  .toggle{width:52px;height:30px;border-radius:15px;background:#ccc;position:relative;cursor:pointer;transition:background 0.3s}
  .toggle.active{background:#4CAF50}
  .toggle::after{content:'';width:24px;height:24px;border-radius:50%;background:#fff;position:absolute;top:3px;left:3px;transition:transform 0.3s;box-shadow:0 1px 3px rgba(0,0,0,0.2)}
  .toggle.active::after{transform:translateX(22px)}
  button{width:100%;padding:14px;border:none;border-radius:10px;background:#2196F3;color:#fff;font-size:16px;font-weight:500;cursor:pointer;transition:background 0.2s}
  button:active{background:#1976D2}
  select{width:100%;padding:12px;border:1px solid #e0e0e0;border-radius:8px;font-size:16px;background:#fff}
  .view-label{font-size:13px;color:#666;padding:4px 0}
  .hint{font-size:12px;color:#999;margin-top:4px}
</style>
</head>
<body>
<div id="form"></div>
<script>
var config = $json;
var loginUrl = ${'"'}$loginUrl${'"'};
var formData = {};

// 从 localStorage 恢复
try {
    var saved = JSON.parse(localStorage.getItem("loginData_${'$'}{sourceKey}") || "{}");
    for (var k in saved) formData[k] = saved[k];
} catch(e) {}

function saveData() {
    localStorage.setItem("loginData_${'$'}{sourceKey}", JSON.stringify(formData));
    // 通知 Android 层同步配置（实时生效）
    if (window.java) window.java.onConfigChanged(JSON.stringify(formData));
}

function get(key) { return formData[key] || ""; }
function set(key, value) { formData[key] = value; saveData(); }

var form = document.getElementById("form");
config.forEach(function(item) {
    var div = document.createElement("div");
    div.className = "form-group";
    var defaultValue = formData[item.name] || item["default"] || "";
    switch(item.type) {
        case "text":
            div.innerHTML = '<label>' + item.name + '</label><input type="text" id="f_' + item.name + '" value="' + defaultValue + '" placeholder="' + (item.hint || '') + '">';
            form.appendChild(div);
            var input = document.getElementById("f_" + item.name);
            input.oninput = function() { formData[item.name] = this.value; saveData(); };
            if (item.action) input.addEventListener("change", function() { try { eval(item.action); } catch(e) {} });
            break;
        case "password":
            div.innerHTML = '<label>' + item.name + '</label><input type="password" id="f_' + item.name + '" value="' + defaultValue + '">';
            form.appendChild(div);
            var pwdInput = document.getElementById("f_" + item.name);
            pwdInput.oninput = function() { formData[item.name] = this.value; saveData(); };
            if (item.action) pwdInput.addEventListener("change", function() { try { eval(item.action); } catch(e) {} });
            break;
        case "toggle":
            var chars = item.chars || ["OFF", "ON"];
            var isActive = defaultValue === chars[1] || defaultValue === true || defaultValue === "true";
            div.innerHTML = '<div class="toggle-row"><label>' + item.name + '</label><div class="toggle ' + (isActive ? 'active' : '') + '" id="f_' + item.name + '"></div></div>';
            form.appendChild(div);
            document.getElementById("f_" + item.name).onclick = function() {
                this.classList.toggle("active");
                formData[item.name] = this.classList.contains("active") ? chars[1] : chars[0];
                saveData();
            };
            if (!formData[item.name]) formData[item.name] = defaultValue || chars[0];
            break;
        case "select":
            var chars = item.chars || [];
            var options = chars.map(function(c) { return '<option ' + (c === defaultValue ? 'selected' : '') + '>' + c + '</option>'; }).join('');
            var viewName = item.viewName ? eval(item.viewName) : item.name;
            div.innerHTML = '<label>' + viewName + '</label><select id="f_' + item.name + '">' + options + '</select>';
            form.appendChild(div);
            document.getElementById("f_" + item.name).onchange = function() { formData[item.name] = this.value; saveData(); };
            break;
        case "button":
            var btn = document.createElement("button");
            var viewName = item.viewName ? eval(item.viewName) : item.name;
            btn.textContent = viewName;
            if (item.style) {
                if (item.style.layout_flexBasisPercent >= 0) btn.style.width = (item.style.layout_flexBasisPercent * 100) + "%";
            }
            btn.onclick = function() {
                if (item.action) {
                    if (item.action.startsWith("http")) { window.open(item.action); }
                    else if (item.action.indexOf("(") >= 0) { try { eval(item.action); } catch(e) { alert(e.message); } }
                    else { window.open(item.action); }
                }
            };
            div.appendChild(btn);
            form.appendChild(div);
            break;
    }
});

// JS 可调用的函数
function result() { return formData; }
function login() { if (typeof window._loginFn === 'function') { window._loginFn(); } else { java.onLogin(); } }
</script>
</body>
</html>
        """.trimIndent()
    }

    private fun buildSimpleLoginHtml(loginUrl: String): String {
        return """
<!DOCTYPE html>
<html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<style>body{font-family:sans-serif;padding:16px;background:#f5f5f5}input{width:100%;padding:12px;margin:8px 0;border:1px solid #ddd;border-radius:8px;font-size:16px}button{width:100%;padding:14px;border:none;border-radius:10px;background:#2196F3;color:#fff;font-size:16px;cursor:pointer}</style>
</head><body>
<h3>登录</h3>
<input type="text" id="username" placeholder="用户名">
<input type="password" id="password" placeholder="密码">
<button onclick="doLogin()">登录</button>
<script>
function doLogin() {
    var u = document.getElementById("username").value;
    var p = document.getElementById("password").value;
    java.setLoginInfo("username", u);
    java.setLoginInfo("password", p);
    java.onLogin();
}
</script>
</body></html>
        """.trimIndent()
    }

    private fun injectBridge(html: String): String {
        // 在 HTML 末尾注入 bridge 脚本
        val bridge = """<script>
if (!window.java) window.java = {};
var _saveKey = "loginData_${'$'}{location.host}";
try { var s = JSON.parse(localStorage.getItem(_saveKey)||"{}"); for(var k in s) { if(window.java.putString) window.java.putString(k, s[k]); } } catch(e){}
</script>"""
        return if (html.contains("</body>")) html.replace("</body>", bridge + "</body>") else html + bridge
    }

    /**
     * JS 桥接对象，注入到 WebView
     */
    inner class LoginJsBridge {
        @JavascriptInterface fun putString(key: String, value: String) { configProvider.setValue(sourceKey, key, value) }
        @JavascriptInterface fun getString(key: String): String = configProvider.getValue(sourceKey, key) ?: ""
        @JavascriptInterface fun onConfigChanged(json: String) { configProvider.setValue(sourceKey, "loginConfig", json) }
        @JavascriptInterface fun log(msg: String) { android.util.Log.d("LoginUi", msg) }
        @JavascriptInterface fun toast(msg: String) { runOnUiThread { Toast.makeText(this@LoginUiActivity, msg, Toast.LENGTH_SHORT).show() } }
        @JavascriptInterface fun ajax(url: String): String {
            return try {
                val client = okhttp3.OkHttpClient()
                val request = okhttp3.Request.Builder().url(url).build()
                client.newCall(request).execute().body?.string() ?: ""
            } catch (_: Exception) { "" }
        }
        @JavascriptInterface fun upLoginData() { runOnUiThread { webView.evaluateJavascript("saveData()", null) } }
        @JavascriptInterface fun onLogin() {
            // 登录按钮点击后，从 CookieManager 同步 Cookie
            val cookies = CookieManager.getInstance().getCookie(sourceKey)
            if (cookies != null) configProvider.setCookie(sourceKey, cookies)
            runOnUiThread { Toast.makeText(this@LoginUiActivity, "登录信息已保存", Toast.LENGTH_SHORT).show() }
        }
        @JavascriptInterface fun open(url: String) {
            runOnUiThread { webView.loadUrl(url) }
        }
    }

    override fun onDestroy() {
        // 同步 WebView Cookie 到配置
        val cookies = CookieManager.getInstance().getCookie(sourceKey)
        if (cookies != null) configProvider.setCookie(sourceKey, cookies)
        webView.destroy()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_SOURCE_KEY = "source_key"
        const val EXTRA_LOGIN_UI = "login_ui"
        const val EXTRA_LOGIN_URL = "login_url"

        fun start(context: Context, source: BookSource) {
            val intent = Intent(context, LoginUiActivity::class.java).apply {
                putExtra(EXTRA_SOURCE_KEY, source.sourceKey)
                putExtra(EXTRA_LOGIN_UI, source.loginUi)
                putExtra(EXTRA_LOGIN_URL, source.loginUrl)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}