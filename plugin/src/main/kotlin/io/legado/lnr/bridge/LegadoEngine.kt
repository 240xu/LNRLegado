package io.legado.lnr.bridge

import io.legado.lnr.engine.analyzer.AnalyzeRule
import io.legado.lnr.engine.analyzer.AnalyzeUrl
import io.legado.lnr.engine.model.*
import io.legado.lnr.engine.rhino.CacheManager
import io.legado.lnr.engine.rhino.JsExtensions
import io.legado.lnr.engine.rhino.RhinoScriptEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Legado 书源执行引擎。
 * 协调规则解析、网络请求、数据转换。
 * 集成被动唤起（loginCheckJs 检测）。
 */
class LegadoEngine(
    private val configProvider: ConfigProvider,
    private var logger: Logger = DefaultLogger(),
    private var loginUiCallback: LoginUiCallback? = null,
) {
    val cacheManager = CacheManager()
    private val client: OkHttpClient = buildClient()
    val jsExtensions: JsExtensions = JsExtensions(client, cacheManager).also {
        it.setLogger { tag, msg -> logger.d(tag, msg) }
    }

    private fun buildClient(): OkHttpClient {
        return OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .cookieJar(CookieJarImpl(configProvider))
            .build()
    }

    fun setLogger(l: Logger) { logger = l }
    fun setLoginUiCallback(cb: LoginUiCallback?) { loginUiCallback = cb }

    // ============ 搜索 ============
    suspend fun search(source: BookSource, keyword: String, page: Int = 1): List<SearchBook> = withContext(Dispatchers.IO) {
        try {
            val analyzeUrl = AnalyzeUrl(ruleUrl = source.searchUrl, key = keyword, page = page, baseUrl = source.bookSourceUrl, source = source, jsExtensions = jsExtensions, client = client)
            val response = analyzeUrl.execute()
            // loginCheckJs 检测（被动唤起）
            if (checkLogin(source, response.body(), response.code())) return@withContext emptyList()
            if (!response.isSuccessful()) return@withContext emptyList()
            analyzeBookList(source, response.body(), response.url(), isSearch = true)
        } catch (e: Exception) { logger.e("LegadoEngine", "搜索失败", e); emptyList() }
    }

    // ============ 发现 ============
    suspend fun explore(source: BookSource, url: String, page: Int = 1): List<SearchBook> = withContext(Dispatchers.IO) {
        try {
            val analyzeUrl = AnalyzeUrl(ruleUrl = url, page = page, baseUrl = source.bookSourceUrl, source = source, jsExtensions = jsExtensions, client = client)
            val response = analyzeUrl.execute()
            if (checkLogin(source, response.body(), response.code())) return@withContext emptyList()
            if (!response.isSuccessful()) return@withContext emptyList()
            analyzeBookList(source, response.body(), response.url(), isSearch = false)
        } catch (e: Exception) { logger.e("LegadoEngine", "发现页失败", e); emptyList() }
    }

    // ============ 书籍详情 ============
    suspend fun getBookInfo(source: BookSource, bookUrl: String): SearchBook = withContext(Dispatchers.IO) {
        try {
            val analyzeUrl = AnalyzeUrl(ruleUrl = bookUrl, baseUrl = source.bookSourceUrl, source = source, jsExtensions = jsExtensions, client = client)
            val response = analyzeUrl.execute()
            if (checkLogin(source, response.body(), response.code())) return@withContext SearchBook()
            val body = response.body()
            val rule = AnalyzeRule(source, jsExtensions, client)
            rule.setContent(body, response.url())
            SearchBook(bookUrl = bookUrl, name = rule.getString(source.ruleBookInfo.name.ifBlank { source.ruleSearch.name }), author = rule.getString(source.ruleBookInfo.author.ifBlank { source.ruleSearch.author }), coverUrl = rule.getString(source.ruleBookInfo.coverUrl.ifBlank { source.ruleSearch.coverUrl }, isUrl = true), intro = rule.getString(source.ruleBookInfo.intro.ifBlank { source.ruleSearch.intro }), kind = rule.getString(source.ruleBookInfo.kind), lastChapter = rule.getString(source.ruleBookInfo.lastChapter), wordCount = rule.getString(source.ruleBookInfo.wordCount))
        } catch (e: Exception) { logger.e("LegadoEngine", "获取详情失败", e); SearchBook(bookUrl = bookUrl) }
    }

    // ============ 目录 ============
    suspend fun getChapterList(source: BookSource, bookUrl: String): List<BookChapter> = withContext(Dispatchers.IO) {
        try {
            val analyzeUrl = AnalyzeUrl(ruleUrl = bookUrl, baseUrl = source.bookSourceUrl, source = source, jsExtensions = jsExtensions, client = client)
            val response = analyzeUrl.execute()
            if (checkLogin(source, response.body(), response.code())) return@withContext emptyList()
            val body = response.body()
            val rule = AnalyzeRule(source, jsExtensions, client)
            rule.setContent(body, response.url())
            val tocRule = source.ruleToc
            val chapters = mutableListOf<BookChapter>()
            val elements = rule.getElements(tocRule.chapterList)
            for ((index, element) in elements.withIndex()) {
                val chapterRule = AnalyzeRule(source, jsExtensions, client)
                chapterRule.setContent(element, response.url())
                val name = chapterRule.getString(tocRule.chapterName)
                val url = chapterRule.getString(tocRule.chapterUrl, isUrl = true)
                val volumeName = chapterRule.getString(tocRule.updateTime)
                if (url.isNotBlank()) chapters.add(BookChapter(url = url, title = name, volumeName = volumeName, index = index))
            }
            chapters
        } catch (e: Exception) { logger.e("LegadoEngine", "获取目录失败", e); emptyList() }
    }

    // ============ 正文 ============
    suspend fun getContent(source: BookSource, chapterUrl: String): Pair<String, String> = withContext(Dispatchers.IO) {
        try {
            val analyzeUrl = AnalyzeUrl(ruleUrl = chapterUrl, baseUrl = source.bookSourceUrl, source = source, jsExtensions = jsExtensions, client = client)
            val response = analyzeUrl.execute()
            if (checkLogin(source, response.body(), response.code())) return@withContext Pair("", "")
            val body = response.body()
            val contentRule = source.ruleContent
            val rule = AnalyzeRule(source, jsExtensions, client)
            rule.setContent(body, response.url())
            val title = if (contentRule.title.isNotBlank()) rule.getString(contentRule.title) else ""
            var content = rule.getString(contentRule.content)
            if (contentRule.replaceRegex.isNotBlank()) content = applyReplaceRegex(content, contentRule.replaceRegex)
            if (source.replaceRegex.isNotBlank()) content = applyReplaceRegex(content, source.replaceRegex)
            Pair(title, content)
        } catch (e: Exception) { logger.e("LegadoEngine", "获取正文失败", e); Pair("", "") }
    }

    // ============ loginCheckJs 被动唤起检测 ============
    private fun checkLogin(source: BookSource, body: String, code: Int): Boolean {
        val checkJs = source.loginCheckJs
        if (checkJs.isBlank()) return false
        try {
            val engine = RhinoScriptEngine(jsExtensions, source.jsLib)
            engine.initScope(source)
            val bindings = mapOf("result" to body, "code" to code)
            val result = engine.evalAsString(checkJs, bindings)
            // 如果 loginCheckJs 返回 true 或非空字符串，表示需要登录
            if (result == "true" || (result.isNotBlank() && result != "false" && result != "0")) {
                logger.i("LegadoEngine", "loginCheckJs 检测到需要登录: ${source.sourceKey}")
                if (source.loginUi.isNotBlank() || source.loginUrl.isNotBlank()) {
                    loginUiCallback?.onLoginRequired(source.sourceKey, source.loginUi, source.loginUrl)
                }
                return true
            }
        } catch (e: Exception) {
            // loginCheckJs 执行异常也视为需要登录
            logger.w("LegadoEngine", "loginCheckJs 执行异常: ${e.message}")
            if (source.loginUi.isNotBlank() || source.loginUrl.isNotBlank()) {
                loginUiCallback?.onLoginRequired(source.sourceKey, source.loginUi, source.loginUrl)
            }
            return true
        }
        return false
    }

    // ============ 工具方法 ============
    private fun analyzeBookList(source: BookSource, body: String, baseUrl: String, isSearch: Boolean): List<SearchBook> {
        val ruleDataBookList: String; val ruleDataName: String; val ruleDataAuthor: String
        val ruleDataCoverUrl: String; val ruleDataIntro: String; val ruleDataKind: String
        val ruleDataWordCount: String; val ruleDataLastChapter: String; val ruleDataBookUrl: String
        if (isSearch) {
            ruleDataBookList = source.ruleSearch.bookList; ruleDataName = source.ruleSearch.name; ruleDataAuthor = source.ruleSearch.author
            ruleDataCoverUrl = source.ruleSearch.coverUrl; ruleDataIntro = source.ruleSearch.intro; ruleDataKind = source.ruleSearch.kind
            ruleDataWordCount = source.ruleSearch.wordCount; ruleDataLastChapter = source.ruleSearch.lastChapter; ruleDataBookUrl = source.ruleSearch.bookUrl
        } else {
            ruleDataBookList = source.ruleExplore.bookList; ruleDataName = source.ruleExplore.name; ruleDataAuthor = source.ruleExplore.author
            ruleDataCoverUrl = source.ruleExplore.coverUrl; ruleDataIntro = source.ruleExplore.intro; ruleDataKind = source.ruleExplore.kind
            ruleDataWordCount = source.ruleExplore.wordCount; ruleDataLastChapter = source.ruleExplore.lastChapter; ruleDataBookUrl = source.ruleExplore.bookUrl
        }
        if (ruleDataBookList.isBlank()) return emptyList()
        val rule = AnalyzeRule(source, jsExtensions, client)
        rule.setContent(body, baseUrl)
        val elements = rule.getElements(ruleDataBookList)
        val books = mutableListOf<SearchBook>()
        for (element in elements) {
            val itemRule = AnalyzeRule(source, jsExtensions, client)
            itemRule.setContent(element, baseUrl)
            val name = itemRule.getString(ruleDataName)
            if (name.isBlank()) continue
            val bookUrl = itemRule.getString(ruleDataBookUrl, isUrl = true)
            books.add(SearchBook(bookUrl = bookUrl, name = name, author = itemRule.getString(ruleDataAuthor), coverUrl = itemRule.getString(ruleDataCoverUrl, isUrl = true), intro = itemRule.getString(ruleDataIntro), kind = itemRule.getString(ruleDataKind), wordCount = itemRule.getString(ruleDataWordCount), lastChapter = itemRule.getString(ruleDataLastChapter)))
        }
        return books
    }

    private fun applyReplaceRegex(content: String, replaceRules: String): String {
        var result = content
        for (rule in replaceRules.split("\n")) {
            if (rule.isBlank()) continue
            val parts = rule.split("##", limit = 2)
            if (parts.size == 2) try { result = result.replace(Regex(parts[0], RegexOption.DOT_MATCHES_ALL), parts[1]) } catch (_: Exception) {}
        }
        return result
    }
}

class CookieJarImpl(private val configProvider: ConfigProvider) : okhttp3.CookieJar {
    private val store = mutableMapOf<String, MutableList<okhttp3.Cookie>>()
    override fun saveFromResponse(url: okhttp3.HttpUrl, cookies: List<okhttp3.Cookie>) { store.getOrPut(url.host) { mutableListOf() }.addAll(cookies) }
    override fun loadForRequest(url: okhttp3.HttpUrl): List<okhttp3.Cookie> = store[url.host] ?: emptyList()
}