package io.legado.app.ui.association

import android.graphics.Color as AndroidColor
import android.view.View
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import io.legado.app.R
import io.legado.app.ui.design.components.NgButtonVariant
import io.legado.app.ui.design.components.NgFilterChipGroupVariant
import io.legado.app.ui.design.components.NgStatusTagStyle
import io.legado.app.ui.design.components.NgStatusTagVariant
import io.legado.app.ui.design.components.compose.NgBottomDrawerSurface
import io.legado.app.ui.design.components.compose.NgDrawerContentCardStyle
import io.legado.app.ui.design.components.compose.NgFileSelectionCheckbox
import io.legado.app.ui.design.components.compose.NgFileSelectionCheckboxVariant
import io.legado.app.ui.design.components.compose.NgFilterChipGroup
import io.legado.app.ui.design.components.compose.NgFilterChipItem
import io.legado.app.ui.design.components.compose.NgFlatActionRail
import io.legado.app.ui.design.components.compose.NgFlatActionRailItem
import io.legado.app.ui.design.components.compose.NgFlatActionRailVariant
import io.legado.app.ui.design.components.compose.NgFormActionButton
import io.legado.app.ui.design.components.compose.NgFormActionButtonAppearance
import io.legado.app.ui.design.components.compose.NgFormActionRow
import io.legado.app.ui.design.components.compose.NgFormField
import io.legado.app.ui.design.components.compose.NgFormGroup
import io.legado.app.ui.design.components.compose.NgFormGroupDivider
import io.legado.app.ui.design.components.compose.NgFormSwitchSettingRow
import io.legado.app.ui.design.components.compose.NgLazyListFastScroller
import io.legado.app.ui.design.components.compose.NgLazyListFastScrollerVariant
import io.legado.app.ui.design.components.compose.NgLongDrawerHeader
import io.legado.app.ui.design.components.compose.NgManagementDrawerPanel
import io.legado.app.ui.design.components.compose.NgManagementDrawerPanelVariant
import io.legado.app.ui.design.components.compose.NgStatusTag
import io.legado.app.ui.design.theme.NgTheme

private const val SOURCE_IMPORT_SHEET_HEIGHT_RATIO = 0.90f
private val SourceImportRowMinHeight = 54.dp

enum class SourceImportItemState(
    val labelRes: Int,
    val variant: NgStatusTagVariant,
) {
    NEW(R.string.book_source_import_state_new, NgStatusTagVariant.SUCCESS),
    UPDATE(R.string.book_source_import_state_update, NgStatusTagVariant.WARNING),
    EXISTING(R.string.book_source_import_state_existing, NgStatusTagVariant.NEUTRAL),
}

data class SourceImportRowModel(
    val key: String,
    val name: String,
    val comment: String?,
    val state: SourceImportItemState,
    val isInvalid: Boolean = false,
)

internal fun BottomSheetDialogFragment.configureSourceImportBottomSheet(
    isDraggable: Boolean,
    heightRatio: Float = SOURCE_IMPORT_SHEET_HEIGHT_RATIO,
) {
    dialog?.window?.apply {
        setBackgroundDrawableResource(R.color.transparent)
        addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        @Suppress("DEPRECATION")
        setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        attributes = attributes.apply { dimAmount = 0.22f }
        decorView.setPadding(0, 0, 0, 0)
    }
    val sheet = dialog?.findViewById<View>(
        com.google.android.material.R.id.design_bottom_sheet
    ) ?: return
    sheet.setBackgroundColor(AndroidColor.TRANSPARENT)
    sheet.layoutParams = sheet.layoutParams.apply {
        height = (resources.displayMetrics.heightPixels * heightRatio).toInt()
    }
    BottomSheetBehavior.from(sheet).apply {
        skipCollapsed = true
        isFitToContents = true
        this.isDraggable = isDraggable
        isDraggableOnNestedScroll = true
        state = BottomSheetBehavior.STATE_EXPANDED
    }
}

private enum class SourceImportDrawerScreen {
    MAIN,
    SETTINGS,
    GROUP,
}

