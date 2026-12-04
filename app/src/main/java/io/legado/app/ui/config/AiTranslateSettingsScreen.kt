package io.legado.app.ui.config

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.help.translate.MlKitTranslator
import io.legado.app.help.translate.TranslateConfig
import io.legado.app.ui.design.components.NgStatusTagSpec
import io.legado.app.ui.design.components.NgStatusTagStyle
import io.legado.app.ui.design.components.NgStatusTagVariant
import io.legado.app.ui.design.components.compose.NgFormDensity
import io.legado.app.ui.design.components.compose.NgFormPanel
import io.legado.app.ui.design.components.compose.NgFormSelectField
import io.legado.app.ui.design.components.compose.NgFormSelectOption
import io.legado.app.ui.design.components.compose.NgFormSwitchSettingRow
import io.legado.app.ui.design.components.compose.NgSettingsGroup
import io.legado.app.ui.design.components.compose.NgSettingsIcon
import io.legado.app.ui.design.components.compose.NgSettingsItem
import io.legado.app.ui.design.components.compose.NgStatusTag
import io.legado.app.ui.design.theme.NgTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
internal data class AiTranslateSettingsScreenState(
    val enabled: Boolean = true,
    val targetLang: String = "zh-CN",
    val modelSummary: String = "",
    val googleFallbackEnabled: Boolean = true,
    val mlkitFallbackEnabled: Boolean = true,
    val mlkitWifiOnly: Boolean = false,
)

internal sealed interface AiTranslateSettingsAction {
    data class ToggleEnabled(val enabled: Boolean) : AiTranslateSettingsAction
    data class SelectTargetLang(val code: String) : AiTranslateSettingsAction
    data object SelectModel : AiTranslateSettingsAction
    data class ToggleGoogleFallback(val enabled: Boolean) : AiTranslateSettingsAction
    data class ToggleMlKitFallback(val enabled: Boolean) : AiTranslateSettingsAction
    data class ToggleMlKitWifiOnly(val enabled: Boolean) : AiTranslateSettingsAction
    data object OpenTranslationManager : AiTranslateSettingsAction
    data class ShowToast(val message: String) : AiTranslateSettingsAction
}

@Composable
internal fun AiTranslateSettingsScreen(
    state: AiTranslateSettingsScreenState,
    onAction: (AiTranslateSettingsAction) -> Unit,
) {
    val arrowIcon = painterResource(R.drawable.ic_arrow_right)
    val downloadedLangs by MlKitTranslator.downloadedLanguagesFlow.collectAsState()
    val downloadingLangs by MlKitTranslator.downloadingLanguagesFlow.collectAsState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            MlKitTranslator.refreshDownloadedModels()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        NgSettingsGroup {
            NgSettingsItem(
                title = "翻译模型（API）",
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
            NgSettingsItem(
                title = "译文管理",
                summary = "管理分类字典与书籍/章节翻译记录",
                onClick = { onAction(AiTranslateSettingsAction.OpenTranslationManager) },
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
                    title = "在线兜底：Google 翻译",
                    summary = "未选择 API 模型或 API 翻译失败时使用 Google 在线翻译兜底",
                    checked = state.googleFallbackEnabled,
                    onCheckedChange = { onAction(AiTranslateSettingsAction.ToggleGoogleFallback(it)) },
                )
                NgFormSwitchSettingRow(
                    title = "离线本地兜底：Google ML Kit",
                    summary = "离线或在线引擎不可用时使用端侧 ML Kit 离线模型兜底（约 30MB/语种）",
                    checked = state.mlkitFallbackEnabled,
                    onCheckedChange = { onAction(AiTranslateSettingsAction.ToggleMlKitFallback(it)) },
                )
                if (state.mlkitFallbackEnabled) {
                    NgFormSwitchSettingRow(
                        title = "ML Kit 仅 Wi-Fi 下载语言包",
                        summary = "避免移动网络自动拉取离线翻译语言包",
                        checked = state.mlkitWifiOnly,
                        onCheckedChange = { onAction(AiTranslateSettingsAction.ToggleMlKitWifiOnly(it)) },
                    )
                }
            }
        }

        if (state.mlkitFallbackEnabled) {
            NgFormPanel(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "ML Kit 离线语言包（已下载 ${downloadedLangs.size} 个）",
                        color = Color(NgTheme.colors.onSurface),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "提前下载目标语言与常用源语言包后，无网络环境也可离线翻译",
                        color = Color(NgTheme.colors.onSurfaceVariant),
                        fontSize = 12.sp,
                    )
                    MlKitTranslator.supportedLanguages.forEachIndexed { index, lang ->
                        if (index > 0) {
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = Color(NgTheme.colors.outlineVariant).copy(alpha = 0.28f),
                            )
                        }
                        val isDownloaded = lang.code in downloadedLangs
                        val isDownloading = lang.code in downloadingLangs
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = lang.label,
                                color = Color(NgTheme.colors.onSurface),
                                fontSize = 13.sp,
                                modifier = Modifier.weight(1f),
                            )
                            if (isDownloaded) {
                                NgStatusTag(
                                    spec = NgStatusTagSpec(
                                        text = "已下载",
                                        variant = NgStatusTagVariant.SUCCESS,
                                        style = NgStatusTagStyle.COMPACT,
                                    )
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "删除",
                                    color = colorResource(R.color.ng_error),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable(enabled = !isDownloading) {
                                            scope.launch {
                                                val res = withContext(Dispatchers.IO) {
                                                    MlKitTranslator.deleteLanguage(lang.code)
                                                }
                                                onAction(
                                                    AiTranslateSettingsAction.ShowToast(
                                                        if (res.isSuccess) "已删除 ${lang.label} 语言包"
                                                        else "删除失败：${res.exceptionOrNull()?.localizedMessage.orEmpty()}"
                                                    )
                                                )
                                            }
                                        }
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            } else if (isDownloading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = Color(NgTheme.colors.primary),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "下载中...",
                                    color = Color(NgTheme.colors.onSurfaceVariant),
                                    fontSize = 12.sp,
                                )
                            } else {
                                Text(
                                    text = "下载",
                                    color = Color(NgTheme.colors.primary),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable {
                                            scope.launch {
                                                val res = withContext(Dispatchers.IO) {
                                                    MlKitTranslator.downloadLanguage(
                                                        langCode = lang.code,
                                                        wifiOnly = state.mlkitWifiOnly,
                                                    )
                                                }
                                                onAction(
                                                    AiTranslateSettingsAction.ShowToast(
                                                        if (res.isSuccess) "已下载 ${lang.label} 语言包"
                                                        else "下载失败：${res.exceptionOrNull()?.localizedMessage ?: "请检查网络"}"
                                                    )
                                                )
                                            }
                                        }
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
