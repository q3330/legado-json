package io.legado.app.model

import android.content.Context.MODE_PRIVATE
import android.content.SharedPreferences
import android.net.Uri
import androidx.core.content.edit
import io.legado.app.R
import io.legado.app.constant.AppLog
import io.legado.app.constant.EventBus
import io.legado.app.constant.SourceType
import io.legado.app.data.appDb
import io.legado.app.data.entities.BaseSource
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.RssReadRecord
import io.legado.app.data.entities.RssSource
import io.legado.app.data.entities.RssStar
import io.legado.app.exception.ContentEmptyException
import io.legado.app.help.CacheManager
import io.legado.app.help.book.getDanmaku
import io.legado.app.help.book.update
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.help.gsyVideo.VideoDownloadCache
import io.legado.app.help.gsyVideo.VideoPlaybackBridge
import io.legado.app.help.gsyVideo.VideoPlaybackTarget
import io.legado.app.help.source.SourceInteractionPolicy
import io.legado.app.model.analyzeRule.AnalyzeUrl
import io.legado.app.model.rss.Rss
import io.legado.app.model.webBook.WebBook
import io.legado.app.utils.FileUtils
import io.legado.app.utils.MD5Utils
import io.legado.app.utils.NetworkUtils
import io.legado.app.utils.externalCache
import io.legado.app.utils.postEvent
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Dispatchers.Main
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.withContext
import splitties.init.appCtx
import java.io.File

object VideoPlay : CoroutineScope by MainScope(){
    private const val VIDEO_POS_NAME = "video_pos_" //单链接播放进度
    private const val VIDEO_POS_SAVE_TIME = 60 * 60 * 24 * 20 //20天
    private var needClearTemp = true //需要清理缓存
    private const val VIDEO_TEMP_PATH = "video_temp"
    private val videoTempFile by lazy { File(FileUtils.getCachePath(), VIDEO_TEMP_PATH) }

    const val VIDEO_PREF_NAME = "video_config"

