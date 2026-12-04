package io.legado.app.help.translate

import com.google.gson.annotations.SerializedName
import io.legado.app.utils.GSON
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import splitties.init.appCtx
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

data class CategorySourceUsage(
    @SerializedName("sourceKey")
    val sourceKey: String = "",
    @SerializedName("sourceName")
    val sourceName: String = "",
    @SerializedName("sourceType")
    val sourceType: String = "book",
)

data class CategoryDictionaryEntry(
    @SerializedName("key")
    val key: String = "",
    @SerializedName("original")
    val original: String = "",
    @SerializedName("translated")
    val translated: String = "",
    @SerializedName("isPreset")
    val isPreset: Boolean = false,
    @SerializedName("usedBy")
    val usedBy: List<CategorySourceUsage> = emptyList(),
    @SerializedName("updatedAt")
    val updatedAt: Long = 0L,
)

private data class CategoryDictionaryDiskModel(
    @SerializedName("version")
    val version: Int = 1,
    @SerializedName("entries")
    val entries: List<CategoryDictionaryEntry> = emptyList(),
    @SerializedName("enabledSources")
    val enabledSources: List<String> = emptyList(),
)

data class CategoryBatchTranslateResult(
    val total: Int,
    val translated: Int,
    val failed: Int,
)

object CategoryDictionaryStore {

    private val persistScope = CoroutineScope(SupervisorJob() + IO)
    private val persistLock = Any()
    private val storeFile by lazy { File(appCtx.filesDir, "category_dictionary.json") }
    private val loaded = AtomicBoolean(false)
    private val persistScheduled = AtomicBoolean(false)

    private val entryMap = ConcurrentHashMap<String, CategoryDictionaryEntry>()
    private val enabledSourceSet = ConcurrentHashMap.newKeySet<String>()

    private val _entriesFlow = MutableStateFlow<List<CategoryDictionaryEntry>>(emptyList())
    val entriesFlow: StateFlow<List<CategoryDictionaryEntry>> = _entriesFlow.asStateFlow()

    private val _enabledSourcesFlow = MutableStateFlow<Set<String>>(emptySet())
    val enabledSourcesFlow: StateFlow<Set<String>> = _enabledSourcesFlow.asStateFlow()

    private val _revisionFlow = MutableStateFlow(0)
    val revisionFlow: StateFlow<Int> = _revisionFlow.asStateFlow()

    private val whitespaceRegex = Regex("\\s+")

