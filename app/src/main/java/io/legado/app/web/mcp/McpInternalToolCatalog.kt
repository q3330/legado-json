package io.legado.app.web.mcp

data class McpInternalToolModule(
    val id: String,
    val title: String,
    val capabilities: List<McpInternalToolCapability>
)

data class McpInternalToolCapability(
    val id: String,
    val title: String,
    val description: String,
    val toolNames: Set<String>,
    val sideEffect: McpToolSideEffect = McpToolSideEffect.READ
) {
    val requiresUserConfirmation: Boolean
        get() = sideEffect.requiresUserConfirmation
}

enum class McpToolSideEffect(val requiresUserConfirmation: Boolean) {
    READ(false),
    AGENT_INTERNAL_WRITE(false),
    APP_WRITE(true),
    DESTRUCTIVE(true)
}

/**
 * Internal-only capability catalog used to limit the tool definitions sent to AI models.
 * External MCP clients continue to receive the complete tools/list response.
 */
object McpInternalToolCatalog {

    val modules: List<McpInternalToolModule> = listOf(
        module(
            id = "general",
            title = "通用",
            capability(
                id = "general.service_info",
                title = "MCP 服务信息",
                description = "检查服务状态并读取接口摘要",
                "legado_ping",
                "legado_get_api_summary"
            )
        ),
        module(
            id = "book_source",
            title = "书源",
            capability(
                id = "book_source.query",
                title = "查询书源",
                description = "列出、统计并读取书源规则",
                "book_source_list",
                "book_source_stats_get",
                "book_source_get"
            ),
            writeCapability(
                id = "book_source.manage",
                title = "管理书源",
                description = "保存、删除以及启停书源",
                "book_source_save",
                "book_source_delete",
                "book_source_set_enabled"
            ),
            capability(
                id = "book_source.search",
                title = "跨源搜书",
                description = "通过已启用书源搜索书籍",
                "book_search"
            ),
            capability(
                id = "book_source.debug",
                title = "制作与调试书源",
                description = "低开销 DOM 结构摘要、离线模板检索、网页抓取、WebView 嗅探、单步规则试算及多线程并发草稿调试",
                "book_source_inspect_dom",
                "book_source_match_templates",
                "book_source_debug",
                "book_source_debug_batch",
                "book_source_fetch_html",
                "book_source_webview_capture",
                "book_source_eval_rule"
            )
        ),
        module(
            id = "explore",
            title = "发现",
            capability("explore.query", "浏览发现", "查询发现书源、分类、分页书单与详情",
                "explore_source_list", "book_source_explore_kinds_get", "explore_books", "explore_book_info"),
            writeCapability("explore.manage", "管理发现", "独立启停发现入口",
                "explore_source_set_enabled")
        ),
        module(
            id = "rss",
            title = "订阅",
            capability("rss.sources", "查询订阅源", "查询、统计、导出订阅源和读取分类",
                "rss_source_list", "rss_source_stats_get", "rss_source_get", "rss_source_export", "rss_source_categories"),
            writeCapability("rss.manage_sources", "管理订阅源", "编辑、导入、删除和启停订阅源",
                "rss_source_save", "rss_source_import", "rss_source_delete", "rss_source_set_enabled"),
            capability("rss.debug", "调试订阅源", "运行原生规则调试，支持临时规则",
                "rss_source_debug"),
            capability("rss.read", "读取订阅文章", "分类和搜索分页、缓存文章与正文读取",
                "rss_articles_fetch", "rss_article_list", "rss_article_get", "rss_article_content_get"),
            capability("rss.library", "查询订阅收藏与历史", "读取收藏、阅读记录和规则订阅",
                "rss_star_list", "rss_star_get", "rss_read_record_list", "rss_read_record_get",
                "rss_rule_subscription_list", "rss_rule_subscription_get"),
            writeCapability("rss.manage_library", "管理订阅收藏与历史", "保存或删除收藏、阅读记录和规则订阅",
                "rss_star_save", "rss_star_delete", "rss_read_record_save", "rss_read_record_delete",
                "rss_rule_subscription_save", "rss_rule_subscription_delete", "rss_rule_subscription_refresh")
        ),
        module(
            id = "bookshelf",
            title = "书架",
            capability(
                id = "bookshelf.query",
                title = "查询书架书籍",
                description = "读取书架统计、书籍列表和当前书籍",
                "bookshelf_stats_get",
                "bookshelf_book_list",
                "bookshelf_book_get",
                "bookshelf_current_book_get"
            ),
            writeCapability(
                id = "bookshelf.manage_books",
                title = "管理书架书籍",
                description = "新增、更新或删除书架书籍",
                "bookshelf_book_upsert",
                "bookshelf_book_delete"
            ),
            writeCapability(
                id = "bookshelf.manage_groups",
                title = "管理书架分组",
                description = "查询和维护分组及书籍分组归属",
                "bookshelf_group_list",
                "bookshelf_group_get",
                "bookshelf_group_upsert",
                "bookshelf_group_delete",
                "bookshelf_book_group_update"
            ),
            capability(
                id = "bookshelf.read_content",
                title = "读取目录与正文",
                description = "读取章节目录、章节正文和正文窗口",
                "bookshelf_chapter_list",
                "bookshelf_chapter_content_get",
                "bookshelf_text_window_get",
                "bookshelf_chapter_snippets_get"
            ),
            capability(
                id = "bookshelf.search_content",
                title = "搜索正文",
                description = "在已缓存或本地章节中定位关键词，返回命中章节清单",
                "bookshelf_text_search"
            ),
            capability(
                id = "bookshelf.cache_status",
                title = "查询章节缓存",
                description = "只读查询章节正文是否已经缓存",
                "bookshelf_cache_status_get"
            ),
            writeCapability(
                id = "bookshelf.manage_cache",
                title = "管理章节缓存",
                description = "查询、下载或清理章节缓存",
                "bookshelf_cache_status_get",
                "bookshelf_cache_download",
                "bookshelf_cache_clear"
            ),
            writeCapability(
                id = "bookshelf.manage_bookmarks",
                title = "管理书签",
                description = "查询、新增、更新或删除书签",
                "bookshelf_bookmark_list",
                "bookshelf_bookmark_get",
                "bookshelf_bookmark_upsert",
                "bookshelf_bookmark_delete"
            ),
            capability(
                id = "bookshelf.search_and_change_source",
                title = "搜书与换源预览",
                description = "搜索书籍、查询来源并预览换源结果",
                "bookshelf_search",
                "bookshelf_book_sources_get",
                "bookshelf_change_source_preview"
            ),
            writeCapability(
                id = "bookshelf.manage_characters",
                title = "管理角色卡",
                description = "查询和维护当前书籍的角色资料",
                "bookshelf_character_profile_get",
                "bookshelf_character_list",
                "bookshelf_character_get",
                "bookshelf_character_upsert",
                "bookshelf_character_delete",
                "bookshelf_character_set_enabled"
            ),
            writeCapability(
                id = "bookshelf.manage_replace_rules",
                title = "管理本书净化规则",
                description = "查询、维护、应用或回滚本书替换规则",
                "bookshelf_replace_rule_list",
                "bookshelf_replace_rule_get",
                "bookshelf_replace_rule_upsert",
                "bookshelf_replace_rule_delete",
                "bookshelf_replace_rule_set_enabled",
                "bookshelf_replace_rule_draft_upsert",
                "bookshelf_replace_rule_draft_apply",
                "bookshelf_replace_rule_rollback"
            )
        ),
        module(
            id = "settings",
            title = "设置与规则",
            capability(
                id = "settings.rule_stats",
                title = "查询规则统计",
                description = "读取目录、净化和字典规则数量",
                "settings_rule_stats_get"
            ),
            writeCapability(
                id = "settings.manage_toc_rules",
                title = "管理 TXT 目录规则",
                description = "查询和维护本地 TXT 目录识别规则",
                "settings_txt_toc_rule_list",
                "settings_txt_toc_rule_get",
                "settings_txt_toc_rule_upsert",
                "settings_txt_toc_rule_delete",
                "settings_txt_toc_rule_set_enabled"
            ),
            writeCapability(
                id = "settings.manage_replace_rules",
                title = "管理全局净化规则",
                description = "查询和维护全局替换净化规则",
                "settings_replace_rule_list",
                "settings_replace_rule_get",
                "settings_replace_rule_upsert",
                "settings_replace_rule_delete",
                "settings_replace_rule_set_enabled"
            ),
            writeCapability(
                id = "settings.manage_dict_rules",
                title = "管理字典规则",
                description = "查询和维护字典查询规则",
                "settings_dict_rule_list",
                "settings_dict_rule_get",
                "settings_dict_rule_upsert",
                "settings_dict_rule_delete",
                "settings_dict_rule_set_enabled"
            )
        ),
        module(
            id = "ai",
            title = "AI 数据",
            capability(
                id = "ai.memory_read",
                title = "查询 AI 记忆",
                description = "只读检查和检索 AI 记忆",
                "agent_memory_status_get",
                "agent_memory_search"
            ),
            capability(
                id = "ai.chat_history",
                title = "查询 AI 聊天历史",
                description = "读取 AI 助手会话和消息详情",
                "ai_chat_conversation_list",
                "ai_chat_conversation_get"
            ),
            capability("ai.model_cache", "查询模型缓存", "读取已保存的模型列表",
                "ai_model_cache_list"),
            internalWriteCapability(
                id = "ai.memory",
                title = "管理 AI 记忆",
                description = "检查、检索或写入 AI 记忆",
                "agent_memory_status_get",
                "agent_memory_search",
                "agent_memory_upsert",
                "agent_memory_batch_upsert"
            )
        ),
        module(
            id = "developer",
            title = "开发调试",
            writeCapability(
                id = "developer.network_logs",
                title = "网络请求日志",
                description = "查询或清空运行时网络日志",
                "network_log_list",
                "network_log_get",
                "network_log_clear"
            ),
            writeCapability(
                id = "developer.app_logs",
                title = "App 调试日志",
                description = "查询或清空 App 内存调试日志",
                "debug_log_list",
                "debug_log_get",
                "debug_log_clear"
            ),
            capability(
                id = "developer.read_aloud_storyboard",
                title = "听书分镜调试",
                description = "读取当前章节的 AI 听书分镜快照",
                "read_aloud_storyboard_debug_get"
            )
        )
    )

