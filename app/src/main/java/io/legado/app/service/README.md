# Android 前台与后台服务（`io.legado.app.service`）

所有前台服务均已适配 Android 16 显式 FGS Type 声明：

- `AudioPlayService`：有声书音频播放服务（`mediaPlayback`）
- `VideoPlayService`：原生视频播放服务（`mediaPlayback`）
- `BaseReadAloudService`：朗读前台服务抽象基类
- `HttpReadAloudService`：在线 / 插件 TTS 朗读服务（`mediaPlayback`）
- `TTSReadAloudService`：系统 TTS 朗读服务（`mediaPlayback`）
- `CacheBookService`：书籍正文离线缓存服务（`dataSync`，支持 Android 16 实时进度通知）
- `DownloadService`：通用文件下载服务（`dataSync`）
- `ExportBookService`：本地书籍导出服务（`dataSync`）
- `CheckSourceService`：书源并发校验服务（`dataSync`）
- `WebService`：局域网 Web 管理与阅读服务（`specialUse`）
- `McpService`：原生 MCP HTTP 服务（`specialUse`）
- `WebTileService`：系统快捷设置磁贴服务（快速开关 Web 服务）
