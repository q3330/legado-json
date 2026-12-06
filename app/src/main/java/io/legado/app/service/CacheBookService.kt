package io.legado.app.service

import android.content.Intent
import android.net.TrafficStats
import android.os.Process
import androidx.core.app.NotificationCompat
import androidx.lifecycle.lifecycleScope
import io.legado.app.R
import io.legado.app.base.BaseService
import io.legado.app.constant.AppConst
import io.legado.app.constant.AppLog
import io.legado.app.constant.EventBus
import io.legado.app.constant.IntentAction
import io.legado.app.constant.NotificationId
import io.legado.app.data.appDb
import io.legado.app.help.book.update
import io.legado.app.help.config.AppConfig
import io.legado.app.model.CacheBook
import io.legado.app.model.webBook.WebBook
import io.legado.app.ui.main.MainActivity
import io.legado.app.utils.ConvertUtils
import io.legado.app.utils.activityPendingIntent
import io.legado.app.utils.buildWithAndroid16Progress
import io.legado.app.utils.postEvent
import io.legado.app.utils.servicePendingIntent
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import splitties.init.appCtx
import splitties.systemservices.notificationManager
import java.util.concurrent.Executors
import kotlin.math.min

/**
 * 缓存书籍服务
 */
class CacheBookService : BaseService() {

    companion object {
        var isRun = false
            private set
    }

    private val threadCount = AppConfig.threadCount
    private var cachePool =
        Executors.newFixedThreadPool(min(threadCount, AppConst.MAX_THREAD)).asCoroutineDispatcher()
    private var downloadJob: Job? = null
    private var notificationContent = appCtx.getString(R.string.service_starting)
    private var lastRxBytes = currentAppRxBytes()
    private var lastSpeedTimeMs = System.currentTimeMillis()
    private var currentSpeedBytesPerSec = 0L
    private var mutex = Mutex()
    private val notificationBuilder by lazy {
        val builder = NotificationCompat.Builder(this, AppConst.channelIdDownload)
            .setSmallIcon(R.drawable.ic_download)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentTitle(getString(R.string.offline_cache))
            .setContentIntent(activityPendingIntent<MainActivity>("mainActivity") {
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            })
        builder.addAction(
            R.drawable.ic_stop_black_24dp,
            getString(R.string.cancel),
            servicePendingIntent<CacheBookService>(IntentAction.stop)
        )
        builder.setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
    }