    val capabilities: List<McpInternalToolCapability> = modules.flatMap { it.capabilities }
    val allCapabilityIds: List<String> = capabilities.map { it.id }
    val allToolNames: Set<String> = capabilities.flatMapTo(linkedSetOf()) { it.toolNames }

    private val capabilityById = capabilities.associateBy { it.id }

    fun normalizeCapabilityIds(capabilityIds: Collection<String>): List<String> {
        val selected = capabilityIds.mapTo(hashSetOf()) { it.trim() }
        return allCapabilityIds.filter { it in selected }
    }

    fun resolveToolNames(capabilityIds: Collection<String>): Set<String> {
        return normalizeCapabilityIds(capabilityIds)
            .flatMapTo(linkedSetOf()) { capabilityById.getValue(it).toolNames }
    }

    fun capability(id: String): McpInternalToolCapability? = capabilityById[id]

    /**
     * 返回 MCP 工具的中文显示名称；内部工具调用协议名（toolName）保持原英文不变。
     */
    fun displayNameOf(toolName: String): String {
        val normalized = toolName.trim().removePrefix("mcp__legado__")
        return toolDisplayNames[normalized] ?: normalized
    }

    /**
     * 将 AI 对话工具调用轨迹（如 `book_source_inspect_dom({...})`）中的英文工具名替换为中文显示名。
     */
    fun formatToolTraceDisplay(traceEntry: String): String {
        val parenIdx = traceEntry.indexOf('(')
        val rawName = (if (parenIdx > 0) traceEntry.substring(0, parenIdx) else traceEntry).trim()
        val displayName = displayNameOf(rawName)
        if (displayName == rawName) return traceEntry
        return if (parenIdx > 0) {
            "$displayName${traceEntry.substring(parenIdx)}"
        } else {
            displayName
        }
    }

