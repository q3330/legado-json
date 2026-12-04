package io.legado.app.ui.book.changesource

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.data.entities.SearchBook
import io.legado.app.ui.design.components.NgSurfaceVariant
import io.legado.app.ui.design.components.compose.NgExpandableActionMenu
import io.legado.app.ui.design.components.compose.NgExpandableActionMenuItem
import io.legado.app.ui.design.components.compose.NgSurface
import io.legado.app.ui.design.theme.NgTheme

internal data class ChangeChapterSourceSettingsUi(
    val checkAuthor: Boolean,
    val loadWordCount: Boolean,
    val loadInfo: Boolean,
    val loadToc: Boolean,
    val selectedGroup: String,
    val groups: List<String>,
    val sameTypeOnly: Boolean = true,
    val selectedGroupUnavailable: Boolean = false,
)

internal enum class ChangeChapterSourceAction {
    TOP,
    BOTTOM,
    EDIT,
    DISABLE,
    DELETE,
}

internal enum class ChangeSourceRowStyle {
    BOOK_FLAT,
    BOOK_CARD,
    CHAPTER_CARD,
}

@Composable
internal fun ChangeBookSourceLoadingIndicator(
    searching: Boolean,
    trackColor: Color = Color.Transparent,
) {
    if (searching) {
        LinearProgressIndicator(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp),
            color = Color(NgTheme.colors.primary),
            trackColor = trackColor,
        )
    } else {
        Spacer(Modifier.height(2.dp))
    }
}

@Composable
internal fun BoxScope.ChangeSourceEmptyGroupHint(visible: Boolean) {
    if (!visible) return
    Text(
        text = stringResource(R.string.change_source_no_matching_group_hint),
        modifier = Modifier
            .align(Alignment.Center)
            .padding(24.dp),
        color = Color(NgTheme.colors.onSurfaceVariant),
        fontSize = 13.sp,
    )
}

@Composable
internal fun ChangeSourceActionMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    onAction: (ChangeChapterSourceAction) -> Unit,
) {
    NgExpandableActionMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        items = changeSourceActionMenuItems(),
        onItemClick = { item ->
            onDismissRequest()
            when (item.itemId) {
                SOURCE_ACTION_TOP -> onAction(ChangeChapterSourceAction.TOP)
                SOURCE_ACTION_BOTTOM -> onAction(ChangeChapterSourceAction.BOTTOM)
                SOURCE_ACTION_EDIT -> onAction(ChangeChapterSourceAction.EDIT)
                SOURCE_ACTION_DISABLE -> onAction(ChangeChapterSourceAction.DISABLE)
                SOURCE_ACTION_DELETE -> onAction(ChangeChapterSourceAction.DELETE)
            }
        },
        width = 144.dp,
        menuContainerColor = Color(NgTheme.colors.cardContainer).copy(alpha = 1f),
    )
}

