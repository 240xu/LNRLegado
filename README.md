# Legado LNR Plugin

**将 lyc486 版 Legado 的 JSON 书源桥接到 LightNovelReader (LNR)**

本项目是一个 LNR 插件，使 LNR 安装后能够直接使用 Legado 格式的 JSON 书源。  
衍生自 [lyc486 版 Legado](https://gitee.com/lyc486/legado)，遵循 GPL-3.0 许可证。

## 项目结构

```
legado-lnr-plugin/
├── build.gradle.kts                 # 根构建脚本
├── settings.gradle.kts              # Gradle 设置
├── gradle.properties                # Gradle 属性
├── gradle/
│   ├── libs.versions.toml           # 版本目录
│   └── wrapper/                     # Gradle Wrapper
├── plugin/
│   ├── build.gradle.kts             # 插件模块构建脚本
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── kotlin/io/legado/lnr/
│       │   ├── engine/              # Legado 规则引擎（裁剪移植）
│       │   │   ├── model/           # 数据模型
│       │   │   │   ├── BookSource.kt    # 书源 JSON 映射
│       │   │   │   └── BookData.kt      # SearchBook/Book/BookChapter
│       │   │   ├── analyzer/        # 规则解析器
│       │   │   │   ├── AnalyzeRule.kt   # 规则总调度器
│       │   │   │   ├── AnalyzeUrl.kt    # URL 构建与请求执行
│       │   │   │   ├── RuleAnalyzer.kt  # 规则字符串切分
│       │   │   │   ├── AnalyzeByJSoup.kt    # CSS 选择器
│       │   │   │   ├── AnalyzeByXPath.kt    # XPath 查询
│       │   │   │   ├── AnalyzeByJSonPath.kt # JSONPath 提取
│       │   │   │   └── AnalyzeByRegex.kt    # 正则匹配
│       │   │   └── rhino/           # Rhino JS 引擎
│       │   │       ├── RhinoScriptEngine.kt # JS 沙箱
│       │   │       └── JsExtensions.kt      # java.* API
│       │   ├── bridge/              # 桥接中间件
│       │   │   ├── LegadoEngine.kt          # 书源执行引擎
│       │   │   ├── LegadoWebBookDataSource.kt # LNR WebBookDataSource 实现
│       │   │   └── ConfigProvider.kt        # 配置持久化（按书源隔离）
│       │   ├── ui/                  # UI 组件
│       │   │   └── LoginUiActivity.kt       # loginUi WebView 面板
│       │   └── plugin/              # 插件入口
│       │       ├── LegadoPlugin.kt          # 插件主类
│       │       └── PluginDiscoveryReceiver.kt
│       └── res/values/
│           └── strings.xml
├── test-sources/                    # 调试用书源 JSON
│   ├── tomato-novel.json
│   ├── tomato-sauce.json
│   └── tomato-aggregate.json
├── 请务必熟读此文档.md              # 项目需求文档
└── Legado官方文档.md                # Legado 规则帮助文档
```

## 架构说明

### 三层架构

1. **引擎层** (`engine/`) — 移植自 Legado 的纯逻辑代码
   - `model/` — 书源 JSON 数据模型，字段名与 Legado 原始格式严格一致
   - `analyzer/` — 规则解析器，支持 CSS、XPath、JSONPath、Regex、JavaScript
   - `rhino/` — Rhino JS 引擎及安全沙箱，暴露 `java.*` API

2. **桥接层** (`bridge/`) — 连接 Legado 引擎与 LNR API
   - `LegadoEngine` — 协调规则解析、网络请求、数据转换
   - `LegadoWebBookDataSource` — 实现 LNR 的 `WebBookDataSource` 接口
   - `ConfigProvider` — 以"书源标识+配置项名"为键的隔离持久化

3. **插件层** (`plugin/` + `ui/`) — LNR 插件入口和 UI
   - `LegadoPlugin` — 插件主类，提供书源导入和管理界面
   - `LoginUiActivity` — loginUi WebView 面板，支持双重唤起

### 桥接映射表

| Legado 操作 | LNR 接口 |
|---|---|
| 搜索 (`searchUrl` + `ruleSearch`) | `SearchProvider.search()` |
| 发现页 (`exploreUrl` + `ruleExplore`) | `ExploreTapPageDataSource.getRowsFlow()` |
| 书籍详情 (`ruleBookInfo`) | `WebBookDataSource.getBookInformation()` |
| 章节目录 (`ruleToc`) | `WebBookDataSource.getBookVolumes()` |
| 正文内容 (`ruleContent`) | `WebBookDataSource.getChapterContent()` |
| loginUi 面板 | `LoginUiActivity` (WebView) |
| `java.*` JS API | `JsExtensions` |

### loginUi 双重唤起

- **被动唤起**：引擎检测到需要登录时（loginCheckJs 返回异常），自动触发
- **主动唤起**：用户在插件设置页面点击"设置"按钮
- 两种方式共用 `LoginUiActivity`，通过 WebView 渲染 loginUi HTML/JS

## 构建

```bash
# 确保 ANDROID_HOME 已设置
./gradlew :plugin:assembleDebug

# 产物位于 plugin/build/outputs/apk/debug/*.apk.lnrp
```

## 测试

1. 构建插件 APK（`.lnrp` 文件）
2. 在 LNR 中安装插件
3. 在插件页面粘贴 `test-sources/` 中的 JSON 书源
4. 测试搜索、发现、目录、正文功能

## 依赖

- OkHttp 5.3.2
- Jsoup 1.22.1
- Rhino 1.7.15
- JsonPath 2.9.0
- LNR API 0.4-SNAPSHOT

## 许可证

GPL-3.0 — 衍生自 [lyc486 版 Legado](https://gitee.com/lyc486/legado)
