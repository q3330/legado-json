# legado-json 功能目录、文件编号与长期偏好手册

> **新会话极速用法（最省额度）**：  
> 以后开新会话时，不需要打冗长的英文文件名，直接说编号即可，例如：  
> - `参考 legado-json/PROJECT_MAP.md，修改 2.1 AI聊天页 的悬浮按钮……`  
> - `参考 legado-json/PROJECT_MAP.md，优化 4.1 原生视频播放器 的……`  
> Agent 只需读取本文件即可 1 步精准定位源码，避免全仓库扫描。

---

## 零、长期偏好与开发约定（固化）

1. **目标测试设备与 SDK 基线**：
   - 测试设备：骁龙 8 Gen1 + 12GB LPDDR5X + 256GB UFS（`arm64-v8a`，支持 `dotprod + fp16 + i8mm`）。
   - SDK 与对齐基线：全 6 模块统一 **`minSdk = 33`（Android 13）** · **`compileSdk / targetSdk = 36`（Android 16）**；`useLegacyPackaging = false`，全部打包 `arm64-v8a` 原生 `.so` 100% 满足 **16 KB ELF + ZIP 对齐**。
   - Android 16 合规：已启用 `enableOnBackInvokedCallback="true"` 预测性返回、零废弃 API Edge-to-Edge、全量前台服务显式 FGS Type（`mediaPlayback` / `dataSync` / `specialUse`）、动态广播 `RECEIVER_NOT_EXPORTED` 与 `NotificationCompat.ProgressStyle` 实时进度通知。
2. **编译与安装脚本**：项目根目录提供交互式工具 `build-release.ps1`（支持双击打开数字菜单选择编译正式版/测试版/安装到设备，按 Enter 退出）。除非用户明确要求由 AI 执行编译或安装，否则代码修改完成后可提醒用户自行双击脚本编译，节省会话额度。
3. **依赖与兼容红线**：
   - `hutool-crypto` 保持 **`5.8.22`**（`5.8.48` 在 Android R8 下会触发 `ProviderFactory.createBouncyCastleProvider()` NPE 导致冷启动闪退）；`MD5Utils` 已直连 Android 原生 JCA `MessageDigest`。
   - `jsoup = 1.16.2`、`jsoupxpath`、`json-path`、`htmlunit-core-js` 升级前须通过黄金回归测试 `BookSourceEngineCompatibilityTest`。
   - 已彻底移除历史冗余与停更依赖：`llama.cpp` / `hymt_jni`（已回切至 `com.google.mlkit:translate:17.0.3` 离线兜底）、`onnxruntime-android`、`cronetlib`、`soundtouch-jni`、`renderscript-toolkit`、`desugar_jdk_libs`、`LiveEventBus`、`Splitties`。
4. **书源 / 订阅源默认请求头**：制作任何书源或订阅源时，默认优先使用 **Windows 桌面版 Chrome User-Agent**（应用默认静态 Chrome 136 UA），避免移动端页面阉割或反爬差异；对强反爬/JS 混淆站点优先采用内置 WebView 静默提取或参考内置 `book_source_creator` Skill。
5. **Git 安全红线**：未经明确指令，绝不执行 `git push` 或破坏性重置操作。
6. **沟通风格**：使用简洁中文、GitHub 风格 Markdown；引用文件时提供可点击路径链接。
7. **省额度与主动建议新开会话约定（防上下文爆炸）**：
   - 跨模块新需求、涉及千行级大文件重构，或当前会话已完成 2~3 个独立任务、累积大量文件读取时，AI 须**主动建议用户新开会话**（并在结束前同步更新本手册、附上一句可直接复制的新会话开场指令），避免单一会话上下文膨胀导致额度浪费与质量下降。
   - 同一任务未结束但上下文较长时，可提醒用户使用 `/compact` 压缩上下文；日常任务默认使用当前模型即可。
8. **文档随改同步约定**：每次完成功能修改、重构或新增文件后，同步更新本手册对应编号的「说明 / 核心文件」，并在文末「九、近期变更与文件索引」追加本次修改的文件路径与对应功能，使手册在日常使用中持续完善。
9. **本地真实浏览器实测技能（`ego-browser` v2.2.1）**：当需要排查书源/漫画/视频在真实浏览器与 App 内的加载差异、复现页面交互、抓包验证请求协议/Cookie/懒加载/并发队列行为时，优先调用已安装的 `ego-browser` 技能（`C:\Users\16693\.gemini\config\skills\ego-browser\SKILL.md`，需通过 `ego-browser nodejs` 在沙箱外运行 `.mjs` 脚本连接本地 Ego Lite 浏览器）。
10. **UI 复用与代码收口红线（严禁整块复制）**：
    - **先复用再扩展，禁止复制粘贴**：新增或修改页面、弹窗、工具栏、选择面板前，必须先检查现有公共组件；存在少量业务差异时优先通过参数、泛型或 Composable 插槽扩展共用组件，严禁在不同模块间直接复制整段 UI 代码。
    - **主页面根视图统一**：主界面各页面统一采用**单全屏 `ComposeView` 根视图**（如书架、发现、订阅），避免再拆分多层 XML + 嵌套子 `ComposeView` 造成弹窗坐标与材质对齐差异。
    - **现有可复用核心组件索引**：
      - 内容卡片 + 顶部下拉面板 / 分组分类选择面板 / 源选择弹窗：`ui/book/explore/ExploreContentCardComponents.kt`（`NgContentCardWithOverlayPanel`、`NgCategoryPickerPanel`、`NgSourcePickerDialog`）；
      - 内容区工具栏与视图切换弹窗：`ui/book/explore/ExploreShowScreen.kt`（`ExploreContentToolbar`、`ExploreLayoutModePopupButton`、`ExploreScrollToTopButton`）；
      - 管理页公共骨架（书源管理 / 订阅源管理 / 书架管理 / 规则管理 / 译文管理共用）：`ui/source/manage/`（`BaseSourceGroupManageDialog`、`SourceGroupManageSheet`、`SourceManageTopBar`、`SourceCheckTaskEntryBanner`、`SourceManageBottomDock`、`SourceManagePanelContainer`、`SourceFlatReorderableList`、`SourceDedupeTreeList`、`SourceGroupedList`、`SourceSectionHeaderCard`、`SourceManageRowSkeleton`、`SourceMiniTag`、`RuleManageTopBar`、`RuleManagePanelContainer`、`RuleManageBottomDock`、`SimpleRuleManageScreen`、`SourceCheckConfigDialog`、`SourceCheckUnderlinedField`、`SourceCheckCollapsibleHeader`、`SourceCheckOptionChip`）；
      - 源调试页公共骨架（书源调试 / 订阅源调试共用）：`ui/source/debug/SourceDebugComponents.kt`（`SourceDebugScaffold`、`SourceDebugTopBar`、`SourceDebugHelpCard`、`SourceDebugHelpSection`、`SourceDebugOptionSelectorDialog`、`SourceDebugTimeline`、`SourceDebugPhaseRow`）；
      - 发现 / 订阅主顶栏公共组件：`ui/main/MainSourceTopBar.kt`（`MainSourceTopBar`）；
      - 换源弹窗公共组件（书源换源 / 章节换源 / 封面换源共用）：`ui/book/changesource/ChangeSourceCommonUi.kt`、`ChangeSourceSettingsUi.kt`（`ChangeSourceResultRow`、`ChangeSourceActionMenu`、`ChangeSourceEmptyGroupHint`、`ChangeBookSourceLoadingIndicator`、`ChangeBookSourceDrawerProgress`、`ChangeSourceSettingsContent`、`ChangeSourceMoreMenu`）；
      - 规则在线导入与源导入抽屉公共组件：`ui/association/BaseOnlineImportDialog.kt`（`BaseOnlineImportDialog`、`OnlineImportUrlDialogContent`）、`ui/association/SourceImportDrawer.kt`（`SourceImportDrawer`、`SourceImportRowModel`、`SourceImportItemState`）；
      - 内置网页弹窗与面板：`ui/login/SourceVerifyBrowserView.kt`（`SourceVerifyBrowserPanel`、`SourceVerifyBrowserDialog`、`BookWebPageDialog`）；
      - 通用设计系统基础件：`ui/design/`（`NgGlassSurface`、`NgDialog`、`NgBottomDrawerSurface`、`NgExpandableActionMenu`）。
    - **已收口记录**：`6.1` 书源管理、`6.4` 订阅源管理、`1.2` 书架管理、`3.8` 译文管理、`7.2` 替换净化 / 字典规则 / TXT 目录规则管理页、规则网络导入弹窗、`8.4` 书源/订阅源导入抽屉、`5.1` 书籍/章节换源弹窗、`6.3 / 6.5` 书源/订阅源调试页、`1.3 / 1.4` 发现/订阅顶栏与 `6.1 / 6.4` 校验配置弹窗均已统一收口至公共组件复用。

