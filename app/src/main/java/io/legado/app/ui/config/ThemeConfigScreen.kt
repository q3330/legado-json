package io.legado.app.ui.config

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.help.config.BookshelfFloatingDockConfig
import io.legado.app.help.config.BookshelfFloatingDockSearchPosition
import io.legado.app.help.config.BookshelfSwipeMode
import io.legado.app.help.config.BookshelfTopBarStyle
import io.legado.app.help.config.FloatingBottomBarConfig
import io.legado.app.help.config.MainBottomBarStyle
import io.legado.app.help.config.NgEffectThemeSelection
import io.legado.app.help.config.NgThemeDrawerProfile
import io.legado.app.help.config.NgInterfaceFontStore
import io.legado.app.help.config.NgSoftGradientColorMode
import io.legado.app.help.config.NgSoftGradientColorPreset
import io.legado.app.help.config.NgSoftGradientLightFieldPreset
import io.legado.app.help.config.NgSoftGradientTheme
import io.legado.app.help.config.NgMulticolorTheme
import io.legado.app.help.config.NgThemeModeGroup
import io.legado.app.help.config.NgThemePresentationMode
import io.legado.app.help.config.NgVisualSystem
import io.legado.app.ui.design.components.NgSettingsTrailing
import io.legado.app.ui.design.components.compose.NgDockSlider
import io.legado.app.ui.design.components.compose.NgCompactSettingsGroup
import io.legado.app.ui.design.components.compose.NgCompactSettingsItem
import io.legado.app.ui.design.components.compose.NgCompactSettingsDivider
import io.legado.app.ui.design.components.compose.NgExpandableSettingsItem
import io.legado.app.ui.design.components.compose.NgFloatingTabBar
import io.legado.app.ui.design.components.compose.NgFloatingTabSpec
import io.legado.app.ui.design.components.compose.NgLauncherIcon
import io.legado.app.ui.design.components.compose.NgSettingsGroup
import io.legado.app.ui.design.components.compose.NgSettingsItem
import io.legado.app.ui.design.components.compose.NgSettingsSectionLabel
import io.legado.app.help.config.NgColorConfigStore
import io.legado.app.ui.design.theme.rememberAppearanceDockSelectionColors
import io.legado.app.ui.design.theme.NgTheme
import kotlin.math.roundToInt

internal data class ThemeConfigScreenState(
    val themeModeGroup: NgThemeModeGroup = NgThemeModeGroup.STANDARD,
    val presentationMode: NgThemePresentationMode = NgThemePresentationMode.STANDARD,
    val standardThemeMode: String = "0",
    val internalThemeMode: NgThemePresentationMode =
        NgThemePresentationMode.SOFT_GRADIENT,
    val softGradientColorMode: NgSoftGradientColorMode = NgSoftGradientColorMode.PRESET,
    val softGradientColor: NgSoftGradientColorPreset = NgSoftGradientColorPreset.CLEAR_BLUE,
    val softGradientCustomColor: Int = NgSoftGradientTheme.defaultCustomColor,
    val softGradientLightField: NgSoftGradientLightFieldPreset =
        NgSoftGradientLightFieldPreset.BALANCED,
    val effectThemeName: String? = null,
    val installedThemeCount: Int = 0,
    val visualSystem: NgVisualSystem = NgVisualSystem.DEFAULT,
    val showLauncherIcon: Boolean = true,
    @param:DrawableRes val launcherIconRes: Int = R.mipmap.ic_launcher,
    val mainBottomBarStyle: MainBottomBarStyle = MainBottomBarStyle.FLOATING,
    val bookshelfSwipeMode: BookshelfSwipeMode = BookshelfSwipeMode.MAIN_PAGES,
    val floatingBottomBarBottomDistancePx: Int = 0,
    val floatingBottomBarTransparency: Int =
        FloatingBottomBarConfig.DEFAULT_TRANSPARENCY_PERCENT,
    val autoHideMainBottomBar: Boolean = false,
    val autoHideMainBottomBarDelaySeconds: Int =
        FloatingBottomBarConfig.DEFAULT_AUTO_HIDE_DELAY_SECONDS,
    val hiddenBottomBarContentInsetPx: Int =
        FloatingBottomBarConfig.DEFAULT_HIDDEN_CONTENT_INSET_PX,
    val drawerProfile: NgThemeDrawerProfile = NgThemeDrawerProfile(),
    val hideSystemNavigationBar: Boolean = true,
    val autoRefresh: Boolean = false,
    val onlyUpdateRead: Boolean = false,
    val defaultToRead: Boolean = false,
    val showDiscovery: Boolean = true,
    val showRss: Boolean = true,
    val defaultHomePage: String = "bookshelf",
    val fontScaleSummary: String = "",
    val dayBackgroundSummary: String = "",
    val nightBackgroundSummary: String = ""
)