    /**
     * 预置常见英文分类名 -> 中文分类名对照表（涵盖常见站点导航/排序与 R18 视频/图片/小说常用分类）。
     */
    private val PRESET_PAIRS: List<Pair<String, String>> = listOf(
        // 常见站点导航与排序
        "Home" to "首页",
        "All" to "全部",
        "All Videos" to "全部视频",
        "All Categories" to "全部分类",
        "Categories" to "分类",
        "Category" to "分类",
        "Tags" to "标签",
        "Channels" to "频道",
        "Channel" to "频道",
        "Models" to "模特",
        "Pornstars" to "女优",
        "Actors" to "演员",
        "Actresses" to "女优",
        "Studios" to "片商",
        "Series" to "系列",
        "Collections" to "合集",
        "Playlists" to "播放列表",
        "Albums" to "相册",
        "Photos" to "图片",
        "Pictures" to "图片",
        "Images" to "图片",
        "Gallery" to "图库",
        "Galleries" to "图库",
        "Videos" to "视频",
        "Movies" to "电影",
        "Clips" to "短片",
        "Shorts" to "短视频",
        "Stories" to "小说",
        "Novels" to "小说",
        "Comics" to "漫画",
        "Manga" to "漫画",
        "Doujinshi" to "同人志",
        "Latest" to "最新",
        "Latest Videos" to "最新视频",
        "New" to "最新",
        "Newest" to "最新",
        "Recent" to "最近更新",
        "Recently Added" to "最近添加",
        "Today" to "今日",
        "This Week" to "本周",
        "This Month" to "本月",
        "Popular" to "热门",
        "Most Popular" to "最受欢迎",
        "Trending" to "趋势热播",
        "Hot" to "热门",
        "Hits" to "热门点击",
        "Best" to "精选",
        "Best Videos" to "精选视频",
        "Featured" to "推荐",
        "Recommended" to "推荐",
        "Top" to "排行",
        "Top Rated" to "最高评分",
        "Most Viewed" to "最多观看",
        "Most Liked" to "最多点赞",
        "Most Favorited" to "最多收藏",
        "Most Commented" to "最多评论",
        "Longest" to "最长时长",
        "Random" to "随机",
        "Exclusive" to "独家",
        "Premium" to "精品",
        "Free" to "免费",
        "Full Length" to "完整版",
        "Full Movie" to "完整电影",
        "HD" to "高清",
        "Full HD" to "全高清",
        "1080p" to "1080P高清",
        "4K" to "4K超清",
        "60FPS" to "60帧高清",
        "VR" to "VR全景",
        "Live" to "直播",
        "Live Cams" to "实时直播",
        "Webcams" to "网络主播",
        "Webcam" to "主播",
        "Cam" to "主播",
        "Verified Amateurs" to "认证素人",
        "Verified Models" to "认证模特",
        "Community" to "社区",

        // R18 视频/图片/小说常用分类
        "Amateur" to "素人",
        "Homemade" to "自拍",
        "Real" to "真实",
        "Reality" to "真人秀",
        "POV" to "第一视角",
        "MILF" to "熟女",
        "Mature" to "成熟熟女",
        "Mom" to "妈妈",
        "Stepmom" to "继母",
        "Step Mom" to "继母",
        "Step Sister" to "继妹",
        "Stepsister" to "继妹",
        "Stepdaughter" to "继女",
        "Step Fantasy" to "家庭幻想",
        "Wife" to "人妻",
        "Housewife" to "家庭主妇",
        "Cougar" to "美熟女",
        "Granny" to "老年熟女",
        "Teen" to "少女",
        "Young" to "年轻",
        "College" to "大学生",
        "School" to "校园",
        "Schoolgirl" to "女学生",
        "Asian" to "亚洲",
        "Japanese" to "日本",
        "JAV" to "日本AV",
        "Korean" to "韩国",
        "Chinese" to "中文国产",
        "Taiwanese" to "台湾",
        "Thai" to "泰国",
        "Indian" to "印度",
        "Arab" to "阿拉伯",
        "European" to "欧美欧洲",
        "Russian" to "俄罗斯",
        "German" to "德国",
        "French" to "法国",
        "Italian" to "意大利",
        "British" to "英国",
        "Czech" to "捷克",
        "Latina" to "拉丁",
        "Brazilian" to "巴西",
        "Ebony" to "黑人",
        "Black" to "黑人",
        "Interracial" to "跨种族",
        "Uncensored" to "无码",
        "Censored" to "有码",
        "Chinese Subtitles" to "中文字幕",
        "English Subtitles" to "英文字幕",
        "Subtitled" to "字幕版",
        "Blonde" to "金发",
        "Brunette" to "棕发",
        "Redhead" to "红发",
        "Big Tits" to "巨乳",
        "Big Boobs" to "巨乳",
        "Large Breasts" to "巨乳",
        "Natural Tits" to "天然美乳",
        "Small Tits" to "美乳贫乳",
        "Big Ass" to "巨臀",
        "Bubble Butt" to "翘臀",
        "Curvy" to "丰满曲线",
        "BBW" to "丰满微胖",
        "Chubby" to "微胖",
        "Petite" to "娇小",
        "Skinny" to "纤细",
        "Athletic" to "健美",
        "Pregnant" to "孕妇",
        "Tattoo" to "纹身",
        "Tattooed" to "纹身",
        "Piercing" to "穿环",
        "Hairy" to "多毛",
        "Shaved" to "白虎光洁",
        "Anal" to "肛交",
        "Creampie" to "内射",
        "Cumshot" to "射精",
        "Cumshots" to "射精合集",
        "Facial" to "颜射",
        "Blowjob" to "口交",
        "Deepthroat" to "深喉",
        "Handjob" to "手交",
        "Titjob" to "乳交",
        "Footjob" to "足交",
        "Feet" to "美足",
        "Squirt" to "潮吹",
        "Squirting" to "潮吹",
        "Orgasm" to "高潮",
        "Masturbation" to "自慰",
        "Solo" to "单人自慰",
        "Solo Female" to "女生自慰",
        "Solo Male" to "男生自慰",
        "Toys" to "情趣玩具",
        "Dildo" to "情趣道具",
        "Fingering" to "指交",
        "Fisting" to "拳交",
        "Double Penetration" to "双洞齐入",
        "DP" to "双洞齐入",
        "Threesome" to "3P多人",
        "Foursome" to "4P多人",
        "Group" to "群交",
        "Group Sex" to "群交",
        "Gangbang" to "轮奸群交",
        "Orgy" to "派对群交",
        "Swingers" to "换妻",
        "Cuckold" to "绿帽NTR",
        "Cheating" to "出轨偷情",
        "Lesbian" to "女同百合",
        "Gay" to "男同",
        "Bisexual" to "双性恋",
        "Shemale" to "伪娘跨性别",
        "Trans" to "跨性别",
        "Transgender" to "跨性别",
        "Ladyboy" to "人妖伪娘",
        "Hardcore" to "重口激烈",
        "Softcore" to "轻柔唯美",
        "Rough" to "粗暴激烈",
        "Romantic" to "浪漫唯美",
        "Passionate" to "激情",
        "Sensual" to "感性唯美",
        "BDSM" to "调教BDSM",
        "Bondage" to "捆绑拘束",
        "Fetish" to "恋物癖好",
        "Femdom" to "女王调教",
        "Domination" to "支配调教",
        "Spanking" to "打屁股",
        "Roleplay" to "角色扮演",
        "Cosplay" to "角色扮演",
        "Uniform" to "制服诱惑",
        "Lingerie" to "情趣内衣",
        "Stockings" to "丝袜美腿",
        "Pantyhose" to "连裤丝袜",
        "Nylon" to "丝袜",
        "Latex" to "乳胶紧身衣",
        "Leather" to "皮革",
        "Bikini" to "比基尼",
        "Teacher" to "老师",
        "Nurse" to "护士",
        "Maid" to "女仆",
        "Secretary" to "秘书",
        "Office" to "办公室",
        "Massage" to "按摩推油",
        "Oiled" to "涂油",
        "Casting" to "试镜面试",
        "Interview" to "采访面试",
        "Audition" to "试镜",
        "Public" to "公共场合",
        "Outdoor" to "户外露出",
        "Beach" to "海滩",
        "Car" to "车震",
        "Shower" to "浴室淋浴",
        "Bath" to "洗浴",
        "Pool" to "泳池",
        "Hidden Cam" to "偷拍视角",
        "Voyeur" to "偷窥视角",
        "Compilation" to "精选合集",
        "PMV" to "节奏混剪",
        "Vintage" to "复古经典",
        "Classic" to "经典",
        "Retro" to "复古",
        "Cartoon" to "卡通动漫",
        "Hentai" to "里番动漫",
        "Anime" to "动漫",
        "3D" to "3D动画",
        "SFM" to "3D动画",
        "AI" to "AI生成",
        "ASMR" to "ASMR助眠",
        "Audio" to "有声音声",
        "Parody" to "恶搞同人",
        "Sci-Fi" to "科幻",
        "Fantasy" to "奇幻",
        "First Time" to "初次体验",
        "Virgin" to "纯情初次",
        "Party" to "派对",
        "Babe" to "性感美女",
        "Babes" to "性感美女",
        "Beautiful" to "高颜值",
        "Cute" to "可爱清纯",
        "Gorgeous" to "绝美",
        "Glamour" to "魅力写真",
        "Model" to "模特",
        "Female Friendly" to "女性向",
        "For Women" to "女性向",
        "Behind The Scenes" to "幕后花絮",
        "Bloopers" to "花絮NG",
        "Funny" to "搞笑",
        "Other" to "其他",
        "Misc" to "综合",
    )