---

## 一、主界面与核心入口（1.x）

| 编号 | 中文功能名 | 说明 | 核心文件（相对 `app/src/main/java/io/legado/app/`） |
|---|---|---|---|
| **1.1** | 主框架与底部导航 | 书架、发现、订阅、我的四栏切换，支持传统底栏、悬浮底栏、双滴融球、底边水滴四种同级样式，统一支持距屏幕底部距离、底栏透明度、自动隐藏（0秒/2秒/5秒）与隐藏后内容区距底距离调节 | `ui/main/MainActivity.kt`、`ui/main/LiquidDropletSwipeIndicatorView.kt` |
| **1.2** | 书架页 | 书籍列表、分组与书架管理（与发现页同构的单全屏 `ComposeView` 架构，支持全量连续滚动、内容区顶部回到顶部按钮及点击分组标题下拉切换分组；书架管理页顶栏、底栏、主容器与条目骨架复用 `ui/source/manage/`） | `ui/main/bookshelf/BaseBookshelfFragment.kt`、`ui/main/bookshelf/style1/BookshelfFragment1.kt`、`ui/main/bookshelf/style1/BookshelfScreen.kt`、`ui/main/bookshelf/style1/books/BookshelfBooksScreen.kt`、`ui/book/manage/` |
| **1.3** | 发现页 | 书源发现分类与列表浏览、内容区顶部回到顶部按钮；内置浏览器模式下右上角显示页面后退按钮并自动隐藏回到顶部按钮 | `ui/main/explore/ExploreFragment.kt`、`ui/main/explore/ExploreModernView.kt`、`ui/book/explore/ExploreShowScreen.kt` |
| **1.4** | 订阅主页 | RSS / 视频 / 网页订阅源入口列表；文章模式内容区顶部提供回到顶部按钮，网页类订阅源在内容区右上角动态显示页面后退按钮，内嵌 WebView 支持 `legado://` / `yuedu://` / `intent://` 一键导入书源与订阅源及自定义拦截/注入 JS | `ui/main/rss/RssFragment.kt`、`ui/main/rss/RssModernView.kt`、`ui/rss/article/RssArticlesScreen.kt` |
| **1.5** | 我的页面 | 设置总入口、主题、规则管理等 | `ui/main/my/MyFragment.kt` |
| **1.6** | AI 悬浮入口（宠物/球） | 全局悬浮 AI 宠物与按钮（含红黄绿状态环） | `ui/main/chatentry/AiChatPetView.kt`、`ui/main/AiChatButtonView.kt` |
| **1.7** | 桌面宠物管理 | 宠物皮肤安装、切换与管理 | `ui/pet/PetManagerActivity.kt`、`help/pet/` |

---

## 二、AI 助理与 AI 设置（2.x）

| 编号 | 中文功能名 | 说明 | 核心文件（相对 `app/src/main/java/io/legado/app/`） |
|---|---|---|---|
| **2.1** | AI 助理聊天页 | 聊天主界面、输入框、思考折叠框、MCP 工具调用 | `ui/config/AiChatActivity.kt` |
| **2.2** | AI 聊天引擎与工具循环 | OpenAI 兼容对话、流式输出、MCP 工具调用、上下文压缩 | `help/ai/AiChatClient.kt` |
| **2.3** | AI 设置总菜单 | 供应商、技能、悬浮入口、AI 净化、AI 助理、AI 听书、AI 翻译 | `ui/config/AiConfigMenuScreen.kt`、`ui/config/AiConfigMenuFragment.kt` |
| **2.4** | AI 设置子页调度 | 管理各 AI 设置子页面切换、模型选择器弹窗 | `ui/config/AiConfigFragment.kt` |
| **2.5** | AI 供应商与模型管理 | 远程 API 提供商列表、模型拉取与管理 | `help/ai/AiProviderStore.kt`、`help/ai/AiManager.kt`、`ui/config/AiProviderListScreen.kt`、`ui/config/AiProviderDetailScreen.kt` |
| **2.6** | AI 模型选择面板 | AI 助理 / 净化 / 听书 / 翻译通用的底部模型选择抽屉与能力过滤 | `ui/config/AiModelSelectionSheet.kt`、`ui/config/AiAssistantConfigUi.kt` |
| **2.7** | AI 配置项与偏好键 | AI 各项开关、选中模型、思考深度、对话透明度等持久化配置 | `help/ai/AiConfig.kt`、`constant/PreferKey.kt` |
| **2.8** | AI 技能（Skills）管理 | 应用内 Skill 列表、导入导出、内置书源制作 Skill 资产 | `ui/config/AiSkillScreens.kt`、`app/src/main/assets/skills/book_source_creator/SKILL.md` |
| **2.9** | 内置 MCP 工具目录 | 暴露给 AI 助理操作书架、书源、订阅源、调试等内部能力 | `web/mcp/` |

---

## 三、AI 翻译与离线兜底（3.x）

| 编号 | 中文功能名 | 说明 | 核心文件（相对 `app/src/main/java/io/legado/app/`） |
|---|---|---|---|
| **3.6** | AI 翻译设置页 | API 翻译模型选择、总开关、目标语言、Google 在线兜底、Google ML Kit 离线本地兜底与语言包管理、译文管理入口 | `ui/config/AiTranslateSettingsScreen.kt`、`ui/config/translate/TranslateConfigActivity.kt`（跳转兼容） |
| **3.7** | 翻译调度核心与 ML Kit 离线引擎 | API 翻译 + Google 在线兜底 + Google ML Kit 离线本地兜底与缓存调度 | `help/translate/TranslateConfig.kt`、`help/translate/BookTitleTranslator.kt`、`help/translate/MlKitTranslator.kt`、`help/translate/LocalLanguageDetector.kt` |
| **3.8** | 译文管理（分类字典与翻译记录） | 复刻 6.1 书源管理页样式的分组列表（分类字典 / 翻译记录），点击分类或书名进入对应翻译编辑页（含书名/简介/目录原文与译文，点击目录进入正文翻译编辑页） | `ui/config/translate/CategoryDictionaryActivity.kt`、`ui/config/translate/TranslateHistoryManageView.kt`、`help/translate/TranslateHistoryStore.kt` |

---

## 四、原生视频播放器与网页解析（4.x）

| 编号 | 中文功能名 | 说明 | 核心文件（相对 `app/src/main/java/io/legado/app/`） |
|---|---|---|---|
| **4.1** | 原生视频播放器 UI | 组件化控制层、手势/HUD/缓冲条、倍速、选集、重播/刷新续播、IJK 硬软解切换、全屏右上角屏显、动态预测性返回、PiP、音轨/字幕；`VideoToolsSheet` 以统一按钮卡片整合播放工具与播放配置（自动播放/直接全屏/底部进度/失败切 IJK/长按倍速），更多菜单不再重复展示「其他播放器打开」，缓存视频与在线视频统一遵循自动播放及直接全屏设置 | `ui/video/VideoPlayerActivity.kt`、`ui/video/VideoPlayerScreen.kt`、`ui/video/VideoControlComponents.kt`、`ui/video/VideoPlayerViewModel.kt` |
| **4.2** | 片头/片尾跳过面板 | 按作品优先（回退源默认）配置跳过片头/片尾秒数、一键设为当前进度/剩余时长 | `ui/video/VideoSkipSheet.kt`、`ui/video/VideoSettings.kt` |
| **4.3** | 视频双内核与防盗链引擎 | Media3 主内核 + 精简 arm64 IJKPlayer 兜底、OkHttp 防盗链、M3U8 去广告清洗、外部播放器 Header 透传 | `help/video/`（`VideoPlayerEngine`、`Media3VideoEngine`、`IjkVideoEngine`、`VideoOkHttpDataSource`、`M3u8AdCleaner`、`ExternalVideoPlayerHelper`）、`model/VideoPlay.kt`、`help/gsyVideo/VideoPlaybackBridge.kt` |
| **4.4** | 后台 WebView 池 | 供书源/订阅源 `webView: true` 静默加载 JS 混淆页与提取真实媒体地址 | `help/webView/WebViewPool.kt` |