/** 书源与订阅源共用的导入抽屉（MAIN / SETTINGS / GROUP 三屏、统计摘要、列表行与底部操作栏）。 */
@Composable
fun SourceImportDrawer(
    title: String,
    itemCount: Int,
    rowModelAt: (Int) -> SourceImportRowModel,
    selectedIndices: Set<Int>,
    selectableCount: Int = itemCount,
    isSelectable: (Int) -> Boolean = { true },
    newSourceCount: Int,
    updateSourceCount: Int,
    invalidSourceCount: Int = 0,
    loading: Boolean,
    importing: Boolean,
    allowImport: Boolean = true,
    error: String?,
    keepName: Boolean,
    keepGroup: Boolean,
    keepEnable: Boolean,
    showComment: Boolean,
    allowEmptyConfig: Boolean? = null,
    customGroupName: String?,
    addToExistingGroup: Boolean,
    groupSuggestions: List<String>,
    onToggle: (Int) -> Unit,
    onToggleAll: () -> Unit,
    onSelectNew: () -> Unit,
    onSelectUpdate: () -> Unit,
    onViewSource: (Int) -> Unit,
    onKeepNameChange: (Boolean) -> Unit,
    onKeepGroupChange: (Boolean) -> Unit,
    onKeepEnableChange: (Boolean) -> Unit,
    onShowCommentChange: (Boolean) -> Unit,
    onAllowEmptyConfigChange: ((Boolean) -> Unit)? = null,
    onApplyGroup: (String?, Boolean) -> Unit,
    onDismiss: () -> Unit,
    onImport: () -> Unit,
) {
    var screen by rememberSaveable { mutableStateOf(SourceImportDrawerScreen.MAIN) }
    BackHandler(enabled = screen != SourceImportDrawerScreen.MAIN) {
        screen = when (screen) {
            SourceImportDrawerScreen.GROUP -> SourceImportDrawerScreen.SETTINGS
            else -> SourceImportDrawerScreen.MAIN
        }
    }

    NgBottomDrawerSurface(
        modifier = Modifier.fillMaxSize(),
        contentCardStyle = NgDrawerContentCardStyle.ADAPTIVE,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(start = 16.dp, top = 6.dp, end = 16.dp, bottom = 12.dp),
        ) {
            when (screen) {
                SourceImportDrawerScreen.MAIN -> SourceImportMainContent(
                    title = title,
                    itemCount = itemCount,
                    rowModelAt = rowModelAt,
                    selectedIndices = selectedIndices,
                    selectableCount = selectableCount,
                    isSelectable = isSelectable,
                    newSourceCount = newSourceCount,
                    updateSourceCount = updateSourceCount,
                    invalidSourceCount = invalidSourceCount,
                    loading = loading,
                    importing = importing,
                    allowImport = allowImport,
                    error = error,
                    showComment = showComment,
                    onSettings = { screen = SourceImportDrawerScreen.SETTINGS },
                    onToggle = onToggle,
                    onToggleAll = onToggleAll,
                    onViewSource = onViewSource,
                    onDismiss = onDismiss,
                    onImport = onImport,
                )

                SourceImportDrawerScreen.SETTINGS -> SourceImportSettingsContent(
                    newSourceCount = newSourceCount,
                    updateSourceCount = updateSourceCount,
                    invalidSourceCount = invalidSourceCount,
                    keepName = keepName,
                    keepGroup = keepGroup,
                    keepEnable = keepEnable,
                    showComment = showComment,
                    allowEmptyConfig = allowEmptyConfig,
                    customGroupName = customGroupName,
                    onBack = { screen = SourceImportDrawerScreen.MAIN },
                    onSelectNew = {
                        onSelectNew()
                        screen = SourceImportDrawerScreen.MAIN
                    },
                    onSelectUpdate = {
                        onSelectUpdate()
                        screen = SourceImportDrawerScreen.MAIN
                    },
                    onGroup = { screen = SourceImportDrawerScreen.GROUP },
                    onKeepNameChange = onKeepNameChange,
                    onKeepGroupChange = onKeepGroupChange,
                    onKeepEnableChange = onKeepEnableChange,
                    onShowCommentChange = onShowCommentChange,
                    onAllowEmptyConfigChange = onAllowEmptyConfigChange,
                    onDone = { screen = SourceImportDrawerScreen.MAIN },
                )

                SourceImportDrawerScreen.GROUP -> SourceImportGroupContent(
                    initialName = customGroupName,
                    initialAdd = addToExistingGroup,
                    suggestions = groupSuggestions,
                    onBack = { screen = SourceImportDrawerScreen.SETTINGS },
                    onApply = { name, add ->
                        onApplyGroup(name, add)
                        screen = SourceImportDrawerScreen.SETTINGS
                    },
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.SourceImportMainContent(
    title: String,
    itemCount: Int,
    rowModelAt: (Int) -> SourceImportRowModel,
    selectedIndices: Set<Int>,
    selectableCount: Int,
    isSelectable: (Int) -> Boolean,
    newSourceCount: Int,
    updateSourceCount: Int,
    invalidSourceCount: Int,
    loading: Boolean,
    importing: Boolean,
    allowImport: Boolean,
    error: String?,
    showComment: Boolean,
    onSettings: () -> Unit,
    onToggle: (Int) -> Unit,
    onToggleAll: () -> Unit,
    onViewSource: (Int) -> Unit,
    onDismiss: () -> Unit,
    onImport: () -> Unit,
) {
    val allSelected = remember(selectableCount, selectedIndices) {
        selectableCount > 0 && selectedIndices.size == selectableCount
    }
    NgLongDrawerHeader(
        title = title,
        actionIconRes = R.drawable.ic_settings,
        actionContentDescription = stringResource(R.string.book_source_import_settings),
        onActionClick = onSettings,
        centerTitle = true,
    )
    Spacer(Modifier.height(4.dp))
    SourceImportSummary(
        selectedCount = selectedIndices.size,
        totalCount = itemCount,
        newSourceCount = newSourceCount,
        updateSourceCount = updateSourceCount,
        invalidSourceCount = invalidSourceCount,
        onInvalidClick = onSettings,
    )
    Spacer(Modifier.height(6.dp))
    SourceImportList(
        itemCount = itemCount,
        rowModelAt = rowModelAt,
        selectedIndices = selectedIndices,
        isSelectable = isSelectable,
        loading = loading,
        error = error,
        showComment = showComment,
        onToggle = onToggle,
        onViewSource = onViewSource,
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
    )
    Spacer(Modifier.height(8.dp))
    SourceImportActions(
        allSelected = allSelected,
        selectedCount = selectedIndices.size,
        importing = importing,
        allowImport = allowImport,
        hasSources = selectableCount > 0,
        onToggleAll = onToggleAll,
        onDismiss = onDismiss,
        onImport = onImport,
    )
}

@Composable
private fun SourceImportSummary(
    selectedCount: Int,
    totalCount: Int,
    newSourceCount: Int,
    updateSourceCount: Int,
    invalidSourceCount: Int,
    onInvalidClick: () -> Unit,
) {
    NgManagementDrawerPanel(
        variant = NgManagementDrawerPanelVariant.COMPACT,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SourceImportSummaryCell(
                text = stringResource(
                    R.string.book_source_import_selected_summary,
                    selectedCount,
                    totalCount,
                ),
                emphasized = true,
                modifier = Modifier.weight(if (invalidSourceCount > 0) 1.35f else 1f),
            )
            SourceImportSummaryDivider()
            SourceImportSummaryCell(
                text = stringResource(
                    R.string.book_source_import_new_summary,
                    newSourceCount,
                ),
                modifier = Modifier.weight(1f),
            )
            SourceImportSummaryDivider()
            SourceImportSummaryCell(
                text = stringResource(
                    R.string.book_source_import_update_summary,
                    updateSourceCount,
                ),
                modifier = Modifier.weight(if (invalidSourceCount > 0) 0.9f else 1f),
            )
            if (invalidSourceCount > 0) {
                SourceImportSummaryDivider()
                SourceImportSummaryCell(
                    text = stringResource(
                        R.string.book_source_import_invalid_summary,
                        invalidSourceCount,
                    ),
                    textColor = Color(NgTheme.colors.error),
                    modifier = Modifier
                        .weight(1f)
                        .clickable(role = Role.Button, onClick = onInvalidClick),
                )
            }
        }
    }
}

@Composable
private fun SourceImportSummaryCell(
    text: String,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
    textColor: Color = Color(
        if (emphasized) NgTheme.colors.primary else NgTheme.colors.onSurfaceVariant
    ),
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = if (emphasized) FontWeight.Medium else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SourceImportSummaryDivider() {
    VerticalDivider(
        modifier = Modifier.height(18.dp),
        thickness = 0.6.dp,
        color = Color(NgTheme.colors.outlineVariant).copy(alpha = 0.32f),
    )
}

@Composable
private fun SourceImportList(
    itemCount: Int,
    rowModelAt: (Int) -> SourceImportRowModel,
    selectedIndices: Set<Int>,
    isSelectable: (Int) -> Boolean,
    loading: Boolean,
    error: String?,
    showComment: Boolean,
    onToggle: (Int) -> Unit,
    onViewSource: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    Box(modifier = modifier) {
        NgManagementDrawerPanel(
            modifier = Modifier.fillMaxSize(),
            variant = NgManagementDrawerPanelVariant.COMPACT,
        ) {
            when {
                loading -> SourceImportMessage(showProgress = true)
                error != null -> SourceImportMessage(text = error)
                itemCount == 0 -> SourceImportMessage(text = stringResource(R.string.empty))
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(
                        count = itemCount,
                        key = { index -> index },
                    ) { index ->
                        val row = rowModelAt(index)
                        SourceImportRow(
                            row = row,
                            selected = index in selectedIndices,
                            selectable = isSelectable(index),
                            showComment = showComment,
                            onToggle = { onToggle(index) },
                            onViewSource = { onViewSource(index) },
                            showDivider = index != itemCount - 1,
                        )
                    }
                }
            }
        }
        if (!loading && error == null && itemCount > 0) {
            NgLazyListFastScroller(
                state = listState,
                itemCount = itemCount,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 2.dp),
                variant = NgLazyListFastScrollerVariant.FLOATING_HANDLE,
            )
        }
    }
}

@Composable
private fun SourceImportMessage(
    text: String? = null,
    showProgress: Boolean = false,
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (showProgress) {
                CircularProgressIndicator(
                    modifier = Modifier.size(28.dp),
                    color = Color(NgTheme.colors.primary),
                    strokeWidth = 2.5.dp,
                )
                Spacer(Modifier.height(12.dp))
            }
            text?.let {
                Text(
                    text = it,
                    modifier = Modifier.padding(horizontal = 20.dp),
                    color = Color(NgTheme.colors.onSurfaceVariant),
                    fontSize = 14.sp,
                    lineHeight = 19.sp,
                )
            }
        }
    }
}

