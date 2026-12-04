package io.legado.app.ui.dict.rule

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.data.entities.DictRule
import io.legado.app.ui.source.manage.SimpleRuleManageScreen

@Composable
internal fun DictRuleScreen(
    rules: List<DictRule>,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onImportLocal: () -> Unit,
    onImportOnline: () -> Unit,
    onImportQr: () -> Unit,
    onImportDefault: () -> Unit,
    onHelp: () -> Unit,
    onEdit: (DictRule) -> Unit,
    onToggleEnabled: (DictRule, Boolean) -> Unit,
    onMoveToTop: (DictRule) -> Unit,
    onMoveToBottom: (DictRule) -> Unit,
    onDelete: (DictRule) -> Unit,
    onReorder: (List<DictRule>) -> Unit,
    onEnableSelection: (List<DictRule>) -> Unit,
    onDisableSelection: (List<DictRule>) -> Unit,
    onExportSelection: (List<DictRule>) -> Unit,
    onDeleteSelection: (List<DictRule>) -> Unit,
) {
    SimpleRuleManageScreen(
        rules = rules,
        searchHintRes = R.string.search_dict_rule,
        selectedCountRes = R.string.dict_rule_selected_count,
        keyOf = DictRule::name,
        titleOf = DictRule::name,
        enabledOf = DictRule::enabled,
        matchesQuery = { rule, query ->
            listOf(rule.name, rule.urlRule, rule.showRule).any {
                it.contains(query, ignoreCase = true)
            }
        },
        rowHeight = 60.dp,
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