---

## 五、阅读器与听书（5.x）

| 编号 | 中文功能名 | 说明 | 核心文件（相对 `app/src/main/java/io/legado/app/`） |
|---|---|---|---|
| **5.1** | 小说/漫画阅读页 | 正文渲染、翻页、菜单、换源、目录、书签、漫画首尾屏蔽广告图、漫画紧凑加载占位与按书独立 90° 步进图片旋转；退出未入书架正文时静默清理不再弹窗询问 | `ui/book/read/ReadBookActivity.kt`、`ui/book/read/BaseReadBookActivity.kt`、`ui/book/manga/ReadMangaActivity.kt`、`ui/book/manga/MangaReaderScreen.kt` |
| **5.2** | 书籍详情页 | 简介、封面、目录预览、加入书架、书名/简介翻译入口；全部非网盘文件类型统一在简介下方内联展示目录/剧集卡片（点击左上角标题进入全部目录，右上角支持「默认网格 / 列表」样式切换；自动统计与按需探测文本字数、漫画图片张数、音视频播放时长；「缓存」按钮作为选章开关，开启后支持点选/长按区间连选、未缓存/从当前起/全选快捷筛选并一键加入下载列表；首次拉取目录即持久化，后续打开/刷新自动静默对比有差异才更新并排除保护已缓存章节） | `ui/book/info/BookInfoActivity.kt`、`ui/book/info/BookInfoScreen.kt`、`ui/book/info/BookInfoViewModel.kt`、`ui/book/info/BookInfoCatalogProbe.kt`、`ui/book/info/BookInfoChapterMerge.kt` |
| **5.3** | 听书与 TTS 配置 | 语音朗读设置、AI 听书分镜、Media3 内置 `SonicAudioProcessor` 变速不变调、TTS 引擎与音色抽屉；文本朗读与音频书籍共用可拖拽悬浮播放胶囊，全页面（除专属播放页外）统一支持拖动贴边隐藏（侧边把手展开）与空闲自动缩小为圆形旋转封面胶囊（自动加载书籍封面/默认封面并圆形遮罩旋转，点击展开暂停/关闭/跳回播放页，由音频播放页「跳过片头」右侧「悬浮窗」按钮控制全局开关，文本朗读主界面显示仍独立受 `showListeningCapsuleOnMain` 管控） | `ui/config/ReadAloudConfigScreen.kt`、`ui/config/TtsEngineConfigScreen.kt`、`help/tts/TtsPlayerFactory.kt`、`help/tts/`、`ui/book/read/aloud/ReadAloudMiniPlayer.kt`、`ui/book/read/aloud/ListeningCapsulePolicy.kt`、`ui/book/audio/AudioPlayScreen.kt` |

---

## 六、书源与订阅源管理 / 调试（6.x）

| 编号 | 中文功能名 | 说明 | 核心文件（相对 `app/src/main/java/io/legado/app/`） |
|---|---|---|---|
| **6.1** | 书源管理与校验 | 书源列表、分组、批量校验（顶栏、底部批量栏、分组管理抽屉、去重折叠卡片与源条目骨架复用 `ui/source/manage/` 公共组件） | `ui/book/source/manage/BookSourceActivity.kt`、`ui/book/source/manage/BookSourceManageScreen.kt`、`ui/book/source/manage/BookSourceCheckActivity.kt`、`ui/source/manage/` |
| **6.2** | 书源编辑页 | 规则编辑、JS 规则代码编辑 | `ui/book/source/edit/BookSourceEditActivity.kt`、`ui/book/source/edit/JsSourceEditActivity.kt` |
| **6.3** | 书源调试页 | 实时搜索/详情/目录/正文调试、悬浮三色环 AI 宠物快速排错 | `ui/book/source/debug/BookSourceDebugActivity.kt`、`ui/book/source/debug/BookSourceDebugScreen.kt` |
| **6.4** | 订阅源管理与阅读 | RSS / 视频订阅源列表、分类页、文章/视频阅读与收藏（管理页公共 UI 复用 `ui/source/manage/`） | `ui/rss/source/manage/RssSourceActivity.kt`、`ui/rss/source/manage/RssSourceManageScreen.kt`、`ui/rss/article/RssSortActivity.kt`、`ui/rss/read/ReadRssActivity.kt`、`ui/source/manage/` |
| **6.5** | 订阅源编辑与调试 | 订阅源规则编辑与调试 | `ui/rss/source/edit/RssSourceEditActivity.kt`、`ui/rss/source/debug/RssSourceDebugActivity.kt` |

---

## 七、规则管理与通用设置（7.x）

| 编号 | 中文功能名 | 说明 | 核心文件（相对 `app/src/main/java/io/legado/app/`） |
|---|---|---|---|
| **7.1** | 规则管理菜单 | TXT 目录规则、替换净化、字典规则 | `ui/config/RuleConfigMenuScreen.kt`、`ui/config/RuleConfigMenuFragment.kt` |
| **7.2** | 替换净化与字典规则 | 正文替换规则、查词字典规则管理 | `ui/replace/ReplaceRuleActivity.kt`、`ui/dict/rule/DictRuleActivity.kt` |
| **7.3** | 设置总菜单与容器 | 所有设置页面的统一 Activity 宿主与浮动标题栏 | `ui/config/ConfigActivity.kt`、`ui/config/SettingsMenuScreen.kt` |
| **7.4** | 主题与外观设置 | 配色、液态玻璃、背景、字体缩放与主题管理；全仓主要页面与弹窗（含译文管理、漫画深色工具面、视频抽屉、AI 聊天页、源编辑器「跟随应用」与旧版导入/WebDAV/代码编辑弹窗）已统一接入 `NgAppTheme` / `NgDialog` / `NgBottomDrawerSurface` | `ui/config/ThemeConfigScreen.kt`、`ui/config/ThemeManagerScreen.kt`、`ui/design/` |
| **7.5** | 备份与存储设置 | WebDAV / 本地备份恢复、自动缓存额度按时间清理（非书架图片/视频/网页与搜索列表缓存，保护书架离线与登录态）、手动缓存清理 | `ui/config/BackupConfigScreen.kt`、`ui/config/StorageConfigScreen.kt`、`ui/config/StorageConfigFragment.kt`、`help/storage/SmartCacheCleaner.kt` |

---

## 八、构建、核心基础设施与外部资产（8.x）

