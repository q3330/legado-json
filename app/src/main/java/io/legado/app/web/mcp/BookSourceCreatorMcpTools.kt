package io.legado.app.web.mcp

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookSource
import io.legado.app.help.http.BackstageWebView
import io.legado.app.help.http.HttpCaptureHelper
import io.legado.app.model.analyzeRule.AnalyzeRule
import io.legado.app.model.analyzeRule.AnalyzeUrl
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject
import io.legado.app.web.mcp.McpModuleSupport.bool
import io.legado.app.web.mcp.McpModuleSupport.field
import io.legado.app.web.mcp.McpModuleSupport.int
import io.legado.app.web.mcp.McpModuleSupport.result
import io.legado.app.web.mcp.McpModuleSupport.string
import io.legado.app.web.mcp.McpModuleSupport.tool
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import splitties.init.appCtx
import java.net.URI

/** Native MCP tools for fetching real HTML, sniffing WebView streams, and evaluating Legado rules. */
internal object BookSourceCreatorMcpTools {

    private val CHARSET_HEADER_REGEX = Regex("""charset=([A-Za-z0-9_.-]+)""", RegexOption.IGNORE_CASE)
    private val META_CHARSET_REGEX = Regex(
        """<meta[^>]+charset\s*=\s*["']?([A-Za-z0-9_.-]+)""",
        RegexOption.IGNORE_CASE
    )
    private val LAZY_IMAGE_ATTRS = listOf("data-original", "data-src", "data-lazy", "data-echo", "data-webp")
    private val ANTI_BOT_MARKERS = listOf(
        "_cf_chl_opt",
        "challenges.cloudflare.com",
        "Just a moment...",
        "Attention Required! | Cloudflare",
        "cf-browser-verification",
        "cf_chl_prog",
        "cdn-cgi/challenge-platform",
        "Verify you are human",
        "Checking your browser before accessing",
        "Enable JavaScript and cookies to continue",
        "ddos-guard",
        " SafeLine ",
        "雷池",
        "宝塔防火墙",
        "网站防火墙",
        "安全狗",
        "创宇盾",
        "人机验证",
        "安全验证",
        "浏览器安全检查",
        "正在进行安全检查",
        "5秒盾",
    )

    fun tools(): List<Map<String, Any>> = listOf(
        tool(
            "book_source_inspect_dom",
            "Preferred low-token webpage inspector: fetches a URL via Legado Cronet/WebView, strips scripts/styles/SVGs, and returns a compact structured DOM skeleton (search forms, nav categories, top repeated card containers with 1 sample card HTML, content/gallery containers, lazy image attrs, pagination, and top-2 matched historical rule templates). Uses ~90% fewer tokens than book_source_fetch_html.",
            mapOf(
                "url" to field("string", "Target URL or Legado URL rule"),
                "tag" to field("string", "Optional saved BookSource.bookSourceUrl to reuse headers/cookies/jsLib"),
                "source_override" to field("object", "Optional temporary BookSource JSON object to reuse headers/cookies/jsLib"),
                "use_web_view" to field("boolean", "Optional: allow or force WebView rendering"),
                "js" to field("string", "Optional JavaScript executed in WebView after page load"),
                "source_type" to field("integer", "Optional target bookSourceType (0=text,1=audio,2=image,3=file,4=video) to improve template matching"),
                "include_templates" to field("boolean", "Include top-2 matched historical rule templates from the distilled corpus, default true"),
                "timeout_seconds" to field("integer", "Timeout in seconds, 1..120, default 30")
            ),
            "url"
        ),
        tool(
            "book_source_match_templates",
            "Query the offline distilled library of 148 high-frequency Legado rule archetypes (distilled from 28,180 book sources + 2,904 RSS sources) by source kind/type, DOM class/id keywords, and site features (post, charset_gbk, lazy_img, jsonpath, xpath, next_content, next_toc, webview, source_regex, js_rule).",
            mapOf(
                "kind" to mapOf(
                    "type" to "string",
                    "enum" to listOf("book", "rss"),
                    "description" to "Source kind: book or rss, default book"
                ),
                "source_type" to field("integer", "Optional bookSourceType (0=text,1=audio,2=image,3=file,4=video) when kind=book"),
                "dom_keywords" to mapOf(
                    "type" to "array",
                    "items" to mapOf("type" to "string"),
                    "description" to "Optional DOM class/id/tag keywords observed on the target site (e.g. ['bookbox','item','list','data-original'])"
                ),
                "features" to mapOf(
                    "type" to "array",
                    "items" to mapOf("type" to "string"),
                    "description" to "Optional feature tags (post, charset_gbk, lazy_img, jsonpath, xpath, next_content, next_toc, webview, source_regex, js_rule, maccms)"
                ),
                "limit" to field("integer", "Max templates to return, 1..5, default 3")
            )
        ),
        tool(
            "book_source_fetch_html",
            "Fetch raw webpage HTML or API response via Legado AnalyzeUrl (powered by Cronet HTTP/2/3 + TLS and automatic WebView fallback when encountering 403/503/Cloudflare/JS challenges) with automatic charset and lazy-image detection. Prefer book_source_inspect_dom first to save tokens; use this when raw HTML/JSON fragments are needed.",
            mapOf(
                "url" to field("string", "Target URL or Legado URL rule"),
                "tag" to field("string", "Optional saved BookSource.bookSourceUrl to reuse headers/cookies/jsLib"),
                "source_override" to field("object", "Optional temporary BookSource JSON object to reuse headers/cookies/jsLib"),
                "use_web_view" to field("boolean", "Optional: allow or force WebView rendering ({\"webView\":true}) for this fetch to bypass Cloudflare 5s shield / JS challenge / 403 WAF"),
                "js" to field("string", "Optional JavaScript executed in WebView after page load"),
                "source_regex" to field("string", "Optional WebView resource sniff regex"),
                "offset" to field("integer", "UTF-16 character offset into body, default 0"),
                "max_chars" to field("integer", "Maximum returned characters, 500..80000, default 6000"),
                "timeout_seconds" to field("integer", "Timeout in seconds, 1..120, default 30")
            ),
            "url"
        ),
        tool(
            "book_source_webview_capture",
            "Render a page in background WebView (mode='webview') to execute JS / sniff video or audio URLs via source_regex, or capture and replay sub-requests (mode='capture_requests') to discover hidden APIs and streams.",
            mapOf(
                "url" to field("string", "Target http/https URL"),
                "tag" to field("string", "Optional saved BookSource.bookSourceUrl"),
                "source_override" to field("object", "Optional temporary BookSource JSON object"),
                "mode" to mapOf(
                    "type" to "string",
                    "enum" to listOf("webview", "capture_requests"),
                    "description" to "Execution mode, default webview"
                ),
                "js" to field("string", "Optional JavaScript executed after page load"),
                "source_regex" to field("string", "Optional media/resource sniff regex for webview mode"),
                "override_url_regex" to field("string", "Optional redirect intercept regex for webview mode"),
                "include_regex" to field("string", "Optional request URL include regex for capture_requests mode"),
                "exclude_regex" to field("string", "Optional request URL exclude regex for capture_requests mode"),
                "wait_ms" to field("integer", "Extra wait time after page load in ms, 0..30000, default 2500"),
                "max_requests" to field("integer", "Max captured requests in capture_requests mode, 1..200, default 50"),
                "replay_response" to field("boolean", "Replay matched GET/HEAD requests in capture_requests mode, default true"),
                "replay_only_matched" to field("boolean", "Only replay matched requests, default true"),
                "offset" to field("integer", "UTF-16 character offset for webview body, default 0"),
                "max_chars" to field("integer", "Maximum returned body chars, 500..80000, default 20000"),
                "timeout_seconds" to field("integer", "Timeout in seconds, 1..120, default 35")
            ),
            "url"
        ),
        tool(
            "book_source_eval_rule",
            "Evaluate Legado AnalyzeRule expressions (Default CSS, XPath, JSONPath, ##regex##, @js:) in memory against provided HTML/JSON or a fetched URL. Supports list_rule + batch field_rules sampling.",
            mapOf(
                "html" to field("string", "Optional HTML or JSON source text; if omitted, url must be provided"),
                "url" to field("string", "Optional base URL (or URL to fetch when html is omitted)"),
                "tag" to field("string", "Optional saved BookSource.bookSourceUrl"),
                "source_override" to field("object", "Optional temporary BookSource JSON object"),
                "list_rule" to field("string", "Optional list selector (e.g. bookList or chapterList)"),
                "rule" to field("string", "Optional single rule string to evaluate"),
                "field_rules" to field("object", "Optional map of field name to rule string for batch evaluation"),
                "is_url" to field("boolean", "Evaluate single rule as URL rule (resolving relative links), default false"),
                "sample_limit" to field("integer", "Max list elements to sample when list_rule is set, 1..20, default 5"),
                "timeout_seconds" to field("integer", "Fetch timeout if url is fetched, 1..120, default 30")
            )
        )
    )