    fun normalizeKey(raw: String): String =
        raw.trim().replace(whitespaceRegex, " ").lowercase(Locale.ROOT)

    fun sourceToggleKey(sourceType: String, sourceKey: String): String =
        "${sourceType.trim().lowercase(Locale.ROOT)}|${sourceKey.trim()}"

    fun ensureLoaded() {
        if (!loaded.compareAndSet(false, true)) return
        val now = System.currentTimeMillis()
        var seededPresets = false
        runCatching {
            if (storeFile.exists()) {
                val raw = storeFile.readText()
                if (raw.isNotBlank()) {
                    val disk = GSON.fromJson(raw, CategoryDictionaryDiskModel::class.java)
                    disk?.entries?.forEach { item ->
                        val key = item.key.ifBlank { normalizeKey(item.original) }
                        if (key.isNotBlank() && item.original.isNotBlank()) {
                            entryMap[key] = item.copy(
                                key = key,
                                original = item.original.trim(),
                                translated = item.translated.trim(),
                                usedBy = item.usedBy.distinctBy { "${it.sourceType}|${it.sourceKey}" },
                            )
                        }
                    }
                    disk?.enabledSources?.forEach { key ->
                        if (key.isNotBlank()) enabledSourceSet.add(key)
                    }
                }
            }
        }
        // Merge any missing preset entries without overwriting user edits
        PRESET_PAIRS.forEach { (orig, zh) ->
            val key = normalizeKey(orig)
            if (!entryMap.containsKey(key)) {
                entryMap[key] = CategoryDictionaryEntry(
                    key = key,
                    original = orig,
                    translated = zh,
                    isPreset = true,
                    usedBy = emptyList(),
                    updatedAt = now,
                )
                seededPresets = true
            }
        }
        publishState()
        if (seededPresets) {
            schedulePersist()
        }
    }