    private val toolDisplayNames: Map<String, String> = mapOf(
        // 通用 & 技能
        "legado_ping" to "服务连通性检测",
        "legado_get_api_summary" to "读取服务接口摘要",
        "use_skill" to "加载技能文档",
        // 书源查询 / 管理 / 制作与调试
        "book_source_list" to "查询书源列表",
        "book_source_stats_get" to "统计书源数量",
        "book_source_get" to "读取书源详情",
        "book_source_save" to "保存书源",
        "book_source_delete" to "删除书源",
        "book_source_set_enabled" to "启停书源",
        "book_search" to "跨源搜索书籍",
        "book_source_inspect_dom" to "页面结构分析",
        "book_source_match_templates" to "匹配历史书源模板",
        "book_source_debug" to "真机调试书源",
        "book_source_debug_batch" to "并发批量调试书源",
        "book_source_fetch_html" to "抓取网页源码",
        "book_source_webview_capture" to "WebView 嗅探抓包",
        "book_source_eval_rule" to "单步规则求值",
        // 发现
        "explore_source_list" to "查询发现书源",
        "book_source_explore_kinds_get" to "读取发现分类",
        "explore_books" to "浏览发现书单",
        "explore_book_info" to "读取发现书籍详情",
        "explore_source_set_enabled" to "启停发现入口",
        // 订阅源与文章
        "rss_source_list" to "查询订阅源列表",
        "rss_source_stats_get" to "统计订阅源数量",
        "rss_source_get" to "读取订阅源详情",
        "rss_source_export" to "导出订阅源",
        "rss_source_categories" to "读取订阅源分类",
        "rss_source_save" to "保存订阅源",
        "rss_source_import" to "导入订阅源",
        "rss_source_delete" to "删除订阅源",
        "rss_source_set_enabled" to "启停订阅源",
        "rss_source_debug" to "真机调试订阅源",
        "rss_articles_fetch" to "拉取订阅文章",
        "rss_article_list" to "查询订阅文章列表",
        "rss_article_get" to "读取订阅文章详情",
        "rss_article_content_get" to "读取订阅文章正文",
        "rss_star_list" to "查询订阅收藏",
        "rss_star_get" to "读取订阅收藏详情",
        "rss_star_save" to "保存订阅收藏",
        "rss_star_delete" to "删除订阅收藏",
        "rss_read_record_list" to "查询订阅阅读记录",
        "rss_read_record_get" to "读取订阅阅读记录",
        "rss_read_record_save" to "保存订阅阅读记录",
        "rss_read_record_delete" to "删除订阅阅读记录",
        "rss_rule_subscription_list" to "查询规则订阅列表",
        "rss_rule_subscription_get" to "读取规则订阅详情",
        "rss_rule_subscription_save" to "保存规则订阅",
        "rss_rule_subscription_delete" to "删除规则订阅",
        "rss_rule_subscription_refresh" to "刷新规则订阅",
        // 书架与阅读
        "bookshelf_stats_get" to "统计书架信息",
        "bookshelf_book_list" to "查询书架书籍",
        "bookshelf_book_get" to "读取书籍详情",
        "bookshelf_current_book_get" to "读取当前在读书籍",
        "bookshelf_book_upsert" to "新增或更新书籍",
        "bookshelf_book_delete" to "删除书架书籍",
        "bookshelf_group_list" to "查询书架分组",
        "bookshelf_group_get" to "读取分组详情",
        "bookshelf_group_upsert" to "保存书架分组",
        "bookshelf_group_delete" to "删除书架分组",
        "bookshelf_book_group_update" to "修改书籍分组",
        "bookshelf_chapter_list" to "读取章节目录",
        "bookshelf_chapter_content_get" to "读取章节正文",
        "bookshelf_text_window_get" to "读取正文片段",
        "bookshelf_chapter_snippets_get" to "读取章节摘要片段",
        "bookshelf_text_search" to "搜索正文关键词",
        "bookshelf_cache_status_get" to "查询章节缓存状态",
        "bookshelf_cache_download" to "下载章节缓存",
        "bookshelf_cache_clear" to "清理章节缓存",
        "bookshelf_bookmark_list" to "查询书签列表",
        "bookshelf_bookmark_get" to "读取书签详情",
        "bookshelf_bookmark_upsert" to "保存书签",
        "bookshelf_bookmark_delete" to "删除书签",
        "bookshelf_search" to "搜书查询",
        "bookshelf_book_sources_get" to "查询书籍可用来源",
        "bookshelf_change_source_preview" to "换源预览",
        "bookshelf_character_profile_get" to "读取角色资料卡",
        "bookshelf_character_list" to "查询角色列表",
        "bookshelf_character_get" to "读取角色详情",
        "bookshelf_character_upsert" to "保存角色资料",
        "bookshelf_character_delete" to "删除角色资料",
        "bookshelf_character_set_enabled" to "启停角色资料",
        "bookshelf_replace_rule_list" to "查询本书净化规则",
        "bookshelf_replace_rule_get" to "读取本书净化规则",
        "bookshelf_replace_rule_upsert" to "保存本书净化规则",
        "bookshelf_replace_rule_delete" to "删除本书净化规则",
        "bookshelf_replace_rule_set_enabled" to "启停本书净化规则",
        "bookshelf_replace_rule_draft_upsert" to "保存净化规则草稿",
        "bookshelf_replace_rule_draft_apply" to "应用净化规则草稿",
        "bookshelf_replace_rule_rollback" to "回滚净化规则",
        // 设置与全局规则
        "settings_rule_stats_get" to "统计规则数量",
        "settings_txt_toc_rule_list" to "查询 TXT 目录规则",
        "settings_txt_toc_rule_get" to "读取 TXT 目录规则",
        "settings_txt_toc_rule_upsert" to "保存 TXT 目录规则",
        "settings_txt_toc_rule_delete" to "删除 TXT 目录规则",
        "settings_txt_toc_rule_set_enabled" to "启停 TXT 目录规则",
        "settings_replace_rule_list" to "查询全局净化规则",
        "settings_replace_rule_get" to "读取全局净化规则",
        "settings_replace_rule_upsert" to "保存全局净化规则",
        "settings_replace_rule_delete" to "删除全局净化规则",
        "settings_replace_rule_set_enabled" to "启停全局净化规则",
        "settings_dict_rule_list" to "查询字典规则",
        "settings_dict_rule_get" to "读取字典规则",
        "settings_dict_rule_upsert" to "保存字典规则",
        "settings_dict_rule_delete" to "删除字典规则",
        "settings_dict_rule_set_enabled" to "启停字典规则",
        // AI 数据
        "agent_memory_status_get" to "查询 AI 记忆状态",
        "agent_memory_search" to "检索 AI 记忆",
        "agent_memory_upsert" to "写入 AI 记忆",
        "agent_memory_batch_upsert" to "批量写入 AI 记忆",
        "ai_chat_conversation_list" to "查询 AI 对话列表",
        "ai_chat_conversation_get" to "读取 AI 对话详情",
        "ai_model_cache_list" to "查询模型缓存列表",
        // 开发调试
        "network_log_list" to "查询网络请求日志",
        "network_log_get" to "读取网络请求详情",
        "network_log_clear" to "清空网络请求日志",
        "debug_log_list" to "查询调试日志",
        "debug_log_get" to "读取调试日志详情",
        "debug_log_clear" to "清空调试日志",
        "read_aloud_storyboard_debug_get" to "读取听书分镜快照",
    )

