package io.legado.lnr.engine.model

/**
 * 搜索结果项 / 书籍摘要
 */
data class SearchBook(
    var bookUrl: String = "",
    var name: String = "",
    var author: String = "",
    var coverUrl: String = "",
    var intro: String = "",
    var kind: String = "",
    var wordCount: String = "",
    var lastChapter: String = "",
    var variable: String = "",
)

/**
 * 书籍详情
 */
data class Book(
    var bookUrl: String = "",
    var name: String = "",
    var author: String = "",
    var coverUrl: String = "",
    var intro: String = "",
    var kind: String = "",
    var wordCount: String = "",
    var lastChapter: String = "",
    var tocUrl: String = "",
    var variable: String = "",
    var type: Int = 0,
)

/**
 * 章节信息
 */
data class BookChapter(
    var url: String = "",
    var title: String = "",
    var volumeName: String = "",
    var isVip: Boolean = false,
    var isPay: Boolean = false,
    var index: Int = 0,
    var variable: String = "",
    var tag: String = "",
)