    private val videoPrefs: SharedPreferences by lazy { appCtx.getSharedPreferences(VIDEO_PREF_NAME, MODE_PRIVATE) }
    /**  是否自动播放  **/
    var autoPlay
        get() = videoPrefs.getBoolean("autoPlay", true)
        set(value) {
            videoPrefs.edit { putBoolean("autoPlay", value) }
        }
    /**  直接全屏，需先启用自动播放  **/
    var startFull
        get() = videoPrefs.getBoolean("startFull", false)
        set(value) {
            videoPrefs.edit { putBoolean("startFull", value) }
        }
    /**  长按倍速  **/
    var longPressSpeed
        get() = videoPrefs.getInt("longPressSpeed", 30)
        set(value) {
            videoPrefs.edit { putInt("longPressSpeed", value) }
        }
    /**  全屏底部进度条  **/
    var fullBottomProgressBar
        get() = videoPrefs.getBoolean("fullBottomProgressBar", true)
        set(value) {
            videoPrefs.edit { putBoolean("fullBottomProgressBar", value) }
        }
    /**  视频画面比例模式  **/
    var aspectMode: String
        get() = videoPrefs.getString("aspectMode", "FIT") ?: "FIT"
        set(value) {
            videoPrefs.edit { putString("aspectMode", value) }
        }
    /**  首选播放内核（EXO / IJK）  **/
    var preferredEngine: String
        get() = videoPrefs.getString("preferredEngine", "EXO") ?: "EXO"
        set(value) {
            videoPrefs.edit { putString("preferredEngine", value) }
        }
    /**  Media3 解析/解码失败时自动降级到 IJKPlayer 重试  **/
    var autoFallbackIjk: Boolean
        get() = videoPrefs.getBoolean("autoFallbackIjk", true)
        set(value) {
            videoPrefs.edit { putBoolean("autoFallbackIjk", value) }
        }
    /**  IJKPlayer 硬解开关（true=MediaCodec硬解，false=FFmpeg纯软解）  **/
    var ijkHardwareDecode: Boolean
        get() = videoPrefs.getBoolean("ijkHardwareDecode", true)
        set(value) {
            videoPrefs.edit { putBoolean("ijkHardwareDecode", value) }
        }
    /**  全屏右上角常驻屏显（兼容旧配置）  **/
    var screenDisplayOverlay: Boolean
        get() = videoPrefs.getBoolean("screenDisplayOverlay", false)
        set(value) {
            videoPrefs.edit { putBoolean("screenDisplayOverlay", value) }
        }
    /**  右上角常驻网速显示开关  **/
    var showNetSpeedOverlay: Boolean
        get() = videoPrefs.getBoolean("showNetSpeedOverlay", screenDisplayOverlay)
        set(value) {
            videoPrefs.edit { putBoolean("showNetSpeedOverlay", value) }
        }
    /**  左上角常驻系统时间显示开关  **/
    var showTimeOverlay: Boolean
        get() = videoPrefs.getBoolean("showTimeOverlay", screenDisplayOverlay)
        set(value) {
            videoPrefs.edit { putBoolean("showTimeOverlay", value) }
        }
    private fun skipScopeSuffix(): String {
        val key = source?.getKey()?.trim().orEmpty()
        return if (key.isEmpty()) "global" else MD5Utils.md5Encode(key)
    }
    private fun skipWorkSuffix(): String? {
        val workKey = book?.bookUrl?.trim()?.takeIf { it.isNotEmpty() }
            ?: rssStar?.link?.trim()?.takeIf { it.isNotEmpty() }
            ?: rssRecord?.record?.trim()?.takeIf { it.isNotEmpty() }
            ?: videoUrl?.trim()?.takeIf { singleUrl && it.isNotEmpty() }
        return workKey?.let { MD5Utils.md5Encode(it) }
    }
    /** 当前片头/片尾作用域描述（优先作品维度，回退源维度） */
    fun skipScopeDisplayName(): String {
        val workName = book?.name?.takeIf { it.isNotBlank() }
            ?: rssStar?.title?.takeIf { it.isNotBlank() }
            ?: rssRecord?.title?.takeIf { it.isNotBlank() }
            ?: videoTitle?.takeIf { singleUrl && it.isNotBlank() }
        if (workName != null) return "当前作品：$workName"
        return "当前源：${source?.getTag()?.takeIf { it.isNotBlank() } ?: "全局默认"}"
    }
    /**  跳过片头秒数（优先按当前作品独立记忆，未设时回退到源默认）  **/
    var skipIntroSec: Int
        get() {
            val workSuffix = skipWorkSuffix()
            if (workSuffix != null && videoPrefs.contains("skipIntroWork_$workSuffix")) {
                return videoPrefs.getInt("skipIntroWork_$workSuffix", 0).coerceIn(0, 1800)
            }
            return videoPrefs.getInt("skipIntroSec_${skipScopeSuffix()}", 0).coerceIn(0, 1800)
        }
        set(value) {
            val safe = value.coerceIn(0, 1800)
            val workSuffix = skipWorkSuffix()
            videoPrefs.edit {
                if (workSuffix != null) {
                    putInt("skipIntroWork_$workSuffix", safe)
                } else {
                    putInt("skipIntroSec_${skipScopeSuffix()}", safe)
                }
            }
        }
    /**  跳过片尾秒数（优先按当前作品独立记忆，未设时回退到源默认）  **/
    var skipOutroSec: Int
        get() {
            val workSuffix = skipWorkSuffix()
            if (workSuffix != null && videoPrefs.contains("skipOutroWork_$workSuffix")) {
                return videoPrefs.getInt("skipOutroWork_$workSuffix", 0).coerceIn(0, 1800)
            }
            return videoPrefs.getInt("skipOutroSec_${skipScopeSuffix()}", 0).coerceIn(0, 1800)
        }
        set(value) {
            val safe = value.coerceIn(0, 1800)
            val workSuffix = skipWorkSuffix()
            videoPrefs.edit {
                if (workSuffix != null) {
                    putInt("skipOutroWork_$workSuffix", safe)
                } else {
                    putInt("skipOutroSec_${skipScopeSuffix()}", safe)
                }
            }
        }
    fun resolveInitialSeekMs(savedPosMs: Long): Long {
        val introMs = skipIntroSec * 1000L
        return maxOf(savedPosMs.coerceAtLeast(0L), introMs)
    }
    /**  弹幕滚动速度  **/
    var danmakuSpeed = 1.2f
    /**  锁屏  **/
    var lockCurScreen = false
    /**  竖屏视频  **/
    var isPortraitVideo = false
    /**  当前是否正在播放本地已缓存的离线视频  **/
    var isPlayingCachedVideo = false

