# legado-json 功能目录、文件编号与长期偏好手册

> **新会话极速用法（最省额度）**：  
> 以后开新会话时，不需要打冗长的英文文件名，直接说编号即可，例如：  
> - `参考 legado-json/PROJECT_MAP.md，修改 2.1 AI聊天页 的悬浮按钮……`  
> - `参考 legado-json/PROJECT_MAP.md，优化 4.1 原生视频播放器 的……`  
> Agent 只需读取本文件即可 1 步精准定位源码，避免全仓库扫描。

---

## 零、长期偏好与开发约定（固化）

1. **目标测试设备**：骁龙 8 Gen1 + 12GB LPDDR5X + 256GB UFS（`arm64-v8a`，支持 `dotprod + fp16 + i8mm`）。
2. **编译与安装脚本**：项目根目录提供交互式工具 `build-release.ps1`（支持双击打开数字菜单选择编译正式版/测试版/安装到设备，按 Enter 退出）。除非用户明确要求由 AI 执行编译或安装，否则代码修改完成后可提醒用户自行双击脚本编译，节省会话额度。
3. **书源 / 订阅源默认请求头**：制作任何书源或订阅源时，默认优先使用 **Windows 桌面版 Chrome User-Agent**，避免移动端页面阉割或反爬差异；对强反爬/JS 混淆站点优先采用内置 WebView 静默提取或参考内置 `book_source_creator` Skill。
4. **Git 安全红线**：未经明确指令，绝不执行 `git push` 或破坏性重置操作。
5. **沟通风格**：使用简洁中文、GitHub 风格 Markdown；引用文件时提供可点击路径链接。
6. **省额度约定**：跨模块或新需求优先新开会话并引用本手册编号；同任务长会话可随时输入 `/compact` 压缩上下文；日常使用默认 Agent（1 倍消耗）。

---

## 一、主界面与核心入口（1.x）

| 编号 | 中文功能名 | 说明 | 核心文件（相对 `app/src/main/java/io/legado/app/`） |
|---|---|---|---|
| **1.1** | 主框架与底部导航 | 书架、发现、订阅、我的四栏切换 | `ui/main/MainActivity.kt` |
| **1.2** | 书架页 | 书籍列表、分组与书架管理 | `ui/main/bookshelf/BaseBookshelfFragment.kt`、`ui/main/bookshelf/style1/books/BooksFragment.kt` |
| **1.3** | 发现页 | 书源发现分类与列表浏览 | `ui/main/explore/ExploreFragment.kt`、`ui/main/explore/ExploreModernView.kt` |
| **1.4** | 订阅主页 | RSS / 视频订阅源入口列表 | `ui/main/rss/RssFragment.kt`、`ui/main/rss/RssModernView.kt` |
| **1.5** | 我的页面 | 设置总入口、主题、规则管理等 | `ui/main/my/MyFragment.kt` |
| **1.6** | AI 悬浮入口（宠物/球） | 全局悬浮 AI 宠物与按钮（含红黄绿状态环） | `ui/main/chatentry/AiChatPetView.kt`、`ui/main/AiChatButtonView.kt` |
| **1.7** | 桌面宠物管理 | 宠物皮肤安装、切换与管理 | `ui/pet/PetManagerActivity.kt`、`help/pet/` |

---

## 二、AI 助理与 AI 设置（2.x）

| 编号 | 中文功能名 | 说明 | 核心文件（相对 `app/src/main/java/io/legado/app/`） |
|---|---|---|---|
| **2.1** | AI 助理聊天页 | 聊天主界面、输入框、思考折叠框、顶部本地模型四态悬浮加载/卸载按钮 | `ui/config/AiChatActivity.kt` |
| **2.2** | AI 聊天引擎与工具循环 | OpenAI / 本地 GGUF 统一对话、流式输出、MCP 工具调用、上下文压缩 | `help/ai/AiChatClient.kt` |
| **2.3** | AI 设置总菜单 | 供应商、本地模型、技能、悬浮入口、AI 净化、AI 助理、AI 听书、AI 翻译 | `ui/config/AiConfigMenuScreen.kt`、`ui/config/AiConfigMenuFragment.kt` |
| **2.4** | AI 设置子页调度 | 管理各 AI 设置子页面切换、模型选择器弹窗、GGUF 文件导入 | `ui/config/AiConfigFragment.kt` |
| **2.5** | AI 供应商与模型管理 | 远程 API 提供商列表、模型拉取与本地虚拟供应商注入（`providersWithLocal`） | `help/ai/AiProviderStore.kt`、`help/ai/AiManager.kt`、`ui/config/AiProviderListScreen.kt`、`ui/config/AiProviderDetailScreen.kt` |
| **2.6** | AI 模型选择面板 | AI 助理 / 净化 / 听书 / 翻译通用的底部模型选择抽屉与能力过滤 | `ui/config/AiModelSelectionSheet.kt`、`ui/config/AiAssistantConfigUi.kt` |
| **2.7** | AI 配置项与偏好键 | AI 各项开关、选中模型、思考深度、对话透明度等持久化配置 | `help/ai/AiConfig.kt`、`constant/PreferKey.kt` |
| **2.8** | AI 技能（Skills）管理 | 应用内 Skill 列表、导入导出、内置书源制作 Skill 资产 | `ui/config/AiSkillScreens.kt`、`app/src/main/assets/skills/book_source_creator/SKILL.md` |
| **2.9** | 内置 MCP 工具目录 | 暴露给 AI 助理操作书架、书源、订阅源、调试等内部能力 | `web/mcp/` |

