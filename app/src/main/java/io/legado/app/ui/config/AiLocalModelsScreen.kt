package io.legado.app.ui.config

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.help.translate.LocalHyMtDownloadState
import io.legado.app.help.translate.LocalHyMtModelManager
import io.legado.app.help.translate.LocalHyMtModelSpec
import io.legado.app.help.translate.LocalHyMtTranslator
import io.legado.app.help.translate.TranslateConfig
import io.legado.app.ui.design.components.NgButtonVariant
import io.legado.app.ui.design.components.NgStatusTagStyle
import io.legado.app.ui.design.components.NgStatusTagVariant
import io.legado.app.ui.design.components.compose.NgFormActionButton
import io.legado.app.ui.design.components.compose.NgFormActionButtonAppearance
import io.legado.app.ui.design.components.compose.NgFormDensity
import io.legado.app.ui.design.components.compose.NgFormField
import io.legado.app.ui.design.components.compose.NgFormPanel
import io.legado.app.ui.design.components.compose.NgFormSelectField
import io.legado.app.ui.design.components.compose.NgFormSelectOption
import io.legado.app.ui.design.components.compose.NgStatusTag
import io.legado.app.ui.design.theme.NgTheme
import io.legado.app.utils.ConvertUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class PresetFilter(val label: String) {
    ALL("全部推荐 (7)"),
    GENERAL("千问 / 通用"),
    GEMMA4("Gemma 4"),
    TRANSLATE("翻译专精"),
    REASONING("深度推理"),
}

