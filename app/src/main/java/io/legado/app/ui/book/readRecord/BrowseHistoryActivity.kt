package io.legado.app.ui.book.readRecord

import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.base.BaseActivity
import io.legado.app.base.ComposeActivityBinding
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.help.book.isAudio
import io.legado.app.help.book.isImage
import io.legado.app.help.book.isVideo
import io.legado.app.help.translate.BookTitleTranslator
import io.legado.app.ui.book.info.BookInfoActivity
import io.legado.app.ui.design.components.NgStatusTagSpec
import io.legado.app.ui.design.components.NgStatusTagStyle
import io.legado.app.ui.design.components.NgStatusTagVariant
import io.legado.app.ui.design.components.compose.NgFloatingSearchToolbar
import io.legado.app.ui.design.components.compose.NgGlassDefaults
import io.legado.app.ui.design.components.compose.NgGlassSurface
import io.legado.app.ui.design.components.compose.NgMaterialRole
import io.legado.app.ui.design.components.compose.NgStatusTag
import io.legado.app.ui.design.theme.NgAppTheme
import io.legado.app.ui.design.theme.NgTheme
import io.legado.app.utils.openUrl
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.viewbindingdelegate.viewBinding
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class BrowseHistoryCategory(val label: String) {
    ALL("全部"),
    TEXT("文本"),
    IMAGE("图片"),
    VIDEO("视频"),
    AUDIO("音频"),
    RSS("订阅"),
}

private data class BrowseHistoryItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val sourceName: String,
    val timestamp: Long,
    val category: BrowseHistoryCategory,
    val book: Book? = null,
    val rssUrl: String? = null,
)

class BrowseHistoryActivity : BaseActivity<ComposeActivityBinding>(imageBg = false) {

    override val binding by viewBinding(ComposeActivityBinding::inflate)

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        binding.composeView.setContent {
            NgAppTheme {
                BrowseHistoryScreen(
                    onBack = ::finish,
                    onOpenItem = ::openHistoryItem,
                )
            }
        }
    }

    private fun openHistoryItem(item: BrowseHistoryItem) {
        val book = item.book
        if (book != null) {
            startActivity<BookInfoActivity> {
                putExtra("name", book.name)
                putExtra("author", book.author)
                putExtra("bookUrl", book.bookUrl)
            }
            return
        }
        val url = item.rssUrl?.takeIf { it.isNotBlank() }
        if (url != null) {
            openUrl(url)
            return
        }
        toastOnUi("未找到对应书籍详情")
    }
}