    private var isLoading = false
    private val loadScope = CoroutineScope(SupervisorJob() + IO)
    var videoUrl: String? = null //播放链接
    var singleUrl = false
    var videoTitle: String? = null
    var source: BaseSource? = null
    var book: Book? = null
    var toc: List<BookChapter>? =  null
    var chapter: BookChapter? = null
    var volumes = arrayListOf<BookChapter>()
    var episodes: List<BookChapter>? =  null
    /**  在当前episodes中的位置  **/
    var chapterInVolumeIndex = 0
    /**  卷章节 -> 线路或者季数  **/
    var durVolumeIndex = 0
    /**  当前卷  **/
    var durVolume: BookChapter? = null
    /**  本集的进度  **/
    var durChapterPos = 0
    var inBookshelf = true
    /**  订阅收藏  **/
    var rssStar: RssStar? = null
    /**  订阅历史记录,收藏优先  **/
    var rssRecord: RssReadRecord? = null
    /**  弹幕相关  **/
    var danmakuFile: File? = null
    var danmakuStr: String? = null
    var danmakuShow = true

    /**
     * 开始播放
     */
    fun startPlay(player: VideoPlaybackTarget) {
        if (source == null && !VideoDownloadCache.isCached(book, chapter, videoUrl)) return
        danmakuStr = null
        danmakuFile = null
        stopLoading()
        player.seekOnStart = 0
        player.loading()
        val currentBook = book
        if (currentBook != null) {
            io.legado.app.help.book.BrowseHistoryStore.recordBook(
                currentBook,
                source as? BookSource,
                touchTimestamp = true,
            )
        } else if (singleUrl && !videoUrl.isNullOrBlank()) {
            io.legado.app.help.book.BrowseHistoryStore.recordDirectVideo(
                videoUrl!!,
                videoTitle.orEmpty(),
                source,
            )
        }
        if (singleUrl) {
            val mUrl = videoUrl ?: return
            val cachedSingle = VideoDownloadCache.getCachedVideoFile(book, null, mUrl)
            if (cachedSingle != null) {
                isPlayingCachedVideo = true
                val localUrl = Uri.fromFile(cachedSingle).toString()
                videoUrl = localUrl
                val savedSinglePos = CacheManager.getLong(VIDEO_POS_NAME + mUrl) ?: 0L
                player.seekOnStart = resolveInitialSeekMs(savedSinglePos)
                player.mapHeadData = emptyMap()
                player.setUp(localUrl, false, null, videoTitle)
                if (autoPlay) {
                    player.startPlayLogic()
                }
                postEvent(EventBus.UP_VIDEO_INFO, arrayListOf(2))
                return
            }
            isPlayingCachedVideo = false
            Coroutine.async(loadScope, IO) {
                val savedSinglePos = CacheManager.getLong(VIDEO_POS_NAME + mUrl) ?: 0L
                player.seekOnStart = resolveInitialSeekMs(savedSinglePos)
                inBookshelf = true
                val analyzeUrl = AnalyzeUrl(
                    mUrl,
                    source = source,
                    ruleData = book,
                    chapter = null
                )
                withContext(Main) {
                    player.mapHeadData = analyzeUrl.headerMap
                    val url = analyzeUrl.url
                    VideoDownloadCache.ensureAutoCache(source, book, null, mUrl)
                    player.setUp(url, false, File(appCtx.externalCache, "exoplayer"), videoTitle)
                    if (autoPlay) {
                        player.startPlayLogic()
                    }
                }
            }.onError {
                player.loadError("加载视频链接失败")
                AppLog.put("加载视频链接失败", it, true)
            }
            return
        }
        player.seekOnStart = resolveInitialSeekMs(durChapterPos.coerceAtLeast(0).toLong())
        (source as? RssSource)?.let { s ->
            val rssArticle = rssStar?.toRssArticle() ?: rssRecord?.toRssArticle()
            if (rssArticle == null) {
                player.loadError("未找到订阅")
                appCtx.toastOnUi("未找到订阅")
                return
            }
            val ruleContent = s.ruleContent
            if (ruleContent.isNullOrBlank()) {
                Coroutine.async(loadScope, IO) {
                    val mUrl = rssArticle.link
                    videoUrl = mUrl
                    val analyzeUrl = AnalyzeUrl(
                        mUrl,
                        source = source,
                        ruleData = rssArticle
                    )
                    withContext(Main) {
                        player.mapHeadData = analyzeUrl.headerMap
                        player.setUp(
                            analyzeUrl.url,
                            false,
                            File(appCtx.externalCache, "exoplayer"),
                            rssArticle.title
                        )
                        if (autoPlay) {
                            player.startPlayLogic()
                        }
                    }
                }.onError {
                    player.loadError("加载订阅源视频链接失败")
                    AppLog.put("加载订阅源视频链接失败", it, true)
                }
            } else {
                Rss.getContent(loadScope, rssArticle, ruleContent, s)
                    .onSuccess(IO) { content ->
                        val content = content.trim()
                        val mUrl = if (content.isEmpty()) {
                            throw ContentEmptyException("正文为空")
                        } else if (content.startsWith("<")) { //当作mpd文本
                            val name = MD5Utils.md5Encode(content) + ".mpd"
                            val file = FileUtils.createFileIfNotExist(videoTempFile,name)
                            file.writeText(content)
                            Uri.fromFile(file).toString()
                        } else {
                            NetworkUtils.getAbsoluteURL(rssArticle.link, content)
                        }
                        videoUrl = mUrl
                        val analyzeUrl = AnalyzeUrl(
                            mUrl,
                            source = source,
                            ruleData = rssArticle
                        )
                        val playUrl = analyzeUrl.url
                        withContext(Main) {
                            player.mapHeadData = analyzeUrl.headerMap
                            player.setUp(playUrl, false, File(appCtx.externalCache, "exoplayer"), rssArticle.title)
                            if (autoPlay) {
                                player.startPlayLogic()
                            }
                        }
                    }.onError {
                        player.loadError("加载订阅源为链接的正文失败")
                        AppLog.put("加载订阅源为链接的正文失败", it, true)
                    }
            }
            return
        }
        val book = book
        if (book == null) {
            player.loadError("未找到书籍")
            appCtx.toastOnUi("未找到书籍")
            return
        }
        chapter = if (episodes.isNullOrEmpty()) {
            //没有卷目录，那么卷就是播放的章节（适合电影类，没有剧集，全是线路卷章节，如果全是章节没有卷的写法，播放完后会继续下一个线路重复播放）
            val durVolume = durVolume
            when {
                durVolume == null -> null
                durVolume.url.startsWith(durVolume.title) -> null //卷章节没获取到链接（链接以标题开头）则返回null
                else -> durVolume
            }
        } else {
            // 优先获取当前索引的剧集，如果不存在则尝试获取第一个剧集
            episodes?.getOrNull(chapterInVolumeIndex) ?: run {
                chapterInVolumeIndex = 0
                episodes?.getOrNull(chapterInVolumeIndex)
            }
        }
        val chapter = chapter
        if (chapter == null) {
            player.loadError("未找到章节")
            appCtx.toastOnUi("未找到章节")
            return
        }
        val cachedEpisodeFile = VideoDownloadCache.getCachedVideoFile(book, chapter, videoUrl)
        if (cachedEpisodeFile != null) {
            isPlayingCachedVideo = true
            val localUrl = Uri.fromFile(cachedEpisodeFile).toString()
            videoUrl = localUrl
            when (val danmaku = chapter.getDanmaku()) {
                is String -> danmakuStr = danmaku
                is File -> danmakuFile = danmaku
            }
            player.mapHeadData = emptyMap()
            player.setUp(localUrl, false, null, chapter.title)
            if (autoPlay) {
                player.startPlayLogic()
            }
            isLoading = false
            postEvent(EventBus.UP_VIDEO_INFO, arrayListOf(2))
            return
        }
        isPlayingCachedVideo = false
        val interactionPolicy = SourceInteractionPolicy(
            blockDialogs = false,
            blockMediaLaunches = true,
            throwOnBlocked = false,
            blockBrowserOnly = true,
        )
        WebBook.getContent(
            scope = loadScope,
            bookSource = source as BookSource,
            book = book,
            bookChapter = chapter,
            context = IO + interactionPolicy,
        )
            .onSuccess(IO) { rawContent ->
                val mUrl = resolvePlayableVideoUrl(
                    rawContent = rawContent,
                    capturedBrowserUrl = interactionPolicy.blockedRequest?.url,
                )
                videoUrl = mUrl
                postEvent(EventBus.UP_VIDEO_INFO, arrayListOf(0))
                val analyzeUrl = AnalyzeUrl(
                    mUrl,
                    source = source,
                    ruleData = book,
                    chapter = chapter
                )
                when (val danmaku = chapter.getDanmaku()) {
                    is String -> danmakuStr = danmaku
                    is File -> danmakuFile = danmaku
                }
                val playUrl = analyzeUrl.url
                VideoDownloadCache.ensureAutoCache(source, book, chapter, mUrl)
                withContext(Main) {
                    player.mapHeadData = analyzeUrl.headerMap
                    player.setUp(playUrl, false, File(appCtx.externalCache, "exoplayer"), chapter.title)
                    if (autoPlay) {
                        player.startPlayLogic()
                    }
                }
            }.onError {
                player.loadError("获取资源链接出错")
                AppLog.put("获取资源链接出错\n$it", it, true)
            }
        isLoading = false
    }