    fun sideEffectOf(
        toolName: String,
        argumentsDeclareWrite: Boolean = false
    ): McpToolSideEffect {
        if (toolName in agentInternalWriteToolNames) {
            return McpToolSideEffect.AGENT_INTERNAL_WRITE
        }
        if (toolName in destructiveToolNames || destructiveFallbackSuffixes.any(toolName::endsWith)) {
            return McpToolSideEffect.DESTRUCTIVE
        }
        if (toolName in appWriteToolNames || appWriteFallbackSuffixes.any(toolName::endsWith) ||
            argumentsDeclareWrite
        ) {
            return McpToolSideEffect.APP_WRITE
        }
        return McpToolSideEffect.READ
    }

    fun requiresUserConfirmation(
        toolName: String,
        argumentsDeclareWrite: Boolean = false
    ): Boolean {
        return sideEffectOf(toolName, argumentsDeclareWrite).requiresUserConfirmation
    }

    private fun module(
        id: String,
        title: String,
        vararg capabilities: McpInternalToolCapability
    ) = McpInternalToolModule(id, title, capabilities.toList())

    private fun capability(
        id: String,
        title: String,
        description: String,
        vararg toolNames: String
    ) = McpInternalToolCapability(
        id = id,
        title = title,
        description = description,
        toolNames = toolNames.toCollection(linkedSetOf()),
        sideEffect = McpToolSideEffect.READ
    )