    fun call(name: String, args: JsonObject): Map<String, Any?>? {
        if (tools().none { it["name"] == name }) return null
        return try {
            validate(name, args)
            val data: Any = when (name) {
                "book_source_inspect_dom" -> inspectDom(args)
                "book_source_match_templates" -> matchTemplates(args)
                "book_source_fetch_html" -> fetchHtml(args)
                "book_source_webview_capture" -> webViewCapture(args)
                "book_source_eval_rule" -> evalRule(args)
                else -> error("Unknown tool: $name")
            }
            result(name, data)
        } catch (e: Exception) {
            result(name, null, e.localizedMessage ?: e.javaClass.simpleName)
        }
    }

    private fun validate(name: String, args: JsonObject) {
        val definition = tools().single { it["name"] == name }
        @Suppress("UNCHECKED_CAST")
        val schema = definition["inputSchema"] as Map<String, Any>
        @Suppress("UNCHECKED_CAST")
        val properties = schema["properties"] as Map<String, Map<String, Any>>
        require(args.keySet().all { it in properties }) { "Unknown argument for $name" }
        @Suppress("UNCHECKED_CAST")
        val required = schema["required"] as List<String>
        required.forEach { key -> require(args.has(key)) { "$key is required" } }
        args.entrySet().forEach { (key, value) ->
            val type = properties.getValue(key)["type"]
            val valid = when (type) {
                "object" -> value.isJsonObject
                "array" -> value.isJsonArray
                "string" -> value.isJsonPrimitive && value.asJsonPrimitive.isString
                "boolean" -> value.isJsonPrimitive && value.asJsonPrimitive.isBoolean
                "integer" -> value.isJsonPrimitive && value.asJsonPrimitive.isNumber &&
                    runCatching { value.asBigDecimal.intValueExact() }.isSuccess
                else -> false
            }
            require(valid) { "$key must be $type" }
        }
        if (args.has("offset")) args.int("offset", 0)
        if (args.has("max_chars")) args.int("max_chars", 6_000, 500, 80_000)
        if (args.has("timeout_seconds")) args.int("timeout_seconds", 30, 1, 120)
        if (args.has("wait_ms")) args.int("wait_ms", 2_500, 0, 30_000)
        if (args.has("max_requests")) args.int("max_requests", 50, 1, 200)
        if (args.has("sample_limit")) args.int("sample_limit", 5, 1, 20)
        if (args.has("limit")) args.int("limit", 3, 1, 5)
        if (args.has("source_type")) args.int("source_type", 0, 0, 4)
        if (args.has("kind")) {
            val kind = args.string("kind", true)!!
            require(kind == "book" || kind == "rss") { "kind must be book or rss" }
        }
        if (args.has("mode")) {
            val mode = args.string("mode", true)!!
            require(mode == "webview" || mode == "capture_requests") {
                "mode must be webview or capture_requests"
            }
        }
    }