@Composable
internal fun AiLocalModelsScreen(
    onImportAnyGguf: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onToast: (String) -> Unit,
) {
    val downloadStates by LocalHyMtModelManager.downloadStates.collectAsState()
    val installedRevision by LocalHyMtModelManager.installedRevision.collectAsState()
    val loadedModelId by LocalHyMtTranslator.loadedModelIdFlow.collectAsState()
    var mirrorUrl by remember { mutableStateOf(TranslateConfig.hyMtMirrorBaseUrl) }
    var unloadDelaySec by remember { mutableIntStateOf(TranslateConfig.hyMtUnloadDelaySeconds) }
    var presetFilter by remember { mutableStateOf(PresetFilter.ALL) }

    val customModels = remember(installedRevision) {
        LocalHyMtModelManager.customModels().filter {
            it.downloadable || LocalHyMtModelManager.isInstalled(it.id)
        }
    }
    val allPresets = remember(installedRevision) {
        LocalHyMtModelManager.catalog.filter { it.downloadable }
    }
    val filteredPresets = remember(allPresets, presetFilter) {
        allPresets.filter { spec ->
            when (presetFilter) {
                PresetFilter.ALL -> true
                PresetFilter.GENERAL -> spec.id.startsWith("qwen") || spec.id.startsWith("llama")
                PresetFilter.GEMMA4 -> spec.id.startsWith("gemma4")
                PresetFilter.TRANSLATE -> spec.id.startsWith("hymt") || spec.id.startsWith("plamo")
                PresetFilter.REASONING -> spec.id.startsWith("deepseek") || spec.id == "qwen35-9b-q4km"
            }
        }
    }
    val arrowIcon = painterResource(R.drawable.ic_arrow_right)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        NgFormPanel(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "导入任意本地 GGUF 模型",
                    color = Color(NgTheme.colors.onSurface),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "支持导入任意 llama.cpp 兼容的 .gguf 模型（如 Qwen3.5、Gemma 4、DeepSeek、Llama、Hy-MT 等），导入后可在「AI助理、AI净化、AI听书、AI翻译」中直接选用。",
                    color = Color(NgTheme.colors.onSurfaceVariant),
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                )
                NgFormActionButton(
                    text = "从本地导入 .gguf 模型文件",
                    onClick = onImportAnyGguf,
                    modifier = Modifier.fillMaxWidth(),
                    variant = NgButtonVariant.PRIMARY,
                    appearance = NgFormActionButtonAppearance.SURFACE_CARD,
                )
                val loadedName = loadedModelId?.let { LocalHyMtModelManager.findSpec(it)?.name ?: it }
                NgFormActionButton(
                    text = if (loadedName == null) "当前无常驻内存模型" else "释放已加载模型内存（$loadedName）",
                    onClick = {
                        LocalHyMtTranslator.unloadAsync()
                        onToast("已释放本地模型内存")
                    },
                    enabled = loadedName != null,
                    modifier = Modifier.fillMaxWidth(),
                    variant = NgButtonVariant.OUTLINE,
                    appearance = NgFormActionButtonAppearance.SURFACE_CARD,
                )
                NgFormSelectField(
                    label = "空闲自动卸载延迟",
                    selectedValue = unloadDelaySec.toString(),
                    options = listOf(
                        NgFormSelectOption("用完立即卸载 (0s)", "0"),
                        NgFormSelectOption("30 秒后卸载", "30"),
                        NgFormSelectOption("60 秒后卸载（推荐）", "60"),
                        NgFormSelectOption("3 分钟后卸载", "180"),
                        NgFormSelectOption("5 分钟后卸载", "300"),
                    ),
                    onValueChange = { raw ->
                        val sec = raw.toIntOrNull() ?: 60
                        unloadDelaySec = sec
                        TranslateConfig.hyMtUnloadDelaySeconds = sec
                    },
                    arrowIcon = arrowIcon,
                    density = NgFormDensity.COMPACT,
                )
            }
        }

        if (customModels.isNotEmpty()) {
            Text(
                text = "自定义与在线添加的模型（${customModels.size}）",
                color = Color(NgTheme.colors.onSurfaceVariant),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = 4.dp),
            )
            customModels.forEach { spec ->
                val installed = remember(installedRevision, spec.id) {
                    LocalHyMtModelManager.isInstalled(spec.id)
                }
                val sizeBytes = remember(installedRevision, spec.id) {
                    LocalHyMtModelManager.installedSizeBytes(spec.id)
                }
                LocalGgufModelCard(
                    spec = spec,
                    installed = installed,
                    installedBytes = sizeBytes,
                    isLoaded = loadedModelId == spec.id,
                    downloadState = downloadStates[spec.id],
                    onDownload = { LocalHyMtModelManager.startDownload(spec) },
                    onCancelDownload = { LocalHyMtModelManager.cancelDownload(spec.id) },
                    onDelete = {
                        LocalHyMtModelManager.deleteModel(spec.id)
                        onToast("已删除 ${spec.name}")
                    },
                )
            }
        }

        NgFormPanel(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "精选端侧模型推荐（适配旗舰 12G 内存）",
                    color = Color(NgTheme.colors.onSurface),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "针对骁龙 8 Elite Gen5 + 12GB LPDDR5X 调优：2B~4B 为日常极速甜点档，8B~9B Q4_K_M 为 12G 内存满血上限档。",
                    color = Color(NgTheme.colors.onSurfaceVariant),
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
                NgFormSelectField(
                    label = "模型下载镜像",
                    selectedValue = mirrorUrl,
                    options = listOf(
                        NgFormSelectOption("国内镜像 (hf-mirror.com)", "https://hf-mirror.com"),
                        NgFormSelectOption("HuggingFace 官方源", "https://huggingface.co"),
                    ),
                    onValueChange = {
                        mirrorUrl = it
                        TranslateConfig.hyMtMirrorBaseUrl = it
                    },
                    arrowIcon = arrowIcon,
                    density = NgFormDensity.COMPACT,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PresetFilter.entries.forEach { item ->
                        FilterChipTag(
                            label = item.label,
                            selected = presetFilter == item,
                            onClick = { presetFilter = item },
                        )
                    }
                }
            }
        }

        filteredPresets.forEach { spec ->
            val installed = remember(installedRevision, spec.id) {
                LocalHyMtModelManager.isInstalled(spec.id)
            }
            val sizeBytes = remember(installedRevision, spec.id) {
                LocalHyMtModelManager.installedSizeBytes(spec.id)
            }
            LocalGgufModelCard(
                spec = spec,
                installed = installed,
                installedBytes = sizeBytes,
                isLoaded = loadedModelId == spec.id,
                downloadState = downloadStates[spec.id],
                onDownload = { LocalHyMtModelManager.startDownload(spec) },
                onCancelDownload = { LocalHyMtModelManager.cancelDownload(spec.id) },
                onDelete = {
                    LocalHyMtModelManager.deleteModel(spec.id)
                    onToast("已删除 ${spec.name}")
                },
            )
        }

        HuggingFaceGgufExplorerPanel(
            mirrorUrl = mirrorUrl,
            arrowIcon = arrowIcon,
            onOpenUrl = onOpenUrl,
            onToast = onToast,
        )

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun HuggingFaceGgufExplorerPanel(
    mirrorUrl: String,
    arrowIcon: androidx.compose.ui.graphics.painter.Painter,
    onOpenUrl: (String) -> Unit,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var searchQuery by remember { mutableStateOf("") }
    var sortMode by remember { mutableStateOf("trendingScore") }
    var loadingRepos by remember { mutableStateOf(false) }
    var repoError by remember { mutableStateOf<String?>(null) }
    var repos by remember { mutableStateOf<List<LocalHyMtModelManager.HfGgufRepoItem>>(emptyList()) }
    var expandedRepoId by remember { mutableStateOf<String?>(null) }
    var loadingFilesRepoId by remember { mutableStateOf<String?>(null) }
    var repoFilesMap by remember {
        mutableStateOf<Map<String, List<LocalHyMtModelManager.HfGgufFileItem>>>(emptyMap())
    }

    fun triggerSearch(customQuery: String = searchQuery, customSort: String = sortMode) {
        loadingRepos = true
        repoError = null
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                LocalHyMtModelManager.searchHuggingFaceGgufRepos(
                    query = customQuery,
                    sort = customSort,
                    mirrorBaseUrl = mirrorUrl,
                )
            }
            loadingRepos = false
            res.fold(
                onSuccess = { repos = it },
                onFailure = { repoError = it.localizedMessage ?: "加载失败" },
            )
        }
    }

    LaunchedEffect(mirrorUrl) {
        triggerSearch()
    }

    val quickTags = listOf(
        "热门趋势" to "",
        "Qwen3.5" to "Qwen3.5",
        "Gemma 4" to "gemma-4",
        "DeepSeek" to "DeepSeek-R1",
        "Llama" to "Llama-3",
        "翻译模型" to "translate",
    )

    NgFormPanel(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "HuggingFace 最新 GGUF 模型筛选",
                    color = Color(NgTheme.colors.onSurface),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                if (loadingRepos) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                    )
                }
            }
            Text(
                text = "实时检索 HuggingFace 社区最新 GGUF 量化模型，点击仓库即可选择量化分档一键拉取，也可跳转网页完整筛选。",
                color = Color(NgTheme.colors.onSurfaceVariant),
                fontSize = 12.sp,
                lineHeight = 17.sp,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                quickTags.forEach { (label, kw) ->
                    FilterChipTag(
                        label = label,
                        selected = searchQuery.trim().equals(kw, ignoreCase = true),
                        onClick = {
                            searchQuery = kw
                            triggerSearch(customQuery = kw)
                        },
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NgFormField(
                    label = "模型关键词",
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = "如 qwen3.5、gemma-4、phi-4",
                    density = NgFormDensity.COMPACT,
                    modifier = Modifier.weight(1f),
                )
                NgFormActionButton(
                    text = "筛选",
                    onClick = { triggerSearch() },
                    variant = NgButtonVariant.PRIMARY,
                    appearance = NgFormActionButtonAppearance.SURFACE_CARD,
                )
            }
            NgFormSelectField(
                label = "排序方式",
                selectedValue = sortMode,
                options = listOf(
                    NgFormSelectOption("近期热门趋势 (Trending)", "trendingScore"),
                    NgFormSelectOption("累计下载最多 (Downloads)", "downloads"),
                    NgFormSelectOption("最近更新发布 (Last Modified)", "lastModified"),
                ),
                onValueChange = {
                    sortMode = it
                    triggerSearch(customSort = it)
                },
                arrowIcon = arrowIcon,
                density = NgFormDensity.COMPACT,
            )

            if (!repoError.isNullOrBlank()) {
                Text(
                    text = "在线检索失败：$repoError（可切换镜像或打开网页筛选）",
                    color = colorResource(R.color.ng_error),
                    fontSize = 12.sp,
                )
            }

            repos.take(10).forEach { repo ->
                val expanded = expandedRepoId == repo.repoId
                val files = repoFilesMap[repo.repoId]
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .border(
                            width = 1.dp,
                            color = Color(NgTheme.colors.outline).copy(alpha = 0.22f),
                            shape = RoundedCornerShape(10.dp),
                        )
                        .clickable {
                            if (expanded) {
                                expandedRepoId = null
                            } else {
                                expandedRepoId = repo.repoId
                                if (files == null && loadingFilesRepoId != repo.repoId) {
                                    loadingFilesRepoId = repo.repoId
                                    scope.launch {
                                        val res = withContext(Dispatchers.IO) {
                                            LocalHyMtModelManager.fetchHuggingFaceRepoGgufFiles(
                                                repoId = repo.repoId,
                                                mirrorBaseUrl = mirrorUrl,
                                            )
                                        }
                                        loadingFilesRepoId = null
                                        res.fold(
                                            onSuccess = { list ->
                                                repoFilesMap = repoFilesMap + (repo.repoId to list)
                                            },
                                            onFailure = { err ->
                                                onToast("读取文件列表失败：${err.localizedMessage ?: "未知错误"}")
                                            },
                                        )
                                    }
                                }
                            }
                        }
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = repo.repoId,
                            modifier = Modifier.weight(1f),
                            color = Color(NgTheme.colors.onSurface),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "⬇ ${formatCompactCount(repo.downloads)} · ❤ ${repo.likes}",
                            color = Color(NgTheme.colors.onSurfaceVariant),
                            fontSize = 11.sp,
                        )
                    }
                    if (expanded) {
                        when {
                            loadingFilesRepoId == repo.repoId -> {
                                Text(
                                    text = "正在获取 GGUF 量化文件列表…",
                                    color = Color(NgTheme.colors.onSurfaceVariant),
                                    fontSize = 12.sp,
                                )
                            }
                            files.isNullOrEmpty() -> {
                                Text(
                                    text = "未找到单文件 .gguf（可能为分卷仓库，可点击下方在网页打开）",
                                    color = Color(NgTheme.colors.onSurfaceVariant),
                                    fontSize = 12.sp,
                                )
                            }
                            else -> {
                                files.take(8).forEach { fileItem ->
                                    val fit12g = fileItem.sizeMb in 1..5800
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(NgTheme.colors.onSurface).copy(alpha = 0.04f))
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = fileItem.rfilename.substringAfterLast('/'),
                                                color = Color(NgTheme.colors.onSurface),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            val sizeLabel = if (fileItem.sizeBytes > 0L) {
                                                ConvertUtils.formatFileSize(fileItem.sizeBytes) +
                                                    if (fit12g) " · 适配 12G 内存" else " · 大体积注意内存"
                                            } else {
                                                "未知体积"
                                            }
                                            Text(
                                                text = sizeLabel,
                                                color = Color(NgTheme.colors.onSurfaceVariant),
                                                fontSize = 11.sp,
                                            )
                                        }
                                        NgFormActionButton(
                                            text = "加入下载",
                                            onClick = {
                                                val added = LocalHyMtModelManager.addAndDownloadRemoteGguf(
                                                    repoId = repo.repoId,
                                                    rfilename = fileItem.rfilename,
                                                    sizeBytes = fileItem.sizeBytes,
                                                )
                                                onToast("已加入下载：${added.name}")
                                            },
                                            variant = NgButtonVariant.PRIMARY,
                                            appearance = NgFormActionButtonAppearance.SURFACE_CARD,
                                        )
                                    }
                                }
                            }
                        }
                        NgFormActionButton(
                            text = "在浏览器查看该仓库主页",
                            onClick = { onOpenUrl("${mirrorUrl.trimEnd('/')}/${repo.repoId}") },
                            modifier = Modifier.fillMaxWidth(),
                            variant = NgButtonVariant.OUTLINE,
                            appearance = NgFormActionButtonAppearance.SURFACE_CARD,
                        )
                    }
                }
            }

            NgFormActionButton(
                text = "在浏览器打开 HuggingFace GGUF 网页筛选页",
                onClick = {
                    val webSort = when (sortMode) {
                        "downloads" -> "downloads"
                        "lastModified" -> "modified"
                        else -> "trending"
                    }
                    val q = searchQuery.trim()
                    val searchParam = if (q.isNotEmpty()) "&search=${Uri.encode(q)}" else ""
                    onOpenUrl("${mirrorUrl.trimEnd('/')}/models?library=gguf&sort=$webSort$searchParam")
                },
                modifier = Modifier.fillMaxWidth(),
                variant = NgButtonVariant.OUTLINE,
                appearance = NgFormActionButtonAppearance.SURFACE_CARD,
            )
        }
    }
}