    private val urlExtractRegex = Regex("""https?://[^\s"'<>]+""", RegexOption.IGNORE_CASE)
    private val directMediaUrlRegex = Regex(
        """\.(m3u8|mp4|flv|mkv|webm|mov|ts|mpd)(\?|$)|/(get_file|video|media|stream|hls)/""",
        RegexOption.IGNORE_CASE,
    )

    internal fun resolvePlayableVideoUrl(
        rawContent: String,
        capturedBrowserUrl: String?,
    ): String {
        val content = rawContent.trim()
        val captured = capturedBrowserUrl?.trim().orEmpty()
        if (content.startsWith("<")) { // 当作 mpd 文本
            val name = MD5Utils.md5Encode(content) + ".mpd"
            val file = FileUtils.createFileIfNotExist(videoTempFile, name)
            file.writeText(content)
            return Uri.fromFile(file).toString()
        }
        // 标准视频源：本身就是单行直链（可带 Legado URL 参数 ,{...}）
        if (content.isNotEmpty() && !content.contains('\n') && !content.contains('\r') &&
            (content.startsWith("http://", true) ||
                content.startsWith("https://", true) ||
                content.startsWith("file://", true) ||
                content.startsWith("rtmp://", true) ||
                content.startsWith("rtsp://", true))
        ) {
            return content
        }
        // 兼容旧版视频书源：正文混杂提示文案 + 直链，或通过 java.startBrowser(url, ...) 传入直链
        val extractedUrls = buildList {
            urlExtractRegex.findAll(content).forEach { match ->
                val cleaned = match.value.trimEnd(',', ';', ')', ']', '}', '。', '，')
                if (cleaned.isNotEmpty()) add(cleaned)
            }
            if (captured.startsWith("http://", true) || captured.startsWith("https://", true)) {
                add(captured)
            }
        }.distinct()
        val preferred = extractedUrls.firstOrNull { directMediaUrlRegex.containsMatchIn(it) }
            ?: extractedUrls.firstOrNull()
        if (!preferred.isNullOrBlank()) {
            return preferred
        }
        if (content.isNotEmpty()) {
            return content
        }
        throw ContentEmptyException("正文为空")
    }

