package io.legado.app.ui.book.source.debug

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.google.gson.JsonObject
import io.legado.app.R
import io.legado.app.base.ComposeActivityBinding
import io.legado.app.base.VMBaseActivity
import io.legado.app.constant.BookSourceType
import io.legado.app.help.ai.AiConfig
import io.legado.app.help.ai.AiSkillRegistry
import io.legado.app.help.pet.PetPluginStore
import io.legado.app.help.source.clearExploreKindsCache
import io.legado.app.help.source.exploreKinds
import io.legado.app.lib.theme.accentColor
import io.legado.app.ui.about.NetworkLogDialog
import io.legado.app.ui.config.AiChatActivity
import io.legado.app.ui.design.theme.NgAppTheme
import io.legado.app.ui.main.AiChatButtonView
import io.legado.app.ui.main.chatentry.AiChatPetView
import io.legado.app.ui.main.chatentry.AiEntryRingStatus
import io.legado.app.ui.main.chatentry.ChatPetViewModel
import io.legado.app.ui.qrcode.QrCodeResult
import io.legado.app.ui.widget.dialog.CodeDialog
import io.legado.app.utils.dpToPx
import io.legado.app.utils.launch
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.showHelp
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.viewbindingdelegate.viewBinding
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class BookSourceDebugActivity :
    VMBaseActivity<ComposeActivityBinding, BookSourceDebugModel>() {

    override val binding by viewBinding(ComposeActivityBinding::inflate)
    override val viewModel by viewModels<BookSourceDebugModel>()
    private val chatPetViewModel by viewModels<ChatPetViewModel>()

    private val timelineState = BookSourceDebugTimelineState()
    private var query by mutableStateOf("")
    private var helpVisible by mutableStateOf(true)
    private var searchExample by mutableStateOf("我的")
    private var exploreExample by mutableStateOf("系统::http://xxx")
    private var exploreOptions by mutableStateOf<List<Pair<String, String>>>(emptyList())
    private var timelineItems by mutableStateOf<List<BookSourceDebugTimelineState.DebugItem>>(
        emptyList()
    )
    private var sourceType by mutableStateOf(BookSourceType.default)
    private var sourceName = ""

    private var petView: AiChatPetView? = null
    private var orbView: AiChatButtonView? = null
    private var petLoadJob: Job? = null

    private val qrCodeResult = registerForActivityResult(QrCodeResult()) {
        it?.let(::startSearch)
    }

    private fun computeDebugRingStatus(
        items: List<BookSourceDebugTimelineState.DebugItem>,
    ): AiEntryRingStatus {
        val phases = items.filterIsInstance<BookSourceDebugTimelineState.DebugItem.Phase>()
        if (phases.isEmpty()) return AiEntryRingStatus.NONE
        return when {
            phases.any { it.status == BookSourceDebugTimelineState.StepStatus.Error } -> AiEntryRingStatus.ERROR
            phases.any { it.status == BookSourceDebugTimelineState.StepStatus.Running } -> AiEntryRingStatus.RUNNING
            phases.all { it.status == BookSourceDebugTimelineState.StepStatus.Success } -> AiEntryRingStatus.SUCCESS
            else -> AiEntryRingStatus.RUNNING
        }
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        chatPetViewModel.restorePlacements(savedInstanceState?.getBundle("chatPetPlacements"))
        attachFloatingAiEntry()
        binding.composeView.setContent {
            val ringStatus = computeDebugRingStatus(timelineItems)
            LaunchedEffect(ringStatus) {
                petView?.debugRingStatus = ringStatus
                orbView?.debugRingStatus = ringStatus
            }
            NgAppTheme {
                androidx.compose.foundation.layout.Box(
                    modifier = androidx.compose.ui.Modifier.fillMaxSize()
                ) {
                    BookSourceDebugScreen(
                        query = query,
                        helpVisible = helpVisible,
                        sourceType = sourceType,
                        searchExample = searchExample,
                        exploreExample = exploreExample,
                        exploreOptions = exploreOptions,
                        timelineItems = timelineItems,
                        onQueryChange = { query = it },
                        onSearch = ::startSearch,
                        onFocusChanged = { helpVisible = it },
                        onBack = ::finish,
                        onAction = ::onMenuAction,
                        onExploreClick = {
                            if (!exploreExample.startsWith("ERROR:")) {
                                startSearch(exploreExample)
                            }
                        },
                        onExploreSelected = { title, url ->
                            exploreExample = "$title::$url"
                            startSearch(exploreExample)
                        },
                        onInfoClick = {
                            query.takeIf(String::isNotBlank)?.let(::startSearch)
                        },
                        onTocClick = { prefixAutoComplete("++") },
                        onContentClick = { prefixAutoComplete("--") },
                        onPhaseClick = ::openRawLog,
                    )
                    io.legado.app.ui.config.AiFloatingStatusCapsule(
                        modifier = androidx.compose.ui.Modifier
                            .align(androidx.compose.ui.Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = 16.dp)
                    )
                }
            }
        }
        viewModel.init(intent.getStringExtra("key")) {
            sourceType = viewModel.bookSource?.bookSourceType ?: BookSourceType.default
            sourceName = viewModel.bookSource?.getDisPlayNameGroup().orEmpty()
            timelineItems = timelineState.setSourceName(sourceName)
            viewModel.bookSource?.ruleSearch?.checkKeyWord
                ?.takeIf(String::isNotBlank)
                ?.let { searchExample = it }
            initExploreKinds()
        }
        viewModel.observe { state, message ->
            lifecycleScope.launch {
                timelineItems = if (state in listOf(10, 20, 30, 40)) {
                    timelineState.addResponse(state, message)
                } else {
                    timelineState.addLog(state, message)
                }
            }
        }
    }

    private fun attachFloatingAiEntry() {
        val contentRoot = findViewById<FrameLayout>(android.R.id.content) ?: return
        val orb = AiChatButtonView(this).apply {
            updateAccentColor(accentColor)
            setOnClickListener { launchAiRepair() }
            visibility = View.GONE
        }
        val orbSize = 72.dpToPx()
        contentRoot.addView(
            orb,
            FrameLayout.LayoutParams(orbSize, orbSize).apply {
                gravity = Gravity.END or Gravity.BOTTOM
                marginEnd = 14.dpToPx()
                bottomMargin = 28.dpToPx()
            }
        )
        val pet = AiChatPetView(this).apply {
            setOnClickListener { launchAiRepair() }
            onAssetLoadFailed = {
                setHostActive(false)
                visibility = View.GONE
                orb.visibility = View.VISIBLE
            }
            visibility = View.GONE
        }
        contentRoot.addView(
            pet,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            )
        )
        orbView = orb
        petView = pet
        refreshFloatingAiEntry()
    }

    override fun onResume() {
        super.onResume()
        refreshFloatingAiEntry()
    }

    override fun onPause() {
        petView?.setHostActive(false)
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBundle("chatPetPlacements", chatPetViewModel.savePlacements())
        super.onSaveInstanceState(outState)
    }

    private fun refreshFloatingAiEntry() {
        val pet = petView ?: return
        val orb = orbView ?: return
        val style = AiConfig.chatEntryStyle
        orb.updateAccentColor(accentColor)
        petLoadJob?.cancel()
        if (!style.isPet) {
            chatPetViewModel.bindingFor(null)
            pet.bindPet(null)
            pet.setHostActive(false)
            pet.visibility = View.GONE
            orb.visibility = View.VISIBLE
            return
        }
        petLoadJob = lifecycleScope.launch {
            val plugin = withContext(IO) { PetPluginStore.load(style.id) }
            if (AiConfig.chatEntryStyle != style) return@launch
            val binding = chatPetViewModel.bindingFor(plugin)
            orb.visibility = if (binding == null) View.VISIBLE else View.GONE
            pet.bindPet(binding)
            val ready = binding != null && !binding.failed
            pet.visibility = if (ready) View.VISIBLE else View.GONE
            pet.setHostActive(ready)
        }
    }

    private fun initExploreKinds() {
        lifecycleScope.launch {
            val kinds = viewModel.bookSource?.exploreKinds()
                ?.filter { !it.url.isNullOrBlank() }
                .orEmpty()
            exploreOptions = kinds.map { it.title to it.url.orEmpty() }
            exploreOptions.firstOrNull()?.let { (title, url) ->
                exploreExample = "$title::$url"
                if (title.startsWith("ERROR:")) {
                    timelineItems = timelineState.addLog(-1, "获取发现出错\n$url")
                    helpVisible = false
                }
            }
        }
    }

    private fun prefixAutoComplete(prefix: String) {
        when {
            query.isBlank() || query.length <= 2 -> query = prefix
            !query.startsWith(prefix) -> startSearch("$prefix$query")
            else -> startSearch(query)
        }
    }

    private fun startSearch(key: String) {
        query = key
        helpVisible = false
        timelineItems = timelineState.clearLogs()
        timelineItems = timelineState.setSourceName(sourceName)
        viewModel.startDebug(
            key,
            error = { toastOnUi("未获取到书源") },
        )
    }

    private fun openRawLog(item: BookSourceDebugTimelineState.DebugItem.Phase) {
        if (!item.hasRawText) return
        val rawText = timelineState.rawText(item.phaseId)
        if (rawText.isBlank()) return
        showDialogFragment(
            CodeDialog(
                code = rawText,
                title = item.title,
                highlightMode = CodeDialog.HighlightMode.DebugLog,
            )
        )
    }

    private fun onMenuAction(itemId: Int) {
        when (itemId) {
            R.id.menu_scan -> qrCodeResult.launch()
            R.id.menu_search_src -> showDialogFragment(
                CodeDialog(viewModel.searchSrc.orEmpty(), title = "html")
            )
            R.id.menu_book_src -> showDialogFragment(
                CodeDialog(viewModel.bookSrc.orEmpty(), title = "html")
            )
            R.id.menu_toc_src -> showDialogFragment(
                CodeDialog(viewModel.tocSrc.orEmpty(), title = "html")
            )
            R.id.menu_content_src -> showDialogFragment(
                CodeDialog(viewModel.contentSrc.orEmpty(), title = "html")
            )
            R.id.menu_ai_repair -> launchAiRepair()
            R.id.menu_network_log -> showDialogFragment(NetworkLogDialog())
            R.id.menu_refresh_explore -> lifecycleScope.launch {
                viewModel.bookSource?.clearExploreKindsCache()
                timelineItems = timelineState.clearLogs()
                helpVisible = true
                initExploreKinds()
            }
            R.id.menu_help -> showHelp("debugHelp")
        }
    }

    private fun launchAiRepair() {
        val source = viewModel.bookSource
        if (source == null) {
            toastOnUi("未获取到书源")
            return
        }
        val snapshot = timelineState.diagnosticSnapshot()
        val ringStatus = computeDebugRingStatus(timelineItems)
        val typeLabel = when (source.bookSourceType) {
            BookSourceType.audio -> "音频(1)"
            BookSourceType.image -> "图片(2)"
            BookSourceType.file -> "文件(3)"
            BookSourceType.video -> "视频(4)"
            else -> "文本(0)"
        }
        val subtitle = when {
            snapshot.hasError -> "报错位置：${snapshot.failedPhaseTitle.orEmpty()}"
            ringStatus == AiEntryRingStatus.RUNNING -> "调试进行中"
            ringStatus == AiEntryRingStatus.SUCCESS -> "调试已通过"
            else -> "待调试"
        }
        val compactPrompt = buildString {
            appendLine("当前正在调试 Legado 书源：")
            appendLine("- 书源名称：${source.bookSourceName}")
            appendLine("- 书源地址(tag)：${source.bookSourceUrl}")
            appendLine("- 类型：$typeLabel")
            if (query.isNotBlank()) {
                appendLine("- 调试输入：$query")
            }
            if (snapshot.hasError) {
                appendLine("- 报错位置：${snapshot.failedPhaseTitle.orEmpty()}")
                snapshot.failedPhaseSummary?.takeIf { it.isNotBlank() }?.let {
                    appendLine("- 错误摘要：$it")
                }
                snapshot.failedPhaseDetail?.takeIf { it.isNotBlank() && it != snapshot.failedPhaseSummary }?.let {
                    appendLine("- 错误详情：${it.take(260)}")
                }
            } else if (snapshot.hasLogs) {
                appendLine("- 调试状态：${snapshot.phaseStatusLines.joinToString(" | ") { it.removePrefix("- ") }}")
            } else {
                appendLine("- 调试状态：尚未运行调试")
            }
            append("说明：请按需通过 MCP 工具 `book_source_get` 读取完整书源并用 `book_source_debug` 真机验证后再保存。")
        }
        val attachmentJson = JsonObject().apply {
            addProperty("id", "book_source_debug")
            addProperty("title", "书源：${source.bookSourceName}")
            addProperty("subtitle", subtitle)
            addProperty("prompt", compactPrompt)
        }.toString()

        val intent = Intent(this, AiChatActivity::class.java).apply {
            putStringArrayListExtra(
                AiChatActivity.EXTRA_LOADED_SKILL_IDS,
                arrayListOf(AiSkillRegistry.SKILL_BOOK_SOURCE_CREATOR)
            )
            putStringArrayListExtra(
                AiChatActivity.EXTRA_CONTEXT_ATTACHMENTS,
                arrayListOf(attachmentJson)
            )
        }
        startActivity(intent)
    }
}