    private fun fetchHtml(args: JsonObject): Map<String, Any?> {
        val rawUrl = args.string("url", true)!!.trim()
        val timeoutSeconds = args.int("timeout_seconds", 30, 1, 120)
        val offset = args.int("offset", 0)
        val maxChars = args.int("max_chars", 6_000, 500, 80_000)
        val explicitUseWebView = args.bool("use_web_view")
        val js = args.string("js")?.takeIf { it.isNotBlank() }
        val sourceRegex = args.string("source_regex")?.takeIf { it.isNotBlank() }
        val alreadyWebView = explicitUseWebView == true || rawUrl.contains("\"webView\"", ignoreCase = true)
        val effectiveUrl = if (explicitUseWebView == true && !rawUrl.contains("webView", ignoreCase = true)) {
            appendWebViewOption(rawUrl)
        } else {
            rawUrl
        }
        val source = resolveBookSource(args, effectiveUrl)
        var response = runBlocking(Dispatchers.IO) {
            withTimeout(timeoutSeconds * 1000L) {
                AnalyzeUrl(
                    mUrl = effectiveUrl,
                    source = source,
                    callTimeout = timeoutSeconds * 1000L,
                    coroutineContext = coroutineContext
                ).getStrResponseAwait(
                    jsStr = js,
                    sourceRegex = sourceRegex,
                    useWebView = explicitUseWebView ?: true,
                    isTest = true
                )
            }
        }
        var body = response.body.orEmpty()
        var autoUpgradedToWebView = false
        val initialChallenge = isAntiBotOrChallengeResponse(response.code(), body)
        if (initialChallenge && !alreadyWebView && explicitUseWebView != false) {
            val webViewUrl = appendWebViewOption(rawUrl, delayTimeMs = 3500L)
            val fallbackResp = runCatching {
                runBlocking(Dispatchers.IO) {
                    withTimeout((timeoutSeconds.coerceAtLeast(35)) * 1000L) {
                        AnalyzeUrl(
                            mUrl = webViewUrl,
                            source = source,
                            callTimeout = (timeoutSeconds.coerceAtLeast(35)) * 1000L,
                            coroutineContext = coroutineContext
                        ).getStrResponseAwait(
                            jsStr = js,
                            sourceRegex = sourceRegex,
                            useWebView = true,
                            isTest = true
                        )
                    }
                }
            }.getOrNull()
            if (fallbackResp != null && !fallbackResp.body.isNullOrBlank()) {
                response = fallbackResp
                body = fallbackResp.body.orEmpty()
                autoUpgradedToWebView = true
            }
        }
        val contentType = runCatching { response.raw.header("Content-Type") }.getOrNull().orEmpty()
        val detectedCharset = detectCharset(contentType, body)
        val lazyAttrs = detectLazyAttributes(body)
        val hasCloudflare = isAntiBotOrChallengeResponse(response.code(), body)
        val window = mcpTextWindow(body, offset, maxChars)
        return linkedMapOf<String, Any?>(
            "url" to rawUrl,
            "final_url" to response.url,
            "status_code" to response.code(),
            "message" to response.message(),
            "call_time_ms" to response.callTime,
            "content_type" to contentType,
            "detected_charset" to detectedCharset,
            "has_cloudflare_challenge" to hasCloudflare,
            "auto_upgraded_to_webview" to autoUpgradedToWebView,
            "recommended_url_option" to if (autoUpgradedToWebView || hasCloudflare) ",{\"webView\":true}" else null,
            "anti_bot_advice" to if (autoUpgradedToWebView || hasCloudflare) {
                "检测到 Cloudflare 5秒盾 / JS 挑战 / 403 防火墙拦截，普通 HTTP (Jsoup) 请求会被直接拦截，已自动切换 {'webView': true} 渲染绕过。制作该站书源时，必须在 searchUrl、exploreUrl 以及被拦截的详情/目录/正文 URL 末尾加上 ,{\"webView\":true}（或通过 ##$##,{\"webView\":true} 追加），并将 enabledCookieJar 设为 true。"
            } else {
                null
            },
            "lazy_img_attributes" to lazyAttrs
        ).filterValues { it != null }.toMutableMap().apply {
            putAll(window)
        }
    }

    private fun webViewCapture(args: JsonObject): Map<String, Any?> {
        val url = args.string("url", true)!!.trim()
        require(url.startsWith("http://") || url.startsWith("https://")) {
            "url must start with http:// or https://"
        }
        val mode = args.string("mode") ?: "webview"
        val timeoutSeconds = args.int("timeout_seconds", 35, 1, 120)
        val waitMs = args.int("wait_ms", 2_500, 0, 30_000).toLong()
        val maxChars = args.int("max_chars", 20_000, 500, 80_000)
        val source = resolveBookSource(args, url)
        if (mode == "capture_requests") {
            val captured = runBlocking(Dispatchers.IO) {
                withTimeout(timeoutSeconds * 1000L) {
                    HttpCaptureHelper.capture(
                        HttpCaptureHelper.Config(
                            url = url,
                            source = source,
                            waitMs = waitMs.coerceAtLeast(500L),
                            timeoutMs = (timeoutSeconds * 1000L).coerceIn(10_000L, 90_000L),
                            includeRegex = args.string("include_regex")?.takeIf { it.isNotBlank() },
                            excludeRegex = args.string("exclude_regex")?.takeIf { it.isNotBlank() },
                            maxRequests = args.int("max_requests", 50, 1, 200),
                            maxBodyChars = maxChars,
                            replayResponse = args.bool("replay_response", true)!!,
                            replayOnlyMatched = args.bool("replay_only_matched", true)!!,
                            js = args.string("js")?.takeIf { it.isNotBlank() },
                            coroutineContext = coroutineContext
                        )
                    )
                }
            }
            val parsed = JsonParser.parseString(captured.toString()).asJsonObject
            require(parsed.get("ok")?.asBoolean == true) {
                parsed.get("error")?.asString ?: "WebView request capture failed"
            }
            return linkedMapOf<String, Any?>(
                "mode" to mode,
                "capture" to parsed
            )
        }

        val offset = args.int("offset", 0)
        val response = runBlocking(Dispatchers.IO) {
            withTimeout(timeoutSeconds * 1000L) {
                BackstageWebView(
                    url = url,
                    tag = source.getKey(),
                    source = source,
                    headerMap = source.getHeaderMap(true),
                    sourceRegex = args.string("source_regex")?.takeIf { it.isNotBlank() },
                    overrideUrlRegex = args.string("override_url_regex")?.takeIf { it.isNotBlank() },
                    javaScript = args.string("js")?.takeIf { it.isNotBlank() },
                    delayTime = waitMs,
                    timeout = timeoutSeconds * 1000L
                ).getStrResponse()
            }
        }
        val body = response.body.orEmpty()
        return linkedMapOf<String, Any?>(
            "mode" to mode,
            "url" to url,
            "final_url" to response.url,
            "status_code" to response.code(),
            "lazy_img_attributes" to detectLazyAttributes(body)
        ).apply {
            putAll(mcpTextWindow(body, offset, maxChars))
        }
    }