    /**
     * 页面销毁时重置播放状态并清理临时文件
     */
    fun releaseAllVideos() {
        if (!isLoading) {
            //还原所有状态
            videoUrl = null
            singleUrl = false
            videoTitle = null
            source = null
            book = null
            toc = null
            chapter = null
            volumes.clear()
            episodes = null
            chapterInVolumeIndex = 0
            durVolumeIndex = 0
            durVolume = null
            durChapterPos = 0
            inBookshelf = true
            rssStar = null
            rssRecord = null
            danmakuStr = null
            danmakuFile = null
            lockCurScreen = false
            isPortraitVideo = false
            isPlayingCachedVideo = false
            if (needClearTemp) {
                needClearTemp = false
                FileUtils.delete(videoTempFile)
            }
        }
    }

    /**
     * 暂停播放
     */
    fun onPause() {
        VideoPlaybackBridge.onVideoPause()
    }

    /**
     * 恢复播放
     */
    fun onResume() {
        VideoPlaybackBridge.onVideoResume()
    }

    /**
     * 恢复暂停状态
     * @param seek 是否产生seek动作,直播设置为false
     */
    fun onResume(seek: Boolean) {
        VideoPlaybackBridge.onVideoResume(seek)
    }

    fun stopLoading() {
        isLoading = false
        loadScope.coroutineContext.cancelChildren()
    }

