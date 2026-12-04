# 书源校验流程说明

本文档基于当前源码 `app/src/main/java/io/legado/app/model/CheckSource.kt`、`app/src/main/java/io/legado/app/service/CheckSourceService.kt` 与 `app/src/main/java/io/legado/app/help/source/SourceContentProbe.kt` 整理，准确描述书源批量校验的配置项、执行阶段、结果分组与状态落库机制。

## 1. 入口与并发架构

- **配置与启动**：`CheckSource.start(context, sources)` 先调用 `CheckSourceTaskStore.begin(sources)` 初始化任务快照、置位 `Debug.isChecking = true`，再通过 `IntentData` 传递选中书源 URL 列表并启动前台服务 `CheckSourceService`（FGS 类型为 `FOREGROUND_SERVICE_TYPE_DATA_SYNC`）。
- **实时任务页面**：点击前台通知跳转 `BookSourceCheckActivity`，实时展示每个书源的当前阶段（`CheckSourceStage`：`DOMAIN` / `SEARCH` / `DISCOVERY` / `INFO` / `CATALOG` / `CONTENT`）、耗时、结果类型与最终状态（`CheckSourceTaskStore`）。
- **并发与批量落库**：
  - 使用固定线程池 `min(AppConfig.threadCount, AppConst.MAX_THREAD)`，通过 `Flow.onEachParallel(threadCount)` 并发校验。
  - 结果写入 `pendingUpdates` 缓冲区，每满 `64` 条或间隔满 `1000ms` 批量执行一次 `appDb.bookSourceDao.update(...)`，任务结束或取消时强制 flush。
  - 同时记录书源可达性状态至 `BookSourceReachabilityStore`，供后续换源与调试参考。

## 2. 校验配置项（`CheckSource`）

所有配置通过 `CacheManager` 持久化（由 `BookSourceCheckDialog` / `SourceCheckConfigDialog` 编辑）：

| 配置字段 | 缓存 Key | 默认值 | 说明 |
| --- | --- | --- | --- |
| `keyword` | — | `"我的"` | 搜索校验默认关键词（优先使用书源自身的 `checkKeyword`） |
| `timeout` | `checkSourceTimeout` | `180000L` (ms) | 单源总校验超时 |
| `wSourceComment` | `wSourceComment` | `true` | 失败时是否将错误摘要写入书源备注（开始时清理旧错误备注） |
| `checkDomain` | `checkDomain` | `false` | 是否先探测 `bookSourceUrl` 域名连通性 |
| `syncSiteName` | `checkSourceSyncSiteName` | `false` | 是否抓取网站真实标题并同步更新 `bookSourceName` |
| `checkSearch` | `checkSearch` | `true` | 是否校验搜索链路 |
| `checkDiscovery` | `checkDiscovery` | `true` | 是否校验发现链路 |
| `checkInfo` | `checkInfo` | `true` | 是否校验书籍详情页 |
| `checkCategory` | `checkCategory` | `true` | 是否校验目录页 |
| `checkContent` | `checkContent` | `true` | 是否校验正文或媒体/文件资源 |
| `blockSourceDialogs` | `checkSourceBlockDialogs` | `true` | 校验期间通过 `SourceInteractionPolicy` 拦截书源脚本弹窗与外跳播放 |
| `textMinLength` | `checkSourceTextMinLength` | `50` | 文本源正文最小可见字数阈值（`<= 0` 不限） |
| `checkImageReachable` | `checkSourceImageReachable` | `true` | 漫画/图片源是否抽样探测图片 URL 可达性 |
| `imageSampleCount` | `checkSourceImageSampleCount` | `2` | 图片源抽样张数（范围 `1..5`） |
| `checkAudioReachable` | `checkSourceAudioReachable` | `true` | 音频源是否探测首条音频流 URL 可达性 |
| `checkVideoReachable` | `checkSourceVideoReachable` | `true` | 视频源是否探测首条视频地址/流可达性 |
| `checkFileDownloadReachable` | `checkSourceFileDownloadReachable` | `true` | 文件源是否探测首条下载链接可达性 |

## 3. 单源执行流程（`doCheckSource`）

1. **前置清理**：调用 `Debug.startChecking(source)`，移除历史失效分组、`源名称获取失败` 与 `通过` 分组；若开启 `wSourceComment`，清除旧错误备注。
2. **弹窗与外跳拦截**：整个 `doCheckSource` 在 `SourceInteractionPolicy` 协程上下文和 `withTimeout(CheckSource.timeout)` 中运行。
   - 若书源脚本尝试拉起外部视频播放器（`SourceInteractionKind.VIDEO_PLAYER`），视为播放地址已成功解析，直接标记 `通过` 并通过校验。
   - 若书源脚本触发其他弹窗/交互请求并被拦截，写入 `已阻止弹窗` 分组，标记任务状态为 `BLOCKED`。