@Composable
private fun BrowseHistoryScreen(
    onBack: () -> Unit,
    onOpenItem: (BrowseHistoryItem) -> Unit,
) {
    var allItems by remember { mutableStateOf<List<BrowseHistoryItem>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(BrowseHistoryCategory.ALL) }
    val scope = rememberCoroutineScope()

    fun loadHistory() {
        scope.launch {
            val loaded = withContext(IO) {
                val list = ArrayList<BrowseHistoryItem>()
                val seenBookNames = HashSet<String>()

                val books = runCatching { appDb.bookDao.all }.getOrDefault(emptyList())
                books.filter { it.durChapterTime > 0L }.forEach { book ->
                    seenBookNames.add(book.name)
                    val category = when {
                        book.isVideo -> BrowseHistoryCategory.VIDEO
                        book.isImage -> BrowseHistoryCategory.IMAGE
                        book.isAudio -> BrowseHistoryCategory.AUDIO
                        else -> BrowseHistoryCategory.TEXT
                    }
                    val displayName = BookTitleTranslator.resolveBookDisplayName(book.bookUrl, book.name)
                    val subtitle = buildString {
                        if (book.durChapterTitle?.isNotBlank() == true) {
                            append(book.durChapterTitle)
                        } else if (book.author.isNotBlank()) {
                            append(book.author)
                        }
                    }
                    list.add(
                        BrowseHistoryItem(
                            id = "book:${book.bookUrl}",
                            title = displayName,
                            subtitle = subtitle,
                            sourceName = book.originName,
                            timestamp = book.durChapterTime,
                            category = category,
                            book = book,
                        )
                    )
                }

                val readRecords = runCatching { appDb.readRecordDao.allShow }.getOrDefault(emptyList())
                readRecords.forEach { rec ->
                    if (rec.bookName.isNotBlank() && rec.bookName !in seenBookNames) {
                        val minutes = (rec.readTime / 60_000L).coerceAtLeast(1L)
                        list.add(
                            BrowseHistoryItem(
                                id = "rec:${rec.bookName}",
                                title = rec.bookName,
                                subtitle = "阅读时长约 ${minutes} 分钟",
                                sourceName = "阅读记录",
                                timestamp = rec.lastRead,
                                category = BrowseHistoryCategory.TEXT,
                            )
                        )
                    }
                }

                val rssRecords = runCatching { appDb.rssReadRecordDao.getRecords() }.getOrDefault(emptyList())
                rssRecords.forEach { rss ->
                    list.add(
                        BrowseHistoryItem(
                            id = "rss:${rss.origin}:${rss.record}",
                            title = rss.title?.takeIf { it.isNotBlank() } ?: rss.record,
                            subtitle = rss.record,
                            sourceName = rss.origin,
                            timestamp = rss.readTime ?: 0L,
                            category = BrowseHistoryCategory.RSS,
                            rssUrl = rss.record,
                        )
                    )
                }

                list.sortedByDescending { it.timestamp }
            }
            allItems = loaded
        }
    }

    LaunchedEffect(Unit) {
        loadHistory()
    }

    val counts = remember(allItems) {
        val map = HashMap<BrowseHistoryCategory, Int>()
        map[BrowseHistoryCategory.ALL] = allItems.size
        BrowseHistoryCategory.entries.forEach { cat ->
            if (cat != BrowseHistoryCategory.ALL) {
                map[cat] = allItems.count { it.category == cat }
            }
        }
        map
    }

    val visibleItems = remember(allItems, selectedCategory, query) {
        val q = query.trim()
        allItems.filter { item ->
            val matchCat = selectedCategory == BrowseHistoryCategory.ALL || item.category == selectedCategory
            if (!matchCat) return@filter false
            if (q.isEmpty()) return@filter true
            item.title.contains(q, ignoreCase = true) ||
                item.subtitle.contains(q, ignoreCase = true) ||
                item.sourceName.contains(q, ignoreCase = true)
        }
    }

    val primary = Color(NgTheme.colors.primary)
    val primaryText = Color(NgTheme.colors.onSurface)
    val secondaryText = Color(NgTheme.colors.onSurfaceVariant)
    val dateFormat = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colorResource(R.color.background))
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Spacer(Modifier.height(8.dp))
        NgFloatingSearchToolbar(
            query = query,
            onQueryChange = { query = it },
            hint = "搜索浏览历史",
            onBack = onBack,
            modifier = Modifier.padding(horizontal = 14.dp),
            onSearch = {},
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BrowseHistoryCategory.entries.forEach { cat ->
                val selected = selectedCategory == cat
                val count = counts[cat] ?: 0
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (selected) primary.copy(alpha = 0.14f)
                            else colorResource(R.color.ng_surface_card)
                        )
                        .clickable { selectedCategory = cat }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = "${cat.label} ($count)",
                        color = if (selected) primary else secondaryText,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        NgGlassSurface(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
            role = NgMaterialRole.CONTENT,
            shape = RoundedCornerShape(NgTheme.shapes.mediumDp.dp),
            style = NgGlassDefaults.bookDetailStyle(
                containerColor = colorResource(R.color.ng_surface_card),
            ),
            liquidCornerRadius = NgTheme.shapes.mediumDp.dp,
        ) {
            if (visibleItems.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.empty),
                        color = secondaryText,
                        fontSize = 14.sp,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 4.dp),
                ) {
                    itemsIndexed(visibleItems, key = { _, item -> item.id }) { index, item ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenItem(item) }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                NgStatusTag(
                                    spec = NgStatusTagSpec(
                                        text = item.category.label,
                                        variant = when (item.category) {
                                            BrowseHistoryCategory.VIDEO -> NgStatusTagVariant.WARNING
                                            BrowseHistoryCategory.IMAGE -> NgStatusTagVariant.INFO
                                            BrowseHistoryCategory.AUDIO -> NgStatusTagVariant.SUCCESS
                                            BrowseHistoryCategory.RSS -> NgStatusTagVariant.INFO
                                            else -> NgStatusTagVariant.NEUTRAL
                                        },
                                        style = NgStatusTagStyle.COMPACT,
                                    )
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = item.title,
                                    color = primaryText,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (item.timestamp > 0L) {
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = dateFormat.format(Date(item.timestamp)),
                                        color = secondaryText,
                                        fontSize = 11.sp,
                                    )
                                }
                            }
                            if (item.subtitle.isNotBlank() || item.sourceName.isNotBlank()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = item.subtitle.ifBlank { item.sourceName },
                                        color = secondaryText,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (item.sourceName.isNotBlank() && item.subtitle.isNotBlank()) {
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = item.sourceName,
                                            color = secondaryText.copy(alpha = 0.8f),
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                        if (index < visibleItems.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                thickness = 0.5.dp,
                                color = secondaryText.copy(alpha = 0.12f),
                            )
                        }
                    }
                }
            }
        }
    }
}