    fun initSource(sourceKey: String?, sourceType: Int?, bookUrl: String?, record:String?): Boolean {
        stopLoading()
        // A new source is a new selection; an Activity/Service handoff does not call initSource.
        toc = null
        chapter = null
        volumes.clear()
        episodes = null
        durVolume = null
        chapterInVolumeIndex = 0
        durVolumeIndex = 0
        durChapterPos = 0
        rssStar = null
        rssRecord = null
        isLoading = true
        source = sourceKey?.let {
            when (sourceType) {
                SourceType.book -> appDb.bookSourceDao.getBookSource(it)
                SourceType.rss -> appDb.rssSourceDao.getByKey(it)
                else -> null
            }
        }
        book = bookUrl?.let {
            toc = appDb.bookChapterDao.getChapterList(it)
            volumes.clear()
            toc?.forEach { t ->
                if (t.isVolume) {
                    volumes.add(t)
                }
            }
            appDb.bookDao.getBook(it) ?: appDb.searchBookDao.getSearchBook(it)?.toBook()
        }?.also { b ->
            chapterInVolumeIndex = b.chapterInVolumeIndex
            durVolumeIndex = b.durVolumeIndex
            durChapterPos = b.durChapterPos
            source = appDb.bookSourceDao.getBookSource(b.origin)
            SourceCallBack.callBackBook(SourceCallBack.START_READ, source as BookSource?, b, chapter)
        }
        upEpisodes()
        if (source == null && !VideoDownloadCache.isCached(book, episodes?.getOrNull(chapterInVolumeIndex), videoUrl)) {
            appCtx.toastOnUi("未找到源")
            return false
        }
        record?.let{ //订阅源
            val sourceKey = sourceKey ?: return@let
            rssStar =appDb.rssStarDao.get(sourceKey, it)?.also{ r ->
                durChapterPos = r.durPos
            }
            if (rssStar == null) {
                rssRecord = appDb.rssReadRecordDao.getRecord(it,sourceKey)?.also{ r ->
                    durChapterPos = r.durPos
                }
            }
        }
        return true
    }