    override fun onCreate() {
        super.onCreate()
        isRun = true
        lifecycleScope.launch {
            while (isActive) {
                delay(1000)
                sampleDownloadSpeed()
                notificationContent = CacheBook.downloadSummary
                upCacheBookNotification()
                postEvent(EventBus.UP_DOWNLOAD, "")
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        intent?.action?.let { action ->
            when (action) {
                IntentAction.start -> addDownloadData(
                    intent.getStringExtra("bookUrl"),
                    intent.getIntExtra("start", 0),
                    intent.getIntExtra("end", 0),
                    intent.getIntArrayExtra("indices"),
                )

                IntentAction.remove -> removeDownload(intent.getStringExtra("bookUrl"))
                IntentAction.stop -> stopSelf()
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onDestroy() {
        isRun = false
        cachePool.close()
        CacheBook.close()
        super.onDestroy()
        postEvent(EventBus.UP_DOWNLOAD, "")
    }

    private fun addDownloadData(
        bookUrl: String?,
        start: Int,
        end: Int,
        indices: IntArray? = null,
    ) {
        bookUrl ?: return
        execute {
            val (cacheBook, needsToc) = synchronized(CacheBook) {
                val model = CacheBook.getOrCreate(bookUrl) ?: return@execute
                val needsToc = appDb.bookChapterDao.getChapterCount(bookUrl) == 0
                if (needsToc) {
                    model.setLoading()
                } else if (indices != null && indices.isNotEmpty()) {
                    val maxIdx = model.book.lastChapterIndex
                    model.addDownload(indices.filter { it in 0..maxIdx })
                } else {
                    val endIndex = if (end < 0) model.book.lastChapterIndex
                    else min(end, model.book.lastChapterIndex)
                    model.addDownload(start, endIndex)
                }
                model to needsToc
            }
            val book = cacheBook.book
            if (needsToc) {
                mutex.withLock {
                    val name = book.name
                    if (book.tocUrl.isEmpty()) {
                        kotlin.runCatching {
                            WebBook.getBookInfoAwait(cacheBook.bookSource, book)
                        }.onFailure {
                            removeDownload(bookUrl)
                            val msg = "《$name》目录为空且加载详情页失败\n${it.localizedMessage}"
                            AppLog.put(msg, it, true)
                            return@execute
                        }
                    }
                    WebBook.getChapterListAwait(cacheBook.bookSource, book).onFailure {
                        if (book.totalChapterNum > 0) {
                            book.totalChapterNum = 0
                            book.update()
                        }
                        removeDownload(bookUrl)
                        val msg = "《$name》目录为空且加载目录失败\n${it.localizedMessage}"
                        AppLog.put(msg, it, true)
                        return@execute
                    }.getOrNull()?.let { toc ->
                        appDb.bookChapterDao.insert(*toc.toTypedArray())
                    }
                    book.update()
                }
                if (indices != null && indices.isNotEmpty()) {
                    val maxIdx = book.lastChapterIndex
                    cacheBook.addDownload(indices.filter { it in 0..maxIdx })
                } else {
                    val endIndex = if (end < 0) book.lastChapterIndex
                    else min(end, book.lastChapterIndex)
                    cacheBook.addDownload(start, endIndex)
                }
            }
            notificationContent = CacheBook.downloadSummary
            upCacheBookNotification()
        }.onFinally {
            if (downloadJob == null) {
                download()
            }
        }
    }

    private fun removeDownload(bookUrl: String?) {
        CacheBook.cacheBookMap[bookUrl]?.stop()
        postEvent(EventBus.UP_DOWNLOAD, "")
        if (downloadJob == null && CacheBook.isRun) {
            download()
            return
        }
        if (CacheBook.cacheBookMap.isEmpty()) {
            stopSelf()
        }
    }

    private fun download() {
        downloadJob?.cancel()
        downloadJob = lifecycleScope.launch(cachePool) {
            CacheBook.startProcessJob(cachePool)
            stopSelf()
        }
    }

    private fun currentAppRxBytes(): Long {
        val uidBytes = TrafficStats.getUidRxBytes(Process.myUid())
        return if (uidBytes >= 0L) uidBytes else TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
    }

    private fun sampleDownloadSpeed() {
        val now = System.currentTimeMillis()
        val curBytes = currentAppRxBytes()
        val elapsedMs = (now - lastSpeedTimeMs).coerceAtLeast(1L)
        val deltaBytes = (curBytes - lastRxBytes).coerceAtLeast(0L)
        currentSpeedBytesPerSec = deltaBytes * 1000L / elapsedMs
        lastRxBytes = curBytes
        lastSpeedTimeMs = now
    }

    private fun upCacheBookNotification() {
        val total = CacheBook.totalDownloadCount
        val finished = CacheBook.finishedDownloadCount.coerceIn(0, total.coerceAtLeast(0))
        val speedStr = "${ConvertUtils.formatFileSize(currentSpeedBytesPerSec)}/s"
        val title = if (total > 0) {
            val pct = (finished * 100 / total).coerceIn(0, 100)
            "${getString(R.string.offline_cache)} · $pct% ($speedStr)"
        } else {
            "${getString(R.string.offline_cache)} ($speedStr)"
        }
        val notification = notificationBuilder
            .setContentTitle(title)
            .setContentText(notificationContent)
            .buildWithAndroid16Progress(total.coerceAtLeast(1), finished, total <= 0)
        notificationManager.notify(NotificationId.CacheBookService, notification)
    }

    /**
     * 更新通知
     */
    override fun startForegroundNotification() {
        val notification = notificationBuilder
            .setContentTitle(getString(R.string.offline_cache))
            .setContentText(notificationContent)
            .buildWithAndroid16Progress(100, 0, true)
        startForeground(
            NotificationId.CacheBookService,
            notification,
            android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
    }

}