@Composable
private fun SourceImportRow(
    row: SourceImportRowModel,
    selected: Boolean,
    selectable: Boolean,
    showComment: Boolean,
    onToggle: () -> Unit,
    onViewSource: () -> Unit,
    showDivider: Boolean,
) {
    var commentExpanded by rememberSaveable(row.key) { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SourceImportRowMinHeight)
                .clickable(enabled = selectable, role = Role.Checkbox, onClick = onToggle)
                .padding(start = 8.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NgFileSelectionCheckbox(
                checked = selected && selectable,
                onCheckedChange = { onToggle() },
                enabled = selectable,
                variant = NgFileSelectionCheckboxVariant.COMPACT,
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 8.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = row.name,
                    modifier = Modifier.weight(1f, fill = false),
                    color = Color(NgTheme.colors.onSurface),
                    fontSize = 15.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (row.isInvalid) {
                    NgStatusTag(
                        text = stringResource(R.string.book_source_import_state_invalid),
                        variant = NgStatusTagVariant.ERROR,
                        style = NgStatusTagStyle.INLINE,
                    )
                }
            }
            NgStatusTag(
                text = stringResource(row.state.labelRes),
                variant = row.state.variant,
                style = NgStatusTagStyle.INLINE,
            )
            TextButton(
                onClick = onViewSource,
                modifier = Modifier.height(40.dp),
                contentPadding = PaddingValues(horizontal = 8.dp),
            ) {
                Text(
                    text = stringResource(R.string.book_source_import_view),
                    color = Color(NgTheme.colors.onSurfaceVariant),
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                )
            }
        }
        if (showComment && !row.comment.isNullOrBlank()) {
            Text(
                text = row.comment,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { commentExpanded = !commentExpanded }
                    .padding(start = 48.dp, end = 12.dp, bottom = 8.dp),
                color = Color(NgTheme.colors.onSurfaceVariant),
                fontSize = 12.sp,
                lineHeight = 17.sp,
                maxLines = if (commentExpanded) 39 else 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 48.dp, end = 10.dp),
                thickness = 0.6.dp,
                color = Color(NgTheme.colors.outlineVariant).copy(alpha = 0.24f),
            )
        }
    }
}

