package io.legado.app.ui.rss.source.manage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.help.source.RssCheckOptions
import io.legado.app.ui.design.components.compose.NgFormSwitchSettingRow
import io.legado.app.ui.design.theme.NgTheme
import io.legado.app.ui.source.manage.SourceCheckCollapsibleHeader
import io.legado.app.ui.source.manage.SourceCheckConfigDialog
import io.legado.app.ui.source.manage.SourceCheckOptionChip
import io.legado.app.ui.source.manage.SourceCheckUnderlinedField

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RssSourceCheckDialog(
    selectedCount: Int,
    onDismiss: () -> Unit,
    onConfirm: (RssCheckOptions) -> Unit,
) {
    var timeoutText by remember { mutableStateOf("15") }
    var timeoutError by remember { mutableStateOf(false) }
    var advancedExpanded by remember { mutableStateOf(true) }
    var checkConnect by remember { mutableStateOf(true) }
    var checkList by remember { mutableStateOf(true) }
    var checkContent by remember { mutableStateOf(false) }
    var writeStatusGroup by remember { mutableStateOf(true) }
    var writeComment by remember { mutableStateOf(false) }

    fun confirm() {
        val timeout = timeoutText.toLongOrNull()
        if (timeout == null || timeout < 3L || timeout > 120L) {
            timeoutError = true
            advancedExpanded = true
            return
        }
        onConfirm(
            RssCheckOptions(
                timeoutSeconds = timeout,
                checkConnect = checkConnect,
                checkList = checkList,
                checkContent = checkContent,
                writeStatusGroup = writeStatusGroup,
                writeComment = writeComment,
            )
        )
    }

    SourceCheckConfigDialog(
        title = "校验订阅源 ($selectedCount)",
        onDismiss = onDismiss,
        onConfirm = ::confirm,
    ) {
        SourceCheckUnderlinedField(
            label = stringResource(R.string.check_source_timeout),
            value = timeoutText,
            onValueChange = { value ->
                timeoutText = value.filter(Char::isDigit)
                timeoutError = false
            },
            isError = timeoutError,
            supportingText = if (timeoutError) "请输入 3~120 秒" else null,
            keyboardType = KeyboardType.Number,
            showHeaderLabel = false,
            onDone = ::confirm,
        )
        Spacer(Modifier.height(6.dp))
        NgFormSwitchSettingRow(
            title = "写入状态分组",
            summary = "按校验结果写入「通过」「域名失效」等分组标签",
            checked = writeStatusGroup,
            onCheckedChange = { writeStatusGroup = it },
        )
        NgFormSwitchSettingRow(
            title = stringResource(R.string.write_source_comment),
            checked = writeComment,
            onCheckedChange = { writeComment = it },
        )
        Spacer(Modifier.height(4.dp))
        SourceCheckCollapsibleHeader(
            title = stringResource(R.string.check_source_item),
            expanded = advancedExpanded,
            onToggle = { advancedExpanded = !advancedExpanded },
            height = 44.dp,
            titleColor = Color(NgTheme.colors.primary),
            titleFontSize = 13.sp,
            chevronSize = 18.dp,
        )
        if (advancedExpanded) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                SourceCheckOptionChip(
                    text = "域名连通",
                    checked = checkConnect,
                    onToggle = {
                        checkConnect = !checkConnect
                        if (!checkConnect && !checkList) checkList = true
                    },
                    minWidth = 0.dp,
                    fontSize = 13.sp,
                )
                SourceCheckOptionChip(
                    text = "列表规则",
                    checked = checkList,
                    onToggle = {
                        checkList = !checkList
                        if (!checkList) checkContent = false
                        if (!checkConnect && !checkList) checkConnect = true
                    },
                    minWidth = 0.dp,
                    fontSize = 13.sp,
                )
                SourceCheckOptionChip(
                    text = "正文规则",
                    checked = checkContent,
                    onToggle = {
                        checkContent = !checkContent
                        if (checkContent) checkList = true
                    },
                    minWidth = 0.dp,
                    fontSize = 13.sp,
                )
            }
        }
    }
}
