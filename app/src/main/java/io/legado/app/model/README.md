# 核心业务与解析模型（`io.legado.app.model`）

本包承载阅读器、听书、漫画、视频、书源引擎与规则解析的核心业务模型：

## 核心子包
- `analyzeRule/`：规则解析引擎（CSS/Jsoup、XPath、JSONPath、正则、Rhino JS 脚本求值）
- `epub/`：EPUB 专项解析与资源处理
- `jsSource/`：单文件 JavaScript 书源运行时支持
- `localBook/`：本地电子书（TXT/EPUB/MOBI/PDF/UMD）导入与解析
- `login/`：书源/订阅源登录流程与会话管理
- `remote/`：WebDAV 等远程书籍访问与同步
- `rss/`：订阅源文章抓取与解析
- `webBook/`：在线书源搜索、发现、详情、目录与正文抓取

## 主要顶层模型
- `ReadBook` / `ReadManga` / `ReadAloud` / `AudioPlay` / `VideoPlay`：文本、漫画、朗读、有声书与视频阅读/播放核心控制器
- `ListeningPlaybackCoordinator`：听书与音频播放协调器
- `CheckSource` / `CheckSourceTaskStore`：书源校验配置与实时任务状态存储
- `Debug` / `SearchBook` / `CacheBook` / `Download`：源调试、跨源搜书与缓存下载调度
