package io.legado.app.ui.video

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.legado.app.R
import io.legado.app.help.gsyVideo.VideoPlaybackBridge
import io.legado.app.model.VideoPlay
import io.legado.app.ui.design.components.NgDialogVariant
import io.legado.app.ui.design.components.compose.NgDialog
import io.legado.app.ui.design.components.compose.NgDialogTextActionButton
import io.legado.app.ui.design.theme.NgTheme

@Composable
internal fun VideoSkipSheet(
    onSaved: (introSec: Int, outroSec: Int) -> Unit = { _, _ -> },
    onDismiss: () -> Unit,
) {
    val state by VideoPlaybackBridge.state.collectAsState()
    val focus = LocalFocusManager.current
    var introInput by rememberSaveable { mutableStateOf(VideoPlay.skipIntroSec.toString()) }
    var outroInput by rememberSaveable { mutableStateOf(VideoPlay.skipOutroSec.toString()) }

    val introVal = introInput.trim().ifEmpty { "0" }.toIntOrNull()?.coerceIn(0, 1800)
    val outroVal = outroInput.trim().ifEmpty { "0" }.toIntOrNull()?.coerceIn(0, 1800)
    val curSec = (state.position / 1000L).toInt().coerceIn(0, 1800)
    val remSec = if (state.duration > state.position) {
        ((state.duration - state.position) / 1000L).toInt().coerceIn(0, 1800)
    } else 0
    val scopeLabel = remember { VideoPlay.skipScopeDisplayName() }

    Dialog(onDismiss) {
        NgDialog(
            title = "跳过片头 / 片尾",
            variant = NgDialogVariant.CLASSIC_CONFIRMATION,
            titleFontSize = 18.sp,
            titleFontWeight = FontWeight.Medium,
            actions = {
                NgDialogTextActionButton("全部清零", {
                    focus.clearFocus()
                    VideoPlay.skipIntroSec = 0
                    VideoPlay.skipOutroSec = 0
                    onSaved(0, 0)
                    onDismiss()
                })
                NgDialogTextActionButton(stringResource(R.string.cancel), {
                    focus.clearFocus()
                    onDismiss()
                })
                NgDialogTextActionButton(
                    text = stringResource(R.string.ok),
                    enabled = introVal != null && outroVal != null,
                    onClick = {
                        val newIntro = introVal ?: return@NgDialogTextActionButton
                        val newOutro = outroVal ?: return@NgDialogTextActionButton
                        focus.clearFocus()
                        VideoPlay.skipIntroSec = newIntro
                        VideoPlay.skipOutroSec = newOutro
                        val introMs = newIntro * 1000L
                        if (state.prepared && introMs > state.position &&
                            (state.duration <= 0L || introMs + 3000L < state.duration)
                        ) {
                            VideoPlaybackBridge.seekTo(introMs)
                        }
                        onSaved(newIntro, newOutro)
                        onDismiss()
                    },
                )
            },
        ) {
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = "生效范围：$scopeLabel（独立记忆，未配置时回退源默认）",
                    color = Color(NgTheme.colors.onSurfaceVariant),
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
                SkipSecondSection(
                    label = "跳过片头（秒）",
                    valueText = introInput,
                    onValueChange = { introInput = it.filter(Char::isDigit).take(4) },
                    onDelta = { delta ->
                        val base = introInput.toIntOrNull() ?: 0
                        introInput = (base + delta).coerceIn(0, 1800).toString()
                    },
                    quickActionLabel = if (state.prepared && curSec > 0) "设为当前进度 (${curSec}s)" else null,
                    onQuickAction = { introInput = curSec.toString() },
                    onClear = { introInput = "0" },
                )
                SkipSecondSection(
                    label = "跳过片尾（秒）",
                    valueText = outroInput,
                    onValueChange = { outroInput = it.filter(Char::isDigit).take(4) },
                    onDelta = { delta ->
                        val base = outroInput.toIntOrNull() ?: 0
                        outroInput = (base + delta).coerceIn(0, 1800).toString()
                    },
                    quickActionLabel = if (state.prepared && remSec in 1..600) "设为剩余时长 (${remSec}s)" else null,
                    onQuickAction = { outroInput = remSec.toString() },
                    onClear = { outroInput = "0" },
                )
            }
        }
    }
}

@Composable
private fun SkipSecondSection(
    label: String,
    valueText: String,
    onValueChange: (String) -> Unit,
    onDelta: (Int) -> Unit,
    quickActionLabel: String?,
    onQuickAction: () -> Unit,
    onClear: () -> Unit,
) {
    val colors = videoContentColors()
    val focus = LocalFocusManager.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                modifier = Modifier.weight(1f),
                color = Color(NgTheme.colors.onSurface),
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
            )
            if (quickActionLabel != null) {
                Text(
                    text = quickActionLabel,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.cell)
                        .clickable(role = Role.Button, onClick = onQuickAction)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    color = Color(NgTheme.colors.primary),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SkipStepButton("-5s") { onDelta(-5) }
            SkipStepButton("-1s") { onDelta(-1) }
            BasicTextField(
                value = valueText,
                onValueChange = onValueChange,
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.cell),
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                cursorBrush = SolidColor(Color(NgTheme.colors.primary)),
                textStyle = TextStyle(
                    color = Color(NgTheme.colors.primary),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                ),
                decorationBox = { field ->
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { field() }
                },
            )
            SkipStepButton("+1s") { onDelta(1) }
            SkipStepButton("+5s") { onDelta(5) }
            SkipStepButton("0") { onClear() }
        }
    }
}

@Composable
private fun SkipStepButton(text: String, onClick: () -> Unit) {
    val colors = videoContentColors()
    Box(
        modifier = Modifier
            .height(40.dp)
            .widthIn(min = 38.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(colors.cell)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = Color(NgTheme.colors.onSurface),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}
