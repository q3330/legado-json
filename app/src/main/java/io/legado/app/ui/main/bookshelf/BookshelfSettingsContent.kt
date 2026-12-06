package io.legado.app.ui.main.bookshelf

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.help.config.*
import io.legado.app.ui.design.components.compose.*
import io.legado.app.ui.design.theme.NgTheme

/** Ephemeral editor state, never serialized into a backup or database. */
internal data class BookshelfSettingsDraft(
    val bottomBarStyle: MainBottomBarStyle = AppConfig.mainBottomBarStyle,
    val bottomDistance: Int = AppConfig.floatingBottomBarBottomDistancePx,
    val bottomTransparency: Int = AppConfig.floatingBottomBarTransparency,
    val autoHideBottomBar: Boolean = AppConfig.autoHideMainBottomBar,
    val autoHideBottomBarDelaySeconds: Int = AppConfig.autoHideMainBottomBarDelaySeconds,
    val hiddenContentInsetPx: Int = AppConfig.hiddenBottomBarContentInsetPx,
    val swipeMode: Int = BookshelfGestureConfig.mode.value,
) {
    fun save(): Boolean {
        val old = BookshelfSettingsDraft()
        AppConfig.mainBottomBarStyle = bottomBarStyle
        AppConfig.floatingBottomBarBottomDistancePx = bottomDistance
        AppConfig.floatingBottomBarTransparency = bottomTransparency
        AppConfig.autoHideMainBottomBar = autoHideBottomBar
        AppConfig.autoHideMainBottomBarDelaySeconds = autoHideBottomBarDelaySeconds
        AppConfig.hiddenBottomBarContentInsetPx = hiddenContentInsetPx
        BookshelfGestureConfig.mode = BookshelfSwipeMode.fromValue(swipeMode)
        return old.copy(swipeMode = swipeMode) != this
    }
}

