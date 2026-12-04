package io.legado.app.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.PopupProperties
import io.legado.app.R
import io.legado.app.ui.design.components.compose.NgExpandableActionMenu
import io.legado.app.ui.design.components.compose.NgExpandableActionMenuItem
import io.legado.app.ui.design.components.compose.NgExpandableActionMenuVariant
import io.legado.app.ui.design.components.compose.NgPopupToggleState
import io.legado.app.ui.design.components.compose.NgSearchBar
import io.legado.app.ui.design.components.compose.NgSearchBarActionButton
import io.legado.app.ui.design.components.compose.NgSearchBarVariant
import io.legado.app.ui.design.theme.NgTheme
import io.legado.app.ui.main.explore.sourceTileColor
import io.legado.app.ui.main.explore.sourceTileContentColor
import io.legado.app.utils.firstDisplayGrapheme

/** 发现页与订阅页共用的顶部搜索、切源按钮、新版/经典切换与右侧展开菜单栏。 */
@Composable
internal fun MainSourceTopBar(
    query: String,
    classicSearchHint: String,
    modernStyle: Boolean,
    modernStyleContentDescription: String,
    currentSourceUrl: String?,
    currentSourceName: String,
    switchSourceDescription: String,
    fallbackSourceGlyph: String,
    searchEnabled: Boolean,
    menuItems: List<NgExpandableActionMenuItem>,
    onMenuItemClick: (NgExpandableActionMenuItem) -> Unit,
    onOpenSourcePicker: () -> Unit,
    onDismissCategories: () -> Unit,
    onToggleModernStyle: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    defaultExpandedMenuItemIds: Set<Int> = emptySet(),
    menuModifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val menuState = remember { NgPopupToggleState() }
    val spacerWidth = if (modernStyle) 6.dp else 8.dp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .padding(start = 10.dp, end = 10.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (modernStyle) {
            MainSourceSwitchButton(
                sourceUrl = currentSourceUrl,
                sourceName = currentSourceName,
                contentDescription = switchSourceDescription,
                fallbackGlyph = fallbackSourceGlyph,
                onClick = onOpenSourcePicker,
            )
            Spacer(Modifier.width(spacerWidth))
        }
        val effectiveSearchEnabled = !modernStyle || searchEnabled
        val submitModernSearch: (String) -> Unit = { rawQuery ->
            focusManager.clearFocus()
            keyboardController?.hide()
            if (modernStyle && searchEnabled) {
                onSearch(rawQuery)
            }
        }
        NgSearchBar(
            query = query,
            onQueryChange = onQueryChange,
            hint = when {
                !modernStyle -> classicSearchHint
                !searchEnabled -> "当前源不支持搜索"
                currentSourceName.isNotBlank() -> "搜索 $currentSourceName"
                else -> stringResource(R.string.search)
            },
            modifier = Modifier.weight(1f),
            enabled = effectiveSearchEnabled,
            searchIcon = painterResource(
                if (modernStyle && !searchEnabled) R.drawable.ic_lock_outline
                else R.drawable.ic_search
            ),
            variant = NgSearchBarVariant.TOOLBAR,
            hideHintOnFocus = true,
            onSearch = submitModernSearch,
            onSearchIconClick = if (modernStyle && searchEnabled) {
                { submitModernSearch(query) }
            } else {
                null
            },
        )
        Spacer(Modifier.width(spacerWidth))
        NgSearchBarActionButton(
            onClick = onToggleModernStyle,
            contentDescription = modernStyleContentDescription,
            icon = painterResource(
                if (modernStyle) R.drawable.ic_bottom_explore_e else R.drawable.ic_chapter_list
            ),
            tint = if (modernStyle) Color(NgTheme.colors.primary) else null,
        )
        Spacer(Modifier.width(spacerWidth))
        Box {
            NgSearchBarActionButton(
                onClick = {
                    onDismissCategories()
                    menuState.onAnchorClick()
                },
                contentDescription = stringResource(R.string.group),
            )
            NgExpandableActionMenu(
                expanded = menuState.expanded,
                onDismissRequest = menuState::onDismissRequest,
                items = menuItems,
                defaultExpandedItemIds = defaultExpandedMenuItemIds,
                modifier = menuModifier,
                variant = NgExpandableActionMenuVariant.SIDE_SLIDE,
                sideSlideEndMargin = 10.dp,
                sideSlideAnchorGap = 8.dp,
                properties = PopupProperties(focusable = true, clippingEnabled = false),
                onItemClick = { item ->
                    if (!menuState.expanded) return@NgExpandableActionMenu
                    menuState.close()
                    onMenuItemClick(item)
                },
            )
        }
    }
}

@Composable
private fun MainSourceSwitchButton(
    sourceUrl: String?,
    sourceName: String,
    contentDescription: String,
    fallbackGlyph: String,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    if (sourceUrl != null && sourceName.isNotBlank()) {
        val tileColorInt = remember(sourceUrl) { sourceTileColor(sourceUrl) }
        val tileContentColor = remember(tileColorInt) { sourceTileContentColor(tileColorInt) }
        val glyph = remember(sourceName, fallbackGlyph) {
            sourceName.trim().firstDisplayGrapheme().uppercase().ifEmpty { fallbackGlyph }
        }
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(shape)
                .background(Color(tileColorInt))
                .clickable(role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = glyph,
                color = tileContentColor,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    } else {
        NgSearchBarActionButton(
            onClick = onClick,
            contentDescription = contentDescription,
            icon = painterResource(R.drawable.ic_cfg_source),
        )
    }
}
