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
import io.legado.app.data.entities.BookSource
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.design.theme.NgAppTheme
import io.legado.app.ui.widget.dialog.CodeDialog
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 导入书源抽屉，保留原选择、覆盖策略、分组与源码编辑语义。 */
class ImportBookSourceDialog() : BottomSheetDialogFragment(), CodeDialog.Callback {

    constructor(source: String, finishOnDismiss: Boolean = false) : this() {
        arguments = Bundle().apply {
            putString(ARG_SOURCE, source)
            putBoolean(ARG_FINISH_ON_DISMISS, finishOnDismiss)
        }
    }

    private val viewModel by viewModels<ImportBookSourceViewModel>()
    private var sources by mutableStateOf<List<BookSourceImportItem>>(
        emptyList(),
        referentialEqualityPolicy(),
    )
    private var selectedIndices by mutableStateOf<Set<Int>>(emptySet())
    private var selectableIndices by mutableStateOf<Set<Int>>(emptySet())
    private var loading by mutableStateOf(true)
    private var importing by mutableStateOf(false)
    private var savingSource by mutableStateOf(false)
    private var loadingSourceCode = false
    private var error by mutableStateOf<String?>(null)
    private var keepName by mutableStateOf(AppConfig.importKeepName)
    private var keepGroup by mutableStateOf(AppConfig.importKeepGroup)
    private var keepEnable by mutableStateOf(AppConfig.importKeepEnable)
    private var showComment by mutableStateOf(AppConfig.importShowComment)
    private var allowEmptyConfig by mutableStateOf(AppConfig.importAllowEmpty)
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
                val newSourceCount = remember(sources, selectableIndices) {
                    selectableIndices.count { viewModel.newSourceStatus[it] }
                }
                val updateSourceCount = remember(sources, selectableIndices) {
                    selectableIndices.count { viewModel.updateSourceStatus[it] }
                }
                val invalidSourceCount = remember(sources) {
                    sources.count(BookSourceImportItem::emptyConfiguration)
                }
                SourceImportDrawer(
                    title = stringResource(R.string.import_book_source),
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
                            key = source.bookSourceUrl,
                            name = source.bookSourceName,
                            comment = source.bookSourceComment,
                            state = state,
                            isInvalid = source.emptyConfiguration,
                        )
                    },
                    selectedIndices = selectedIndices,
                    selectableCount = selectableIndices.size,
                    isSelectable = { it in selectableIndices },
                    newSourceCount = newSourceCount,
                    updateSourceCount = updateSourceCount,
                    invalidSourceCount = invalidSourceCount,
                    loading = loading,
                    importing = importing,
                    allowImport = !savingSource,
                    error = error,
                    keepName = keepName,
                    keepGroup = keepGroup,
                    keepEnable = keepEnable,
                    showComment = showComment,
                    allowEmptyConfig = allowEmptyConfig,
                    customGroupName = customGroupName,
                    addToExistingGroup = addToExistingGroup,
                    groupSuggestions = groupSuggestions,
                    onToggle = ::toggleSelection,
                    onToggleAll = ::toggleAll,
                    onSelectNew = { toggleMatchingSources(viewModel.newSourceStatus) },
                    onSelectUpdate = { toggleMatchingSources(viewModel.updateSourceStatus) },
                    onViewSource = ::viewSource,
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
                    onAllowEmptyConfigChange = { allow ->
                        allowEmptyConfig = allow
                        AppConfig.importAllowEmpty = allow
                        viewModel.setAllowEmptyConfig(allow)
                        selectableIndices = viewModel.selectableIndices
                        applySelection(selectedIndices)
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
        observeImportState()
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
            .onFailure { AppLog.put("显示导入书源抽屉失败 tag:$tag", it) }
    }

    private fun observeImportState() {
        viewModel.errorLiveData.observe(viewLifecycleOwner) {
            loading = false
            error = it
        }
        viewModel.successLiveData.observe(viewLifecycleOwner) { count ->
            loading = false
            if (count > 0) {
                error = null
                sources = viewModel.allSources.toList()
                selectableIndices = viewModel.selectableIndices
                selectedIndices = viewModel.selectStatus.indices.filterTo(LinkedHashSet(count)) { index ->
                    viewModel.selectStatus[index]
                }
            } else {
                error = getString(R.string.wrong_format)
            }
        }
    }

    private fun loadGroupSuggestions() {
        viewLifecycleOwner.lifecycleScope.launch {
            runCatching {
                withContext(IO) { appDb.bookSourceDao.allGroups().toList() }
            }.onSuccess {
                groupSuggestions = it
            }.onFailure {
                AppLog.put("导入书源抽屉获取分组失败\n${it.localizedMessage}", it)
            }
        }
    }

    private fun toggleSelection(index: Int) {
        if (index !in selectableIndices) return
        applySelection(selectedIndices.toMutableSet().apply {
            if (!add(index)) remove(index)
        })
    }

    private fun toggleAll() {
        applySelection(
            if (selectableIndices.isNotEmpty() && selectedIndices.size == selectableIndices.size) {
                emptySet()
            } else {
                selectableIndices
            }
        )
    }

    private fun toggleMatchingSources(statuses: List<Boolean>) {
        val matchingIndices = statuses.indices.filter {
            it in selectableIndices && statuses[it]
        }
        if (matchingIndices.isEmpty()) return
        val shouldSelect = matchingIndices.any { it !in selectedIndices }
        applySelection(selectedIndices.toMutableSet().apply {
            matchingIndices.forEach { index ->
                if (shouldSelect) add(index) else remove(index)
            }
        })
    }

    private fun applySelection(indices: Set<Int>) {
        selectedIndices = viewModel.applySelection(indices)
    }

    private fun viewSource(index: Int) {
        if (index !in sources.indices || loadingSourceCode || importing || savingSource) return
        loadingSourceCode = true
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val code = withContext(IO) { viewModel.previewSourceCode(index) }
                showDialogFragment(CodeDialog(code, disableEdit = false, requestId = index.toString()))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                AppLog.put("读取书源预览失败", error)
                context?.toastOnUi(error.localizedMessage ?: "读取书源预览失败")
            } finally {
                loadingSourceCode = false
            }
        }
    }

    private fun importSelected() {
        applySelection(selectedIndices)
        if (importing || savingSource || selectedIndices.isEmpty()) return
        updateImporting(true)
        viewModel.importSelect {
            updateImporting(false)
            dismissAllowingStateLoss()
        }
    }

    private fun updateImporting(value: Boolean) {
        importing = value
        isCancelable = !value
        (dialog as? BottomSheetDialog)?.apply {
            setCanceledOnTouchOutside(!value)
            behavior.isDraggable = !value
        }
    }

    override fun onCodeSave(code: String, requestId: String?) {
        val index = requestId?.toIntOrNull() ?: return
        if (index !in sources.indices || importing || savingSource) return
        savingSource = true
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val source = withContext(IO) { GSON.fromJsonObject<BookSource>(code).getOrThrow() }
                viewModel.updatePreviewSource(index, source)
                sources = viewModel.allSources.toList()
                selectableIndices = viewModel.selectableIndices
                applySelection(selectedIndices)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                AppLog.put("保存书源预览失败", error)
                context?.toastOnUi(error.localizedMessage ?: "保存书源预览失败")
            } finally {
                savingSource = false
            }
        }
    }

    private companion object {
        const val ARG_SOURCE = "source"
        const val ARG_FINISH_ON_DISMISS = "finishOnDismiss"
    }
}
