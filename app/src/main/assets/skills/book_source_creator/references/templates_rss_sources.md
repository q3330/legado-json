# Legado 订阅源制作与视频转订阅模板（RssSource）

当目标是**资讯/图集/视频站点**，尤其是以下场景时，应优先制作 **订阅源（`RssSource`）**：
1. 视频书源（`bookSourceType = 4`）无法提取直链，或直链带有加密切片/防盗链/复杂 DPlayer 逻辑导致阅读内置播放器无法播放；
2. 站点以多分区分类浏览为主（如「视频1区 / 视频2区 / 视频3区」），直接用阅读内置 RSS WebView 打开原网页即可原生播放视频。

## 1. 视频站订阅源的两种播放模式（按优先级选择）

### 模式 A（首选）：静默后台 WebView 提取直链 → 直达应用内置原生播放器（`type = 2`）
适用于强 JS 混淆/反爬，但在 WebView 渲染后的详情页 DOM 中能提取出 `.m3u8` / `.mp4` 直链（如 `a.ep-btn[data-url]`）的视频站：
- `type`: **`2`**（直接打开应用内置原生 `VideoPlayerActivity`，支持手势倍速、小窗、片头片尾跳过，**零网页闪烁、免手动点播放**）
- `ruleLink`: 末尾追加 `,{"webView":true,"webViewDelayTime":1500}`（如 `.vod-txt a@href##$##,{"webView":true,"webViewDelayTime":1500}`），让后台无头 `BackstageWebView` 静默渲染详情页；
- `ruleContent`: **必须返回纯视频直链字符串**（如 `a.ep-btn[data-url]@data-url`），**严禁**留空或返回 `<div...>` 等 HTML（`VideoPlay.kt` 会把 `<` 开头的内容误当 `.mpd` 文本处理）；
- `ruleNextPage`: **`"PAGE"`** —— 当 `sortUrl` 已包含 `<,_{{page}}>` 与 `,{"webView":true,"webViewDelayTime":1500}` 时，自动复用当前分类 URL 递增页码翻页。

### 模式 B（兜底）：内置 WebView 打开原网页播放（`type = 0`）
仅当视频流无法提取直链、强加密或原生 ExoPlayer 确实无法解码时使用：
- `type`: **`0`（必须填 `0` 网页模式！）** —— `ReadRss.kt` 只有 `type = 0` 才会打开内置 WebView（`ReadRssActivity`）；
- `ruleLink`: 保持纯净网页 URL（如 `.vod-txt a@href`，不加 `,{"webView":true}`）；
- `ruleContent`: **`""`（留空）**，`enableJs: true`、`loadWithBaseUrl: true`、`enabledCookieJar: true`；
- `injectJs`: 可用于隐藏顶部分类/广告/推荐（仅保留播放器区域）、自动点击播放按钮，或在 Android WebView 原生 HLS 异常时强制 `DPlayer` 走 `type: 'customHls'` + `new Hls({ enableWorker: false })`。

## 2. 标准模板（强 JS 混淆 / 动态渲染视频站）

```json
[
  {
    "sourceUrl": "https://example.com/#v1",
    "sourceName": "站点名·视频1区",
    "sourceIcon": "",
    "sourceGroup": "AI制作书源,视频",
    "sourceComment": "内置 WebView 渲染列表并直接打开原网页播放视频",
    "enabled": true,
    "enabledCookieJar": true,
    "header": "{\"User-Agent\":\"Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36\",\"Referer\":\"https://example.com/\"}",
    "sortUrl": "分类A::/vod/list_1<,_{{page}}>.html,{\"webView\":true,\"webViewDelayTime\":1500}\n分类B::/vod/list_2<,_{{page}}>.html,{\"webView\":true,\"webViewDelayTime\":1500}",
    "singleUrl": false,
    "articleStyle": 1,
    "ruleArticles": "div.vod:not(.adv)",
    "ruleNextPage": "PAGE",
    "ruleTitle": ".vod-txt a@text",
    "rulePubDate": ".vod-date@text",
    "ruleDescription": "",
    "ruleImage": ".vod-img img@data-original||.vod-img img@src",
    "ruleLink": ".vod-txt a@href##$##,{\"webView\":true,\"webViewDelayTime\":1500}",
    "ruleContent": "a.ep-btn[data-url]@data-url",
    "enableJs": true,
    "loadWithBaseUrl": true,
    "type": 2,
    "searchUrl": "/search.html?q={{key}}&page={{page}},{\"webView\":true,\"webViewDelayTime\":1500}"
  }
]
```

## 3. 多分区拆分与去重规范

- `RssSource.sourceUrl` 是数据库主键（`@PrimaryKey`）。
- 若站点有多个大区（例如视频 1/2/3 区，合计 30+ 分类），直接堆进一个订阅源会导致 Tab 过长且容易出现同名分类冲突。
- 推荐拆分为多个 `RssSource` 对象放在同一个 JSON 数组中，使用 URL hash 区分主键（如 `https://example.com/#v1`、`https://example.com/#v2`、`https://example.com/#v3`），并用统一的 `sourceGroup` 归组；相对链接 `/vod/list_1.html` 仍会自动基于 `https://example.com/` 正确解析。

## 4. 订阅源 MCP 调试与保存流程

1. 先用 `book_source_inspect_dom(..., use_web_view=true)` 提取真实导航分类与列表 DOM；
2. 用 `book_source_eval_rule` 单步验证 `ruleArticles`、`ruleTitle`、`ruleLink`、`ruleImage`、`rulePubDate`；
3. 调用 `rss_source_save`（单个）或 `rss_source_import`（批量多个分区）写入后，立即调用 `rss_source_debug(source_url=...)` 进行真机列表解析调试；
4. 若某字段提取异常，可传 `source_override` 快速验证修复，再调用 `rss_source_save` 更新保存。