    private fun evalRule(args: JsonObject): Map<String, Any?> {
        val rawHtml = args.string("html")?.takeIf { it.isNotEmpty() }
        val urlArg = args.string("url")?.trim()?.takeIf { it.isNotBlank() }
        require(rawHtml != null || urlArg != null) { "Either html or url is required" }
        val listRule = args.string("list_rule")?.takeIf { it.isNotBlank() }
        val singleRule = args.string("rule")?.takeIf { it.isNotBlank() }
        val fieldRulesObj = args.get("field_rules")?.takeIf { it.isJsonObject }?.asJsonObject
        require(listRule != null || singleRule != null || (fieldRulesObj != null && fieldRulesObj.size() > 0)) {
            "At least one of list_rule, rule, or field_rules is required"
        }

        val source = resolveBookSource(args, urlArg ?: "https://example.com/")
        var effectiveUrl = urlArg ?: source.bookSourceUrl
        var autoUpgradedToWebView = false
        val htmlText = if (rawHtml != null) {
            rawHtml
        } else {
            val timeoutSeconds = args.int("timeout_seconds", 30, 1, 120)
            var response = runBlocking(Dispatchers.IO) {
                withTimeout(timeoutSeconds * 1000L) {
                    AnalyzeUrl(
                        mUrl = urlArg!!,
                        source = source,
                        callTimeout = timeoutSeconds * 1000L,
                        coroutineContext = coroutineContext
                    ).getStrResponseAwait(useWebView = true, isTest = true)
                }
            }
            if (isAntiBotOrChallengeResponse(response.code(), response.body.orEmpty()) &&
                !urlArg!!.contains("\"webView\"", ignoreCase = true)
            ) {
                val webViewUrl = appendWebViewOption(urlArg, delayTimeMs = 3500L)
                val fallbackResp = runCatching {
                    runBlocking(Dispatchers.IO) {
                        withTimeout((timeoutSeconds.coerceAtLeast(35)) * 1000L) {
                            AnalyzeUrl(
                                mUrl = webViewUrl,
                                source = source,
                                callTimeout = (timeoutSeconds.coerceAtLeast(35)) * 1000L,
                                coroutineContext = coroutineContext
                            ).getStrResponseAwait(useWebView = true, isTest = true)
                        }
                    }
                }.getOrNull()
                if (fallbackResp != null && !fallbackResp.body.isNullOrBlank()) {
                    response = fallbackResp
                    autoUpgradedToWebView = true
                }
            }
            effectiveUrl = response.url.ifBlank { urlArg!! }
            response.body.orEmpty()
        }

        val book = Book().apply {
            origin = source.bookSourceUrl
            originName = source.bookSourceName
        }
        val rootAnalyze = AnalyzeRule(ruleData = book, source = source).apply {
            if (effectiveUrl.startsWith("http://", true) || effectiveUrl.startsWith("https://", true)) {
                setRedirectUrl(effectiveUrl)
            }
            setContent(htmlText, effectiveUrl)
        }

        val isUrl = args.bool("is_url", false)!!
        val sampleLimit = args.int("sample_limit", 5, 1, 20)

        if (listRule != null) {
            val elements = rootAnalyze.getElements(listRule)
            val samples = elements.take(sampleLimit).mapIndexed { index, element ->
                val itemBook = Book().apply {
                    origin = source.bookSourceUrl
                    originName = source.bookSourceName
                }
                val itemRule = AnalyzeRule(ruleData = itemBook, source = source).apply {
                    if (effectiveUrl.startsWith("http://", true) || effectiveUrl.startsWith("https://", true)) {
                        setRedirectUrl(effectiveUrl)
                    }
                    setContent(element, effectiveUrl)
                }
                val fieldsResult = linkedMapOf<String, Any?>()
                fieldRulesObj?.entrySet()?.forEach { (fieldName, ruleElement) ->
                    val expr = ruleElement.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
                    if (expr.isNotBlank()) {
                        val fieldIsUrl = shouldTreatAsUrlField(fieldName)
                        fieldsResult[fieldName] = runCatching {
                            itemRule.getString(expr, isUrl = fieldIsUrl)
                        }.getOrElse { "ERROR: ${it.localizedMessage}" }
                    }
                }
                val ruleResult = singleRule?.let { expr ->
                    runCatching { itemRule.getString(expr, isUrl = isUrl) }
                        .getOrElse { "ERROR: ${it.localizedMessage}" }
                }
                linkedMapOf<String, Any?>(
                    "index" to index,
                    "fields" to fieldsResult.takeIf { it.isNotEmpty() },
                    "rule_value" to ruleResult
                ).filterValues { it != null }
            }
            return linkedMapOf<String, Any?>(
                "base_url" to effectiveUrl,
                "html_chars" to htmlText.length,
                "auto_upgraded_to_webview" to autoUpgradedToWebView.takeIf { it },
                "recommended_url_option" to if (autoUpgradedToWebView) ",{\"webView\":true}" else null,
                "list_rule" to listRule,
                "element_count" to elements.size,
                "sample_count" to samples.size,
                "samples" to samples
            ).filterValues { it != null }
        }

        val fieldsResult = linkedMapOf<String, Any?>()
        fieldRulesObj?.entrySet()?.forEach { (fieldName, ruleElement) ->
            val expr = ruleElement.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
            if (expr.isNotBlank()) {
                val fieldIsUrl = shouldTreatAsUrlField(fieldName)
                fieldsResult[fieldName] = runCatching {
                    rootAnalyze.getString(expr, isUrl = fieldIsUrl)
                }.getOrElse { "ERROR: ${it.localizedMessage}" }
            }
        }
        val singleString = singleRule?.let { expr ->
            runCatching { rootAnalyze.getString(expr, isUrl = isUrl) }
                .getOrElse { "ERROR: ${it.localizedMessage}" }
        }
        val singleList = singleRule?.let { expr ->
            runCatching { rootAnalyze.getStringList(expr, isUrl = isUrl).orEmpty().take(sampleLimit) }
                .getOrElse { listOf("ERROR: ${it.localizedMessage}") }
        }
        return linkedMapOf<String, Any?>(
            "base_url" to effectiveUrl,
            "html_chars" to htmlText.length,
            "auto_upgraded_to_webview" to autoUpgradedToWebView.takeIf { it },
            "recommended_url_option" to if (autoUpgradedToWebView) ",{\"webView\":true}" else null,
            "fields" to fieldsResult.takeIf { it.isNotEmpty() },
            "rule_value" to singleString,
            "rule_list_sample" to singleList
        ).filterValues { it != null }
    }

