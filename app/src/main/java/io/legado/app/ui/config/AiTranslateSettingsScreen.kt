package io.legado.app.ui.config

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.help.translate.TranslateConfig
import io.legado.app.ui.design.components.compose.NgFormDensity
import io.legado.app.ui.design.components.compose.NgFormPanel
import io.legado.app.ui.design.components.compose.NgFormSelectField
import io.legado.app.ui.design.components.compose.NgFormSelectOption
import io.legado.app.ui.design.components.compose.NgFormSwitchSettingRow
import io.legado.app.ui.design.components.compose.NgSettingsGroup
import io.legado.app.ui.design.components.compose.NgSettingsIcon
import io.legado.app.ui.design.components.compose.NgSettingsItem

@Immutable
internal data class AiTranslateSettingsScreenState(
    val enabled: Boolean = true,
    val targetLang: String = "zh-CN",
    val modelSummary: String = "",
    val googleFallbackEnabled: Boolean = true,
)

internal sealed interface AiTranslateSettingsAction {
    data class ToggleEnabled(val enabled: Boolean) : AiTranslateSettingsAction
    data class SelectTargetLang(val code: String) : AiTranslateSettingsAction
    data object SelectModel : AiTranslateSettingsAction
    data class ToggleGoogleFallback(val enabled: Boolean) : AiTranslateSettingsAction
}

@Composable
internal fun AiTranslateSettingsScreen(
    state: AiTranslateSettingsScreenState,
    onAction: (AiTranslateSettingsAction) -> Unit,
) {
    val arrowIcon = painterResource(R.drawable.ic_arrow_right)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        NgSettingsGroup {
            NgSettingsItem(
                title = "翻译模型",
                summary = state.modelSummary,
                onClick = { onAction(AiTranslateSettingsAction.SelectModel) },
                trailingSpacing = 0.dp,
                leading = {
                    NgSettingsIcon(
                        painter = painterResource(R.drawable.ic_translate),
                        contentDescription = null,
                    )
                },
            )
        }

        NgFormPanel(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NgFormSwitchSettingRow(
                    title = "启用 AI 翻译",
                    summary = "控制书名、简介、目录与正文翻译功能总开关",
                    checked = state.enabled,
                    onCheckedChange = { onAction(AiTranslateSettingsAction.ToggleEnabled(it)) },
                )
                NgFormSelectField(
                    label = "翻译目标语言",
                    selectedValue = state.targetLang,
                    options = TranslateConfig.supportedTargetLangs.map {
                        NgFormSelectOption(label = "${it.label} (${it.code})", value = it.code)
                    },
                    onValueChange = { onAction(AiTranslateSettingsAction.SelectTargetLang(it)) },
                    arrowIcon = arrowIcon,
                    density = NgFormDensity.COMPACT,
                )
                NgFormSwitchSettingRow(
                    title = "兜底翻译：Google 翻译",
                    summary = "未选择 AI 模型或 AI 翻译失败时自动使用 Google 翻译兜底",
                    checked = state.googleFallbackEnabled,
                    onCheckedChange = { onAction(AiTranslateSettingsAction.ToggleGoogleFallback(it)) },
                )
            }
        }
    }
}