    private fun internalWriteCapability(
        id: String,
        title: String,
        description: String,
        vararg toolNames: String
    ) = McpInternalToolCapability(
        id = id,
        title = title,
        description = description,
        toolNames = toolNames.toCollection(linkedSetOf()),
        sideEffect = McpToolSideEffect.AGENT_INTERNAL_WRITE
    )

    private fun writeCapability(
        id: String,
        title: String,
        description: String,
        vararg toolNames: String
    ) = McpInternalToolCapability(
        id = id,
        title = title,
        description = description,
        toolNames = toolNames.toCollection(linkedSetOf()),
        sideEffect = McpToolSideEffect.APP_WRITE
    )

    private val agentInternalWriteToolNames = setOf(
        "agent_memory_upsert",
        "agent_memory_batch_upsert"
    )

    private val appWriteToolNames = setOf(
        "explore_source_set_enabled",
        "rss_source_save",
        "rss_source_import",
        "rss_source_set_enabled",
        "rss_star_save",
        "rss_read_record_save",
        "rss_rule_subscription_save",
        "rss_rule_subscription_refresh",
        "book_source_save",
        "book_source_set_enabled",
        "bookshelf_book_upsert",
        "bookshelf_group_upsert",
        "bookshelf_book_group_update",
        "bookshelf_cache_download",
        "bookshelf_bookmark_upsert",
        "bookshelf_character_upsert",
        "bookshelf_character_set_enabled",
        "bookshelf_replace_rule_upsert",
        "bookshelf_replace_rule_set_enabled",
        "bookshelf_replace_rule_draft_upsert",
        "bookshelf_replace_rule_draft_apply",
        "settings_txt_toc_rule_upsert",
        "settings_txt_toc_rule_set_enabled",
        "settings_replace_rule_upsert",
        "settings_replace_rule_set_enabled",
        "settings_dict_rule_upsert",
        "settings_dict_rule_set_enabled"
    )

    private val destructiveToolNames = setOf(
        "rss_source_delete",
        "rss_star_delete",
        "rss_read_record_delete",
        "rss_rule_subscription_delete",
        "book_source_delete",
        "bookshelf_book_delete",
        "bookshelf_group_delete",
        "bookshelf_cache_clear",
        "bookshelf_bookmark_delete",
        "bookshelf_character_delete",
        "bookshelf_replace_rule_delete",
        "bookshelf_replace_rule_rollback",
        "settings_txt_toc_rule_delete",
        "settings_replace_rule_delete",
        "settings_dict_rule_delete",
        "network_log_clear",
        "debug_log_clear"
    )

    // Unknown future tools fail closed by conventional mutating suffixes. Registered tools
    // should still be added to the explicit sets above so review semantics remain auditable.
    private val destructiveFallbackSuffixes = listOf(
        "_delete",
        "_rollback",
        "_archive",
        "_clear"
    )

    private val appWriteFallbackSuffixes = listOf(
        "_upsert",
        "_set_enabled",
        "_apply",
        "_save",
        "_download",
        "_group_update"
    )
}