@Composable
internal fun BookshelfSettingsFields(
    tab: Int,
    draft: BookshelfSettingsDraft,
    onChange: (BookshelfSettingsDraft) -> Unit,
) {
    val metrics = androidx.compose.ui.platform.LocalContext.current.resources.displayMetrics
    if (tab == 1) {
        NgFormGroup(stringResource(R.string.main_bottom_bar_style)) {
            SettingsChoiceRail(
                titles = listOf(
                    stringResource(R.string.traditional_bottom_bar),
                    stringResource(R.string.floating_bottom_bar),
                    stringResource(R.string.liquid_droplet_style_metaball),
                    stringResource(R.string.liquid_droplet_style_bottom),
                ),
                selected = draft.bottomBarStyle.value,
            ) { index ->
                onChange(draft.copy(bottomBarStyle = MainBottomBarStyle.fromValue(index)))
            }
        }
        if (
            (draft.autoHideBottomBar || draft.bottomBarStyle == MainBottomBarStyle.DUAL_METABALL) &&
            draft.swipeMode != BookshelfSwipeMode.MAIN_PAGES.value
        ) {
            Text(
                text = stringResource(R.string.liquid_droplet_swipe_hint),
                color = Color(NgTheme.colors.primary),
                fontSize = 12.sp,
                lineHeight = 17.sp,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        NgFormPanel {
            SettingsSlider(
                stringResource(R.string.floating_bottom_bar_bottom_distance),
                FloatingBottomBarConfig.resolveBottomDistancePx(draft.bottomDistance, metrics.density),
                0..100,
                "px",
            ) {
                onChange(draft.copy(bottomDistance = FloatingBottomBarConfig.normalizeBottomDistancePx(it)))
            }
            NgFormGroupDivider()
            SettingsSlider(
                stringResource(R.string.main_bottom_bar_transparency),
                draft.bottomTransparency,
                0..100,
                "%",
            ) {
                onChange(draft.copy(bottomTransparency = it))
            }
        }
        NgFormPanel {
            NgSettingsItem(
                title = stringResource(R.string.auto_hide_main_bottom_bar),
                summary = stringResource(R.string.auto_hide_main_bottom_bar_summary),
                trailing = io.legado.app.ui.design.components.NgSettingsTrailing.SWITCH,
                checked = draft.autoHideBottomBar,
                onCheckedChange = { onChange(draft.copy(autoHideBottomBar = it)) },
            )
            if (draft.autoHideBottomBar) {
                NgFormGroupDivider()
                val delayOptions = FloatingBottomBarConfig.AUTO_HIDE_DELAY_OPTIONS_SECONDS
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.auto_hide_main_bottom_bar_delay),
                        modifier = Modifier.weight(1f),
                        fontSize = 14.sp,
                        color = Color(NgTheme.colors.onSurface),
                    )
                    NgFloatingTabBar(
                        items = delayOptions.map { seconds ->
                            NgFloatingTabSpec(
                                text = stringResource(
                                    R.string.auto_hide_main_bottom_bar_delay_value,
                                    seconds,
                                )
                            )
                        },
                        selectedIndex = delayOptions.indexOf(draft.autoHideBottomBarDelaySeconds).coerceAtLeast(0),
                        onTabSelected = { onChange(draft.copy(autoHideBottomBarDelaySeconds = delayOptions[it])) },
                        modifier = Modifier.width(172.dp),
                    )
                }
                NgFormGroupDivider()
                SettingsSlider(
                    stringResource(R.string.hidden_bottom_bar_content_inset),
                    draft.hiddenContentInsetPx,
                    FloatingBottomBarConfig.MIN_HIDDEN_CONTENT_INSET_PX..
                        FloatingBottomBarConfig.MAX_HIDDEN_CONTENT_INSET_PX,
                    "px",
                ) {
                    onChange(
                        draft.copy(
                            hiddenContentInsetPx = FloatingBottomBarConfig.normalizeHiddenContentInsetPx(it)
                        )
                    )
                }
            }
        }
        NgFormGroup(stringResource(R.string.bookshelf_swipe_pages)) {
            Column(Modifier.selectableGroup()) {
                listOf(R.string.bookshelf_swipe_main, R.string.bookshelf_swipe_groups, R.string.close).forEachIndexed { index, title ->
                    Row(
                        Modifier.fillMaxWidth().selectable(draft.swipeMode == index, role = Role.RadioButton,
                            onClick = { onChange(draft.copy(swipeMode = index)) }).padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = draft.swipeMode == index, onClick = null)
                        Column(Modifier.padding(start = 10.dp).weight(1f)) {
                            Text(stringResource(title), fontSize = 14.sp, color = Color(NgTheme.colors.onSurface))
                            if (index == 1) SettingsNote(stringResource(R.string.bookshelf_swipe_groups_summary))
                        }
                    }
                    if (index != 2) NgFormGroupDivider()
                }
            }
        }
    }
}

@Composable
private fun SettingsChoiceRail(titles: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(4.dp).selectableGroup()) {
        titles.forEachIndexed { index, title ->
            Box(
                Modifier.weight(1f).heightIn(min = 44.dp)
                    .background(if (selected == index) Color(NgTheme.colors.primary).copy(alpha = 0.18f) else Color.Transparent, RoundedCornerShape(8.dp))
                    .selectable(selected == index, role = Role.Tab, onClick = { onSelect(index) }).padding(horizontal = 4.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(title, fontSize = 13.sp, maxLines = 1, color = Color(if (selected == index) NgTheme.colors.primary else NgTheme.colors.onSurface))
            }
        }
    }
}

@Composable
internal fun SettingsSlider(title: String, value: Int, range: IntRange, unit: String, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = 14.sp, color = Color(NgTheme.colors.onSurface))
        NgSlider(value = value.toFloat(), onValueChange = { onChange(it.toInt().coerceIn(range)) },
            valueRange = range.first.toFloat()..range.last.toFloat(), variant = NgSliderVariant.COMPACT,
            modifier = Modifier.weight(1f).padding(horizontal = 10.dp))
        Text(if (unit == "%") "$value%" else "$value $unit", fontSize = 13.sp,
            color = Color(NgTheme.colors.onSurfaceVariant), modifier = Modifier.widthIn(min = 42.dp))
    }
}

@Composable
private fun SettingsNote(text: String) {
    Text(text, color = Color(NgTheme.colors.onSurfaceVariant), fontSize = 12.sp, lineHeight = 17.sp,
        modifier = Modifier.padding(top = 4.dp))
}
