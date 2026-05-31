package io.legado.lnr.engine.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/**
 * Legado 书源 JSON 完整映射。
 * 使用 kotlinx.serialization，无需额外 Gson 依赖。
 */
@Serializable
data class BookSource(
    @SerialName("bookSourceName") var bookSourceName: String = "",
    @SerialName("bookSourceUrl") var bookSourceUrl: String = "",
    @SerialName("bookSourceGroup") var bookSourceGroup: String = "",
    @SerialName("bookSourceType") var bookSourceType: Int = 0,
    @SerialName("bookSourceComment") var bookSourceComment: String = "",
    @SerialName("bookUrlPattern") var bookUrlPattern: String = "",
    @SerialName("customOrder") var customOrder: Int = 0,
    @SerialName("enabled") var enabled: Boolean = true,
    @SerialName("enabledExplore") var enabledExplore: Boolean = true,
    @SerialName("enabledCookieJar") var enabledCookieJar: Boolean = false,
    @SerialName("concurrentRate") var concurrentRate: String = "",
    @SerialName("header") var header: String = "",
    @SerialName("loginUrl") var loginUrl: String = "",
    @SerialName("loginUi") var loginUi: String = "",
    @SerialName("loginCheckJs") var loginCheckJs: String = "",
    @SerialName("weight") var weight: Int = 0,
    @SerialName("customButton") var customButton: Boolean = false,
    @SerialName("jsLib") var jsLib: String = "",
    @SerialName("searchUrl") var searchUrl: String = "",
    @SerialName("ruleSearch") var ruleSearch: RuleSearch = RuleSearch(),
    @SerialName("exploreUrl") var exploreUrl: String = "",
    @SerialName("ruleExplore") var ruleExplore: RuleExplore = RuleExplore(),
    @SerialName("ruleBookInfo") var ruleBookInfo: RuleBookInfo = RuleBookInfo(),
    @SerialName("ruleToc") var ruleToc: RuleToc = RuleToc(),
    @SerialName("ruleContent") var ruleContent: RuleContent = RuleContent(),
    @SerialName("replaceRegex") var replaceRegex: String = "",
    @SerialName("imageStyle") var imageStyle: String = "",
    @SerialName("payAction") var payAction: String = "",
    @SerialName("bookSourceRegex") var bookSourceRegex: String = "",
    @SerialName("lastUpdateTime") var lastUpdateTime: Long = 0,
    @SerialName("respondTime") var respondTime: Long = 180000L,
    @SerialName("eventListener") var eventListener: Boolean = false,
) {
    val sourceKey: String get() = bookSourceUrl.ifEmpty { bookSourceName }

    companion object {
        private val json = Json { ignoreUnknownKeys = true; isLenient = true }

        fun fromJson(jsonStr: String): BookSource? = try {
            json.decodeFromString<BookSource>(jsonStr)
        } catch (_: Exception) { null }

        fun fromJsonArray(jsonStr: String): List<BookSource> = try {
            json.decodeFromString<List<BookSource>>(jsonStr)
        } catch (_: Exception) { emptyList() }
    }
}

@Serializable
data class RuleSearch(
    var bookList: String = "", var name: String = "", var author: String = "",
    var coverUrl: String = "", var intro: String = "", var kind: String = "",
    var wordCount: String = "", var lastChapter: String = "", var bookUrl: String = "",
)

@Serializable
data class RuleExplore(
    var bookList: String = "", var name: String = "", var author: String = "",
    var coverUrl: String = "", var intro: String = "", var kind: String = "",
    var wordCount: String = "", var lastChapter: String = "", var bookUrl: String = "",
)

@Serializable
data class RuleBookInfo(
    var init: String = "", var name: String = "", var author: String = "",
    var coverUrl: String = "", var intro: String = "", var kind: String = "",
    var wordCount: String = "", var lastChapter: String = "", var updateTime: String = "",
    var bookUrl: String = "", var downloadUrls: String = "", var tocUrl: String = "",
)

@Serializable
data class RuleToc(
    var chapterList: String = "", var chapterName: String = "", var chapterUrl: String = "",
    var isVolume: String = "", var updateTime: String = "", var nextTocUrl: String = "",
)

@Serializable
data class RuleContent(
    var content: String = "", var title: String = "", var isVip: String = "",
    var isPay: String = "", var replaceRegex: String = "", var imageStyle: String = "",
    var sourceRegex: String = "", var nextContentUrl: String = "",
)
