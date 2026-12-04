package io.legado.app.ui.code.config

import android.content.Context
import android.content.DialogInterface
import android.os.Bundle
import android.view.View
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.rosemoe.sora.widget.CodeEditor.FLAG_DRAW_LINE_SEPARATOR
import io.github.rosemoe.sora.widget.CodeEditor.FLAG_DRAW_WHITESPACE_FOR_EMPTY_LINE
import io.github.rosemoe.sora.widget.CodeEditor.FLAG_DRAW_WHITESPACE_INNER
import io.github.rosemoe.sora.widget.CodeEditor.FLAG_DRAW_WHITESPACE_IN_SELECTION
import io.github.rosemoe.sora.widget.CodeEditor.FLAG_DRAW_WHITESPACE_LEADING
import io.github.rosemoe.sora.widget.CodeEditor.FLAG_DRAW_WHITESPACE_TRAILING
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.constant.PreferKey
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.design.components.NgDialogVariant
import io.legado.app.ui.design.components.compose.NgDialog
import io.legado.app.ui.design.components.compose.NgDialogTextActionButton
import io.legado.app.ui.design.theme.NgAppTheme
import io.legado.app.ui.design.theme.NgTheme
import io.legado.app.ui.widget.dialog.applyNgDialogWindow
import io.legado.app.ui.widget.number.NumberPickerDialog
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.putPrefInt

class SettingsDialog(
    private val context: Context,
    private val callBack: CallBack,
) : BaseComposeDialogFragment() {

    private val initialNonPrintable = AppConfig.editNonPrintable
    private var fontScale by mutableIntStateOf(AppConfig.editFontScale)
    private var autoComplete by mutableStateOf(AppConfig.editAutoComplete)
    private var nonPrintableFlags by mutableIntStateOf(initialNonPrintable)

    override fun onStart() {
        super.onStart()
        applyNgDialogWindow()
    }

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
        val flagItems = listOf(
            FLAG_DRAW_WHITESPACE_LEADING to R.string.whitespace_leading,
            FLAG_DRAW_WHITESPACE_INNER to R.string.whitespace_inner,
            FLAG_DRAW_WHITESPACE_TRAILING to R.string.whitespace_trailing,
            FLAG_DRAW_WHITESPACE_FOR_EMPTY_LINE to R.string.whitespace_empty,
            FLAG_DRAW_LINE_SEPARATOR to R.string.line_separator,
            FLAG_DRAW_WHITESPACE_IN_SELECTION to R.string.whitespace_selection,
        )
        (view as ComposeView).apply {
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                NgAppTheme(updateSystemBars = false) {
                    NgDialog(
                        title = stringResource(R.string.config_settings),
                        variant = NgDialogVariant.CLASSIC_CONFIRMATION,
                        actions = {
                            NgDialogTextActionButton(
                                text = stringResource(R.string.close),
                                onClick = { dismissAllowingStateLoss() },
                            )
                        },
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 46.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(role = Role.Button, onClick = ::openFontSizePicker)
                                    .padding(horizontal = 4.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.font_scale),
                                    modifier = Modifier.weight(1f),
                                    color = Color(NgTheme.colors.onSurface),
                                    fontSize = 15.sp,
                                )
                                Text(
                                    text = context.getString(R.string.font_size, fontScale),
                                    color = Color(NgTheme.colors.primary),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 46.dp)
                                    .padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.auto_complete),
                                    modifier = Modifier.weight(1f),
                                    color = Color(NgTheme.colors.onSurface),
                                    fontSize = 15.sp,
                                )
                                Switch(
                                    checked = autoComplete,
                                    onCheckedChange = { checked ->
                                        autoComplete = checked
                                        putPrefBoolean(PreferKey.editAutoComplete, checked)
                                        callBack.upEdit(autoComplete = checked)
                                    },
                                )
                            }
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = Color(NgTheme.colors.outlineVariant).copy(alpha = 0.4f),
                            )
                            Text(
                                text = stringResource(R.string.non_printable_set),
                                color = Color(NgTheme.colors.onSurfaceVariant),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            flagItems.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    pair.forEach { (flag, labelRes) ->
                                        val checked = (nonPrintableFlags and flag) != 0
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 42.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .toggleable(
                                                    value = checked,
                                                    role = Role.Checkbox,
                                                    onValueChange = { enabled ->
                                                        nonPrintableFlags = if (enabled) {
                                                            nonPrintableFlags or flag
                                                        } else {
                                                            nonPrintableFlags and flag.inv()
                                                        }
                                                    },
                                                )
                                                .padding(horizontal = 4.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Checkbox(checked = checked, onCheckedChange = null)
                                            Text(
                                                text = stringResource(labelRes),
                                                modifier = Modifier.padding(start = 4.dp),
                                                color = Color(NgTheme.colors.onSurface),
                                                fontSize = 13.sp,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun openFontSizePicker() {
        NumberPickerDialog(requireContext())
            .setTitle(getString(R.string.font_scale))
            .setMaxValue(36)
            .setMinValue(9)
            .setValue(fontScale)
            .setCustomButton(R.string.btn_default_s) {
                fontScale = 16
                putPrefInt(PreferKey.editFontScale, 16)
                callBack.upEdit(fontSize = 16)
            }
            .show {
                fontScale = it
                putPrefInt(PreferKey.editFontScale, it)
                callBack.upEdit(fontSize = it)
            }
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        if (nonPrintableFlags != initialNonPrintable) {
            putPrefInt(PreferKey.editNonPrintable, nonPrintableFlags)
            callBack.upEdit(editNonPrintable = nonPrintableFlags)
        }
    }

    interface CallBack {
        fun upEdit(
            fontSize: Int? = null,
            autoComplete: Boolean? = null,
            autoWarp: Boolean? = null,
            editNonPrintable: Int? = null,
        )
    }
}