| 编号 | 中文功能名 | 说明 | 文件路径（相对工作区根 `app/`） |
|---|---|---|---|
| **8.1** | 一键编译安装脚本 | 双击数字菜单编译正式版/测试版、ADB 安装、Enter 退出 | `legado-json/build-release.ps1` |
| **8.2** | 应用与模块构建配置 | `settings.gradle.kts`、根 `build.gradle.kts`、5 个 `.kts` 子模块、`app/build.gradle`、`libs.versions.toml`（Compose BOM `2025.12.00`、Room Kotlin 生成、16 KB 对齐） | `legado-json/app/build.gradle`、`legado-json/gradle/libs.versions.toml`、`legado-json/settings.gradle.kts` |
| **8.3** | 轻量核心基础设施 | 协程事件总线 `AppEventBus`、内置 `splitties/` 扩展、原生 JCA `MD5Utils`、纯 Kotlin `StackBlur`、Android 16 `ProgressStyle` 通知扩展 | `utils/EventBusExtensions.kt`、`utils/MD5Utils.kt`、`utils/BitmapUtils.kt`、`utils/Android16NotificationExt.kt`、`app/src/main/java/splitties/` |
| **8.4** | 一键导入与深度链接 | 处理 `yuedu://` / `legado://` / `intent://` 外部、订阅内嵌网页及网络导入（含大小写容错、未编码 `&` 参数与 URL 编码内联 JSON） | `ui/association/OnLineImportActivity.kt`、`ui/association/ImportBookSourceViewModel.kt` |
| **8.5** | 书源引擎回归测试 | 守护 `jsoup` / `JsoupXpath` / `json-path` / `hutool-crypto` 升级的黄金单元测试集 | `legado-json/app/src/test/java/io/legado/app/model/analyzeRule/BookSourceEngineCompatibilityTest.kt` |
| **8.6** | 书源/订阅源仓库 | 已制作并测试好的 JSON 源存放目录 | `legadoSkill/` |
| **8.7** | 书源制作规范手册 | 5 类源模板（S1~S5）、桌面 UA 规范、反爬/WebView 决策树与样本索引 | `legadoSkill/SOURCE_GUIDE.md` |
| **8.8** | 项目架构、接口与规范文档 | 根目录 `README.md` / `English.md` / `CHANGELOG.md` / `api.md`；`docs/` 下涵盖 MCP 接口（`MCP_API.md`）、书源校验流程（`BOOK_SOURCE_CHECK_FLOW.md`）、NG 设计与视觉规范（`NG_DESIGN_SYSTEM_ARCHITECTURE.md`、`NG_VISUAL_SYSTEMS.md`、`READING_NG_UI_STYLE.md`、`COMPOSE_MIGRATION_STANDARD.md`、`MD3_THEME_PACKAGE_COMPATIBILITY_MATRIX.md`）、AI 能力与评测（`AI_MODEL_SUPPORT.md`、`AI_BOOK_SCAN_ID_PROTOCOL.md`、`AI_PURIFY_EVAL.md`、`SKILL_VERSIONING.md`）及 BGM 协议设计（`BGM_DESIGN.md`、`BGM_PROTOCOL_SOURCES.md`） | `legado-json/docs/`、`legado-json/api.md`、`legado-json/CHANGELOG.md` |

---

## 九、近期变更与文件索引（滚动更新）

> 每次改动后按「日期 / 编号 / 修改文件 / 对应功能」追加记录，方便后续会话快速回溯。

