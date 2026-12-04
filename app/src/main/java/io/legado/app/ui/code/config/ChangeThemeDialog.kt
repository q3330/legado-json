package io.legado.app.ui.code.config

import android.content.Context
import android.os.Bundle
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.constant.PreferKey
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ThemeConfig
import io.legado.app.ui.design.components.NgDialogVariant
import io.legado.app.ui.design.components.compose.NgDialog
import io.legado.app.ui.design.components.compose.NgDialogTextActionButton
import io.legado.app.ui.design.theme.NgAppTheme
import io.legado.app.ui.design.theme.NgTheme
import io.legado.app.ui.widget.dialog.applyNgDialogWindow
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.putPrefInt

class ChangeThemeDialog() : BaseComposeDialogFragment() {
    private var callBack: CallBack? = null
    private var editTemeAuto by mutableStateOf(AppConfig.editTemeAuto)
    private var themeIndex by mutableIntStateOf(0)

    private val isDark: Boolean
        get() = editTemeAuto && ThemeConfig.isDarkTheme(requireContext())

    companion object {
        private val THEME_ROWS = listOf(
            listOf(
                0 to R.string.edit_theme_monokai_dimmed,
                1 to R.string.edit_theme_monokai,
            ),
            listOf(
                2 to R.string.edit_theme_modern_dark,
                3 to R.string.edit_theme_modern_light,
            ),
            listOf(
                4 to R.string.edit_theme_solarized_dark,
                5 to R.string.edit_theme_solarized_light,
            ),
            listOf(
                6 to R.string.edit_theme_abyss,
                7 to R.string.edit_theme_quiet_light,
            ),
        )
    }

    override fun onAttach(context: Context) {
        super.onAttach(context)
        if (context is CallBack) {
            callBack = context
        }
    }

    override fun onStart() {
        super.onStart()
        applyNgDialogWindow()
    }

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
        syncThemeState()
        (view as ComposeView).apply {
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                NgAppTheme(updateSystemBars = false) {
                    NgDialog(
                        title = stringResource(R.string.change_theme),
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
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.system_auto),
                                    modifier = Modifier.weight(1f),
                                    color = Color(NgTheme.colors.onSurface),
                                    fontSize = 15.sp,
                                )
                                Switch(
                                    checked = editTemeAuto,
                                    onCheckedChange = { checked ->
                                        putPrefBoolean(PreferKey.editTemeAuto, checked)
                                        editTemeAuto = checked
                                        syncThemeState()
                                    },
                                )
                            }
                            THEME_ROWS.forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    pair.forEach { (idx, labelRes) ->
                                        val selected = themeIndex == idx
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 44.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(
                                                    if (selected) {
                                                        Color(NgTheme.colors.primaryContainer)
                                                    } else {
                                                        Color(NgTheme.colors.surfaceContainerLow)
                                                    }
                                                )
                                                .selectable(
                                                    selected = selected,
                                                    role = Role.RadioButton,
                                                    onClick = { selectTheme(idx) },
                                                )
                                                .padding(horizontal = 8.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            RadioButton(selected = selected, onClick = null)
                                            Text(
                                                text = stringResource(labelRes),
                                                modifier = Modifier.padding(start = 4.dp),
                                                color = Color(NgTheme.colors.onSurface),
                                                fontSize = 13.sp,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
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

    private fun syncThemeState() {
        themeIndex = if (isDark) AppConfig.editThemeDark else AppConfig.editTheme
        callBack?.upTheme(themeIndex)
    }

    private fun selectTheme(index: Int) {
        themeIndex = index
        if (isDark) {
            putPrefInt(PreferKey.editThemeDark, index)
        } else {
            putPrefInt(PreferKey.editTheme, index)
        }
        callBack?.upTheme(index)
    }

    interface CallBack {
        fun upTheme(index: Int)
    }
}