internal enum class ThemeConfigSection {
    ALL,
    APPEARANCE,
    INTERFACE
}

@Composable
internal fun ThemeConfigScreen(
    state: ThemeConfigScreenState,
    section: ThemeConfigSection,
    onThemeModeGroupSelected: (NgThemeModeGroup) -> Unit,
    onStandardThemeModeSelected: (String) -> Unit,
    onInternalThemeModeSelected: (NgThemePresentationMode) -> Unit,
    onSoftGradientColorSelected: (NgSoftGradientColorPreset) -> Unit,
    onSoftGradientCustomColorSelected: (Int) -> Unit,
    onSoftGradientLightFieldSelected: (NgSoftGradientLightFieldPreset) -> Unit,
    onVisualSystemSelected: (NgVisualSystem) -> Unit,
    onLauncherIconClick: () -> Unit,
    onMainBottomBarStyleSelected: (MainBottomBarStyle) -> Unit,
    onBookshelfSwipeModeSelected: (BookshelfSwipeMode) -> Unit,
    onFloatingBottomBarBottomDistanceChanged: (Int) -> Unit,
    onFloatingBottomBarBottomDistanceChangeFinished: () -> Unit,
    onFloatingBottomBarTransparencyChanged: (Int) -> Unit,
    onFloatingBottomBarTransparencyChangeFinished: () -> Unit,
    onAutoHideMainBottomBarChanged: (Boolean) -> Unit,
    onAutoHideMainBottomBarDelaySelected: (Int) -> Unit,
    onHiddenBottomBarContentInsetChanged: (Int) -> Unit,
    onHiddenBottomBarContentInsetChangeFinished: () -> Unit,
    onDrawerProfileChanged: (NgThemeDrawerProfile) -> Unit,
    onDrawerProfileChangeFinished: () -> Unit,
    onSelectDrawerImage: (Boolean) -> Unit,
    onHideSystemNavigationBarChanged: (Boolean) -> Unit,
    onAutoRefreshChanged: (Boolean) -> Unit,
    onOnlyUpdateReadChanged: (Boolean) -> Unit,
    onDefaultToReadChanged: (Boolean) -> Unit,
    onShowDiscoveryChanged: (Boolean) -> Unit,
    onShowRssChanged: (Boolean) -> Unit,
    onDefaultHomePageSelected: (String) -> Unit,
    onOpenCustomColors: () -> Unit,
    onOpenFontScale: () -> Unit,
    onOpenCoverConfig: () -> Unit,
    onOpenThemeManager: () -> Unit,
    onOpenDayBackground: () -> Unit,
    onOpenNightBackground: () -> Unit
) {
    val context = LocalContext.current
    val drawerColors = when (state.presentationMode) {
        NgThemePresentationMode.SOFT_GRADIENT -> NgSoftGradientTheme.colors(context)
        NgThemePresentationMode.MULTICOLOR -> NgMulticolorTheme.colors
        NgThemePresentationMode.EFFECT_THEME -> NgEffectThemeSelection.colors(context)
        else -> NgColorConfigStore.current(context)
    }
    val showAppearance = section != ThemeConfigSection.INTERFACE
    val showInterface = section != ThemeConfigSection.APPEARANCE
    val dockSelectionColors = rememberAppearanceDockSelectionColors(state.presentationMode)
    var visualSystemExpanded by rememberSaveable { mutableStateOf(false) }
    var bottomBarExpanded by rememberSaveable { mutableStateOf(false) }
    var bookshelfSwipeExpanded by rememberSaveable { mutableStateOf(false) }
    var drawerAppearanceExpanded by rememberSaveable { mutableStateOf(false) }
    var showSoftGradientColorSheet by rememberSaveable { mutableStateOf(false) }
    var showInterfaceFontSheet by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(top = 16.dp, bottom = 24.dp)
    ) {
        if (showAppearance) {
            NgCompactSettingsGroup {
                ThemeModeGroupSetting(state.themeModeGroup, onThemeModeGroupSelected, dockSelectionColors)
                NgCompactSettingsDivider()
                if (state.themeModeGroup == NgThemeModeGroup.INTERNAL) {
                    ThemeInternalModeChoices(state, onInternalThemeModeSelected)
                    if (state.internalThemeMode == NgThemePresentationMode.SOFT_GRADIENT) {
                        NgCompactSettingsDivider()
                        ThemeSoftGradientSettings(
                            state = state,
                            onLightFieldSelected = onSoftGradientLightFieldSelected,
                            onOpenColor = { showSoftGradientColorSheet = true },
                            selectionColors = dockSelectionColors,
                        )
                    }
                } else {
                    ThemeDisplayModeSetting(state.standardThemeMode, onStandardThemeModeSelected, dockSelectionColors)
                    NgCompactSettingsDivider()
                    NgCompactSettingsItem(
                        title = stringResource(R.string.theme_list),
                        summary = stringResource(R.string.ng_theme_installed_count, state.installedThemeCount),
                        onClick = onOpenThemeManager,
                    )
                    NgCompactSettingsDivider()
                    NgCompactSettingsItem(
                        title = stringResource(R.string.ng_custom_colors),
                        summary = stringResource(R.string.ng_theme_day_night_colors),
                        onClick = onOpenCustomColors,
                    )
                    if (state.presentationMode != NgThemePresentationMode.EFFECT_THEME) {
                        NgCompactSettingsDivider()
                        ThemeBackgroundSetting(
                            daySummary = state.dayBackgroundSummary,
                            nightSummary = state.nightBackgroundSummary,
                            onOpenDay = onOpenDayBackground,
                            onOpenNight = onOpenNightBackground,
                        )
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            NgSettingsSectionLabel(stringResource(R.string.ng_appearance_common))
            NgCompactSettingsGroup {
                if (state.presentationMode != NgThemePresentationMode.EINK) {
                    NgCompactSettingsItem(
                        title = stringResource(R.string.ng_visual_system),
                        summary = stringResource(state.visualSystem.labelRes()),
                        onClick = { visualSystemExpanded = !visualSystemExpanded },
                    )
                    if (visualSystemExpanded) {
                        NgFloatingTabBar(
                            items = listOf(
                                NgFloatingTabSpec(text = stringResource(R.string.ng_visual_system_transparent_glass)),
                                NgFloatingTabSpec(text = stringResource(R.string.ng_visual_system_liquid_glass)),
                            ),
                            selectedIndex = NgVisualSystem.entries.indexOf(state.visualSystem),
                            onTabSelected = { onVisualSystemSelected(NgVisualSystem.entries[it]) },
                            selectionColors = dockSelectionColors,
                            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                        )
                    }
                    NgCompactSettingsDivider()
                }
                if (state.showLauncherIcon) {
                    NgCompactSettingsItem(
                        title = stringResource(R.string.change_icon),
                        summary = stringResource(R.string.change_icon_summary),
                        trailing = NgSettingsTrailing.CUSTOM,
                        onClick = onLauncherIconClick,
                        customTrailing = {
                            LauncherIconPreview(state.launcherIconRes, stringResource(R.string.change_icon))
                        },
                    )
                    NgCompactSettingsDivider()
                }
                NgCompactSettingsItem(
                    title = stringResource(R.string.font_scale),
                    summary = state.fontScaleSummary,
                    onClick = onOpenFontScale,
                )
                NgCompactSettingsDivider()
                val interfaceFontRevision by NgInterfaceFontStore.revision.collectAsState()
                val fontChoice = NgInterfaceFontStore.choice(context)
                val fontName = NgInterfaceFontStore.name(context)
                val systemFontIndex = NgInterfaceFontStore.systemChoices.indexOf(fontChoice)
                val fontSummary = remember(interfaceFontRevision, fontChoice, fontName, context) {
                    if (systemFontIndex >= 0) context.resources.getStringArray(R.array.system_typefaces)[systemFontIndex]
                    else fontName.ifBlank { context.getString(R.string.font_mode_custom) }
                }
                NgCompactSettingsItem(
                    title = stringResource(R.string.interface_font),
                    summary = fontSummary,
                    onClick = { showInterfaceFontSheet = true },
                )
            }
        }

        if (showInterface) NgSettingsGroup {
            if (showInterface) {
                val bottomBarStyleName = stringResource(
                    when (state.mainBottomBarStyle) {
                        MainBottomBarStyle.TRADITIONAL -> R.string.traditional_bottom_bar
                        MainBottomBarStyle.FLOATING -> R.string.floating_bottom_bar
                        MainBottomBarStyle.DUAL_METABALL -> R.string.liquid_droplet_style_metaball
                        MainBottomBarStyle.BOTTOM_CONNECTED -> R.string.liquid_droplet_style_bottom
                    }
                )
                val bottomBarSummary = if (state.autoHideMainBottomBar) {
                    "$bottomBarStyleName · ${
                        stringResource(
                            R.string.auto_hide_main_bottom_bar_summary_tag,
                            state.autoHideMainBottomBarDelaySeconds,
                        )
                    }"
                } else {
                    bottomBarStyleName
                }
                NgExpandableSettingsItem(
                    title = stringResource(R.string.main_bottom_bar_style),
                    summary = bottomBarSummary,
                    expanded = bottomBarExpanded,
                    onExpandedChange = { bottomBarExpanded = it }
                ) {
                    NgFloatingTabBar(
                        items = listOf(
                            NgFloatingTabSpec(
                                text = stringResource(R.string.traditional_bottom_bar),
                            ),
                            NgFloatingTabSpec(
                                text = stringResource(R.string.floating_bottom_bar),
                            ),
                            NgFloatingTabSpec(
                                text = stringResource(R.string.liquid_droplet_style_metaball),
                            ),
                            NgFloatingTabSpec(
                                text = stringResource(R.string.liquid_droplet_style_bottom),
                            ),
                        ),
                        selectedIndex = state.mainBottomBarStyle.value,
                        onTabSelected = { index ->
                            onMainBottomBarStyleSelected(MainBottomBarStyle.fromValue(index))
                        },
                        modifier = Modifier.fillMaxWidth(),
                        selectionColors = dockSelectionColors,
                    )
                    if (
                        (state.autoHideMainBottomBar ||
                            state.mainBottomBarStyle == MainBottomBarStyle.DUAL_METABALL) &&
                        state.bookshelfSwipeMode != BookshelfSwipeMode.MAIN_PAGES
                    ) {
                        Text(
                            text = stringResource(R.string.liquid_droplet_swipe_hint),
                            color = Color(NgTheme.colors.primary),
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                        )
                    }
                    NgDockSlider(
                        title = stringResource(
                            R.string.floating_bottom_bar_bottom_distance
                        ),
                        valueText = stringResource(
                            R.string.bookshelf_floating_dock_top_distance_value,
                            state.floatingBottomBarBottomDistancePx
                        ),
                        minimumText = stringResource(
                            R.string.bookshelf_floating_dock_top_distance_value,
                            FloatingBottomBarConfig.MIN_BOTTOM_DISTANCE_PX
                        ),
                        maximumText = stringResource(
                            R.string.bookshelf_floating_dock_top_distance_value,
                            FloatingBottomBarConfig.MAX_BOTTOM_DISTANCE_PX
                        ),
                        value = state.floatingBottomBarBottomDistancePx.toFloat(),
                        valueRange = FloatingBottomBarConfig.MIN_BOTTOM_DISTANCE_PX.toFloat()..
                            FloatingBottomBarConfig.MAX_BOTTOM_DISTANCE_PX.toFloat(),
                        steps = FloatingBottomBarConfig.BOTTOM_DISTANCE_SLIDER_STEPS,
                        onValueChange = { value ->
                            onFloatingBottomBarBottomDistanceChanged(value.roundToInt())
                        },
                        onValueChangeFinished =
                            onFloatingBottomBarBottomDistanceChangeFinished
                    )
                    NgDockSlider(
                        title = stringResource(R.string.main_bottom_bar_transparency),
                        valueText = stringResource(
                            R.string.bookshelf_floating_dock_transparency_value,
                            state.floatingBottomBarTransparency
                        ),
                        minimumText = stringResource(
                            R.string.bookshelf_floating_dock_transparency_value,
                            FloatingBottomBarConfig.MIN_TRANSPARENCY_PERCENT
                        ),
                        maximumText = stringResource(
                            R.string.bookshelf_floating_dock_transparency_value,
                            FloatingBottomBarConfig.MAX_TRANSPARENCY_PERCENT
                        ),
                        value = state.floatingBottomBarTransparency.toFloat(),
                        valueRange = FloatingBottomBarConfig.MIN_TRANSPARENCY_PERCENT.toFloat()..
                            FloatingBottomBarConfig.MAX_TRANSPARENCY_PERCENT.toFloat(),
                        onValueChange = { value ->
                            onFloatingBottomBarTransparencyChanged(value.roundToInt())
                        },
                        onValueChangeFinished =
                            onFloatingBottomBarTransparencyChangeFinished
                    )
                    NgSettingsItem(
                        title = stringResource(R.string.auto_hide_main_bottom_bar),
                        summary = stringResource(R.string.auto_hide_main_bottom_bar_summary),
                        trailing = NgSettingsTrailing.SWITCH,
                        checked = state.autoHideMainBottomBar,
                        onCheckedChange = onAutoHideMainBottomBarChanged,
                    )
                    AnimatedVisibility(visible = state.autoHideMainBottomBar) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val delayOptions = FloatingBottomBarConfig.AUTO_HIDE_DELAY_OPTIONS_SECONDS
                            NgSettingsItem(
                                title = stringResource(R.string.auto_hide_main_bottom_bar_delay),
                                trailing = NgSettingsTrailing.CUSTOM,
                                customTrailing = {
                                    NgFloatingTabBar(
                                        items = delayOptions.map { seconds ->
                                            NgFloatingTabSpec(
                                                text = stringResource(
                                                    R.string.auto_hide_main_bottom_bar_delay_value,
                                                    seconds,
                                                )
                                            )
                                        },
                                        selectedIndex = delayOptions.indexOf(
                                            state.autoHideMainBottomBarDelaySeconds
                                        ).coerceAtLeast(0),
                                        onTabSelected = { index ->
                                            onAutoHideMainBottomBarDelaySelected(delayOptions[index])
                                        },
                                        modifier = Modifier.width(172.dp),
                                        selectionColors = dockSelectionColors,
                                    )
                                },
                            )
                            NgDockSlider(
                                title = stringResource(R.string.hidden_bottom_bar_content_inset),
                                valueText = stringResource(
                                    R.string.bookshelf_floating_dock_top_distance_value,
                                    state.hiddenBottomBarContentInsetPx
                                ),
                                minimumText = stringResource(
                                    R.string.bookshelf_floating_dock_top_distance_value,
                                    FloatingBottomBarConfig.MIN_HIDDEN_CONTENT_INSET_PX
                                ),
                                maximumText = stringResource(
                                    R.string.bookshelf_floating_dock_top_distance_value,
                                    FloatingBottomBarConfig.MAX_HIDDEN_CONTENT_INSET_PX
                                ),
                                value = state.hiddenBottomBarContentInsetPx.toFloat(),
                                valueRange = FloatingBottomBarConfig.MIN_HIDDEN_CONTENT_INSET_PX.toFloat()..
                                    FloatingBottomBarConfig.MAX_HIDDEN_CONTENT_INSET_PX.toFloat(),
                                steps = FloatingBottomBarConfig.HIDDEN_CONTENT_INSET_SLIDER_STEPS,
                                onValueChange = { value ->
                                    onHiddenBottomBarContentInsetChanged(value.roundToInt())
                                },
                                onValueChangeFinished =
                                    onHiddenBottomBarContentInsetChangeFinished
                            )
                        }
                    }
                }
                val swipeModeSummary = stringResource(
                    when (state.bookshelfSwipeMode) {
                        BookshelfSwipeMode.MAIN_PAGES -> R.string.bookshelf_swipe_main
                        BookshelfSwipeMode.GROUPS_FIRST -> R.string.bookshelf_swipe_groups
                        BookshelfSwipeMode.DISABLED -> R.string.close
                    }
                )
                NgExpandableSettingsItem(
                    title = stringResource(R.string.bookshelf_swipe_pages),
                    summary = swipeModeSummary,
                    expanded = bookshelfSwipeExpanded,
                    onExpandedChange = { bookshelfSwipeExpanded = it }
                ) {
                    Column(Modifier.selectableGroup()) {
                        listOf(
                            BookshelfSwipeMode.MAIN_PAGES to R.string.bookshelf_swipe_main,
                            BookshelfSwipeMode.GROUPS_FIRST to R.string.bookshelf_swipe_groups,
                            BookshelfSwipeMode.DISABLED to R.string.close,
                        ).forEach { (mode, titleRes) ->
                            val selected = state.bookshelfSwipeMode == mode
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .selectable(
                                        selected = selected,
                                        role = Role.RadioButton,
                                        onClick = { onBookshelfSwipeModeSelected(mode) },
                                    )
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(selected = selected, onClick = null)
                                Column(Modifier.padding(start = 10.dp).weight(1f)) {
                                    Text(
                                        text = stringResource(titleRes),
                                        fontSize = 14.sp,
                                        color = Color(NgTheme.colors.onSurface),
                                    )
                                    if (mode == BookshelfSwipeMode.GROUPS_FIRST) {
                                        Text(
                                            text = stringResource(R.string.bookshelf_swipe_groups_summary),
                                            color = Color(NgTheme.colors.onSurfaceVariant),
                                            fontSize = 12.sp,
                                            lineHeight = 17.sp,
                                            modifier = Modifier.padding(top = 2.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                NgExpandableSettingsItem(
                title = stringResource(R.string.ng_drawer_appearance),
                summary = ngDrawerBackgroundSourceName(state.drawerProfile.source),
                expanded = drawerAppearanceExpanded,
                onExpandedChange = { drawerAppearanceExpanded = it },
            ) {
                NgDrawerBackgroundSettingsContent(
                    profile = state.drawerProfile,
                    colors = drawerColors,
                    onProfileChanged = onDrawerProfileChanged,
                    onProfileChangeFinished = onDrawerProfileChangeFinished,
                    onSelectImage = onSelectDrawerImage,
                )
            }
                NgSettingsItem(
                title = stringResource(R.string.pt_hide_navigation_bar),
                summary = stringResource(R.string.ps_hide_navigation_bar),
                trailing = NgSettingsTrailing.SWITCH,
                checked = state.hideSystemNavigationBar,
                onCheckedChange = onHideSystemNavigationBarChanged,
                onClick = {
                    onHideSystemNavigationBarChanged(!state.hideSystemNavigationBar)
                }
            )
            }
            if (section == ThemeConfigSection.ALL) {
                NgSettingsItem(
                    title = stringResource(R.string.cover_config),
                    summary = stringResource(R.string.cover_config_summary),
                    onClick = onOpenCoverConfig
                )
            }
        }

        if (section == ThemeConfigSection.INTERFACE) {
            Spacer(Modifier.height(4.dp))
            NgSettingsSectionLabel(stringResource(R.string.main_activity))
            NgSettingsGroup {
                InterfaceSwitchSettingItem(
                    title = stringResource(R.string.pt_auto_refresh),
                    summary = stringResource(R.string.ps_auto_refresh),
                    checked = state.autoRefresh,
                    onCheckedChange = onAutoRefreshChanged
                )
                AnimatedVisibility(visible = state.autoRefresh) {
                    InterfaceSwitchSettingItem(
                        title = stringResource(R.string.only_update_read),
                        summary = stringResource(R.string.ps_only_update_read),
                        checked = state.onlyUpdateRead,
                        onCheckedChange = onOnlyUpdateReadChanged
                    )
                }
                InterfaceSwitchSettingItem(
                    title = stringResource(R.string.pt_default_read),
                    summary = stringResource(R.string.ps_default_read),
                    checked = state.defaultToRead,
                    onCheckedChange = onDefaultToReadChanged
                )
                InterfaceSwitchSettingItem(
                    title = stringResource(R.string.show_discovery),
                    checked = state.showDiscovery,
                    onCheckedChange = onShowDiscoveryChanged
                )
                InterfaceSwitchSettingItem(
                    title = stringResource(R.string.show_rss),
                    checked = state.showRss,
                    onCheckedChange = onShowRssChanged
                )
                DefaultHomePageSettingItem(
                    selectedValue = state.defaultHomePage,
                    onValueSelected = onDefaultHomePageSelected
                )
            }
        }
    }

    if (showInterfaceFontSheet) {
        ThemeInterfaceFontEditorSheet(onDismissRequest = { showInterfaceFontSheet = false })
    }
    NgSoftGradientColorPresetSheet(
        show = showSoftGradientColorSheet,
        currentMode = state.softGradientColorMode,
        current = state.softGradientColor,
        customColor = state.softGradientCustomColor,
        onDismissRequest = { showSoftGradientColorSheet = false },
        onSelected = onSoftGradientColorSelected,
        onCustomColorSelected = onSoftGradientCustomColorSelected,
    )
}

internal fun NgSoftGradientLightFieldPreset.labelRes(): Int = when (this) {
    NgSoftGradientLightFieldPreset.BALANCED -> R.string.ng_soft_gradient_light_balanced
    NgSoftGradientLightFieldPreset.CLEAR -> R.string.ng_soft_gradient_light_clear
    NgSoftGradientLightFieldPreset.STILL_SEA -> R.string.ng_soft_gradient_light_still_sea
    NgSoftGradientLightFieldPreset.AQUA -> R.string.ng_soft_gradient_light_aqua
    NgSoftGradientLightFieldPreset.FLOW_SHADOW -> R.string.ng_soft_gradient_light_flow_shadow
}

internal fun NgSoftGradientColorPreset.labelRes(): Int = when (this) {
    NgSoftGradientColorPreset.CLEAR_BLUE -> R.string.ng_soft_gradient_clear_blue
    NgSoftGradientColorPreset.DUSK_VIOLET -> R.string.ng_soft_gradient_dusk_violet
    NgSoftGradientColorPreset.YOUNG_BAMBOO -> R.string.ng_soft_gradient_young_bamboo
    NgSoftGradientColorPreset.FOREST_AFTER_RAIN -> R.string.ng_soft_gradient_forest_after_rain
    NgSoftGradientColorPreset.CHERRY_GLOW -> R.string.ng_soft_gradient_cherry_glow
    NgSoftGradientColorPreset.APRICOT -> R.string.ng_soft_gradient_apricot
    NgSoftGradientColorPreset.AMBER -> R.string.ng_soft_gradient_amber
    NgSoftGradientColorPreset.INDIGO_SEA -> R.string.ng_soft_gradient_indigo_sea
    NgSoftGradientColorPreset.CELADON -> R.string.ng_soft_gradient_celadon
    NgSoftGradientColorPreset.MOON_WHITE -> R.string.ng_soft_gradient_moon_white
    NgSoftGradientColorPreset.COCOA -> R.string.ng_soft_gradient_cocoa
    NgSoftGradientColorPreset.GRAPHITE -> R.string.ng_soft_gradient_graphite
}


private fun NgVisualSystem.labelRes(): Int = when (this) {
    NgVisualSystem.TRANSPARENT_GLASS -> R.string.ng_visual_system_transparent_glass
    NgVisualSystem.LIQUID_GLASS -> R.string.ng_visual_system_liquid_glass
}

@Composable
private fun InterfaceSwitchSettingItem(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    summary: String? = null
) {
    NgSettingsItem(
        title = title,
        summary = summary,
        trailing = NgSettingsTrailing.SWITCH,
        checked = checked,
        onCheckedChange = onCheckedChange,
        onClick = { onCheckedChange(!checked) }
    )
}

@Composable
private fun DefaultHomePageSettingItem(
    selectedValue: String,
    onValueSelected: (String) -> Unit
) {
    var showDialog by remember { mutableStateOf(false) }
    val options = listOf(
        ConfigChoiceOption(label = stringResource(R.string.bookshelf), value = "bookshelf"),
        ConfigChoiceOption(label = stringResource(R.string.discovery), value = "explore"),
        ConfigChoiceOption(label = stringResource(R.string.rss), value = "rss"),
        ConfigChoiceOption(label = stringResource(R.string.my), value = "my"),
    )
    val selectedLabel = options.firstOrNull { it.value == selectedValue }?.label
        ?: stringResource(R.string.bookshelf)
    NgSettingsItem(
        title = stringResource(R.string.default_home_page),
        value = selectedLabel,
        trailing = NgSettingsTrailing.VALUE,
        onClick = { showDialog = true },
    )
    if (showDialog) {
        ConfigChoiceDialog(
            title = stringResource(R.string.default_home_page),
            options = options,
            selectedValue = selectedValue,
            onDismissRequest = { showDialog = false },
            onSelected = { value ->
                showDialog = false
                onValueSelected(value)
            },
        )
    }
}

@Composable
private fun LauncherIconPreview(
    @DrawableRes iconRes: Int,
    contentDescription: String
) {
    NgLauncherIcon(
        iconRes = iconRes,
        contentDescription = contentDescription,
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(12.dp)),
    )
}