| 日期 | 编号 | 修改文件（相对 `app/src/main/java/io/legado/app/`） | 对应功能与改动说明 |
|---|---|---|---|
| 2026-12-02 | **5.2** | `ui/book/info/BookInfoScreen.kt`、`ui/book/info/BookInfoActivity.kt` | 重构漫画/图片类与视频类详情页，在简介下方内联展示目录/剧集卡片（线路切换、正倒序、当前进度高亮、展开/收起、点击直达对应一集/一话） |
| 2026-12-02 | **1.3** | `ui/book/explore/ExploreShowScreen.kt`、`ui/main/explore/ExploreModernView.kt`、`ui/main/explore/ExploreScreen.kt`、`ui/main/explore/ExploreFragment.kt`、`ui/login/SourceVerifyBrowserView.kt` | 发现页中间内容区右上角刷新按钮左侧新增页面后退按钮；内置浏览器模式执行 `WebView.goBack()`，常规浏览模式按历史栈返回上一书源/分类/搜索/页码 |
| 2026-12-02 | **4.1** | `ui/video/VideoPlayerActivity.kt`、`ui/video/VideoPlayerScreen.kt`、`ui/video/VideoControlComponents.kt`、`ui/video/VideoSettings.kt` | 移除缓存视频强制默认全屏逻辑（统一遵循「自动全屏」设置）；将「更多 → 配置」中的 5 项配置合并入 `VideoToolsSheet` 播放工具面板并移除冗余菜单项 |
| 2026-12-02 | **1.3 / 1.4 / 5.2** | `ui/book/explore/ExploreShowScreen.kt`、`ui/login/SourceVerifyBrowserView.kt`、`ui/main/rss/RssModernView.kt`、`ui/rss/article/RssArticlesScreen.kt`、`ui/book/info/BookInfoScreen.kt` | 发现页「返回上一级」改为仅在内置浏览器模式下显示并跟随 `WebView.canGoBack()`，同时开启内置浏览器模式时自动隐藏翻页控制；订阅页网页类订阅源内容区右上角新增同类「返回上一级」按钮；漫画/视频详情页将上方卡片的「目录」与「缓存」合并进简介下方内联目录/剧集卡片标题栏 |
| 2026-12-03 | **1.2 / 1.3 / 1.4** | `ui/main/bookshelf/style1/books/BookshelfBooksScreen.kt`、`ui/book/explore/ExploreShowScreen.kt`、`ui/rss/article/RssArticlesScreen.kt` | 将书架页、发现页与订阅页内容区顶部的 `< 第X页 >` 翻页控制统一替换为「回到顶部」图标按钮（`ExploreScrollToTopButton`），书架页同步改为全量连续滚动展示，点击一键滚回列表/网格最上方 |
| 2026-12-03 | **零 / 8.x** | `PROJECT_MAP.md` | 备注 `ego-browser`（v2.2.1）本地真实浏览器实测技能，用于书源/漫画/视频页面加载差异与网络行为排查 |
| 2026-12-03 | **5.1** | `constant/PreferKey.kt`、`help/config/AppConfig.kt`、`help/http/HttpHelper.kt`、`help/glide/OkHttpStreamFetcher.kt`、`model/analyzeRule/AnalyzeUrl.kt`、`model/BookCover.kt`、`ui/book/manga/MangaImages.kt`、`ui/book/manga/MangaPagedImages.kt`、`ui/book/manga/MangaReaderScreen.kt`、`ui/book/manga/MangaReaderState.kt`、`ui/book/manga/ReadMangaActivity.kt` | 优化漫画大图章节加载与顺序预加载：`okHttpClientManga` 独立连接池与 `Dispatcher`（`callTimeout=0`、移除 `no-cache`/`Connection: Keep-Alive` 并补全浏览器图片头与代理透传）；`OkHttpStreamFetcher` 新增 429/5xx/断流指数退避重试、域名级限流冷静期、403 Referer 回退、HTML 响应拦截与 WebView Cookie 合并；漫画设置「预加载图片」下方新增可调项（紧邻向后优先、向前预加载、预加载并发、图床单域并发，均持久化并实时生效），设为 `0` 时顺序加载全部，失败卡片展示具体错误原因 |
| 2026-12-03 | **7.5** | `help/storage/SmartCacheCleaner.kt`、`help/glide/LegadoGlideModule.kt`、`App.kt`、`ui/book/manga/ReadMangaActivity.kt`、`ui/video/VideoPlayerActivity.kt`、`ui/config/StorageConfigScreen.kt`、`ui/config/StorageConfigFragment.kt`、`ui/config/ConfigViewModel.kt`、`constant/PreferKey.kt`、`help/config/AppConfig.kt` | 新增智能缓存配额与按时间自动清理：存储设置新增「自动缓存额度」（默认 2048 MB，0 不限制）与「清理临时浏览缓存」并实时统计分类占用（图片/非书架媒体/网页与临时缓存）；启动及退出漫画/视频页后台按最旧时间自动清理至额度 80%，严格保留书架离线内容与 WebView 登录 Cookie |
| 2026-12-03 | **1.2** | `ui/main/bookshelf/style1/BookshelfFragment1.kt`、`ui/main/bookshelf/style1/books/BooksFragment.kt`、`ui/main/bookshelf/style1/books/BookshelfBooksScreen.kt` | 为书架页中间内容区上方的分组标题添加点击展开切换分组面板（复刻发现/订阅分类面板样式，右上角支持列表/多列网格视图切换），与发现页和订阅页保持一致 |
| 2026-12-03 | **1.2 / 1.3 / 1.4** | `ui/main/bookshelf/style1/BookshelfScreen.kt`、`ui/main/explore/ExploreTopBar.kt`、`ui/main/explore/ExploreScreen.kt`、`ui/main/explore/ExploreModernView.kt`、`ui/book/explore/ExploreShowScreen.kt`、`ui/main/rss/RssTopBar.kt`、`ui/rss/article/RssArticlesScreen.kt` | 移除书架顶部切换分组按钮与发现/订阅（含新旧布局及点源进入页）顶部展开分类按钮，统一通过中间内容区左上角分组/分类标题切换；将发现页翻译按钮移至中间内容区工具栏「回到顶部」左侧，并为订阅页（新旧布局共用）同等适配列表标题翻译按钮 |
| 2026-12-03 | **1.2 / 浏览历史** | `ui/book/explore/ExploreShowScreen.kt`、`ui/main/bookshelf/style1/books/BooksFragment.kt`、`ui/main/bookshelf/style1/books/BookshelfBooksScreen.kt`、`ui/book/readRecord/BrowseHistoryActivity.kt` | 修复 `ExploreLayoutModePopupButton` 视图切换弹窗定位（改用基于锚点坐标的 `PopupPositionProvider`）；为书架列表新增向右滑动快速移出书架（默认保留本地原文件与缓存并移入浏览历史）；浏览历史页删除同步清理对应缓存与本地文件（本地书籍支持取消勾选保留原文件），移除顶部栏分类筛选按钮并改为中间内容区左上角点击展开同款分类面板 |
| 2026-12-03 | **1.4 / 6.4 / 8.4** | `ui/main/rss/RssModernView.kt`、`ui/rss/read/ReadRssActivity.kt`、`ui/association/OnLineImportActivity.kt` | 修复订阅页内嵌网页（`RssInlineWebView`）点击一键导入书源/订阅源无响应的问题：补齐 `shouldOverrideUrlLoading`、`injectJs`、SSL、Cookie 与 `cacheFirst`/`loadWithBaseUrl` 行为；新增 `OnLineImportActivity.resolveImportUri` 统一处理大小写不敏感的 `legado://`/`yuedu://` 及 `intent://` 包装导入链接，并同步兼容 `ReadRssActivity` 与 URL 编码内联 JSON |
| 2026-12-04 | **7.4 / 2.1 / 3.8 / 4.1 / 5.1 / 6.2 / 6.4 / 6.5** | `ui/config/translate/CategoryDictionaryActivity.kt`、`ui/config/translate/TranslateHistoryManageView.kt`、`ui/book/changesource/ChangeBookSourceDialog.kt`、`ui/book/info/BookInfoActivity.kt`、`ui/book/info/edit/BookInfoEditActivity.kt`、`ui/book/toc/TocActivity.kt`、`ui/design/theme/NgMangaPanelTheme.kt`、`ui/design/components/compose/NgGlassSurface.kt`、`ui/rss/source/manage/RssSourceManageScreen.kt`、`ui/rss/article/ReadRecordDialog.kt`、`ui/rss/favorites/RssFavoritesScreen.kt`、`ui/rss/source/edit/RssSourceEditScreen.kt`、`ui/rss/subscription/RuleSubScreen.kt`、`ui/video/VideoContentColors.kt`、`ui/video/VideoSpeedSheet.kt`、`ui/video/VideoEpisodeSheet.kt`、`ui/video/VideoControlComponents.kt`、`ui/config/AiChatActivity.kt`、`ui/source/edit/SourceEditorTheme.kt`、`ui/source/edit/SourceEditorAppearance.kt`、`ui/book/source/edit/BookSourceEditActivity.kt`、`ui/book/source/edit/JsSourceEditActivity.kt`、`ui/rss/source/edit/RssSourceEditActivity.kt`、`ui/association/AddToBookshelfDialog.kt`、`ui/association/OpenUrlConfirmDialog.kt`、`ui/code/config/ChangeThemeDialog.kt`、`ui/code/config/SettingsDialog.kt`、`ui/book/import/remote/ServersDialog.kt`、`ui/book/import/remote/ServerConfigDialog.kt`、`ui/widget/dialog/BottomWebViewDialog.kt` | 完成全项目五阶段主题外观统一适配：打通 3.8 译文管理页全局背景/渐变/特效透传；修复详情页打开换源弹窗串用小说阅读配色及详情/目录页残留 `toolBarTheme = Theme.Dark`；清理 3 个零引用废弃 XML 弹窗及布局；解除 `NgMangaPanelTheme` 强制浅色锁定以适配夜间模式；将订阅模块 7 处与 AI 聊天页 5 处原生 `AlertDialog` 收口至 `NgDialog`；视频播放器倍速/选集/音轨/工具面板接入 `NgBottomDrawerSurface`/`NgSideDrawerSurface`/`NgDialogSurface` 与 `NgTheme` 语义色；AI 聊天页补齐 `AppContextWrapper` 字体缩放、系统栏同步与主色衍生高亮；书源/订阅源/JS 源编辑器新增并默认启用「跟随应用」模式及宿主背景透传；将 6 个存量旧版 XML 弹窗迁移至 `BaseComposeDialogFragment` + `NgDialog` 并删除 7 份废弃布局，为 `BottomWebViewDialog` 底色接入主题抽屉色 |
| 2026-12-04 | **5.1** | `data/entities/Book.kt`、`ui/book/manga/MangaReaderState.kt`、`ui/book/manga/ReadMangaActivity.kt`、`ui/book/manga/MangaReaderScreen.kt`、`ui/book/manga/MangaImages.kt`、`test/.../MangaReaderContractTest.kt` | 缩小漫画/图片类纵向连续阅读未加载图片占位高度（由整屏高调整为 160–240dp 紧凑占位并精简加载指示器尺寸）；在「显示 → 高级滤镜」新增单按钮「旋转 90°」图片旋转控制（0°→90°→180°→270° 循环），实时旋转渲染并适配纵横比与逐页/连续模式，配置通过 `Book.ReadConfig.mangaImageRotation` 按书籍独立持久化 |
| 2026-12-04 | **1.2 / 1.3** | `ui/book/explore/ExploreShowScreen.kt` | 修复 `ExploreLayoutModePopupButton` 在嵌套 `ComposeView`（如书架页 `BooksFragment` 位于 `bookshelf_screen` 顶部栏下方）中因 `anchorBounds` 未叠加宿主 `ComposeView` 窗口偏移导致视图切换弹窗向上偏移到顶部工具栏区域的问题，改为基于 `hostView.getLocationInWindow` + `boundsInRoot` 计算真实窗口坐标 |
| 2026-12-04 | **5.2** | `ui/book/info/BookInfoScreen.kt`、`ui/book/info/BookInfoActivity.kt`、`ui/login/SourceVerifyBrowserView.kt`、`ui/design/components/compose/NgExpandableActionMenu.kt` | 书籍详情页顶部翻译按钮右侧新增浏览器图标，点击弹出内置网页弹窗（`BookWebPageDialog`，复用书源 UA/Header/Cookie 并支持右上角一键「外部浏览器」打开）；更多菜单「拷贝书籍URL」左侧图标支持独立点击直接跳转外部浏览器打开书籍网页（点击文字仍保留拷贝 URL） |
| 2026-12-04 | **1.2** | `ui/main/bookshelf/style1/BookshelfFragment1.kt`、`ui/main/MainActivity.kt`、`androidTest/.../BookshelfThemeRecreationInstrumentedTest.kt`（移除 `BooksFragment.kt`、`fragment_bookshelf1.xml`） | 将书架页重构为与发现页同构的单全屏 `ComposeView` 根视图：移除 XML 布局与子 `BooksFragment` 嵌套及 `childFragmentManager` 事务池，将书籍列表流、排序/刷新、书籍操作回调与分组左右滑动画（Compose `graphicsLayer` 驱动）统一收敛至 `BookshelfFragment1`，`MainActivity` 改由 `isTouchInContentPanel` / `isTouchInFloatingDock` 判定手势区域 |
| 2026-12-04 | **1.2 / 1.3 / 1.4 / 浏览历史** | `ui/book/explore/ExploreContentCardComponents.kt`（新增）、`ui/book/explore/ExploreShowScreen.kt`、`ui/main/bookshelf/style1/books/BookshelfBooksScreen.kt`、`ui/rss/article/RssArticlesScreen.kt`、`ui/book/readRecord/BrowseHistoryActivity.kt`、`ui/main/explore/ExploreModernView.kt`、`ui/main/rss/RssModernView.kt` | 抽离四页共用的内容卡片 + 顶部下拉覆盖面板外壳 `NgContentCardWithOverlayPanel`、分组/分类选择面板 `NgCategoryPickerPanel` 及发现/订阅共用的源选择弹窗 `NgSourcePickerDialog`，并将 `RssContentToolbar` 合并入 `ExploreContentToolbar`，累计净消除约 800 行重复 UI 代码 |
| 2026-12-04 | **1.3 / 1.4** | `help/config/AppConfig.kt`、`ui/main/explore/ExploreModernView.kt`、`ui/main/rss/RssModernView.kt` | 移除新版「发现」切换书源弹窗与「订阅」切换订阅源弹窗右上角关闭按钮，替换为同款视图切换按钮（`ExploreLayoutModePopupButton`），支持列表视图与多列网格视图切换并分别持久化（`exploreSourcePickerLayoutMode` / `rssSourcePickerLayoutMode`） |
| 2026-12-04 | **6.1 / 6.4** | `ui/source/manage/SourceGroupManageSheet.kt`（新增）、`ui/source/manage/SourceManageBottomDock.kt`（新增）、`ui/source/manage/SourceManageTopBar.kt`（新增）、`ui/source/manage/SourceManageListComponents.kt`（新增）、`ui/book/source/manage/GroupManageDialog.kt`、`ui/book/source/manage/BookSourceManageBottomDock.kt`、`ui/book/source/manage/BookSourceManageScreen.kt`、`ui/rss/source/manage/GroupManageDialog.kt`、`ui/rss/source/manage/RssSourceManageBottomDock.kt`、`ui/rss/source/manage/RssSourceManageScreen.kt` | 将 6.1 书源管理与 6.4 订阅源管理高度重复的分组管理抽屉（`BaseSourceGroupManageDialog` / `SourceGroupManageSheet`）、底部批量操作栏（`SourceManageBottomDock`）、顶部工具栏与校验进度横幅（`SourceManageTopBar` / `SourceCheckTaskEntryBanner`）、主容器/平铺拖拽列表/去重折叠树/分组折叠卡片与源条目行骨架（`SourceManageRowSkeleton` / `SourceMiniTag`）统一抽离至 `ui/source/manage/`，保留各自业务逻辑、Action 与 DAO 独立 |
| 2026-12-04 | **1.2 / 书架管理** | `ui/source/manage/SourceManageTopBar.kt`、`ui/source/manage/SourceManageBottomDock.kt`、`ui/source/manage/SourceManageListComponents.kt`、`ui/book/manage/BookshelfManageTopBar.kt`、`ui/book/manage/BookshelfManageBottomDock.kt`、`ui/book/manage/BookshelfManageBookCard.kt`、`ui/book/manage/BookshelfManageScreen.kt` | 扩展公共管理组件支持隐藏视图切换按钮、自定义已选文案、隐藏独立删除按钮及条目副标题/无状态点模式；将书架管理页顶栏统一为独立按钮风格，并全面复用 `SourceManageTopBar`、`SourceManageBottomDock`、`SourceManagePanelContainer`、`SourceManageRowSkeleton` 与 `SourceMiniTag` |
| 2026-12-04 | **4.1** | `ui/video/VideoPlayerActivity.kt`、`ui/video/VideoPlayerScreen.kt`、`ui/video/VideoControlComponents.kt`、`model/VideoPlay.kt` | 移除更多菜单中冗余的「其他播放器打开」（保留「播放工具」与错误页的外部播放入口）；将 `VideoToolsSheet` 下方「播放配置」5 项全部转为同款按钮卡片并入播放工具网格（布尔开关项支持点击即切不关闭面板）；修复 `VideoPlayerActivity.observeLiveBus()` 监听 `UP_VIDEO_INFO(2)` 残留无条件强制缓存视频全屏的 bug，并同步让缓存视频遵循 `autoPlay` 与 `startFull` 控制 |
| 2026-12-04 | **1.2 / 浏览历史** | `ui/source/manage/SourceManageBottomDock.kt`、`ui/book/manage/BookshelfManageBottomDock.kt`、`ui/book/readRecord/BrowseHistoryActivity.kt`、`ui/rss/article/RssArticlesScreen.kt` | 书架管理页与浏览历史页底部批量操作栏统一复用 `SourceManageBottomDock` 并在选中条目时于底栏单独露出红色「删除」按钮，同时将「删除」从「更多」菜单移出；补齐 `RssArticlesScreen.kt` 缺失的 `ExploreToolbarButton` 导入 |
| 2026-12-04 | **7.2 / 3.8** | `ui/association/BaseOnlineImportDialog.kt`（新增）、`ui/replace/ReplaceRuleOnlineImportDialog.kt`、`ui/dict/rule/DictRuleOnlineImportDialog.kt`、`ui/book/toc/rule/TxtTocRuleOnlineImportDialog.kt`、`ui/source/manage/SourceGroupManageSheet.kt`、`ui/replace/GroupManageDialog.kt`、`ui/source/manage/RuleManageComponents.kt`（新增）、`ui/replace/ReplaceRuleScreen.kt`、`ui/dict/rule/DictRuleScreen.kt`、`ui/book/toc/rule/TxtTocRuleScreen.kt`、`ui/source/manage/SourceManageTopBar.kt`、`ui/source/manage/SourceManageListComponents.kt`、`ui/config/translate/CategoryDictionaryActivity.kt` | 第一、二批 UI 收口：将替换/字典/TXT目录三类规则网络导入弹窗收口至 `BaseOnlineImportDialog`；扩展 `BaseSourceGroupManageDialog` 支持行内删除确认并收口替换净化分组抽屉；抽离 `RuleManageComponents.kt` 收口三大规则管理主页面；将 3.8 译文管理页顶栏、分组折叠卡片、条目行骨架、批量翻译进度横幅与底部批量栏统一迁移至 `ui/source/manage/`，保留各模块 ViewModel、Action 与 DAO 完全独立（`:app:compileAppDebugKotlin` 编译通过） |
| 2026-12-04 | **8.4 / 5.1 / 6.1 / 6.3 / 6.4 / 6.5 / 1.3 / 1.4** | `ui/association/SourceImportDrawer.kt`（新增）、`ui/association/ImportBookSourceDialog.kt`、`ui/association/ImportRssSourceDialog.kt`、`ui/book/changesource/ChangeSourceCommonUi.kt`（新增）、`ui/book/changesource/ChangeBookSourceDialogUi.kt`、`ui/book/changesource/ChangeChapterSourceDialogUi.kt`、`ui/source/debug/SourceDebugComponents.kt`（新增）、`ui/book/source/debug/BookSourceDebugScreen.kt`、`ui/rss/source/debug/RssSourceDebugScreen.kt`、`ui/main/MainSourceTopBar.kt`（新增）、`ui/main/explore/ExploreTopBar.kt`、`ui/main/rss/RssTopBar.kt`、`ui/source/manage/SourceCheckConfigDialog.kt`（新增）、`ui/book/source/manage/BookSourceCheckDialog.kt`、`ui/rss/source/manage/RssSourceCheckDialog.kt` | 第三、四批 UI 收口：抽离书源/订阅源共用的三屏导入抽屉 `SourceImportDrawer`（MAIN/SETTINGS/GROUP、统计摘要、列表行、底部操作栏与 BottomSheet 窗口配置）；抽离换源弹窗公共组件 `ChangeSourceCommonUi`（结果行、点赞/点踩评分栏、长按 `NgExpandableActionMenu`、加载条与空分组提示）；抽离书源/订阅源调试页公共骨架 `SourceDebugComponents`（顶栏、帮助卡片、分类/发现选择弹窗与时间线阶段行）；抽离发现/订阅共用顶栏 `MainSourceTopBar`；抽离书源/订阅源校验配置弹窗公共外壳与表单项 `SourceCheckConfigDialog`，保持各模块业务逻辑、Action、ViewModel 与 DAO 完全独立（`:app:compileAppDebugKotlin` 编译通过） |
| 2026-12-04 | **1.1 / 1.2 / 5.3 / 7.4** | `constant/PreferKey.kt`、`help/config/FloatingBottomBarConfig.kt`、`help/config/AppConfig.kt`、`ui/config/ThemeConfigScreen.kt`、`ui/config/ThemeConfigFragment.kt`、`ui/config/ThemeEditScreen.kt`、`ui/main/bookshelf/BookshelfLayoutDialog.kt`、`ui/main/bookshelf/BookshelfSettingsContent.kt`、`ui/main/bookshelf/style1/BookshelfFragment1.kt`、`ui/main/bookshelf/style1/BookshelfScreen.kt`（移除 `BookshelfFloatingDock.kt`）、`res/layout/activity_main.xml`、`ui/main/MainActivity.kt`、`ui/book/read/aloud/ListeningCapsulePolicy.kt`、`ui/book/read/aloud/ReadAloudMiniPlayer.kt`、`ui/config/AiChatActivity.kt`、`test/.../ListeningCapsulePolicyTest.kt` | 「我的 → 界面布局 → 主界面底栏样式」（及书架设置底栏 Tab）新增「自动隐藏主界面底栏」开关与显示时长（2秒/5秒），主界面默认全屏隐藏底栏并在左右滑动切换页面或点击底栏时平滑弹出并于设定时长后自动收起；复用现有 `ReadAloudMiniPlayer` 扩展 `ListeningCapsulePolicy`，使音频类书籍播放时在除 `AudioPlayActivity` 外的所有页面自动显示可拖拽悬浮播放胶囊（含封面跳回播放页、暂停/继续与关闭停止）；同步清理界面布局、主题编辑与书架设置中已失效的「书架顶栏样式」入口及死代码 `BookshelfFloatingDock.kt`（保留旧主题包备份/导入字段兼容） |
| 2026-12-04 | **8.8 / 全仓文档** | `README.md`、`English.md`、`CHANGELOG.md`、`api.md`、`PROJECT_MAP.md`、`docs/{MCP_API,BOOK_SOURCE_CHECK_FLOW,AI_PURIFY_EVAL,AI_MODEL_SUPPORT,NG_DESIGN_SYSTEM_ARCHITECTURE,READING_NG_UI_STYLE}.md`、源码包 7 份 `README.md`、主题插件 3 份素材 `README.md`（清理 9 份失效/重复文档） | 全面审计并更新/重写项目内全部 `.md` 文档：清理 `AI_BOOK_SCAN_V0/V2_DESIGN`、`NG_COMPONENT_ACCEPTANCE_CHECKLIST`、重复 Skill 草稿及历史空占位 README 共 9 份；同步 `README`/`English`/`CHANGELOG`/`api`/`MCP_API`/`BOOK_SOURCE_CHECK_FLOW`/`AI_PURIFY_EVAL` 及 NG 架构文档与当前代码对齐，并在 `PROJECT_MAP.md` 补全 `docs/` 索引与修复 ML Kit/路径偏差 |
| 2026-12-04 | **7.4 / 全仓弹窗与主题适配** | `ui/design/components/compose/NgDialog.kt`、`ui/config/ConfigChoiceDialog.kt`、`ui/config/ThemeConfigScreen.kt`、`ui/design/components/compose/NgChoiceCard.kt`、`ui/widget/dialog/MarkdownTextDrawer.kt`、`ui/widget/dialog/TextDialog.kt`、`ui/about/LegacyLogDialogUi.kt`、`ui/about/NetworkLogDialog.kt`、`ui/about/AppLogDialog.kt`、`ui/about/AppLogThrowableDialog.kt`、`utils/DialogExtensions.kt` | 全面收口与主题/材质化改造设置页及首次运行弹窗：① `NgDialog`/`NgDialogSurface`/`NgCompactEditorDialog` 移除静态纯白 `R.color.ng_surface_card`，统一通过 `NgDialogGlassShell` 接入 `NgVisualSurface(role = NgMaterialRole.OVERLAY)` 与宿主 Activity 背景采样，完整受「外观 → 组件材质」（透明玻璃 / 液态玻璃）与全局主题色管控，自动覆盖语言、检查更新查找版本、存储与缓存全部 9 项、高级设置 UA/Hosts/直链上传等全仓弹窗，并强化 `ConfigChoiceDialog` 选中态主色高亮；② 将「界面布局 → 默认主页」由原生 `DropdownMenu` 收口至 `ConfigChoiceDialog`；③ 重构 `NgChoiceCard`（TEXT 变体，即「抽屉背景」4 个纯白按钮）改用 `NgSettingsCardSurface(CONTROL)` 接入玻璃态与主题管理，与同页 `NgFloatingTabBar` 风格统一；④ 将 `UpdateDialog`（`MarkdownTextDialogContent`）、日志弹窗（`LegacyLogDialogUi`/`NetworkLogDialog`/`AppLogDialog`/`AppLogThrowableDialog`）与全仓首次运行帮助/更新日志弹窗 `TextDialog` 迁移至 `NgDialogSurface`（内容区同步半透明化），并升级 `AlertDialog.applyTint()` 接入 `NgThemeResolver` + `NgVisualSystemStore` 半透明与窗口模糊（覆盖首次运行隐私协议、崩溃提示、WebDAV 恢复等全部 `alert()` 弹窗）（`:app:compileAppDebugKotlin` 编译通过） |
| 2026-12-04 | **1.1 / 1.2 / 1.3 / 1.4** | `ui/main/MainActivity.kt`、`ui/main/bookshelf/style1/BookshelfFragment1.kt`、`ui/main/explore/ExploreFragment.kt`、`ui/main/rss/RssFragment.kt`、`ui/book/explore/ExploreContentCardComponents.kt` | 修复主界面底栏自动隐藏与三页内容区底部高度不同步问题：`MainActivity` 新增响应式 `bottomContentInsetPx: StateFlow<Int>`，在底栏显示/隐藏动画、样式切换与系统 WindowInsets 变化时按 `bottomBarAutoHidden` 实时推送高度（底栏显示时避让底栏高度，隐藏后仅保留导航栏安全区）；书架、发现与订阅三页统一订阅该状态，并在共用外壳 `NgContentCardWithOverlayPanel` 内以 200ms `animateDpAsState` 平滑过渡底边距（`:app:compileAppDebugKotlin` 编译通过） |
| 2026-12-04 | **全仓死代码清理** | `res/values/ids.xml`；移除 `ui/book/manga/recyclerview/`（7 文件）、`ui/book/read/MangaMenu.kt`、`utils/RecyclerViewExtensions.kt`、`lib/theme/view/{ThemeCheckBox,ThemeProgressBar,ThemeRadioButton}.kt`、`ui/widget/` 10 个废弃自定义 View、`lib/aliyun/ALiYun.kt`、`data/entities/BookChapterReview.kt`、`help/EventMessage.kt`、`utils/` 9 个零引用工具文件、16 个废弃 Layout XML 与 14 个废弃 Menu XML | 按三批清理全仓高置信度死代码（共 64 个文件及 2 个空目录）：彻底移除旧漫画 RecyclerView 阅读器链路与旧视频遗留布局、Compose 化残留的旧自定义 View/Layout/Menu、历史空壳类与零引用工具文件；将仍被 Compose 页面/菜单引用的 26 个逻辑 `R.id.*` 常量按项目规范收口至 `res/values/ids.xml`（`:app:compileAppDebugKotlin` 编译通过） |
| 2026-12-05 | **1.2 / AI 助手** | `ui/main/bookshelf/style1/BookshelfFragment1.kt`、`ui/config/AiChatActivity.kt` | 清理两处编译/发布警告：移除 `BookshelfFragment1.kt` 冗余判空（`Condition is always 'true'`）；将 `AiChatActivity.kt` 中 `confirmAiToolCalls` 内嵌于 `suspend` 协程的 `ComposeView.setContent` 抽离至普通辅助函数 `showAiToolConfirmationDialog`，彻底消除 Release 构建 `reportAppReleaseComposeMappingErrors` 的 `Failed to tokenize ... invokeSuspend` 警告 |
| 2026-12-05 | **1.1 / 1.2 / 7.4** | `constant/PreferKey.kt`、`help/config/FloatingBottomBarConfig.kt`、`help/config/AppConfig.kt`、`ui/main/LiquidDropletSwipeIndicatorView.kt`（新增）、`res/layout/activity_main.xml`、`ui/main/MainActivity.kt`、`ui/config/ThemeConfigScreen.kt`、`ui/config/ThemeConfigFragment.kt`、`ui/main/bookshelf/BookshelfSettingsContent.kt`、`ui/main/bookshelf/BookshelfLayoutDialog.kt`、`res/values-zh/strings.xml`、`res/values/strings.xml` | 「主界面底栏样式」新增第 3 种「水滴滑显」样式并内置两种可自由切换的 AGSL 液态水滴形态（双滴融球 Metaball、底边水滴：底部独立显示全部导航图标无外框，选中图标由与屏幕底边相连的凸起水滴包裹并随滑动横向流动），仅在左右滑动切换主界面时显示纯图标并在切换完成后立即收缩消融、全屏零占位；同时将「书架设置 → 滑动翻页」迁移至「主界面底栏样式」正下方（界面布局与书架设置弹窗同步整合，并精简书架设置多余 Tab） |
| 2026-12-06 | **1.1** | `ui/main/LiquidDropletSwipeIndicatorView.kt`、`ui/main/MainActivity.kt` | 全面升级「水滴滑显」液态物理与光学折射体验：① 为「底边水滴」引入 `Choreographer` 双弹簧物理引擎（头快尾慢斜向拖尾液颈 + 速度耦合挤压拉伸 + 落位果冻回弹）与 4 枚独立微水珠统一 AGSL Metaball 吞并/吐出融合，切换完成后向下塌陷回流进屏幕底边消融；② 为「双滴融球」与「底边水滴」两种形态统一接入 `RenderNode` + `RenderEffect.createRuntimeShaderEffect` 实时背景透镜折射、边缘色散与湿润高光 |
| 2026-12-06 | **5.3** | `constant/PreferKey.kt`、`help/config/AppConfig.kt`、`ui/book/read/aloud/ListeningCapsulePolicy.kt`、`ui/book/read/aloud/ReadAloudMiniPlayer.kt`、`ui/book/audio/AudioPlayScreen.kt`、`ui/book/audio/AudioPlayActivity.kt`、`ui/config/AiChatActivity.kt`、`res/values/strings.xml`、`res/values-zh/strings.xml`、`test/.../ListeningCapsulePolicyTest.kt` | 扩展共用听书悬浮胶囊支持文本朗读与音频播放全页面显示（自动排除 `AudioPlayActivity` / `ReadAloudPlayerActivity` 专属播放页，并在 `AiChatActivity` 补齐 `ALOUD_STATE` / `TTS_PROGRESS` 监听）；新增全局悬浮显示配置 `showGlobalListeningCapsule`（默认开启）及音频播放页「跳过片头」右侧「悬浮窗」开关按钮，同时保持文本朗读在主界面的显示规则完全独立受 `AppConfig.showListeningCapsuleOnMain` 控制（`:app:compileAppDebugKotlin` 编译通过） |
| 2026-12-06 | **5.1 / 5.3** | `service/ReadAloudRelayoutPolicy.kt`（新增）、`service/BaseReadAloudService.kt`、`model/ReadBook.kt`、`ui/book/read/ReadBookActivity.kt`、`ui/book/read/page/provider/ChapterProvider.kt`、`ui/book/read/aloud/ReadAloudLauncher.kt`、`test/.../ReadAloudRelayoutPolicyTest.kt`（新增） | 修复文本小说开启朗读后退出重进正文页导致进度重置从章首/页首重读的问题：新增 `ReadAloudRelayoutPolicy` 与 `BaseReadAloudService.onActiveChapterRelayout` 在同书同章重排时热更新 `textChapter`/`pageIndex` 无感续接（按页朗读或正文变化时通过 `ReadBook.readAloud(preservePosition = true)` 按精确字符偏移续播）；`ReadBook.upData` 保护正在朗读的实时进度防旧库记录倒灌；补齐暂停/停止朗读落盘及重排首帧高亮补绘；`ReadAloudLauncher` 仅在无有效排版尺寸时初始化 `ChapterProvider.upViewSize` 避免无谓重排（`:app:compileAppDebugKotlin` 编译通过） |
| 2026-12-06 | **1.1 / 1.2 / 7.4** | `constant/PreferKey.kt`、`help/config/FloatingBottomBarConfig.kt`、`help/config/AppConfig.kt`、`ui/main/LiquidDropletSwipeIndicatorView.kt`、`ui/main/MainActivity.kt`、`ui/config/ThemeConfigScreen.kt`、`ui/config/ThemeConfigFragment.kt`、`ui/main/bookshelf/BookshelfSettingsContent.kt`、`ui/main/bookshelf/BookshelfLayoutDialog.kt`、`res/values-zh/strings.xml`、`res/values/strings.xml` | 扁平化「主界面底栏样式」为 4 项同级选择（传统底栏 / 悬浮底栏 / 双滴融球 / 底边水滴），移除「水滴滑显」二级菜单并自动迁移旧配置；将距屏幕底部、底栏透明度、自动隐藏底栏统一为四样式通用控制（水滴样式关闭自动隐藏时支持常驻显示与直接点击切页）；自动隐藏新增「0秒」立即隐藏选项，并新增「隐藏后内容距底」（0–100 px，默认 24 px）控制以优化隐藏底栏后书架/发现/订阅三页内容区底部留白 |
| 2026-12-06 | **5.2** | `help/config/AppConfig.kt`、`ui/book/info/BookInfoActivity.kt`、`ui/book/info/BookInfoScreen.kt` | 统一全部非网盘文件类型（文本/小说、音频、漫画/图片、视频）书籍详情页共用简介下方内联目录/剧集卡片（自动适配章/集/话单位与分卷定位）；将目录卡片右上角「全部」按钮替换为「默认 / 列表」样式切换（持久化 `bookInfoInlineCatalogListStyle`，默认网格样式，新增单列左对齐列表样式以完整展示较长章节名，点击左上角标题仍直达全部目录页）（`:app:compileAppDebugKotlin` 编译通过） |
| 2026-12-06 | **5.2 / 4.1** | `ui/book/info/BookInfoCatalogProbe.kt`（新增）、`ui/book/info/BookInfoActivity.kt`、`ui/book/info/BookInfoScreen.kt`、`data/dao/BookChapterDao.kt`、`model/CacheBook.kt`、`service/CacheBookService.kt`、`help/gsyVideo/VideoBookExporter.kt`、`model/VideoPlay.kt`、`ui/video/VideoPlayerActivity.kt` | 详情页内联目录新增四类章节元数据统计与按需无痕探测（文本小说字数、漫画图片张数与实时补图进度、音频及视频播放时长，并支持视频播放时自动落盘 `chapter.end`）；将目录卡片「缓存」按钮改造为「缓存开关」，开启后支持手动点选、长按区间连选及「未缓存 / 从当前起 / 全选」快捷选择并将选中章节/剧集追加加入 `CacheBookService` / `VideoBookExporter` 下载队列（`:app:compileAppDebugKotlin` 编译通过） |
| 2026-12-06 | **5.2** | `ui/book/info/BookInfoChapterMerge.kt`（新增）、`ui/book/info/BookInfoViewModel.kt`、`ui/book/info/BookInfoActivity.kt` | 优化书籍详情页目录持久化与刷新策略：首次拉取目录即持久化至 Room（未入书架书籍以 `BookType.notShelf` 落库并规避 `(name, author)` 唯一索引冲突）；再次进入详情页优先秒显已存目录并后台静默拉取最新目录做差异对比，无差异不重写库、不抖动 UI；有差异更新时排除保护已缓存章节（保留原 `title / url / wordCount / end / resourceUrl / variable` 避免缓存文件映射失效），仅更新未缓存章节与追加新章节（`:app:compileAppDebugKotlin` 编译通过） |
| 2026-12-06 | **5.3** | `ui/book/read/aloud/ReadAloudMiniPlayer.kt` | 升级全局听书悬浮胶囊交互：全页面（含正文页、主界面及所有全局页面）统一支持拖动至左右边缘贴边隐藏（侧边把手点击展开）；新增自动缩小为圆形旋转封面胶囊（空闲 1.8s / 操作后 3.5s 自动收起控制区，仅保留圆形遮罩书籍封面随播放旋转，无封面时回退默认封面，点击圆形胶囊平滑展开暂停/关闭/跳转播放页控制）（`:app:compileAppDebugKotlin` 编译通过） |
