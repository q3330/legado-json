**2026/12/04**

* **离线翻译引擎与译文管理调整**：
  * 移除本地 GGUF 大模型（`llama.cpp` / `hymt_jni`）及相关 C++ 构建，恢复轻量级 **Google ML Kit（`com.google.mlkit:translate:17.0.3`）** 作为离线兜底翻译引擎（保留远程 AI API 与 Google 在线翻译），大幅精简安装包体积与内存占用。
  * 「分类字典」升级为「译文管理」（分类字典 + 翻译记录），统一支持检索、分组编辑与按源同步。
* **书架、漫画阅读器与缓存治理**：
  * 书架页重构为单 `ComposeView` 承载，消除 `ViewPager2` / Fragment 嵌套切换开销并统一顶栏与导航栏手势体验。
  * 漫画阅读器优化图片预加载与双指/切页加载稳定性，新增 90° 画面旋转与首尾去广告图快捷入口。
  * 新增智能缓存清理机制 `SmartCacheCleaner`（配额限制 + LRU 自动清理），防止图片/视频缓存无限膨胀。
* **NG 视觉体系与跨模块 UI 复用收口**：
  * 完成 5 阶段 NG 主题统一（顶栏、表单、弹窗、导航栏与液态玻璃表面参数一致化），统一 Compose 与残余 View 页面样式。
  * 分 4 批完成跨模块重复 UI 收口（通用源管理页、分组/排序/编辑弹窗、导入抽屉 `SourceImportDrawer`、换源通用组件 `ChangeSourceCommonUi`、源调试页脚手架 `SourceDebugComponents`、发现/订阅顶栏 `MainSourceTopBar` 及源校验配置弹窗 `SourceCheckConfigDialog`），各模块业务逻辑、ViewModel 与 DAO 保持完全独立。
* **项目文档全面更新与清理**：
  * 清理 9 个失效或重复的历史文档与空占位 README，同步重写/更新根目录文档、`docs/` 接口与设计文档及源码包 README，并在 `PROJECT_MAP.md` 中补全 `docs/` 索引。

---

**2026/12/02**

* **Android 16（API 36）深度适配与架构现代化**：
  * 全工程 6 个模块统一将 `minSdk` 提升至 `33`（Android 13）、`compileSdk / targetSdk = 36`（Android 16），移除 `coreLibraryDesugaring`、V1 签名、历史存储权限与大量旧版本兼容死代码。
  * **100% 16 KB 页大小对齐**：`hymt_jni` 增加 `-Wl,-z,max-page-size=16384`，启用 `useLegacyPackaging = false`，全包 9 个 `arm64-v8a` 原生 `.so` 均满足 16 KB ELF 与 ZIP 不压缩直映射对齐。
  * 开启全局预测性返回手势（`enableOnBackInvokedCallback="true"`），移除 `BaseActivity` 无条件返回拦截，为视频播放器接入动态 `BackHandler`。
  * 全面清除废弃的 `systemUiVisibility` / `statusBarColor` / `navigationBarColor`，统一收敛至 `WindowCompat` / `WindowInsetsController` Edge-to-Edge。
  * 为全部 10 个前台服务补齐显式 FGS Type（`WebService` / `McpService` 改为 `specialUse` 避免 `dataSync` 6 小时超时），移除 `BaseService.onCreate` 后台拉起权限页的 BAL 隐患，补齐动态广播 `RECEIVER_NOT_EXPORTED`，并为 `CacheBookService` 接入 Android 16 `NotificationCompat.ProgressStyle` 实时进度通知。
* **依赖升级与大幅减重（移除 8 组历史/停更依赖）**：
  * 升级 **Compose BOM** 至 `2025.12.00`（Compose `1.10.0` + Material 3 `1.4`）、`commons-text` 至 `1.15.0`；开启 Room 原生 Kotlin 代码生成；将 `settings.gradle.kts`、根 `build.gradle.kts` 及 5 个 `:modules:*` 子模块迁移至 Gradle Kotlin DSL（`.kts`），并替换废弃的 `applicationVariants` 为 `androidComponents.onVariants`。
  * 移除已废弃的 ONNX / ML Kit 旧离线翻译引擎、陈旧 Cronet（128.0）动态加载（统一收敛至 OkHttp 5 与静态 Chrome 136 桌面 UA）、SoundTouch JNI（TTS 变速不变调切换至 Media3 内置 `SonicAudioProcessor`）、`RenderScript Toolkit`（改用零依赖 Kotlin StackBlur）、`LiveEventBus`（改用轻量协程 `AppEventBus`）与 `Splitties`（改用轻量内部扩展，减少冷启动 `ContentProvider` 开销）。
  * 新增书源解析/加密引擎黄金回归测试 `BookSourceEngineCompatibilityTest`；`MD5Utils` 改用 Android 原生 JCA `MessageDigest`。