3. **域名校验（`checkDomain == true`）**：
   - 非 `http`/`https` 开头的 `bookSourceUrl`：写入 `非HTTP源地址` 并立即抛 `NoStackTraceException`。
   - HTTP(S) 源：若同时开启 `syncSiteName`，调用 `SourceContentProbe.probeWebsiteTitleAwait`（带 `titleProbeCache` 去重与 3500ms 超时）同时检测可达性与标题；否则使用 TCP Socket 探测（2000ms 超时）。不可达则写入 `域名失效` 并终止。
4. **搜索校验（`checkSearch == true`）**：
   - JS 源或 `searchUrl` 非空时，调用 `WebBook.searchBookAwait`；结果为空写入 `搜索失效`，非空则对首本书执行 `checkBook(..., isSearchBook = true)`。
   - 普通源 `searchUrl` 为空则写入 `搜索链接规则为空`。
5. **发现校验（`checkDiscovery == true` 且 `exploreUrl` 非空）**：
   - 解析 `source.exploreKinds()`（同时收集分类标题用于后续 R18 识别）；首个可用分类 URL 为空则写入 `发现规则为空`。
   - 调用 `WebBook.exploreBookAwait`；结果为空写入 `发现失效`，非空则对首本书执行 `checkBook(..., isSearchBook = false)`。
6. **详情 / 目录 / 分类型内容校验（`checkBook`）**：
   - **详情（`checkInfo`）**：当 `book.tocUrl` 为空或为文件源时调用 `WebBook.getBookInfoAwait`。
   - **文件源（`BookSourceType.file`）**：跳过目录，若开启 `checkContent`，校验 `book.downloadUrls` 非空并按 `checkFileDownloadReachable` 探测首条链接。
   - **目录（`checkCategory`）**：拉取章节列表，过滤卷名占位项后取前 2 章；目录为空写入 `搜索目录失效` / `发现目录失效`。
   - **正文与资源（`checkContent`）**：拉取首章内容并按 `source.bookSourceType` 分类校验：
     - **文本**：统计可见字数，为空或小于 `textMinLength` 抛 `ContentEmptyException`（写入 `搜索正文失效` / `发现正文失效`）。
     - **图片/漫画**：提取去重图片列表，开启 `checkImageReachable` 时抽样 `1..5` 张探测可达性，全部失败则报错。
     - **音频**：提取首条 HTTP 音频地址，开启 `checkAudioReachable` 时探测可达性。
     - **视频**：提取首条 HTTP 视频地址，开启 `checkVideoReachable` 时按直链/网页类型探测可达性。
7. **站点名称同步与 R18 自动分组**：
   - 若开启 `syncSiteName` 且至少启用了域名/搜索/发现之一：优先复用域名或内容阶段捕获的页面标题更新 `bookSourceName`，获取失败则写入 `源名称获取失败`。
   - 通过 `BookSourceR18Detector.isR18(source, r18ExtraTexts)` 自动识别 R18 书源并追加 `BookSourceR18Detector.R18_GROUP_NAME` 分组（保留原有分组）。
8. **最终判定**：
   - 若仍存在任何失效分组（`source.getInvalidGroupNames()` 非空），抛出 `NoStackTraceException` 归为失败。
   - 否则写入 `通过` 分组，标记可达与任务通过，并记录 `source.respondTime`。

## 4. 异常与写入分组汇总

| 触发条件 | 写入分组 |
| --- | --- |
| 全部启用阶段通过（或视频源成功解析外跳播放地址） | `通过` |
| 触发书源脚本弹窗被 `SourceInteractionPolicy` 拦截 | `已阻止弹窗` |
| 单源总耗时超过 `CheckSource.timeout` | `校验超时` |
| 抛出 `ScriptException` / `WrappedException` | `js失效` |
| 其他非 `NoStackTraceException` 异常 | `网站失效` |
| 域名校验时源地址非 HTTP(S) | `非HTTP源地址` |
| 域名不可访问 | `域名失效` |
| 搜索地址为空 / 搜索结果为空 | `搜索链接规则为空` / `搜索失效` |
| 发现规则为空 / 发现结果为空 | `发现规则为空` / `发现失效` |
| 搜索或发现链路目录/正文为空 | `搜索目录失效` / `发现目录失效` / `搜索正文失效` / `发现正文失效` |
| 开启同步源名称但未提取到有效站点标题 | `源名称获取失败` |
| 命中 R18 规则特征 | `BookSourceR18Detector.R18_GROUP_NAME`（追加，不覆盖其他分组） |