    internal fun resolveBookSource(args: JsonObject, fallbackUrl: String? = null): BookSource {
        val tag = args.string("tag")?.trim()?.takeIf { it.isNotBlank() }
        val overrideObj = args.get("source_override")?.takeIf { it.isJsonObject }?.asJsonObject
        val overrideUrl = overrideObj?.get("bookSourceUrl")
            ?.takeIf { it.isJsonPrimitive }?.asString?.trim()?.takeIf { it.isNotBlank() }
        val stored = tag?.let(appDb.bookSourceDao::getBookSource)
            ?: overrideUrl?.let(appDb.bookSourceDao::getBookSource)
        if (overrideObj != null) {
            val base = stored ?: temporarySourceFor(overrideUrl ?: tag ?: fallbackUrl ?: "https://example.com/")
            return mergeBookSource(base, overrideObj)
        }
        if (stored != null) return stored
        return temporarySourceFor(tag ?: fallbackUrl ?: "https://example.com/")
    }

    internal fun mergeBookSource(base: BookSource, overrideObj: JsonObject): BookSource {
        val baseJson = GSON.toJsonTree(base).asJsonObject
        mergeJsonObject(baseJson, overrideObj)
        val parsed = GSON.fromJsonObject<BookSource>(baseJson.toString()).getOrNull()
            ?: throw IllegalArgumentException("Invalid BookSource JSON in source_override")
        if (parsed.bookSourceUrl.isBlank()) parsed.bookSourceUrl = base.bookSourceUrl
        if (parsed.bookSourceName.isBlank()) parsed.bookSourceName = base.bookSourceName.ifBlank { parsed.bookSourceUrl }
        return parsed
    }

    internal fun mergeJsonObject(target: JsonObject, patch: JsonObject) {
        patch.entrySet().forEach { (key, value) ->
            if (value.isJsonNull) {
                target.add(key, value)
                return@forEach
            }
            val existing = target.get(key)
            if (existing != null && existing.isJsonObject && value.isJsonObject) {
                mergeJsonObject(existing.asJsonObject, value.asJsonObject)
            } else {
                target.add(key, value.deepCopy())
            }
        }
    }

    private fun temporarySourceFor(rawUrl: String): BookSource {
        val clean = rawUrl.trim().substringBefore(",{").trim()
        val origin = runCatching {
            val uri = URI(clean)
            if (!uri.scheme.isNullOrBlank() && !uri.host.isNullOrBlank()) {
                "${uri.scheme}://${uri.host}"
            } else {
                clean
            }
        }.getOrDefault(clean)
        val host = runCatching { URI(origin).host.orEmpty() }.getOrDefault("")
        return BookSource(
            bookSourceUrl = origin.ifBlank { "https://example.com/" },
            bookSourceName = host.ifBlank { origin.ifBlank { "TempSource" } },
            enabledCookieJar = true,
        )
    }

    private fun isAntiBotOrChallengeResponse(statusCode: Int, body: String): Boolean {
        if (statusCode in listOf(401, 403, 412, 429, 503, 520, 521, 522, 523, 524, 525, 526)) {
            return true
        }
        if (body.isBlank()) return true
        val sample = body.take(24_000)
        if (ANTI_BOT_MARKERS.any { marker -> sample.contains(marker, ignoreCase = true) }) {
            return true
        }
        if (sample.length < 1800 &&
            (sample.contains("<title>403", ignoreCase = true) ||
                sample.contains("403 Forbidden", ignoreCase = true) ||
                sample.contains("Access Denied", ignoreCase = true) ||
                (sample.contains("<script", ignoreCase = true) &&
                    !sample.contains("<div", ignoreCase = true) &&
                    !sample.contains("<p", ignoreCase = true)))
        ) {
            return true
        }
        return false
    }

    private fun appendWebViewOption(rawUrl: String, delayTimeMs: Long? = null): String {
        val idx = rawUrl.indexOf(",{")
        if (idx < 0) {
            return if (delayTimeMs != null && delayTimeMs > 0L) {
                "$rawUrl,{\"webView\":true,\"webViewDelayTime\":$delayTimeMs}"
            } else {
                "$rawUrl,{\"webView\":true}"
            }
        }
        val base = rawUrl.substring(0, idx)
        val jsonPart = rawUrl.substring(idx + 1)
        val obj = runCatching { JsonParser.parseString(jsonPart).asJsonObject }.getOrNull()
            ?: return "$rawUrl,{\"webView\":true}"
        obj.addProperty("webView", true)
        if (delayTimeMs != null && delayTimeMs > 0L && !obj.has("webViewDelayTime")) {
            obj.addProperty("webViewDelayTime", delayTimeMs)
        }
        return "$base,${GSON.toJson(obj)}"
    }

    private fun detectCharset(contentType: String, body: String): String {
        CHARSET_HEADER_REGEX.find(contentType)?.groupValues?.getOrNull(1)?.let {
            return it.uppercase()
        }
        META_CHARSET_REGEX.find(body.take(4096))?.groupValues?.getOrNull(1)?.let {
            return it.uppercase()
        }
        return "UTF-8"
    }

    private fun detectLazyAttributes(body: String): List<String> {
        val sample = body.take(120_000)
        return LAZY_IMAGE_ATTRS.filter { attr ->
            sample.contains("$attr=", ignoreCase = true)
        }
    }

    private data class TemplateEntry(
        val id: String,
        val kind: String,
        val sourceType: Int?,
        val freq: Int,
        val features: Set<String>,
        val domTokens: Set<String>,
        val rawObj: JsonObject,
    )

