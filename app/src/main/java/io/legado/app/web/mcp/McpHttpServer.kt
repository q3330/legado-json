package io.legado.app.web.mcp

import fi.iki.elonen.NanoHTTPD
import io.legado.app.service.McpService
import java.net.InetAddress

class McpHttpServer(
    hostname: String?,
    port: Int
) : NanoHTTPD(hostname, port) {

    constructor(port: Int) : this(null, port)

    override fun serve(session: IHTTPSession): Response {
        val remoteIp = session.remoteIpAddress
        if (!isAllowedClientIp(remoteIp)) {
            return newFixedLengthResponse(
                Response.Status.FORBIDDEN,
                "application/json; charset=utf-8",
                """{"error":"MCP server only allows localhost or private LAN clients"}"""
            )
        }
        val origin = session.headers["origin"]
        if (!origin.isNullOrBlank() && !isAllowedOrigin(origin)) {
            return newFixedLengthResponse(
                Response.Status.FORBIDDEN,
                "application/json; charset=utf-8",
                """{"error":"Cross-origin requests from external sites are not allowed"}"""
            )
        }
        McpService.serve()
        val contentType = ContentType(session.headers["content-type"]).tryUTF8()
        session.headers["content-type"] = contentType.contentTypeHeader
        val files = HashMap<String, String>()
        val postData = if (session.method == Method.POST) {
            try {
                session.parseBody(files)
            } catch (e: Exception) {
                return newFixedLengthResponse(
                    Response.Status.BAD_REQUEST,
                    "application/json; charset=utf-8",
                    """{"jsonrpc":"2.0","error":{"code":-32700,"message":"Invalid request body"}}"""
                )
            }
            files["postData"]
        } else {
            null
        }
        return McpServer.serve(session.method, session.uri, postData)
    }

    companion object {
        internal fun isAllowedOrigin(origin: String): Boolean {
            val host = runCatching { java.net.URI(origin.trim()).host }.getOrNull() ?: return false
            if (host.equals("localhost", ignoreCase = true)) return true
            return isAllowedClientIp(host)
        }

        internal fun isAllowedClientIp(remoteIp: String?): Boolean {
            val cleaned = remoteIp?.trim()?.substringBefore('%').orEmpty()
            if (cleaned.isEmpty()) return false
            if (cleaned == "127.0.0.1" || cleaned == "::1" || cleaned == "0:0:0:0:0:0:0:1") {
                return true
            }
            return runCatching {
                val address = InetAddress.getByName(cleaned)
                address.isLoopbackAddress || address.isSiteLocalAddress || address.isLinkLocalAddress
            }.getOrDefault(false)
        }
    }
}