---

## 三、端侧本地模型（GGUF）与 AI 翻译（3.x）

| 编号 | 中文功能名 | 说明 | 核心文件（相对 `app/src/main/java/io/legado/app/`） |
|---|---|---|---|
| **3.1** | 本地模型管理页 | 任意 `.gguf` 导入、7 款旗舰预置卡片、底部 HuggingFace 最新 GGUF 实时筛选下载、内存释放 | `ui/config/AiLocalModelsScreen.kt` |
| **3.2** | 本地模型仓库与下载器 | 预置清单、自定义 GGUF 持久化、HF API 检索、能力自动识别（思考/工具） | `help/translate/LocalHyMtModelManager.kt` |
| **3.3** | 端侧推理调度引擎 | `llama.cpp` 生命周期、多轮原生模板（Qwen3.5/Gemma 4/DeepSeek）、四态状态流、翻译清洗 | `help/translate/LocalHyMtTranslator.kt`、`help/translate/HyMtNative.kt` |
| **3.4** | 本地模型 AI 适配层 | 将本地 GGUF 封装为通用 `AiProvider`，供 AI 净化/听书/翻译/聊天调用 | `help/ai/LocalGgufAiProvider.kt` |
| **3.5** | 原生 C++ 推理核心 | `llama.cpp` JNI 封装、`dotprod+fp16+i8mm` + `llamafile` 加速、KV 复用、24ms 自适应流式、算子级中断 | `app/src/main/cpp/hymt_jni.cpp`、`app/src/main/cpp/CMakeLists.txt` |
| **3.6** | AI 翻译设置页 | 翻译模型选择、总开关、目标语言、Google 兜底翻译开关 | `ui/config/AiTranslateSettingsScreen.kt`、`ui/config/translate/TranslateConfigActivity.kt`（跳转兼容） |
| **3.7** | 翻译调度核心 | AI 翻译（本地/API）+ Google 兜底翻译与缓存调度 | `help/translate/TranslateConfig.kt`、`help/translate/BookTitleTranslator.kt` |
| **3.8** | 翻译记录与分类字典 | 合并后的双标签页（分类字典 \| 翻译记录），跨引擎管理译名与章节翻译历史 | `ui/config/translate/CategoryDictionaryActivity.kt`、`ui/config/translate/TranslateHistoryManageView.kt`、`help/translate/TranslateHistoryStore.kt` |

---

## 四、原生视频播放器与网页解析（4.x）

| 编号 | 中文功能名 | 说明 | 核心文件（相对 `app/src/main/java/io/legado/app/`） |
|---|---|---|---|
| **4.1** | 原生视频播放器 UI | 组件化控制层、手势/HUD/缓冲条、倍速、选集、片头尾提示、PiP 画中画与音轨/字幕 | `ui/video/VideoPlayerActivity.kt`、`ui/video/VideoPlayerScreen.kt`、`ui/video/VideoControlComponents.kt`、`ui/video/VideoPlayerViewModel.kt` |
| **4.2** | 片头/片尾跳过面板 | 按作品优先（回退源默认）配置跳过片头/片尾秒数、一键设为当前进度/剩余时长 | `ui/video/VideoSkipSheet.kt`、`ui/video/VideoSettings.kt` |
| **4.3** | 视频双内核与防盗链引擎 | Media3 主内核 + 精简 arm64 IJKPlayer 兜底、OkHttp 防盗链、M3U8 去广告清洗、外部播放器 Header 透传 | `help/video/`（`VideoPlayerEngine`、`Media3VideoEngine`、`IjkVideoEngine`、`VideoOkHttpDataSource`、`M3u8AdCleaner`、`ExternalVideoPlayerHelper`）、`model/VideoPlay.kt`、`help/gsyVideo/VideoPlaybackBridge.kt` |
| **4.4** | 后台 WebView 池 | 供书源/订阅源 `webView: true` 静默加载 JS 混淆页与提取真实媒体地址 | `help/webView/WebViewPool.kt` |

