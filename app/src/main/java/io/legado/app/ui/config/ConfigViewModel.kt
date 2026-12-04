package io.legado.app.ui.config

import android.app.Application
import android.content.Context
import io.legado.app.R
import io.legado.app.base.BaseViewModel
import io.legado.app.data.appDb
import io.legado.app.data.entities.BookCharacterProfile
import io.legado.app.help.AppWebDav
import io.legado.app.help.storage.SmartCacheCleaner
import io.legado.app.model.BookCacheManager
import io.legado.app.utils.FileUtils
import io.legado.app.utils.restart
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.delay
import splitties.init.appCtx

class ConfigViewModel(application: Application) : BaseViewModel(application) {

    fun upWebDavConfig() {
        execute {
            AppWebDav.upConfig()
        }
    }

    fun clearCache(onDone: (() -> Unit)? = null) {
        execute {
            BookCacheManager.clearAll()
            FileUtils.delete(context.cacheDir.absolutePath)
            clearUnlinkedCharacterProfiles()
        }.onSuccess {
            context.toastOnUi(R.string.clear_cache_success)
            onDone?.invoke()
        }
    }

    fun clearBrowsingCache(onDone: (() -> Unit)? = null) {
        execute {
            SmartCacheCleaner.clearBrowsingCache(context)
        }.onSuccess { freed ->
            val msg = if (freed > 0L) {
                "已清理临时浏览缓存，释放 ${SmartCacheCleaner.formatSize(freed)}"
            } else {
                "临时浏览缓存已清理"
            }
            context.toastOnUi(msg)
            onDone?.invoke()
        }
    }

    fun trimCacheToQuota(onDone: (() -> Unit)? = null) {
        execute {
            SmartCacheCleaner.trimToQuotaIfNeeded(context, force = true)
        }.onSuccess { freed ->
            if (freed > 0L) {
                context.toastOnUi("超出缓存额度，已按时间自动释放 ${SmartCacheCleaner.formatSize(freed)}")
            }
            onDone?.invoke()
        }
    }

    private fun clearUnlinkedCharacterProfiles() {
        val linkedWorkKeys = appDb.bookDao.all
            .map { BookCharacterProfile.workKey(it.name, it.author) }
            .toHashSet()
        appDb.bookCharacterDao.getProfiles()
            .filterNot { it.workKey in linkedWorkKeys }
            .forEach { appDb.bookCharacterDao.deleteProfile(it.workKey) }
    }

    fun clearWebViewData() {
        execute {
            FileUtils.delete(context.getDir("webview", Context.MODE_PRIVATE))
            FileUtils.delete(context.getDir("hws_webview", Context.MODE_PRIVATE), true)
            context.toastOnUi(R.string.clear_webview_data_success)
            delay(3000)
            appCtx.restart()
        }
    }

    fun shrinkDatabase() {
        execute {
            appDb.openHelper.writableDatabase.execSQL("VACUUM")
        }.onSuccess {
            context.toastOnUi(R.string.success)
        }
    }

}