* **阅读、视频与导入体验优化**：
  * 去除阅读未加入书架的小说、漫画/图片、视频及听书退出时的「放入书架」确认弹窗，退出时直接静默清理临时记录。
  * 原生视频播放器新增重播、刷新流保持进度续播、IJKPlayer 硬解/软解切换、全屏右上角常驻屏显（网速/进度/时间）与工具面板；漫画阅读器首尾去广告图设置项上移至顶部。
  * 增强 `yuedu://` / `legado://` 一键导入与「网络导入」解析容错（修复含未编码 `&` 参数被截断及大小写路径兼容问题）。

---

**2026/11/24**

* **分类字典与翻译优化**：
  * 新增独立「分类字典」管理页（位于「规则管理 -> 翻译接口」下方），采用书源管理同款分组/列表布局，将「未翻译 / 已关联 / 预设」作为折叠分组；点击词条进入详情编辑页（编辑译文 + 关联书源列表，保存后自动同步）。
  * 预置 200+ 常见站点导航/排序词与 R18 视频/图片/小说常用英文分类对照表；支持使用当前翻译引擎一键翻译未翻译分类并保存。
  * 发现与订阅页展开分类弹窗的翻译按钮改为按源持久化的开关样式（绿色表示开启），仅在开启时匹配一次字典，不再每次打开弹窗重复请求翻译引擎。
  * 发现页（新版/旧版）书名批量翻译调整为每批 4 本，返回结果后再翻译下一批；书籍详情页翻译调整为严格顺序执行（书名 → 简介 → 目录 → 其他作品书名）。
* **发现、订阅、书架与详情页体验**：
  * 新版与旧版发现页、订阅页中间内容区的刷新按钮统一放置于右上角视图切换按钮左侧（移除旧版标题栏刷新按钮）。
  * 书籍详情页新增并默认启用「封面大图布局」（上方居中大图封面 + 单行滚动书名 + 标签，下方沿用原版信息卡片，可在详情页设置中切换）。
  * 书架顶部搜索栏旁新增「浏览历史」快捷入口，支持按全部 / 文本 / 图片 / 视频 / 音频 / 订阅分类筛选与检索。
  * 去除视频正文选集与视频播放器控制栏中的手动下载按钮；视频、图片、文本打开阅读即自动静默缓存到本地（视频缓存支持 2GB 自动 LRU 淘汰）。
* **AI 助手、本地记忆与 MCP 增强**：
  * 新增应用级后台执行器 `AiChatSessionRunner`，退出聊天页面后书源制作等长任务继续在后台运行并自动持久化到数据库；重新进入聊天页自动恢复活跃/运行中会话及未发送输入草稿。
  * 大幅降低多轮 AI Token 消耗：剥离历史轮次 `reasoning_content`、裁剪较早轮次大体积工具输出、单次工具结果上限收敛至 32K、按预估阈值及时触发上下文压缩。
  * 修复本地记忆系统多处问题：关闭记忆时不注入记忆工具 Schema 与提示词；开启时免去额外 `agent_memory_status_get` 往返；修复部分回执确认误删待确认提示的 Bug；`agent_memory_upsert` 增加自然键去重并精简回显负载。
  * 书源调试页支持一键召唤 AI 解析与修复报错；MCP 新增仅本机/局域网访问限制、跨站 `Origin` 校验、异常体 400 容错与切网自动重绑定；AI 保存书源自动归入「AI制作书源」分组。
* **安全、稳定性与代码清理**：
  * 修复 `BookmarkDao` 书签检索 SQL 优先级导致跨书泄露的 Bug；为分类字典与翻译历史增加 `.tmp` 原子写入保护。
  * 备份/恢复体系新增 `PreferKey.aiProvidersJson`（含 AI API Key）AES 加密备份，并将翻译引擎配置、分类字典与翻译历史纳入备份与恢复。
  * 收紧 `HttpServer` CORS 反射策略与 `NetworkLog` 内存上限（`200 × 64KB` + `ThreadLocal` 日期格式化）；修复 `VideoPlaybackBridge.detach` 引用残留与 2 处失配单元测试。
  * 清理 41 个零引用死文件（旧 `lib/prefs/` 包与 30 个零引用 XML 布局）、移除未使用依赖（`swiperefreshlayout`、`viewpager2`）并更新过时 Gradle 配置。