---

## 五、阅读器与听书（5.x）

| 编号 | 中文功能名 | 说明 | 核心文件（相对 `app/src/main/java/io/legado/app/`） |
|---|---|---|---|
| **5.1** | 小说/漫画阅读页 | 正文渲染、翻页、菜单、换源、目录、书签与漫画模式 | `ui/book/read/ReadBookActivity.kt`、`ui/book/read/BaseReadBookActivity.kt`、`ui/book/read/ReadMenu.kt` |
| **5.2** | 书籍详情页 | 简介、封面、目录预览、加入书架、书名/简介翻译入口 | `ui/book/info/BookInfoActivity.kt` |
| **5.3** | 听书与 TTS 配置 | 语音朗读设置、AI 听书分镜、TTS 引擎与音色抽屉 | `ui/config/ReadAloudConfigScreen.kt`、`ui/config/TtsEngineConfigScreen.kt`、`help/tts/` |

---

## 六、书源与订阅源管理 / 调试（6.x）

| 编号 | 中文功能名 | 说明 | 核心文件（相对 `app/src/main/java/io/legado/app/`） |
|---|---|---|---|
| **6.1** | 书源管理与校验 | 书源列表、分组、批量校验 | `ui/book/source/manage/BookSourceActivity.kt`、`ui/book/source/manage/BookSourceCheckActivity.kt` |
| **6.2** | 书源编辑页 | 规则编辑、JS 规则代码编辑 | `ui/book/source/edit/BookSourceEditActivity.kt`、`ui/book/source/edit/JsSourceEditActivity.kt` |
| **6.3** | 书源调试页 | 实时搜索/详情/目录/正文调试、悬浮三色环 AI 宠物快速排错 | `ui/book/source/debug/BookSourceDebugActivity.kt`、`ui/book/source/debug/BookSourceDebugScreen.kt` |
| **6.4** | 订阅源管理与阅读 | RSS / 视频订阅源列表、分类页、文章/视频阅读与收藏 | `ui/rss/source/manage/RssSourceActivity.kt`、`ui/rss/article/RssSortActivity.kt`、`ui/rss/read/ReadRssActivity.kt` |
| **6.5** | 订阅源编辑与调试 | 订阅源规则编辑与调试 | `ui/rss/source/edit/RssSourceEditActivity.kt`、`ui/rss/source/debug/RssSourceDebugActivity.kt` |

---

## 七、规则管理与通用设置（7.x）

| 编号 | 中文功能名 | 说明 | 核心文件（相对 `app/src/main/java/io/legado/app/`） |
|---|---|---|---|
| **7.1** | 规则管理菜单 | TXT 目录规则、替换净化、字典规则、翻译记录与分类字典 | `ui/config/RuleConfigMenuScreen.kt`、`ui/config/RuleConfigMenuFragment.kt` |
| **7.2** | 替换净化与字典规则 | 正文替换规则、查词字典规则管理 | `ui/replace/ReplaceRuleActivity.kt`、`ui/dict/rule/DictRuleActivity.kt` |
| **7.3** | 设置总菜单与容器 | 所有设置页面的统一 Activity 宿主与浮动标题栏 | `ui/config/ConfigActivity.kt`、`ui/config/SettingsMenuScreen.kt` |
| **7.4** | 主题与外观设置 | 配色、液态玻璃、背景、字体缩放与主题管理 | `ui/config/ThemeConfigScreen.kt`、`ui/config/ThemeManagerScreen.kt`、`ui/design/` |
| **7.5** | 备份与存储设置 | WebDAV / 本地备份恢复、缓存清理 | `ui/config/BackupConfigScreen.kt`、`ui/config/StorageConfigScreen.kt` |

---

## 八、构建、脚本与外部资产（8.x）

| 编号 | 中文功能名 | 说明 | 文件路径（相对工作区根 `app/`） |
|---|---|---|---|
| **8.1** | 一键编译安装脚本 | 双击数字菜单编译正式版/测试版、ADB 安装、Enter 退出 | `legado-json/build-release.ps1` |
| **8.2** | 应用构建配置 | Gradle 依赖、签名、R8、NDK/CMake 配置 | `legado-json/app/build.gradle` |
| **8.3** | 书源/订阅源仓库 | 已制作并测试好的 JSON 源存放目录 | `legadoSkill/` |
| **8.4** | 书源制作规范手册 | 5 类源模板（S1~S5）、桌面 UA 规范、反爬/WebView 决策树与样本索引 | `legadoSkill/SOURCE_GUIDE.md` |
