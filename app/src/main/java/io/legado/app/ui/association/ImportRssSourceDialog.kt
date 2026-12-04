package io.legado.app.ui.association

import android.app.Dialog
import android.content.DialogInterface
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import io.legado.app.R
import io.legado.app.constant.AppLog
import io.legado.app.constant.PreferKey
import io.legado.app.data.appDb
import io.legado.app.data.entities.RssSource
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.design.theme.NgAppTheme
import io.legado.app.ui.widget.dialog.CodeDialog
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 导入订阅源抽屉，与书源导入抽屉共用公共导入抽屉 UI。 */
class ImportRssSourceDialog() : BottomSheetDialogFragment(), CodeDialog.Callback {

    constructor(source: String, finishOnDismiss: Boolean = false) : this() {
        arguments = Bundle().apply {
            putString(ARG_SOURCE, source)
            putBoolean(ARG_FINISH_ON_DISMISS, finishOnDismiss)
        }
    }

    private val viewModel by viewModels<ImportRssSourceViewModel>()
    private var sources by mutableStateOf<List<RssSource>>(
        emptyList(),
        referentialEqualityPolicy(),
    )
    private var selectedIndices by mutableStateOf<Set<Int>>(emptySet())
    private var loading by mutableStateOf(true)
    private var importing by mutableStateOf(false)
    private var error by mutableStateOf<String?>(null)
    private var keepName by mutableStateOf(AppConfig.importKeepName)
    private var keepGroup by mutableStateOf(AppConfig.importKeepGroup)
    private var keepEnable by mutableStateOf(AppConfig.importKeepEnable)
    private var showComment by mutableStateOf(AppConfig.importShowComment)
    private var customGroupName by mutableStateOf<String?>(null)
    private var addToExistingGroup by mutableStateOf(false)
    private var groupSuggestions by mutableStateOf<List<String>>(emptyList())

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog =
        BottomSheetDialog(requireContext(), theme)

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View = ComposeView(requireContext()).apply {
        setBackgroundColor(AndroidColor.TRANSPARENT)
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        customGroupName = viewModel.groupName
        addToExistingGroup = viewModel.isAddGroup
        (view as ComposeView).setContent {
            NgAppTheme(updateSystemBars = false) {
                val localSources = viewModel.checkSources
                val newSourceCount = remember(sources, localSources) {
                    sources.indices.count { localSources.getOrNull(it) == null }
                }
                val updateSourceCount = remember(sources, localSources) {
                    sources.indices.count { index ->
                        val local = localSources.getOrNull(index)
                        local != null && sources[index].lastUpdateTime > local.lastUpdateTime
                    }
                }
                SourceImportDrawer(
                    title = stringResource(R.string.import_rss_source),
                    itemCount = sources.size,
                    rowModelAt = { index ->
                        val source = sources[index]
                        val local = localSources.getOrNull(index)
                        val state = when {
                            local == null -> SourceImportItemState.NEW
                            source.lastUpdateTime > local.lastUpdateTime -> SourceImportItemState.UPDATE
                            else -> SourceImportItemState.EXISTING
                        }
                        SourceImportRowModel(
                            key = source.sourceUrl,
                            name = source.sourceName,
                            comment = source.sourceComment,
                            state = state,
                        )
                    },
                    selectedIndices = selectedIndices,
                    newSourceCount = newSourceCount,
                    updateSourceCount = updateSourceCount,
                    loading = loading,
                    importing = importing,
                    error = error,
                    keepName = keepName,
                    keepGroup = keepGroup,
                    keepEnable = keepEnable,
                    showComment = showComment,
                    customGroupName = customGroupName,
                    addToExistingGroup = addToExistingGroup,
                    groupSuggestions = groupSuggestions,
                    onToggle = ::toggleSelection,
                    onToggleAll = ::toggleAll,
                    onSelectNew = { selectMatching { index -> localSources.getOrNull(index) == null } },
                    onSelectUpdate = {
                        selectMatching { index ->
                            val local = localSources.getOrNull(index)
                            local != null && sources[index].lastUpdateTime > local.lastUpdateTime
                        }
                    },
                    onViewSource = ::editSource,
                    onKeepNameChange = {
                        keepName = it
                        putPrefBoolean(PreferKey.importKeepName, it)
                    },
                    onKeepGroupChange = {
                        keepGroup = it
                        putPrefBoolean(PreferKey.importKeepGroup, it)
                    },
                    onKeepEnableChange = {
                        keepEnable = it
                        AppConfig.importKeepEnable = it
                    },
                    onShowCommentChange = {
                        showComment = it
                        AppConfig.importShowComment = it
                    },
                    onApplyGroup = { name, add ->
                        customGroupName = name
                        addToExistingGroup = add
                        viewModel.groupName = name
                        viewModel.isAddGroup = add
                    },
                    onDismiss = { dismissAllowingStateLoss() },
                    onImport = ::importSelected,
                )
            }
        }
        viewModel.errorLiveData.observe(viewLifecycleOwner) {
            loading = false
            error = it
        }
        viewModel.successLiveData.observe(viewLifecycleOwner) { count ->
            loading = false
            if (count > 0) {
                error = null
                sources = viewModel.allSources.toList()
                selectedIndices = viewModel.selectStatus.indices
                    .filterTo(linkedSetOf()) { index -> viewModel.selectStatus[index] }
            } else {
                error = getString(R.string.wrong_format)
            }
        }
        loadGroupSuggestions()
        val source = arguments?.getString(ARG_SOURCE)
        when {
            source.isNullOrEmpty() -> dismissAllowingStateLoss()
            viewModel.successLiveData.value == null && viewModel.errorLiveData.value == null -> {
                viewModel.importSource(source)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        configureSourceImportBottomSheet(isDraggable = !importing)
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        if (arguments?.getBoolean(ARG_FINISH_ON_DISMISS) == true) activity?.finish()
    }

    override fun show(manager: FragmentManager, tag: String?) {
        runCatching { super.show(manager, tag) }
            .onFailure { AppLog.put("显示导入订阅源抽屉失败 tag:$tag", it) }
    }

    private fun loadGroupSuggestions() {
        viewLifecycleOwner.lifecycleScope.launch {
            runCatching {
                withContext(IO) { appDb.rssSourceDao.allGroups().toList() }
            }.onSuccess { groupSuggestions = it }
        }
    }

    private fun toggleSelection(index: Int) {
        if (index !in sources.indices) return
        selectedIndices = selectedIndices.toMutableSet().apply {
            if (!add(index)) remove(index)
        }
        viewModel.selectStatus[index] = index in selectedIndices
    }

    private fun toggleAll() {
        selectedIndices = if (selectedIndices.size == sources.size) {
            emptySet()
        } else {
            sources.indices.toSet()
        }
        viewModel.selectStatus.indices.forEach {
            viewModel.selectStatus[it] = it in selectedIndices
        }
    }

    private fun selectMatching(predicate: (Int) -> Boolean) {
        val matching = sources.indices.filter(predicate)
        if (matching.isEmpty()) return
        val shouldSelect = matching.any { it !in selectedIndices }
        selectedIndices = selectedIndices.toMutableSet().apply {
            matching.forEach { if (shouldSelect) add(it) else remove(it) }
        }
        viewModel.selectStatus.indices.forEach {
            viewModel.selectStatus[it] = it in selectedIndices
        }
    }

    private fun editSource(index: Int) {
        val source = sources.getOrNull(index) ?: return
        showDialogFragment(
            CodeDialog(
                GSON.toJson(source),
                disableEdit = false,
                requestId = index.toString(),
            )
        )
    }

    private fun importSelected() {
        if (importing || selectedIndices.isEmpty()) return
        importing = true
        viewModel.importSelect {
            importing = false
            dismissAllowingStateLoss()
        }
    }

    override fun onCodeSave(code: String, requestId: String?) {
        val index = requestId?.toIntOrNull() ?: return
        runCatching {
            GSON.fromJsonObject<RssSource>(code).getOrThrow()
        }.onSuccess { edited ->
            viewModel.allSources[index] = edited
            sources = sources.toMutableList().apply { set(index, edited) }
        }.onFailure {
            context?.toastOnUi(it.localizedMessage ?: "格式错误")
        }
    }

    private companion object {
        const val ARG_SOURCE = "source"
        const val ARG_FINISH_ON_DISMISS = "finishOnDismiss"
    }
}
