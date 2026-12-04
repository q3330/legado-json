package io.legado.app.ui.book.toc.rule

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.data.entities.TxtTocRule
import io.legado.app.ui.source.manage.SimpleRuleManageScreen

@Composable
internal fun TxtTocRuleScreen(
    rules: List<TxtTocRule>,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onImportLocal: () -> Unit,
    onImportOnline: () -> Unit,
    onImportQr: () -> Unit,
    onImportDefault: () -> Unit,
    onHelp: () -> Unit,
    onEdit: (TxtTocRule) -> Unit,
    onToggleEnabled: (TxtTocRule, Boolean) -> Unit,
    onMoveToTop: (TxtTocRule) -> Unit,
    onMoveToBottom: (TxtTocRule) -> Unit,
    onDelete: (TxtTocRule) -> Unit,
    onReorder: (List<TxtTocRule>) -> Unit,
    onEnableSelection: (List<TxtTocRule>) -> Unit,
    onDisableSelection: (List<TxtTocRule>) -> Unit,
    onExportSelection: (List<TxtTocRule>) -> Unit,
    onDeleteSelection: (List<TxtTocRule>) -> Unit,
) {
    SimpleRuleManageScreen(
        rules = rules,
        searchHintRes = R.string.search_txt_toc_rule,
        selectedCountRes = R.string.txt_toc_rule_selected_count,
        keyOf = TxtTocRule::id,
        titleOf = TxtTocRule::name,
        subtitleOf = TxtTocRule::example,
        enabledOf = TxtTocRule::enable,
        matchesQuery = { rule, query ->
            listOf(rule.name, rule.rule, rule.replacement, rule.example.orEmpty()).any {
                it.contains(query, ignoreCase = true)
            }
        },
        rowHeight = 70.dp,
        onBack = onBack,
        onAdd = onAdd,
        onImportLocal = onImportLocal,
        onImportOnline = onImportOnline,
        onImportQr = onImportQr,
        onImportDefault = onImportDefault,
        onHelp = onHelp,
        onEdit = onEdit,
        onToggleEnabled = onToggleEnabled,
        onMoveToTop = onMoveToTop,
        onMoveToBottom = onMoveToBottom,
        onDelete = onDelete,
        onReorder = onReorder,
        onEnableSelection = onEnableSelection,
        onDisableSelection = onDisableSelection,
        onExportSelection = onExportSelection,
        onDeleteSelection = onDeleteSelection,
    )
}
