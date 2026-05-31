package io.legado.lnr.bridge

import io.nightfish.lightnovelreader.api.book.*
import io.nightfish.lightnovelreader.api.content.builder.ContentBuilder
import io.nightfish.lightnovelreader.api.content.component.ImageComponentData
import io.nightfish.lightnovelreader.api.content.component.SimpleTextComponentData
import io.nightfish.lightnovelreader.api.web.WebBookDataSource
import io.nightfish.lightnovelreader.api.web.explore.ExploreExpandedPageDataSource
import io.nightfish.lightnovelreader.api.web.explore.ExplorePageProvider
import io.nightfish.lightnovelreader.api.web.explore.ExploreTapPageDataSource
import io.nightfish.lightnovelreader.api.web.search.SearchProvider
import io.nightfish.lightnovelreader.api.web.search.SearchResult
import io.nightfish.lightnovelreader.api.web.search.SearchType
import io.nightfish.lightnovelreader.api.util.LocalString
import io.nightfish.lightnovelreader.api.explore.ExploreBooksRow
import io.nightfish.lightnovelreader.api.explore.ExploreDisplayBook
import io.nightfish.lightnovelreader.api.util.Cache
import android.net.Uri
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import io.legado.lnr.engine.model.BookSource
import io.legado.lnr.engine.model.SearchBook
import io.legado.lnr.engine.model.BookChapter

/**
 * Legado → LNR 桥接数据源。
 * 实现 LNR 的 WebBookDataSource 接口，内部调用 LegadoEngine 完成实际工作。
 */
class LegadoWebBookDataSource(
    private val bookSource: BookSource,
    private val engine: LegadoEngine,
    private val configProvider: ConfigProvider,
) : WebBookDataSource {

    override val id: Int = bookSource.sourceKey.hashCode()

    override suspend fun isOffLine(): Boolean = false
    override val offLine: Boolean = false
    override val isOffLineFlow: StateFlow<Boolean> = MutableStateFlow(false)
    override val cache: Cache? = null

    // ============ 搜索 ============

    override val searchProvider: SearchProvider = object : SearchProvider {
        override val searchTypes: List<SearchType> = listOf(
            SearchType("default", LocalString("默认"), LocalString("输入关键词搜索"))
        )

        override fun search(searchType: SearchType, keyword: String): Flow<SearchResult> = flow {
            try {
                val books = engine.search(bookSource, keyword, 1)
                for (book in books) {
                    emit(SearchResult.MultipleBook(toBookInformation(book)))
                }
                emit(SearchResult.End())
            } catch (e: Exception) {
                emit(SearchResult.Error(e))
            }
        }
    }

    // ============ 探索页 ============

    override val explorePageProvider: ExplorePageProvider =
        object : ExplorePageProvider.DefaultExplorePageProvider {
            override val explorePageIdList: List<String> =
                if (bookSource.exploreUrl.isNotBlank()) listOf("main") else emptyList()

            override val exploreTapPageDataSourceMap: Map<String, ExploreTapPageDataSource> =
                if (bookSource.exploreUrl.isNotBlank()) {
                    mapOf("main" to LegadoExploreTapDataSource(bookSource, engine))
                } else emptyMap()

            override val exploreExpandedPageDataSourceMap: Map<String, ExploreExpandedPageDataSource> = emptyMap()
        }

    // ============ 书籍详情 ============

    override suspend fun getBookInformation(id: String): BookInformation = withContext(Dispatchers.IO) {
        try {
            val book = engine.getBookInfo(bookSource, id)
            toBookInformation(book)
        } catch (e: Exception) {
            BookInformation.empty(id)
        }
    }

    // ============ 章节目录 ============

    override suspend fun getBookVolumes(id: String): BookVolumes = withContext(Dispatchers.IO) {
        try {
            val chapters = engine.getChapterList(bookSource, id)
            if (chapters.isEmpty()) return@withContext BookVolumes.empty(id)

            // 按卷名分组
            val grouped = chapters.groupBy { it.volumeName.ifBlank { "默认卷" } }
            val volumes = grouped.map { (volumeName, chapterList) ->
                Volume(
                    volumeId = "${id}_$volumeName",
                    volumeTitle = volumeName,
                    chapters = chapterList.map { ch ->
                        ChapterInformation(
                            id = ch.url,
                            title = ch.title,
                        )
                    }
                )
            }
            BookVolumes(id, volumes)
        } catch (e: Exception) {
            BookVolumes.empty(id)
        }
    }

    // ============ 章节内容 ============

    override suspend fun getChapterContent(chapterId: String, bookId: String): ChapterContent =
        withContext(Dispatchers.IO) {
            try {
                val (title, contentText) = engine.getContent(bookSource, chapterId)
                if (contentText.isBlank()) return@withContext ChapterContent.empty(chapterId)

                // 将 Legado 正文转换为 LNR 组件格式
                val builder = ContentBuilder()
                val lines = contentText.split("\n")
                for (line in lines) {
                    val trimmed = line.trim()
                    if (trimmed.isBlank()) continue
                    // 检测图片
                    val imgMatch = Regex("""<img\s+src\s*=\s*["']([^"']+)["']""").find(trimmed)
                    if (imgMatch != null) {
                        builder.component(ImageComponentData(Uri.parse(imgMatch.groupValues[1])))
                    } else {
                        // 处理 HTML 标签 - 简单去除
                        val cleanText = trimmed
                            .replace(Regex("<[^>]+>"), "")
                            .replace("&nbsp;", " ")
                            .replace("&lt;", "<")
                            .replace("&gt;", ">")
                            .replace("&amp;", "&")
                        if (cleanText.isNotBlank()) {
                            builder.component(SimpleTextComponentData(cleanText))
                        }
                    }
                }

                MutableChapterContent(
                    id = chapterId,
                    title = title,
                    content = builder.build(),
                )
            } catch (e: Exception) {
                ChapterContent.empty(chapterId)
            }
        }

    // ============ 工具方法 ============

    private fun toBookInformation(book: SearchBook): BookInformation {
        return MutableBookInformation(
            id = book.bookUrl,
            title = book.name,
            subtitle = book.kind,
            coverUrl = if (book.coverUrl.isNotBlank()) Uri.parse(book.coverUrl) else Uri.EMPTY,
            author = book.author,
            description = book.intro,
            tags = book.kind.split(",", "/", "|", " ").filter { it.isNotBlank() },
            publishingHouse = "",
            wordCount = WordCount(book.wordCount.toIntOrNull() ?: 0),
            lastUpdated = LocalDateTime.now(),
            isComplete = false,
        )
    }
}

/**
 * Legado 发现页卡片数据源
 */
class LegadoExploreTapDataSource(
    private val bookSource: BookSource,
    private val engine: LegadoEngine,
) : ExploreTapPageDataSource {
    override val title: String = bookSource.bookSourceName.ifBlank { "发现" }

    override fun getRowsFlow(): Flow<List<ExploreBooksRow>> = flow {
        try {
            val books = engine.explore(bookSource, bookSource.exploreUrl, 1)
            if (books.isNotEmpty()) {
                val displayBooks = books.map { book ->
                    ExploreDisplayBook(
                        id = book.bookUrl,
                        title = book.name,
                        coverUri = if (book.coverUrl.isNotBlank()) Uri.parse(book.coverUrl) else Uri.EMPTY,
                        author = book.author,
                    )
                }
                emit(listOf(ExploreBooksRow("推荐", displayBooks)))
            }
        } catch (_: Exception) {}
    }
}
