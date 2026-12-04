# Web 与 MCP 服务层（`io.legado.app.web`）

本包基于 NanoHTTPD 提供本地/局域网 HTTP、WebSocket 与原生 MCP 服务：

- `HttpServer.kt`：Web 书架与规则管理 HTTP 服务（默认端口 `1122`，含局域网 CORS 白名单限制；接口说明见仓库根目录 `api.md`）
- `WebSocketServer.kt`：书源调试、订阅源调试与在线搜书 WebSocket 服务
- `mcp/`：原生 Model Context Protocol（MCP）服务端实现（`McpHttpServer.kt`、`McpServer.kt`、`McpInternalChannel.kt`、`McpInternalToolCatalog.kt` 及各模块处理器，默认端口 `1124`；完整文档见 `docs/MCP_API.md`）
- `socket/`：WebSocket 会话处理（`BookSourceDebugWebSocket`、`RssSourceDebugWebSocket`、`BookSearchWebSocket`）
- `utils/`：静态资源加载、MIME 与请求辅助工具