@Composable
private fun changeSourceActionMenuItems(): List<NgExpandableActionMenuItem> = listOf(
    NgExpandableActionMenuItem(
        SOURCE_ACTION_TOP,
        R.string.to_top,
        R.drawable.ic_arrow_drop_up,
    ),
    NgExpandableActionMenuItem(
        SOURCE_ACTION_BOTTOM,
        R.string.to_bottom,
        R.drawable.ic_arrow_down,
    ),
    NgExpandableActionMenuItem(
        SOURCE_ACTION_EDIT,
        R.string.edit_source,
        R.drawable.ic_edit,
    ),
    NgExpandableActionMenuItem(
        SOURCE_ACTION_DISABLE,
        R.string.disable_source,
        R.drawable.ic_baseline_close,
        dividerBefore = true,
    ),
    NgExpandableActionMenuItem(
        SOURCE_ACTION_DELETE,
        R.string.delete_source,
        R.drawable.ic_outline_delete,
    ),
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ChangeSourceResultRow(
    item: SearchBook,
    current: Boolean,
    score: Int,
    showWordCount: Boolean,
    style: ChangeSourceRowStyle,
    onClick: () -> Unit,
    onAction: (ChangeChapterSourceAction) -> Unit,
    onScoreChanged: (Int) -> Unit,
) {
    var actionMenuExpanded by remember(item.bookUrl) { mutableStateOf(false) }
    var displayedScore by remember(item.bookUrl) { mutableIntStateOf(score) }
    LaunchedEffect(score) { displayedScore = score }

    val colors = NgTheme.colors
    val primaryText = Color(colors.onSurface)
    val secondaryText = Color(colors.onSurfaceVariant)
    val primary = Color(colors.primary)
    val isChapterCard = style == ChangeSourceRowStyle.CHAPTER_CARD

    val rowBody: @Composable () -> Unit = {
        Box {
            if (isChapterCard) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(colors.inputContainer))
                        .combinedClickable(
                            role = Role.Button,
                            onClick = onClick,
                            onLongClick = { actionMenuExpanded = true },
                        )
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ChangeSourceScoreButtons(
                        score = displayedScore,
                        collapseOpposite = false,
                        onScoreChanged = { next ->
                            displayedScore = next
                            onScoreChanged(next)
                        },
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = item.originName,
                                modifier = Modifier.weight(1f),
                                color = primaryText,
                                fontSize = 15.sp,
                                fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = item.author,
                                modifier = Modifier.padding(start = 8.dp),
                                color = secondaryText,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (current) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_check),
                                    contentDescription = null,
                                    modifier = Modifier
                                        .padding(start = 6.dp)
                                        .size(18.dp),
                                    tint = primary,
                                )
                            }
                        }
                        Text(
                            text = item.getDisplayLastChapterTitle(),
                            modifier = Modifier.padding(top = 4.dp),
                            color = secondaryText,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (showWordCount) {
                            Row(
                                modifier = Modifier.padding(top = 3.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                item.chapterWordCountText?.takeIf { it.isNotBlank() }?.let {
                                    Text(it, color = secondaryText, fontSize = 11.sp)
                                }
                                if (item.respondTime >= 0) {
                                    Text(
                                        text = stringResource(R.string.respondTime, item.respondTime),
                                        color = secondaryText,
                                        fontSize = 11.sp,
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 60.dp)
                        .background(
                            if (current) primary.copy(alpha = 0.04f) else Color.Transparent
                        )
                        .combinedClickable(
                            role = Role.Button,
                            onClick = { if (!current) onClick() },
                            onLongClick = { actionMenuExpanded = true },
                        )
                        .padding(start = 30.dp, end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 10.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = item.originName,
                                modifier = Modifier.weight(1f),
                                color = primaryText,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = item.author,
                                modifier = Modifier.widthIn(max = 160.dp),
                                color = secondaryText,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (current) {
                                Spacer(Modifier.width(10.dp))
                                val currentSourceDescription = stringResource(
                                    R.string.change_source_current
                                )
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .border(
                                            width = 1.5.dp,
                                            color = primary,
                                            shape = CircleShape,
                                        )
                                        .semantics {
                                            contentDescription = currentSourceDescription
                                        },
                                )
                            }
                        }
                        Text(
                            text = item.getDisplayLastChapterTitle(),
                            color = secondaryText,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (showWordCount && !item.chapterWordCountText.isNullOrBlank()) {
                            Text(
                                text = item.chapterWordCountText.orEmpty(),
                                color = secondaryText,
                                fontSize = 14.sp,
                            )
                        }
                        if (showWordCount && item.respondTime >= 0) {
                            Text(
                                text = stringResource(R.string.respondTime, item.respondTime),
                                color = secondaryText,
                                fontSize = 14.sp,
                            )
                        }
                    }
                }
                Box(Modifier.matchParentSize()) {
                    ChangeSourceScoreButtons(
                        score = displayedScore,
                        collapseOpposite = true,
                        onScoreChanged = { next ->
                            displayedScore = next
                            onScoreChanged(next)
                        },
                        modifier = Modifier
                            .width(30.dp)
                            .fillMaxHeight(),
                    )
                }
            }
            ChangeSourceActionMenu(
                expanded = actionMenuExpanded,
                onDismissRequest = { actionMenuExpanded = false },
                onAction = onAction,
            )
        }
    }

    if (style == ChangeSourceRowStyle.BOOK_CARD) {
        NgSurface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            variant = NgSurfaceVariant.BORDERLESS_CARD,
        ) { rowBody() }
    } else {
        rowBody()
    }
}

@Composable
private fun ChangeSourceScoreButtons(
    score: Int,
    collapseOpposite: Boolean,
    onScoreChanged: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = if (collapseOpposite) Arrangement.SpaceEvenly else Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (!collapseOpposite || score >= 0) {
            IconButton(
                onClick = { onScoreChanged(if (score > 0) 0 else 1) },
                modifier = Modifier.size(30.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_praise),
                    contentDescription = stringResource(R.string.like_source),
                    tint = if (collapseOpposite) {
                        colorResource(
                            if (score > 0) R.color.md_red_A200 else R.color.md_red_100
                        )
                    } else {
                        Color(NgTheme.colors.error).copy(alpha = if (score > 0) 1f else 0.34f)
                    },
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        if (!collapseOpposite || score <= 0) {
            IconButton(
                onClick = { onScoreChanged(if (score < 0) 0 else -1) },
                modifier = Modifier.size(30.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_praise),
                    contentDescription = stringResource(R.string.not_like_source),
                    tint = if (collapseOpposite) {
                        colorResource(
                            if (score < 0) R.color.md_blue_A200 else R.color.md_blue_100
                        )
                    } else {
                        colorResource(R.color.ng_info).copy(alpha = if (score < 0) 1f else 0.34f)
                    },
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer { rotationX = 180f },
                )
            }
        }
    }
}

@Composable
internal fun ChangeBookSourceDrawerProgress(
    text: String,
    fraction: Float,
    onClick: (() -> Unit)? = null,
) {
    val colors = NgTheme.colors
    val actionModifier = if (onClick != null) {
        Modifier.clickable(role = Role.Button, onClick = onClick)
    } else {
        Modifier
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .then(actionModifier),
    ) {
        HorizontalDivider(
            modifier = Modifier.align(Alignment.TopCenter),
            thickness = 0.5.dp,
            color = Color(colors.outlineVariant).copy(alpha = 0.42f),
        )
        Text(
            text = text,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(horizontal = 16.dp),
            color = Color(colors.onSurfaceVariant),
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .height(3.dp)
                .background(Color(colors.outlineVariant).copy(alpha = 0.28f)),
        ) {
            if (fraction > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(fraction)
                        .background(Color(colors.primary)),
                )
            }
        }
    }
}

private const val SOURCE_ACTION_TOP = 0x62001001
private const val SOURCE_ACTION_BOTTOM = 0x62001002
private const val SOURCE_ACTION_EDIT = 0x62001003
private const val SOURCE_ACTION_DISABLE = 0x62001004
private const val SOURCE_ACTION_DELETE = 0x62001005