    fun upEpisodes() {
        val volumes = volumes
        if (volumes.isEmpty()) {
            durVolume = null
            episodes = toc
            return
        }
        val toc = toc ?: return
        durVolume = volumes.getOrNull(durVolumeIndex)
        if (durVolume == null) {
            durVolumeIndex = 0
            durVolume = volumes.getOrNull(durVolumeIndex)
        }
        val startInt = durVolume?.index ?: 0
        val endInt = volumes.getOrNull(durVolumeIndex + 1)?.index ?: toc.size
        episodes = toc.subList(startInt + 1, endInt)
    }

    fun upDurIndex(offset: Int, player: VideoPlaybackTarget): Boolean {
        val episodes = episodes ?: return false
        val index = chapterInVolumeIndex + offset
        if (index < 0) {
            appCtx.toastOnUi("已到开头")
            return false
        }
        if (index >= episodes.size) {
            appCtx.toastOnUi("已播放完")
            return false
        }
        chapterInVolumeIndex = index
        saveRead(0)
        startPlay(player)
        postEvent(EventBus.UP_VIDEO_INFO, arrayListOf(1)) //更新选集视图
        return true
    }

    fun saveRead(durPos: Int? = null) {
        val book = book
        val rssStar = rssStar
        val rssRecord = rssRecord
        val durPos = durPos ?: io.legado.app.help.gsyVideo.VideoPlaybackBridge.currentPositionMs.toInt()
        durChapterPos = durPos
        if (book == null && rssStar == null && rssRecord == null) {
            videoUrl?.let { videoUrl ->
                CacheManager.put(VIDEO_POS_NAME + videoUrl, durPos, VIDEO_POS_SAVE_TIME)
            }
            return
        }
        val durVolumeIndex = durVolumeIndex
        val chapterInVolumeIndex = chapterInVolumeIndex
        val source = source
        val volumes = volumes.toList()
        val durVolume = durVolume
        val toc = toc
        Coroutine.async {
            book?.let { book ->
                book.lastCheckCount = 0
                val durTime = System.currentTimeMillis()
                book.durChapterTime = durTime
                book.durVolumeIndex = durVolumeIndex
                book.chapterInVolumeIndex = chapterInVolumeIndex
                val durChapterIndex = if (volumes.isEmpty()) chapterInVolumeIndex else
                    (durVolume?.index ?: 0) + chapterInVolumeIndex + 1
                book.durChapterIndex = durChapterIndex
                book.durChapterPos = durPos
                val chapter = toc?.getOrNull(durChapterIndex)
                videoTitle = chapter?.title
                book.durChapterTitle = chapter?.title
                SourceCallBack.callBackBook(SourceCallBack.SAVE_READ, source as BookSource?, book, chapter, durTime.toString())
                book.update()
            }
            rssStar?.let {
                it.durPos = durPos
                videoTitle = it.title
                appDb.rssStarDao.update(it)
            }
            rssRecord?.let {
                it.durPos = durPos
                videoTitle = it.title
                appDb.rssReadRecordDao.update(it)
            }
            postEvent(EventBus.VIDEO_SUB_TITLE, videoTitle ?: appCtx.getString(R.string.data_loading))
        }
    }

    fun getDisplayCover(): String? {
        return book?.getDisplayCover() ?: rssStar?.image ?: rssRecord?.image
    }

    fun saveDurChapterDuration(durationMs: Long) {
        if (durationMs <= 0L) return
        val curBook = book ?: return
        val targetChapter = chapter ?: episodes?.getOrNull(chapterInVolumeIndex) ?: return
        if (targetChapter.end == durationMs) return
        targetChapter.end = durationMs
        Coroutine.async {
            appDb.bookChapterDao.upDuration(curBook.bookUrl, targetChapter.url, durationMs)
        }
    }
}
