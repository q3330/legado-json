package io.legado.app.ui.config.translate

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.help.translate.BookTitleTranslator
import io.legado.app.help.translate.TranslateHistoryStore
import io.legado.app.help.translate.TranslatedBookHistory
import io.legado.app.help.translate.TranslatedChapterHistory
import io.legado.app.help.translate.TranslatedParagraphPair
import io.legado.app.ui.design.components.NgButtonVariant
import io.legado.app.ui.design.components.compose.NgFloatingTitleToolbar
import io.legado.app.ui.design.components.compose.NgFloatingToolbarActionButton
import io.legado.app.ui.design.components.compose.NgFormActionButton
import io.legado.app.ui.design.components.compose.NgFormActionButtonAppearance
import io.legado.app.ui.design.components.compose.NgFormDensity
import io.legado.app.ui.design.components.compose.NgFormField
import io.legado.app.ui.design.components.compose.NgGlassDefaults
import io.legado.app.ui.design.components.compose.NgGlassSurface
import io.legado.app.ui.design.components.compose.NgMaterialRole
import io.legado.app.ui.design.components.compose.NgSearchBar
import io.legado.app.ui.design.components.compose.NgSearchBarVariant
import io.legado.app.ui.design.theme.NgTheme
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 书籍翻译编辑页：
 * 包含书名原文与译文、简介原文与译文、目录原文与译文（列表样式，点击进入正文翻译编辑页）。
 */