    private fun publishState() {
        val sorted = entryMap.values.sortedWith(
            compareBy<CategoryDictionaryEntry>(
                { it.translated.isNotBlank() }, // untranslated first
                { it.usedBy.isEmpty() },        // associated with sources first
                { -it.usedBy.size },
                { it.isPreset },                // custom entries before untouched presets
                { it.original.lowercase(Locale.ROOT) },
            )
        )
        _entriesFlow.value = sorted
        _enabledSourcesFlow.value = enabledSourceSet.toSet()
        _revisionFlow.value += 1
    }

    private fun schedulePersist() {
        if (!persistScheduled.compareAndSet(false, true)) return
        persistScope.launch {
            delay(500)
            persistScheduled.set(false)
            persistNow()
        }
    }

    private fun persistNow() {
        synchronized(persistLock) {
            runCatching {
                val model = CategoryDictionaryDiskModel(
                    version = 1,
                    entries = entryMap.values.sortedBy { it.key },
                    enabledSources = enabledSourceSet.sorted(),
                )
                val json = GSON.toJson(model)
                val tmp = File(storeFile.parentFile, "${storeFile.name}.tmp")
                tmp.writeText(json)
                if (!tmp.renameTo(storeFile)) {
                    storeFile.writeText(json)
                    tmp.delete()
                }
            }
        }
    }

    fun reloadFromDisk() {
        synchronized(persistLock) {
            entryMap.clear()
            enabledSourceSet.clear()
            loaded.set(false)
        }
        ensureLoaded()
    }

    fun isSourceEnabled(sourceType: String, sourceKey: String): Boolean {
        if (sourceKey.isBlank()) return false
        ensureLoaded()
        return sourceToggleKey(sourceType, sourceKey) in enabledSourceSet
    }

    /**
     * 仅在用户开启分类翻译开关时调用一次：
     * 1. 标记该书源/订阅源开启分类字典翻译；
     * 2. 用字典快速匹配所有分类标签：
     *    - 命中已有/预设词条 -> 在该词条的 usedBy 中记录此书源；
     *    - 未命中且需要翻译 -> 自动填入字典（译文为空，同时记录此书源），便于后续在「分类字典」手动修改或一键引擎翻译。
     */
    fun enableAndMatchSource(
        sourceType: String,
        sourceKey: String,
        sourceName: String,
        labels: Collection<String>,
    ): Int {
        if (sourceKey.isBlank()) return 0
        ensureLoaded()
        val toggleKey = sourceToggleKey(sourceType, sourceKey)
        enabledSourceSet.add(toggleKey)

        val cleanName = sourceName.trim().ifBlank { sourceKey.trim() }
        val usage = CategorySourceUsage(
            sourceKey = sourceKey.trim(),
            sourceName = cleanName,
            sourceType = sourceType.trim().lowercase(Locale.ROOT),
        )
        val now = System.currentTimeMillis()
        var matchedCount = 0

        labels.asSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { normalizeKey(it) }
            .forEach { label ->
                val key = normalizeKey(label)
                if (key.isEmpty()) return@forEach
                val existing = entryMap[key]
                if (existing != null) {
                    if (existing.translated.isNotBlank()) {
                        matchedCount++
                    }
                    val alreadyRecorded = existing.usedBy.any {
                        it.sourceType == usage.sourceType && it.sourceKey == usage.sourceKey
                    }
                    if (!alreadyRecorded) {
                        entryMap[key] = existing.copy(
                            usedBy = existing.usedBy + usage,
                            updatedAt = now,
                        )
                    } else if (existing.usedBy.any {
                            it.sourceType == usage.sourceType &&
                                it.sourceKey == usage.sourceKey &&
                                it.sourceName != usage.sourceName
                        }
                    ) {
                        entryMap[key] = existing.copy(
                            usedBy = existing.usedBy.map {
                                if (it.sourceType == usage.sourceType && it.sourceKey == usage.sourceKey) {
                                    usage
                                } else {
                                    it
                                }
                            },
                            updatedAt = now,
                        )
                    }
                } else if (BookTitleTranslator.needsTranslation(label)) {
                    entryMap[key] = CategoryDictionaryEntry(
                        key = key,
                        original = label,
                        translated = "",
                        isPreset = false,
                        usedBy = listOf(usage),
                        updatedAt = now,
                    )
                }
            }

        publishState()
        schedulePersist()
        return matchedCount
    }