@Composable
private fun SourceImportActions(
    allSelected: Boolean,
    selectedCount: Int,
    importing: Boolean,
    allowImport: Boolean,
    hasSources: Boolean,
    onToggleAll: () -> Unit,
    onDismiss: () -> Unit,
    onImport: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SourceImportSelectAllAction(
            allSelected = allSelected,
            enabled = hasSources && !importing,
            onClick = onToggleAll,
        )
        NgFormActionButton(
            text = stringResource(R.string.cancel),
            onClick = onDismiss,
            enabled = !importing,
            modifier = Modifier.weight(1f),
            appearance = NgFormActionButtonAppearance.SURFACE_CARD,
        )
        NgFormActionButton(
            text = if (importing) {
                stringResource(R.string.importing)
            } else {
                stringResource(R.string.book_source_import_action)
            },
            onClick = onImport,
            modifier = Modifier.weight(1f),
            enabled = selectedCount > 0 && !importing && allowImport,
            variant = NgButtonVariant.PRIMARY,
        )
    }
}

@Composable
private fun SourceImportSelectAllAction(
    allSelected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val contentColor = Color(
        if (allSelected) NgTheme.colors.primary else NgTheme.colors.onSurfaceVariant
    )
    Row(
        modifier = Modifier
            .width(112.dp)
            .height(36.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else 0.45f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.width(48.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_select_all),
                contentDescription = null,
                modifier = Modifier.size(19.dp),
                tint = contentColor,
            )
        }
        Text(
            text = stringResource(
                if (allSelected) {
                    R.string.book_source_import_deselect_all
                } else {
                    R.string.book_source_import_select_all
                }
            ),
            color = contentColor,
            fontSize = 13.sp,
            lineHeight = 17.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ColumnScope.SourceImportSettingsContent(
    newSourceCount: Int,
    updateSourceCount: Int,
    invalidSourceCount: Int,
    keepName: Boolean,
    keepGroup: Boolean,
    keepEnable: Boolean,
    showComment: Boolean,
    allowEmptyConfig: Boolean?,
    customGroupName: String?,
    onBack: () -> Unit,
    onSelectNew: () -> Unit,
    onSelectUpdate: () -> Unit,
    onGroup: () -> Unit,
    onKeepNameChange: (Boolean) -> Unit,
    onKeepGroupChange: (Boolean) -> Unit,
    onKeepEnableChange: (Boolean) -> Unit,
    onShowCommentChange: (Boolean) -> Unit,
    onAllowEmptyConfigChange: ((Boolean) -> Unit)?,
    onDone: () -> Unit,
) {
    NgLongDrawerHeader(
        title = stringResource(R.string.book_source_import_settings),
        navigationIconRes = R.drawable.ic_arrow_back,
        navigationContentDescription = stringResource(R.string.back),
        onNavigationClick = onBack,
        centerTitle = true,
    )
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
        contentPadding = PaddingValues(top = 8.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            NgFormGroup(title = stringResource(R.string.book_source_import_selection_scope)) {
                SourceImportSettingsActionRow(
                    title = stringResource(R.string.select_new_source),
                    trailingText = stringResource(
                        R.string.book_source_import_source_count,
                        newSourceCount,
                    ),
                    enabled = newSourceCount > 0,
                    onClick = onSelectNew,
                )
                NgFormGroupDivider()
                SourceImportSettingsActionRow(
                    title = stringResource(R.string.select_update_source),
                    trailingText = stringResource(
                        R.string.book_source_import_source_count,
                        updateSourceCount,
                    ),
                    enabled = updateSourceCount > 0,
                    onClick = onSelectUpdate,
                )
                if (allowEmptyConfig != null && onAllowEmptyConfigChange != null) {
                    NgFormGroupDivider()
                    NgFormSwitchSettingRow(
                        title = stringResource(R.string.book_source_import_allow_empty),
                        summary = if (invalidSourceCount > 0) {
                            stringResource(
                                R.string.book_source_import_allow_empty_summary_count,
                                invalidSourceCount,
                            )
                        } else {
                            stringResource(R.string.book_source_import_allow_empty_summary)
                        },
                        checked = allowEmptyConfig,
                        onCheckedChange = onAllowEmptyConfigChange,
                    )
                }
            }
        }
        item {
            NgFormGroup(title = stringResource(R.string.book_source_import_group_section)) {
                SourceImportSettingsActionRow(
                    title = stringResource(R.string.diy_source_group),
                    trailingText = customGroupName?.takeIf(String::isNotBlank)
                        ?: stringResource(R.string.book_source_import_group_unset),
                    onClick = onGroup,
                )
            }
        }
        item {
            NgFormGroup(title = stringResource(R.string.book_source_import_keep_section)) {
                NgFormSwitchSettingRow(
                    title = stringResource(R.string.keep_original_name),
                    checked = keepName,
                    onCheckedChange = onKeepNameChange,
                )
                NgFormGroupDivider()
                NgFormSwitchSettingRow(
                    title = stringResource(R.string.keep_group),
                    checked = keepGroup,
                    onCheckedChange = onKeepGroupChange,
                )
                NgFormGroupDivider()
                NgFormSwitchSettingRow(
                    title = stringResource(R.string.keep_enable),
                    checked = keepEnable,
                    onCheckedChange = onKeepEnableChange,
                )
                NgFormGroupDivider()
                NgFormSwitchSettingRow(
                    title = stringResource(R.string.show_source_comment),
                    checked = showComment,
                    onCheckedChange = onShowCommentChange,
                )
            }
        }
    }
    NgFormActionButton(
        text = stringResource(R.string.book_source_import_done),
        onClick = onDone,
        modifier = Modifier.fillMaxWidth(),
        variant = NgButtonVariant.PRIMARY,
    )
}

@Composable
private fun SourceImportSettingsActionRow(
    title: String,
    trailingText: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else 0.45f)
            .padding(start = 14.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            color = Color(NgTheme.colors.onSurface),
            fontSize = 14.sp,
            lineHeight = 18.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = trailingText,
            color = Color(NgTheme.colors.onSurfaceVariant),
            fontSize = 13.sp,
            lineHeight = 17.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Icon(
            painter = painterResource(R.drawable.ic_chevron_right_20),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = Color(NgTheme.colors.onSurfaceVariant),
        )
    }
}

