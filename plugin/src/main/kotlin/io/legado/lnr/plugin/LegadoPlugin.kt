package io.legado.lnr.plugin

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.legado.lnr.bridge.*
import io.legado.lnr.engine.model.BookSource
import io.legado.lnr.ui.LoginUiActivity
import io.nightfish.lightnovelreader.api.plugin.LightNovelReaderPlugin
import io.nightfish.lightnovelreader.api.plugin.Plugin
import io.nightfish.lightnovelreader.api.ui.components.SettingsClickableEntry
import io.nightfish.lightnovelreader.api.userdata.UserDataRepositoryApi
import io.nightfish.lightnovelreader.api.web.WebBookDataSourceManagerApi
import io.nightfish.lightnovelreader.api.web.WebDataSourceItem

/**
 * Legado LNR 插件入口。
 * 1. 加载 Legado JSON 书源并注册为 LNR 数据源
 * 2. 提供书源管理界面（导入、设置、loginUi 入口）
 * 3. 集成被动唤起（loginCheckJs 检测时自动打开面板）
 */
@Suppress("unused")
@Plugin(
    version = 1,
    name = "Legado Book Source Bridge",
    versionName = "1.0.0",
    author = "Legado LNR Bridge",
    description = "使 LNR 能够使用 Legado (lyc486 版) 的 JSON 书源。支持全部规则类型、loginUi 面板、被动唤起。",
    updateUrl = "",
    apiVersion = 2,
)
class LegadoPlugin(
    private val webBookDataSourceManagerApi: WebBookDataSourceManagerApi,
    private val userDataRepositoryApi: UserDataRepositoryApi,
) : LightNovelReaderPlugin {

    private lateinit var configProvider: ConfigProvider
    private lateinit var engine: LegadoEngine
    private val loadedSources = mutableStateListOf<BookSource>()

    override fun onLoad() {
        Log.i("LegadoPlugin", "Legado 插件加载中...")
        val context = webBookDataSourceManagerApi as? android.content.Context ?: return
        configProvider = ConfigProvider(context)
        engine = LegadoEngine(configProvider).also {
            // 设置 Logger
            it.setLogger(object : Logger {
                override fun d(tag: String, msg: String) { Log.d(tag, msg) }
                override fun i(tag: String, msg: String) { Log.i(tag, msg) }
                override fun w(tag: String, msg: String) { Log.w(tag, msg) }
                override fun e(tag: String, msg: String, throwable: Throwable?) { if (throwable != null) Log.e(tag, msg, throwable) else Log.e(tag, msg) }
            })
            // 设置被动唤起回调
            it.setLoginUiCallback(object : LoginUiCallback {
                override fun onLoginRequired(sourceKey: String, loginUi: String, loginUrl: String) {
                    val source = loadedSources.find { it.sourceKey == sourceKey }
                    if (source != null) {
                        Log.i("LegadoPlugin", "被动唤起: 打开书源面板 $sourceKey")
                        LoginUiActivity.start(context, source)
                    }
                }
                override fun onSourceSettingRequired(sourceKey: String, loginUi: String, loginUrl: String) {
                    val source = loadedSources.find { it.sourceKey == sourceKey }
                    if (source != null) LoginUiActivity.start(context, source)
                }
            })
        }
        Log.i("LegadoPlugin", "Legado 插件已加载")
    }

    override fun onUnload() { Log.i("LegadoPlugin", "Legado 插件已卸载") }

    /**
     * 导入书源 JSON 并注册为 LNR 数据源
     */
    fun importBookSources(json: String): Int {
        val sources = BookSource.fromJsonArray(json)
        var count = 0
        for (source in sources) {
            if (!source.enabled) continue
            if (source.searchUrl.isBlank() && source.exploreUrl.isBlank()) continue
            try {
                val dataSource = LegadoWebBookDataSource(source, engine, configProvider)
                val item = WebDataSourceItem(source.sourceKey.hashCode(), source.bookSourceName, "Legado")
                webBookDataSourceManagerApi.registerWebDataSource(dataSource, item)
                loadedSources.add(source)
                count++
                Log.i("LegadoPlugin", "已注册书源: ${source.bookSourceName}")
            } catch (e: Exception) {
                Log.e("LegadoPlugin", "注册书源失败: ${source.bookSourceName}", e)
            }
        }
        return count
    }

    fun openSourceLoginUi(sourceKey: String) {
        val source = loadedSources.find { it.sourceKey == sourceKey } ?: return
        val context = webBookDataSourceManagerApi as? android.content.Context ?: return
        LoginUiActivity.start(context, source)
    }

    @Composable
    override fun PageContent(paddingValues: PaddingValues) {
        var importText by remember { mutableStateOf("") }
        var showImport by remember { mutableStateOf(false) }
        var statusMsg by remember { mutableStateOf("") }

        Column(
            modifier = Modifier.padding(paddingValues).clip(RoundedCornerShape(16.dp)),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            // 导入书源
            SettingsClickableEntry(
                modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainer),
                title = "导入书源",
                description = if (statusMsg.isNotBlank()) statusMsg else "粘贴 Legado JSON 书源字符串，支持数组格式",
                onClick = { showImport = !showImport }
            )

            if (showImport) {
                Card(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        OutlinedTextField(value = importText, onValueChange = { importText = it }, label = { Text("粘贴书源 JSON") }, modifier = Modifier.fillMaxWidth(), minLines = 4, maxLines = 10)
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(onClick = {
                            if (importText.isNotBlank()) {
                                val count = importBookSources(importText)
                                statusMsg = "成功导入 $count 个书源"
                                importText = ""; showImport = false
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text("导入并注册") }
                    }
                }
            }

            // 书源列表
            SettingsClickableEntry(
                modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainer),
                title = "已加载书源",
                description = "${loadedSources.size} 个书源已加载",
                onClick = {}
            )

            LazyColumn(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(loadedSources) { source ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = source.bookSourceName, style = MaterialTheme.typography.bodyLarge)
                                Text(text = source.bookSourceGroup, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row {
                                if (source.loginUi.isNotBlank() || source.loginUrl.isNotBlank()) {
                                    TextButton(onClick = { openSourceLoginUi(source.sourceKey) }) { Text("设置") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}