    private val distilledTemplates: List<TemplateEntry> by lazy {
        runCatching {
            val raw = appCtx.assets.open("skills/book_source_creator/templates_index.json")
                .bufferedReader()
                .use { it.readText() }
            val root = JsonParser.parseString(raw).asJsonObject
            val arr = root.getAsJsonArray("templates") ?: return@runCatching emptyList()
            arr.mapNotNull { el ->
                val obj = el.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
                val id = obj.get("id")?.asString ?: return@mapNotNull null
                val kind = obj.get("kind")?.asString ?: "book"
                val sourceType = obj.get("sourceType")?.takeIf { it.isJsonPrimitive }?.asInt
                val freq = obj.get("freq")?.takeIf { it.isJsonPrimitive }?.asInt ?: 1
                val features = obj.getAsJsonArray("features")?.mapNotNull {
                    it.takeIf { p -> p.isJsonPrimitive }?.asString?.lowercase()
                }?.toSet().orEmpty()
                val domTokens = obj.getAsJsonArray("domTokens")?.mapNotNull {
                    it.takeIf { p -> p.isJsonPrimitive }?.asString?.lowercase()
                }?.toSet().orEmpty()
                TemplateEntry(id, kind, sourceType, freq, features, domTokens, obj)
            }
        }.getOrDefault(emptyList())
    }

    private fun matchTemplates(args: JsonObject): Map<String, Any?> {
        val kind = args.string("kind") ?: "book"
        val sourceType = if (args.has("source_type")) args.int("source_type", 0, 0, 4) else null
        val limit = args.int("limit", 3, 1, 5)
        val domKeywords = args.get("dom_keywords")?.takeIf { it.isJsonArray }?.asJsonArray
            ?.mapNotNull { it.takeIf { p -> p.isJsonPrimitive }?.asString?.trim()?.lowercase()?.takeIf(String::isNotEmpty) }
            ?.toSet().orEmpty()
        val features = args.get("features")?.takeIf { it.isJsonArray }?.asJsonArray
            ?.mapNotNull { it.takeIf { p -> p.isJsonPrimitive }?.asString?.trim()?.lowercase()?.takeIf(String::isNotEmpty) }
            ?.toSet().orEmpty()
        val matched = matchTemplatesInternal(kind, sourceType, domKeywords, features, limit)
        return linkedMapOf(
            "kind" to kind,
            "source_type" to sourceType,
            "total_index_size" to distilledTemplates.size,
            "matched_count" to matched.size,
            "templates" to matched,
        ).filterValues { it != null }
    }

    private fun matchTemplatesInternal(
        kind: String,
        sourceType: Int?,
        domKeywords: Set<String>,
        features: Set<String>,
        limit: Int,
    ): List<Map<String, Any?>> {
        val candidates = distilledTemplates.filter { entry ->
            entry.kind == kind && (sourceType == null || entry.sourceType == sourceType)
        }
        if (candidates.isEmpty()) return emptyList()
        val ranked = candidates.map { entry ->
            var score = 0
            domKeywords.forEach { kw ->
                if (kw in entry.domTokens) score += 12
                else if (entry.domTokens.any { it.contains(kw) || kw.contains(it) }) score += 5
            }
            features.forEach { feat ->
                if (feat in entry.features) score += 10
            }
            // Small frequency bonus so popular CMS archetypes win ties
            score += kotlin.math.min(entry.freq / 25, 10)
            entry to score
        }.sortedWith(compareByDescending<Pair<TemplateEntry, Int>> { it.second }.thenByDescending { it.first.freq })
            .take(limit)

        return ranked.map { (entry, score) ->
            val obj = entry.rawObj
            linkedMapOf<String, Any?>(
                "id" to entry.id,
                "score" to score,
                "freq" to entry.freq,
                "sourceType" to entry.sourceType,
                "features" to entry.features.sorted(),
                "searchUrl" to obj.get("searchUrl")?.asString,
                "exploreUrl" to obj.get("exploreUrl")?.asString,
                "ruleSearch" to obj.get("ruleSearch"),
                "ruleExplore" to obj.get("ruleExplore"),
                "ruleBookInfo" to obj.get("ruleBookInfo"),
                "ruleToc" to obj.get("ruleToc"),
                "ruleContent" to obj.get("ruleContent"),
                "ruleArticles" to obj.get("ruleArticles")?.asString,
                "ruleTitle" to obj.get("ruleTitle")?.asString,
                "ruleLink" to obj.get("ruleLink")?.asString,
                "ruleImage" to obj.get("ruleImage")?.asString,
                "ruleNextPage" to obj.get("ruleNextPage")?.asString,
            ).filterValues { it != null }
        }
    }