    fun disableSource(sourceType: String, sourceKey: String) {
        if (sourceKey.isBlank()) return
        ensureLoaded()
        val toggleKey = sourceToggleKey(sourceType, sourceKey)
        if (enabledSourceSet.remove(toggleKey)) {
            publishState()
            schedulePersist()
        }
    }

    /**
     * 仅查内存字典，不做任何实时网络翻译或写入。
     */
    fun lookupTranslation(rawLabel: String): String? {
        val trimmed = rawLabel.trim()
        if (trimmed.isEmpty()) return null
        ensureLoaded()
        val key = normalizeKey(trimmed)
        return entryMap[key]?.translated?.takeIf { it.isNotBlank() }
    }

    fun upsertEntry(original: String, translated: String): CategoryDictionaryEntry? {
        val cleanOrig = original.trim()
        val key = normalizeKey(cleanOrig)
        if (key.isEmpty()) return null
        ensureLoaded()
        val now = System.currentTimeMillis()
        val existing = entryMap[key]
        val updated = if (existing != null) {
            existing.copy(
                original = existing.original.ifBlank { cleanOrig },
                translated = translated.trim(),
                updatedAt = now,
            )
        } else {
            CategoryDictionaryEntry(
                key = key,
                original = cleanOrig,
                translated = translated.trim(),
                isPreset = false,
                usedBy = emptyList(),
                updatedAt = now,
            )
        }
        entryMap[key] = updated
        publishState()
        schedulePersist()
        return updated
    }

    fun deleteEntry(key: String) {
        ensureLoaded()
        if (entryMap.remove(key) != null) {
            publishState()
            schedulePersist()
        }
    }

    fun deleteEntries(keys: Collection<String>): Int {
        if (keys.isEmpty()) return 0
        ensureLoaded()
        var removed = 0
        for (key in keys) {
            if (entryMap.remove(key) != null) {
                removed++
            }
        }
        if (removed > 0) {
            publishState()
            schedulePersist()
        }
        return removed
    }

    fun restorePresets(): Int {
        ensureLoaded()
        val now = System.currentTimeMillis()
        var restored = 0
        PRESET_PAIRS.forEach { (orig, zh) ->
            val key = normalizeKey(orig)
            val existing = entryMap[key]
            if (existing == null) {
                entryMap[key] = CategoryDictionaryEntry(
                    key = key,
                    original = orig,
                    translated = zh,
                    isPreset = true,
                    usedBy = emptyList(),
                    updatedAt = now,
                )
                restored++
            } else if (existing.translated.isBlank()) {
                entryMap[key] = existing.copy(
                    translated = zh,
                    isPreset = true,
                    updatedAt = now,
                )
                restored++
            }
        }
        if (restored > 0) {
            publishState()
            schedulePersist()
        }
        return restored
    }

    /**
     * 使用当前配置的翻译引擎一键翻译所有未翻译词条并保存到字典。
     */
    suspend fun translateUntranslatedWithEngine(
        onProgress: ((done: Int, total: Int) -> Unit)? = null,
    ): CategoryBatchTranslateResult = withContext(IO) {
        ensureLoaded()
        val pending = entryMap.values
            .filter { it.translated.isBlank() && it.original.isNotBlank() }
            .sortedBy { it.original.lowercase(Locale.ROOT) }
        if (pending.isEmpty()) {
            return@withContext CategoryBatchTranslateResult(0, 0, 0)
        }
        val total = pending.size
        var done = 0
        var translatedCount = 0
        val now = System.currentTimeMillis()
        BookTitleTranslator.withTranslationSession {
            pending.chunked(20).forEach { batch ->
                val originals = batch.map { it.original }
                val map = runCatching {
                    BookTitleTranslator.translateBatch(originals)
                }.getOrDefault(emptyMap())
                var batchChanged = false
                batch.forEach { entry ->
                    val dst = map[entry.original]?.trim().orEmpty()
                    if (dst.isNotBlank() && !dst.equals(entry.original, ignoreCase = true)) {
                        val current = entryMap[entry.key] ?: entry
                        entryMap[entry.key] = current.copy(
                            translated = dst,
                            updatedAt = now,
                        )
                        translatedCount++
                        batchChanged = true
                    }
                    done++
                }
                if (batchChanged) {
                    publishState()
                    persistNow()
                }
                onProgress?.invoke(done, total)
            }
        }
        CategoryBatchTranslateResult(
            total = total,
            translated = translatedCount,
            failed = (total - translatedCount).coerceAtLeast(0),
        )
    }
}