@Composable
private fun FilterChipTag(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(999.dp)
    val bg = if (selected) {
        Color(NgTheme.colors.primary).copy(alpha = 0.16f)
    } else {
        Color(NgTheme.colors.onSurface).copy(alpha = 0.05f)
    }
    val textColor = if (selected) {
        Color(NgTheme.colors.primary)
    } else {
        Color(NgTheme.colors.onSurfaceVariant)
    }
    Text(
        text = label,
        color = textColor,
        fontSize = 12.sp,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        modifier = Modifier
            .clip(shape)
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

private fun formatCompactCount(value: Long): String = when {
    value >= 1_000_000L -> String.format("%.1fM", value / 1_000_000.0)
    value >= 1_000L -> String.format("%.1fk", value / 1_000.0)
    else -> value.toString()
}

@Composable
private fun LocalGgufModelCard(
    spec: LocalHyMtModelSpec,
    installed: Boolean,
    installedBytes: Long,
    isLoaded: Boolean,
    downloadState: LocalHyMtDownloadState?,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onDelete: () -> Unit,
) {
    NgFormPanel(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = spec.name,
                    modifier = Modifier.weight(1f),
                    color = Color(NgTheme.colors.onSurface),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                NgStatusTag(
                    text = when {
                        isLoaded -> "运行中"
                        installed -> "已安装"
                        else -> spec.badgeLabel
                    },
                    variant = when {
                        isLoaded -> NgStatusTagVariant.SUCCESS
                        installed -> NgStatusTagVariant.PRIMARY
                        else -> NgStatusTagVariant.NEUTRAL
                    },
                    style = NgStatusTagStyle.REGULAR,
                )
            }
            Text(
                text = spec.summary,
                color = Color(NgTheme.colors.onSurfaceVariant),
                fontSize = 12.sp,
                lineHeight = 17.sp,
            )
            val sizeText = when {
                installed && installedBytes > 0L -> "已占用 ${ConvertUtils.formatFileSize(installedBytes)}"
                spec.approxSizeMb > 0 -> "预计体积约 ${spec.approxSizeMb} MB" +
                    if (spec.repoId.isNotBlank()) " · ${spec.repoId}" else ""
                else -> "本地文件"
            }
            Text(
                text = sizeText,
                color = Color(NgTheme.colors.onSurfaceVariant),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (downloadState?.downloading == true) {
                val progress = if (downloadState.totalBytes > 0L) {
                    (downloadState.downloadedBytes.toFloat() / downloadState.totalBytes.toFloat()).coerceIn(0f, 1f)
                } else null
                if (progress != null) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                    )
                }
                Text(
                    text = "已下载 ${ConvertUtils.formatFileSize(downloadState.downloadedBytes)}" +
                        if (downloadState.totalBytes > 0L) " / ${ConvertUtils.formatFileSize(downloadState.totalBytes)}" else "",
                    color = Color(NgTheme.colors.onSurfaceVariant),
                    fontSize = 12.sp,
                )
            } else if (!downloadState?.error.isNullOrBlank()) {
                Text(
                    text = "下载失败：${downloadState?.error}",
                    color = colorResource(R.color.ng_error),
                    fontSize = 12.sp,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (downloadState?.downloading == true) {
                    NgFormActionButton(
                        text = "取消下载",
                        onClick = onCancelDownload,
                        modifier = Modifier.weight(1f),
                        variant = NgButtonVariant.OUTLINE,
                        appearance = NgFormActionButtonAppearance.SURFACE_CARD,
                    )
                } else if (!installed && spec.downloadable) {
                    NgFormActionButton(
                        text = "下载模型",
                        onClick = onDownload,
                        modifier = Modifier.weight(1f),
                        variant = NgButtonVariant.PRIMARY,
                        appearance = NgFormActionButtonAppearance.SURFACE_CARD,
                    )
                }
                if (installed || (!spec.downloadable && LocalHyMtModelManager.customModels().any { it.id == spec.id }) ||
                    (spec.id.startsWith("hf_") && downloadState?.downloading != true)
                ) {
                    NgFormActionButton(
                        text = if (installed) "删除模型" else "移除卡片",
                        onClick = onDelete,
                        modifier = Modifier.weight(1f),
                        variant = NgButtonVariant.OUTLINE,
                        appearance = NgFormActionButtonAppearance.SURFACE_CARD,
                    )
                }
            }
        }
    }
}