@Composable
internal fun BookTranslationEditScreen(
    book: TranslatedBookHistory,
    onBack: () -> Unit,
    onClickChapter: (TranslatedChapterHistory) -> Unit,
    onDeleteBook: () -> Unit,
    onCopy: (String) -> Unit,
    onToast: (String) -> Unit,
) {
    var originalTitle by remember(book.engineId, book.bookKey, book.originalTitle) {
        mutableStateOf(book.originalTitle)
    }
    var translatedTitle by remember(book.engineId, book.bookKey, book.translatedTitle) {
        mutableStateOf(book.translatedTitle)
    }
    var originalIntro by remember(book.engineId, book.bookKey, book.originalIntro) {
        mutableStateOf(book.originalIntro)
    }
    var translatedIntro by remember(book.engineId, book.bookKey, book.translatedIntro) {
        mutableStateOf(book.translatedIntro)
    }
    var chapterQuery by remember(book.engineId, book.bookKey) { mutableStateOf("") }
    var translatingTitle by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val primaryText = Color(NgTheme.colors.onSurface)
    val secondaryText = Color(NgTheme.colors.onSurfaceVariant)
    val primary = Color(NgTheme.colors.primary)
    val cardShape = RoundedCornerShape(NgTheme.shapes.mediumDp.dp)
    val cardStyle = NgGlassDefaults.bookDetailStyle(
        containerColor = colorResource(R.color.ng_surface_card),
    )

    val filteredChapters = remember(book.chapters, chapterQuery) {
        val q = chapterQuery.trim()
        val sorted = book.chapters.sortedBy { it.chapterIndex }
        if (q.isEmpty()) sorted
        else sorted.filter { ch ->
            ch.originalChapterTitle.contains(q, ignoreCase = true) ||
                ch.translatedChapterTitle.contains(q, ignoreCase = true)
        }
    }

    fun saveBookEdits() {
        val saved = TranslateHistoryStore.updateBookTranslation(
            bookKey = book.bookKey,
            engineId = book.engineId,
            newTranslatedTitle = translatedTitle,
            newTranslatedIntro = translatedIntro,
            newOriginalTitle = originalTitle,
            newOriginalIntro = originalIntro,
        )
        if (saved) {
            onToast("已保存书籍翻译")
        } else {
            onToast("保存失败，未找到该记录")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        NgFloatingTitleToolbar(
            title = book.displayTitle.ifBlank { "编辑书籍翻译" },
            onBack = onBack,
            modifier = Modifier.padding(horizontal = 14.dp),
            trailingContent = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    NgFloatingToolbarActionButton(
                        iconRes = R.drawable.ic_book_info_delete,
                        contentDescription = stringResource(R.string.delete),
                        tint = colorResource(R.color.ng_error),
                        onClick = onDeleteBook,
                    )
                    NgFloatingToolbarActionButton(
                        iconRes = R.drawable.ic_check,
                        contentDescription = stringResource(R.string.save),
                        tint = primary,
                        onClick = ::saveBookEdits,
                    )
                }
            },
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(start = 14.dp, top = 8.dp, end = 14.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 1. 书名原文与译文
            item(key = "book_title_card") {
                NgGlassSurface(
                    modifier = Modifier.fillMaxWidth(),
                    role = NgMaterialRole.CONTENT,
                    shape = cardShape,
                    style = cardStyle,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "书名",
                                color = primaryText,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                            )
                            if (originalTitle.isNotBlank()) {
                                TranslateInlineTextAction(
                                    text = if (translatingTitle) "翻译中..." else "引擎翻译",
                                    color = primary,
                                    enabled = !translatingTitle,
                                    onClick = {
                                        val src = originalTitle.trim()
                                        if (src.isEmpty() || translatingTitle) return@TranslateInlineTextAction
                                        translatingTitle = true
                                        scope.launch {
                                            try {
                                                val dst = withContext(IO) {
                                                    BookTitleTranslator.translateText(src)
                                                }
                                                if (!dst.isNullOrBlank()) {
                                                    translatedTitle = dst
                                                } else {
                                                    onToast("未获取到有效译文")
                                                }
                                            } finally {
                                                translatingTitle = false
                                            }
                                        }
                                    },
                                )
                            }
                        }
                        NgFormField(
                            label = "书名原文",
                            value = originalTitle,
                            onValueChange = { originalTitle = it },
                            placeholder = "输入书名原文",
                            density = NgFormDensity.COMPACT,
                        )
                        NgFormField(
                            label = "书名译文",
                            value = translatedTitle,
                            onValueChange = { translatedTitle = it },
                            placeholder = "输入书名译文",
                            density = NgFormDensity.COMPACT,
                        )
                    }
                }
            }

            // 2. 简介原文与译文
            item(key = "book_intro_card") {
                NgGlassSurface(
                    modifier = Modifier.fillMaxWidth(),
                    role = NgMaterialRole.CONTENT,
                    shape = cardShape,
                    style = cardStyle,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "简介",
                                color = primaryText,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                            )
                            if (translatedIntro.isNotBlank()) {
                                TranslateInlineTextAction(
                                    text = "复制译文",
                                    color = primary,
                                    onClick = { onCopy(translatedIntro) },
                                )
                            }
                        }
                        TranslateLabeledMultilineField(
                            label = "简介原文",
                            labelColor = secondaryText,
                            value = originalIntro,
                            onValueChange = { originalIntro = it },
                            placeholder = "暂无简介原文",
                            minHeightDp = 72,
                        )
                        TranslateLabeledMultilineField(
                            label = "简介译文",
                            labelColor = primary,
                            value = translatedIntro,
                            onValueChange = { translatedIntro = it },
                            placeholder = "输入简介译文",
                            minHeightDp = 72,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            NgFormActionButton(
                                text = "保存书名与简介",
                                onClick = ::saveBookEdits,
                                variant = NgButtonVariant.PRIMARY,
                                appearance = NgFormActionButtonAppearance.DIALOG,
                            )
                        }
                    }
                }
            }

            // 3. 目录原文与译文（列表样式）
            item(key = "book_toc_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "目录 (${book.chapters.size})",
                        color = primaryText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "点击章节进入正文翻译编辑",
                        color = secondaryText,
                        fontSize = 11.sp,
                    )
                }
            }

            if (book.chapters.size > 5) {
                item(key = "book_toc_search") {
                    NgSearchBar(
                        query = chapterQuery,
                        onQueryChange = { chapterQuery = it },
                        hint = "搜索目录原文或译文",
                        modifier = Modifier.fillMaxWidth(),
                        variant = NgSearchBarVariant.TOOLBAR,
                        hideHintOnFocus = true,
                    )
                }
            }

            if (filteredChapters.isEmpty()) {
                item(key = "book_toc_empty") {
                    NgGlassSurface(
                        modifier = Modifier.fillMaxWidth(),
                        role = NgMaterialRole.CONTENT,
                        shape = cardShape,
                        style = cardStyle,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 28.dp, horizontal = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (book.chapters.isEmpty()) {
                                    "本书暂无目录翻译记录"
                                } else {
                                    "未找到匹配的目录"
                                },
                                color = secondaryText,
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
            } else {
                item(key = "book_toc_list") {
                    NgGlassSurface(
                        modifier = Modifier.fillMaxWidth(),
                        role = NgMaterialRole.CONTENT,
                        shape = cardShape,
                        style = cardStyle,
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            filteredChapters.forEachIndexed { index, chapter ->
                                BookTocRow(
                                    chapter = chapter,
                                    showDivider = index < filteredChapters.lastIndex,
                                    onClick = { onClickChapter(chapter) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BookTocRow(
    chapter: TranslatedChapterHistory,
    showDivider: Boolean,
    onClick: () -> Unit,
) {
    val primaryText = Color(NgTheme.colors.onSurface)
    val secondaryText = Color(NgTheme.colors.onSurfaceVariant)
    val origTitle = chapter.originalChapterTitle.trim()
    val transTitle = chapter.translatedChapterTitle.trim()

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .widthIn(min = 28.dp)
                    .height(22.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(NgTheme.colors.surfaceContainerLow)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "${chapter.chapterIndex + 1}",
                    modifier = Modifier.padding(horizontal = 6.dp),
                    color = secondaryText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = transTitle.ifBlank { origTitle.ifBlank { "第 ${chapter.chapterIndex + 1} 章" } },
                    color = primaryText,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (origTitle.isNotBlank() && origTitle != transTitle) {
                    Text(
                        text = origTitle,
                        color = secondaryText,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (chapter.paragraphs.isNotEmpty()) {
                TranslateMiniTag(
                    text = "${chapter.paragraphs.size}段",
                    containerColor = Color(NgTheme.colors.primaryContainer),
                    contentColor = Color(NgTheme.colors.primary),
                )
            } else {
                TranslateMiniTag(
                    text = "仅标题",
                    containerColor = colorResource(R.color.ng_info_container),
                    contentColor = colorResource(R.color.ng_info),
                )
            }
            Spacer(Modifier.width(4.dp))
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right_20),
                contentDescription = null,
                tint = secondaryText.copy(alpha = 0.65f),
                modifier = Modifier.size(18.dp),
            )
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 52.dp, end = 12.dp),
                thickness = 0.6.dp,
                color = Color(NgTheme.colors.outlineVariant).copy(alpha = 0.24f),
            )
        }
    }
}

/**
 * 正文翻译编辑页：
 * 上方显示目录原文与译文，下方显示正文原文与译文（按段落编辑并保存）。
 */
@Composable
internal fun ChapterTranslationEditScreen(
    book: TranslatedBookHistory,
    chapter: TranslatedChapterHistory,
    onBack: () -> Unit,
    onCopy: (String) -> Unit,
    onToast: (String) -> Unit,
) {
    var originalChapterTitle by remember(book.bookKey, chapter.chapterIndex, chapter.originalChapterTitle) {
        mutableStateOf(chapter.originalChapterTitle)
    }
    var translatedChapterTitle by remember(book.bookKey, chapter.chapterIndex, chapter.translatedChapterTitle) {
        mutableStateOf(chapter.translatedChapterTitle)
    }
    val editableParagraphs = remember(book.bookKey, chapter.chapterIndex, chapter.paragraphs) {
        mutableStateListOf<TranslatedParagraphPair>().apply {
            addAll(chapter.paragraphs)
        }
    }

    val primaryText = Color(NgTheme.colors.onSurface)
    val secondaryText = Color(NgTheme.colors.onSurfaceVariant)
    val primary = Color(NgTheme.colors.primary)
    val cardShape = RoundedCornerShape(NgTheme.shapes.mediumDp.dp)
    val cardStyle = NgGlassDefaults.bookDetailStyle(
        containerColor = colorResource(R.color.ng_surface_card),
    )

    fun saveChapterEdits() {
        val ok = TranslateHistoryStore.updateChapterRecord(
            bookKey = book.bookKey,
            engineId = book.engineId,
            chapterIndex = chapter.chapterIndex,
            newOriginalChapterTitle = originalChapterTitle,
            newTranslatedChapterTitle = translatedChapterTitle,
            newParagraphs = editableParagraphs.toList(),
        )
        if (ok) {
            onToast("已保存章节翻译")
        } else {
            onToast("保存失败，未找到该章节")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        NgFloatingTitleToolbar(
            title = "正文翻译编辑",
            onBack = onBack,
            modifier = Modifier.padding(horizontal = 14.dp),
            trailingContent = {
                NgFloatingToolbarActionButton(
                    iconRes = R.drawable.ic_check,
                    contentDescription = stringResource(R.string.save),
                    tint = primary,
                    onClick = ::saveChapterEdits,
                )
            },
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(start = 14.dp, top = 8.dp, end = 14.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 上方：目录原文与译文
            item(key = "chapter_title_card") {
                NgGlassSurface(
                    modifier = Modifier.fillMaxWidth(),
                    role = NgMaterialRole.CONTENT,
                    shape = cardShape,
                    style = cardStyle,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "目录标题（第 ${chapter.chapterIndex + 1} 章）",
                                color = primaryText,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = book.displayTitle,
                                color = secondaryText,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        NgFormField(
                            label = "目录原文",
                            value = originalChapterTitle,
                            onValueChange = { originalChapterTitle = it },
                            placeholder = "输入目录原文",
                            density = NgFormDensity.COMPACT,
                        )
                        NgFormField(
                            label = "目录译文",
                            value = translatedChapterTitle,
                            onValueChange = { translatedChapterTitle = it },
                            placeholder = "输入目录译文",
                            density = NgFormDensity.COMPACT,
                        )
                    }
                }
            }

            // 下方：正文原文与译文标题栏
            item(key = "chapter_body_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "正文内容 (${editableParagraphs.size} 段)",
                        color = primaryText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    if (editableParagraphs.isNotEmpty()) {
                        TranslateInlineTextAction(
                            text = "复制全部译文",
                            color = primary,
                            onClick = {
                                val allText = editableParagraphs
                                    .mapNotNull { it.translated.takeIf(String::isNotBlank) }
                                    .joinToString("\n\n")
                                if (allText.isNotBlank()) onCopy(allText)
                            },
                        )
                    }
                }
            }

            if (editableParagraphs.isEmpty()) {
                item(key = "chapter_body_empty") {
                    NgGlassSurface(
                        modifier = Modifier.fillMaxWidth(),
                        role = NgMaterialRole.CONTENT,
                        shape = cardShape,
                        style = cardStyle,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 28.dp, horizontal = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "本章暂无正文翻译记录",
                                color = secondaryText,
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
            } else {
                itemsIndexed(
                    items = editableParagraphs,
                    key = { idx, _ -> "para_${chapter.chapterIndex}_$idx" },
                ) { index, pair ->
                    NgGlassSurface(
                        modifier = Modifier.fillMaxWidth(),
                        role = NgMaterialRole.CONTENT,
                        shape = cardShape,
                        style = cardStyle,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "第 ${index + 1} 段",
                                    color = secondaryText,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.weight(1f),
                                )
                                if (pair.original.isNotBlank()) {
                                    TranslateInlineTextAction(
                                        text = "复制原文",
                                        color = secondaryText,
                                        onClick = { onCopy(pair.original) },
                                    )
                                    Spacer(Modifier.width(8.dp))
                                }
                                if (pair.translated.isNotBlank()) {
                                    TranslateInlineTextAction(
                                        text = "复制译文",
                                        color = primary,
                                        onClick = { onCopy(pair.translated) },
                                    )
                                }
                            }
                            TranslateLabeledMultilineField(
                                label = "正文原文",
                                labelColor = secondaryText,
                                value = pair.original,
                                onValueChange = { newOrig ->
                                    editableParagraphs[index] = pair.copy(original = newOrig)
                                },
                                placeholder = "输入正文原文",
                                minHeightDp = 48,
                            )
                            TranslateLabeledMultilineField(
                                label = "正文译文",
                                labelColor = primary,
                                value = pair.translated,
                                onValueChange = { newTrans ->
                                    editableParagraphs[index] = pair.copy(translated = newTrans)
                                },
                                placeholder = "输入正文译文",
                                minHeightDp = 48,
                            )
                        }
                    }
                }
            }

            item(key = "chapter_save_footer") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    NgFormActionButton(
                        text = "保存目录与正文",
                        onClick = ::saveChapterEdits,
                        variant = NgButtonVariant.PRIMARY,
                        appearance = NgFormActionButtonAppearance.DIALOG,
                    )
                }
            }
        }
    }
}

@Composable
private fun TranslateInlineTextAction(
    text: String,
    color: Color,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Text(
        text = text,
        color = if (enabled) color else color.copy(alpha = 0.45f),
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
private fun TranslateLabeledMultilineField(
    label: String,
    labelColor: Color,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    minHeightDp: Int,
) {
    val editorShape = RoundedCornerShape(NgTheme.shapes.mediumDp.dp)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            color = labelColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = minHeightDp.dp)
                .clip(editorShape)
                .background(colorResource(R.color.ng_translucent_management_card_surface))
                .border(0.8.dp, Color(NgTheme.colors.outline).copy(alpha = 0.65f), editorShape)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    color = Color(NgTheme.colors.onSurfaceVariant).copy(alpha = 0.6f),
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.fillMaxWidth(),
                textStyle = TextStyle(
                    fontFamily = NgTheme.fontFamily,
                    color = Color(NgTheme.colors.onSurface),
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                ),
                cursorBrush = SolidColor(Color(NgTheme.colors.primary)),
            )
        }
    }
}