@Composable
private fun ColumnScope.SourceImportGroupContent(
    initialName: String?,
    initialAdd: Boolean,
    suggestions: List<String>,
    onBack: () -> Unit,
    onApply: (String?, Boolean) -> Unit,
) {
    var groupName by rememberSaveable(initialName) { mutableStateOf(initialName.orEmpty()) }
    var addToExisting by rememberSaveable(initialName, initialAdd) {
        mutableStateOf(initialAdd)
    }
    val suggestionItems = remember(suggestions) {
        suggestions.map { NgFilterChipItem(key = it, label = it) }
    }
    NgLongDrawerHeader(
        title = stringResource(R.string.diy_source_group),
        navigationIconRes = R.drawable.ic_arrow_back,
        navigationContentDescription = stringResource(R.string.back),
        onNavigationClick = onBack,
        centerTitle = true,
    )
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
        contentPadding = PaddingValues(top = 8.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Column {
                NgFormField(
                    label = stringResource(R.string.group_name),
                    value = groupName,
                    onValueChange = { groupName = it },
                    placeholder = stringResource(R.string.book_source_import_group_unset),
                )
                if (suggestionItems.isNotEmpty()) {
                    NgFilterChipGroup(
                        items = suggestionItems,
                        selectedKeys = groupName.takeIf(suggestions::contains)
                            ?.let(::setOf)
                            .orEmpty(),
                        onToggle = { groupName = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        variant = NgFilterChipGroupVariant.TWO_ROW_RAIL,
                    )
                }
            }
        }
        item {
            NgFormGroup(title = stringResource(R.string.book_source_import_group_mode)) {
                Column(modifier = Modifier.padding(8.dp)) {
                    NgFlatActionRail(
                        items = listOf(
                            NgFlatActionRailItem(
                                label = stringResource(R.string.book_source_import_replace_group),
                                emphasized = !addToExisting,
                            ),
                            NgFlatActionRailItem(
                                label = stringResource(R.string.book_source_import_add_group),
                                emphasized = addToExisting,
                            ),
                        ),
                        onItemClick = { index -> addToExisting = index == 1 },
                        variant = NgFlatActionRailVariant.TEXT_MODE_PICKER,
                    )
                    Text(
                        text = stringResource(
                            if (addToExisting) {
                                R.string.book_source_import_add_group_summary
                            } else {
                                R.string.book_source_import_replace_group_summary
                            }
                        ),
                        modifier = Modifier.padding(start = 4.dp, top = 10.dp, end = 4.dp),
                        color = Color(NgTheme.colors.onSurfaceVariant),
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                }
            }
        }
    }
    NgFormActionRow {
        NgFormActionButton(
            text = stringResource(R.string.cancel),
            onClick = onBack,
            modifier = Modifier.weight(1f),
        )
        NgFormActionButton(
            text = stringResource(R.string.book_source_import_apply),
            onClick = {
                onApply(groupName.trim().takeIf(String::isNotBlank), addToExisting)
            },
            modifier = Modifier.weight(1f),
            variant = NgButtonVariant.PRIMARY,
        )
    }
}