    private fun inspectDom(args: JsonObject): Map<String, Any?> {
        val rawUrl = args.string("url", true)!!.trim()
        val timeoutSeconds = args.int("timeout_seconds", 30, 1, 120)
        val explicitUseWebView = args.bool("use_web_view")
        val js = args.string("js")?.takeIf { it.isNotBlank() }
        val includeTemplates = args.bool("include_templates", true)!!
        val sourceType = if (args.has("source_type")) args.int("source_type", 0, 0, 4) else null
        val alreadyWebView = explicitUseWebView == true || rawUrl.contains("\"webView\"", ignoreCase = true)
        val effectiveUrl = if (explicitUseWebView == true && !rawUrl.contains("webView", ignoreCase = true)) {
            appendWebViewOption(rawUrl)
        } else {
            rawUrl
        }
        val source = resolveBookSource(args, effectiveUrl)
        var response = runBlocking(Dispatchers.IO) {
            withTimeout(timeoutSeconds * 1000L) {
                AnalyzeUrl(
                    mUrl = effectiveUrl,
                    source = source,
                    callTimeout = timeoutSeconds * 1000L,
                    coroutineContext = coroutineContext
                ).getStrResponseAwait(
                    jsStr = js,
                    useWebView = explicitUseWebView ?: true,
                    isTest = true
                )
            }
        }
        var body = response.body.orEmpty()
        var autoUpgradedToWebView = false
        if (isAntiBotOrChallengeResponse(response.code(), body) && !alreadyWebView && explicitUseWebView != false) {
            val webViewUrl = appendWebViewOption(rawUrl, delayTimeMs = 3500L)
            val fallbackResp = runCatching {
                runBlocking(Dispatchers.IO) {
                    withTimeout((timeoutSeconds.coerceAtLeast(35)) * 1000L) {
                        AnalyzeUrl(
                            mUrl = webViewUrl,
                            source = source,
                            callTimeout = (timeoutSeconds.coerceAtLeast(35)) * 1000L,
                            coroutineContext = coroutineContext
                        ).getStrResponseAwait(jsStr = js, useWebView = true, isTest = true)
                    }
                }
            }.getOrNull()
            if (fallbackResp != null && !fallbackResp.body.isNullOrBlank()) {
                response = fallbackResp
                body = fallbackResp.body.orEmpty()
                autoUpgradedToWebView = true
            }
        }
        val finalUrl = response.url.ifBlank { rawUrl.substringBefore(",{").trim() }
        val contentType = runCatching { response.raw.header("Content-Type") }.getOrNull().orEmpty()
        val detectedCharset = detectCharset(contentType, body)
        val lazyAttrs = detectLazyAttributes(body)
        val hasCloudflare = isAntiBotOrChallengeResponse(response.code(), body)

        // If response is JSON API, return compact JSON schema preview directly
        val trimmedBody = body.trimStart()
        if (contentType.contains("json", ignoreCase = true) ||
            trimmedBody.startsWith("{") ||
            trimmedBody.startsWith("[")
        ) {
            val matched = if (includeTemplates) {
                matchTemplatesInternal("book", sourceType, emptySet(), setOf("jsonpath"), 2)
            } else null
            return linkedMapOf<String, Any?>(
                "url" to rawUrl,
                "final_url" to finalUrl,
                "status_code" to response.code(),
                "content_type" to contentType,
                "is_json_api" to true,
                "total_chars" to body.length,
                "json_preview" to body.take(2500),
                "matched_templates" to matched,
            ).filterValues { it != null }
        }

        val doc = Jsoup.parse(body, finalUrl)
        val inlineScripts = doc.select("script:not([src])")
            .map { it.data().trim() }
            .filter { it.isNotEmpty() }
        val maxInlineScript = inlineScripts.maxByOrNull { it.length }
        val lastInlineScript = inlineScripts.lastOrNull()
        val totalInlineScriptChars = inlineScripts.sumOf { it.length }
        val detectedVideoPlayers = doc.select("script[src]")
            .map { it.attr("src").trim() }
            .filter { src ->
                val low = src.lowercase()
                low.contains("hls") || low.contains("dplayer") || low.contains("artplayer") ||
                    low.contains("xgplayer") || low.contains("video.js") || low.contains("ckplayer")
            }
            .distinct()
            .take(5)
        doc.select("script, style, svg, noscript, iframe, link[rel=stylesheet]").remove()

        val forms = doc.select("form").take(4).map { form ->
            linkedMapOf<String, Any?>(
                "action" to form.attr("action").ifBlank { form.absUrl("action") },
                "method" to form.attr("method").ifBlank { "GET" }.uppercase(),
                "cls" to form.className().takeIf { it.isNotBlank() },
                "inputs" to form.select("input, select, button").take(8).map { inp ->
                    linkedMapOf<String, Any?>(
                        "tag" to inp.tagName(),
                        "name" to inp.attr("name").takeIf { it.isNotBlank() },
                        "type" to inp.attr("type").takeIf { it.isNotBlank() },
                        "placeholder" to inp.attr("placeholder").take(24).takeIf { it.isNotBlank() },
                    ).filterValues { it != null }
                }
            ).filterValues { it != null }
        }

        val navLinks = LinkedHashMap<String, String>()
        doc.select("header a[href], nav a[href], .nav a[href], .menu a[href], .navbar a[href], ul.nav a[href]")
            .forEach { a ->
                if (navLinks.size >= 20) return@forEach
                val href = a.attr("href").trim()
                val text = a.text().trim()
                if (href.isNotEmpty() && href != "#" && !href.startsWith("javascript:", true) &&
                    text.length in 1..14 && href !in navLinks
                ) {
                    navLinks[href] = text
                }
            }

        // Find repeated list/card containers (parents with >= 3 similar child elements containing links)
        val repeatedContainers = doc.select("div, ul, ol, tbody, section, dl").asSequence()
            .mapNotNull { parent ->
                val kids = parent.children()
                if (kids.size < 3) return@mapNotNull null
                val grouped = kids.groupBy { "${it.tagName()}.${it.className().trim()}" }
                val best = grouped.maxByOrNull { it.value.size } ?: return@mapNotNull null
                if (best.value.size < 3) return@mapNotNull null
                val sample = best.value.first()
                val hasLink = sample.selectFirst("a[href]") != null || sample.tagName() == "a"
                if (!hasLink) return@mapNotNull null
                val hasImg = sample.selectFirst("img") != null
                val score = best.value.size * (if (hasImg) 3 else 1) + (if (sample.text().length in 4..400) 4 else 0)
                Triple(score, parent to sample, best.value.size)
            }
            .sortedByDescending { it.first }
            .distinctBy { (_, pair, _) -> compactSelector(pair.second) }
            .take(3)
            .map { (_, pair, count) ->
                val (parent, sample) = pair
                linkedMapOf<String, Any?>(
                    "parent_selector" to compactSelector(parent),
                    "item_selector" to compactSelector(sample),
                    "count" to count,
                    "sample_html" to sample.outerHtml().replace(Regex("\\s+"), " ").take(550),
                )
            }
            .toList()

        // Find candidate content / gallery containers
        val contentContainers = doc.select("article, main, div[id], div[class], section[class]").asSequence()
            .mapNotNull { el ->
                val idLow = el.id().lowercase()
                val clsLow = el.className().lowercase()
                val isCandidate = listOf("content", "chapter", "booktxt", "nr1", "post", "article", "gallery", "detail", "pics", "read")
                    .any { kw -> idLow.contains(kw) || clsLow.contains(kw) }
                val imgs = el.select("img")
                val ownTextLen = el.text().length
                if (!isCandidate && imgs.size < 3 && ownTextLen < 300) return@mapNotNull null
                if (ownTextLen > 120_000 && imgs.size < 3) return@mapNotNull null
                val score = (if (isCandidate) 30 else 0) + imgs.size * 8 + kotlin.math.min(ownTextLen / 200, 25)
                Triple(score, el, imgs)
            }
            .sortedByDescending { it.first }
            .distinctBy { compactSelector(it.second) }
            .take(3)
            .map { (_, el, imgs) ->
                linkedMapOf<String, Any?>(
                    "selector" to compactSelector(el),
                    "text_chars" to el.text().length,
                    "img_count" to imgs.size,
                    "text_preview" to el.text().take(160).takeIf { it.isNotBlank() },
                    "sample_imgs" to imgs.take(2).map { img ->
                        linkedMapOf<String, Any?>(
                            "cls" to img.className().takeIf { it.isNotBlank() },
                            "src" to img.attr("src").take(90).takeIf { it.isNotBlank() },
                            "data-original" to img.attr("data-original").take(90).takeIf { it.isNotBlank() },
                            "data-src" to img.attr("data-src").take(90).takeIf { it.isNotBlank() },
                        ).filterValues { it != null }
                    }.takeIf { it.isNotEmpty() },
                ).filterValues { it != null }
            }
            .toList()

        val pagerLinks = doc.select(".page-navigator a, .pagination a, .pager a, .pages a, .page a, .nav-links a, a[rel=next]")
            .take(8)
            .map { a ->
                linkedMapOf(
                    "text" to a.text().trim().take(12),
                    "href" to a.attr("href").trim(),
                    "cls" to a.className().takeIf { it.isNotBlank() },
                ).filterValues { it != null }
            }

        val observedKeywords = LinkedHashSet<String>()
        repeatedContainers.forEach { m ->
            extractTokenWords(m["item_selector"]?.toString().orEmpty(), observedKeywords)
            extractTokenWords(m["parent_selector"]?.toString().orEmpty(), observedKeywords)
        }
        contentContainers.forEach { m ->
            extractTokenWords(m["selector"]?.toString().orEmpty(), observedKeywords)
        }
        val possibleJsObfuscation = !alreadyWebView &&
            !autoUpgradedToWebView &&
            repeatedContainers.isEmpty() &&
            contentContainers.isEmpty() &&
            ((maxInlineScript?.length ?: 0) >= 12_000 || (totalInlineScriptChars >= 20_000 && body.length > 25_000))
        val scriptObfuscationHints = if (possibleJsObfuscation) {
            linkedMapOf<String, Any?>(
                "inline_script_count" to inlineScripts.size,
                "total_inline_script_chars" to totalInlineScriptChars,
                "largest_script" to maxInlineScript?.let {
                    mapOf(
                        "chars" to it.length,
                        "head" to it.take(320),
                        "tail" to it.takeLast(240),
                    )
                },
                "last_script" to lastInlineScript?.takeIf { it !== maxInlineScript }?.let {
                    mapOf(
                        "chars" to it.length,
                        "head" to it.take(450),
                        "tail" to it.takeLast(300),
                    )
                },
                "advice" to "检测到页面主体由前端 JS 混淆/动态脚本渲染（静态 DOM 无有效卡片但存在超大内联脚本）。推荐优先采用 webView: true 策略：1) 立即调用 book_source_inspect_dom(..., use_web_view=true) 获取渲染后的真实 DOM；2) 在 searchUrl、exploreUrl 以及 bookUrl/tocUrl 末尾直接附加 ,{\"webView\":true,\"webViewDelayTime\":1500}，编写简洁的纯 CSS 选择器即可（无需硬写复杂的 @js: 逆向解密，更稳定且抗网站改版）；3) 仅在用户明确要求脱离 WebView 追求纯文本高速缓存时，再考虑编写 jsLib 解码。",
            ).filterValues { it != null }
        } else {
            null
        }

        val observedFeatures = LinkedHashSet<String>()
        if (forms.any { it["method"] == "POST" }) observedFeatures.add("post")
        if (!detectedCharset.equals("UTF-8", ignoreCase = true)) observedFeatures.add("charset_gbk")
        if (lazyAttrs.isNotEmpty()) observedFeatures.add("lazy_img")
        if (autoUpgradedToWebView || hasCloudflare || possibleJsObfuscation) observedFeatures.add("webview")

        val matchedTemplates = if (includeTemplates) {
            matchTemplatesInternal("book", sourceType, observedKeywords, observedFeatures, 2)
        } else null

        val recommendedUrlOption = when {
            autoUpgradedToWebView || hasCloudflare -> ",{\"webView\":true}"
            possibleJsObfuscation -> ",{\"webView\":true,\"webViewDelayTime\":1500}"
            else -> null
        }

        return linkedMapOf<String, Any?>(
            "url" to rawUrl,
            "final_url" to finalUrl,
            "status_code" to response.code(),
            "detected_charset" to detectedCharset,
            "has_cloudflare_challenge" to hasCloudflare,
            "auto_upgraded_to_webview" to autoUpgradedToWebView.takeIf { it },
            "possible_js_obfuscation" to possibleJsObfuscation.takeIf { it },
            "js_obfuscation_hints" to scriptObfuscationHints,
            "detected_video_players" to detectedVideoPlayers.takeIf { it.isNotEmpty() },
            "recommended_url_option" to recommendedUrlOption,
            "lazy_img_attributes" to lazyAttrs.takeIf { it.isNotEmpty() },
            "html_total_chars" to body.length,
            "title" to doc.title().take(80).takeIf { it.isNotBlank() },
            "h1" to doc.selectFirst("h1, h2")?.let { "${compactSelector(it)} => ${it.text().take(50)}" },
            "forms" to forms.takeIf { it.isNotEmpty() },
            "nav_links" to navLinks.entries.map { mapOf("text" to it.value, "href" to it.key) }.takeIf { it.isNotEmpty() },
            "repeated_containers" to repeatedContainers.takeIf { it.isNotEmpty() },
            "content_containers" to contentContainers.takeIf { it.isNotEmpty() },
            "pagination_links" to pagerLinks.takeIf { it.isNotEmpty() },
            "matched_templates" to matchedTemplates?.takeIf { it.isNotEmpty() },
        ).filterValues { it != null }
    }

    private fun compactSelector(el: Element): String {
        val id = el.id().trim()
        if (id.isNotEmpty()) return "${el.tagName()}#$id"
        val classes = el.classNames().filter { it.isNotBlank() }.take(2)
        return if (classes.isNotEmpty()) "${el.tagName()}.${classes.joinToString(".")}" else el.tagName()
    }

    private fun extractTokenWords(selector: String, out: MutableSet<String>) {
        Regex("[A-Za-z][A-Za-z0-9_-]{2,20}").findAll(selector).forEach { m ->
            val low = m.value.lowercase()
            if (low !in setOf("div", "span", "section", "article", "main", "row", "col", "container")) {
                out.add(low)
            }
        }
    }

    private fun shouldTreatAsUrlField(fieldName: String): Boolean {
        val lower = fieldName.lowercase()
        return lower == "bookurl" ||
            lower == "coverurl" ||
            lower == "tocurl" ||
            lower == "chapterurl" ||
            lower == "nexttocurl" ||
            lower == "nextcontenturl" ||
            lower == "downloadurls" ||
            lower.endsWith("url")
    }
}
