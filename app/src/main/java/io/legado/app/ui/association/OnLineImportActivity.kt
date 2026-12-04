package io.legado.app.ui.association

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.viewModels
import io.legado.app.R
import io.legado.app.base.VMBaseActivity
import io.legado.app.databinding.ActivityTranslucenceBinding
import io.legado.app.lib.dialogs.alert
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.viewbindingdelegate.viewBinding

/**
 * 网络一键导入
 * 格式: legado://import/{path}?src={url}
 */
class OnLineImportActivity :
    VMBaseActivity<ActivityTranslucenceBinding, OnLineImportViewModel>() {

    override val binding by viewBinding(ActivityTranslucenceBinding::inflate)
    override val viewModel by viewModels<OnLineImportViewModel>()

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        viewModel.successLive.observe(this) {
            when (it.first) {
                "bookSource" -> showDialogFragment(
                    ImportBookSourceDialog(it.second, true)
                )
                "rssSource" -> showDialogFragment(
                    ImportRssSourceDialog(it.second, true)
                )
                "replaceRule" -> showDialogFragment(
                    ImportReplaceRuleDialog(it.second, true)
                )
                "txtRule" -> showDialogFragment(
                    ImportTxtTocRuleDialog(it.second, true)
                )
                "dictRule" -> showDialogFragment(
                    ImportDictRuleDialog(it.second, true)
                )
            }
        }
        viewModel.errorLive.observe(this) {
            finallyDialog(getString(R.string.error), it)
        }
        val dataUri = intent.data
        if (dataUri == null) {
            finish()
            return
        }
        val url = extractSrcUrl(dataUri)
        if (url.isNullOrEmpty()) {
            finish()
            return
        }
        val normalizedPath = dataUri.path?.trimEnd('/')?.lowercase().orEmpty()
        val normalizedHost = dataUri.host?.lowercase().orEmpty()
        when (normalizedPath) {
            "/booksource" -> showDialogFragment(
                ImportBookSourceDialog(url, true)
            )

            "/rsssource" -> showDialogFragment(
                ImportRssSourceDialog(url, true)
            )

            "/replacerule" -> showDialogFragment(
                ImportReplaceRuleDialog(url, true)
            )

            "/texttocrule" -> showDialogFragment(
                ImportTxtTocRuleDialog(url, true)
            )

            "/dictrule" -> showDialogFragment(
                ImportDictRuleDialog(url, true)
            )

            "/theme" -> finallyDialog(
                getString(R.string.error),
                getString(R.string.legacy_theme_import_unsupported),
            )

            "/readconfig" -> viewModel.getBytes(url) { bytes ->
                viewModel.importReadConfig(bytes, this::finallyDialog)
            }

            "/addtobookshelf" -> showDialogFragment(
                AddToBookshelfDialog(url, true)
            )

            "/importonline" -> when (normalizedHost) {
                "booksource" -> showDialogFragment(
                    ImportBookSourceDialog(url, true)
                )

                "rsssource" -> showDialogFragment(
                    ImportRssSourceDialog(url, true)
                )

                "replace", "replacerule" -> showDialogFragment(
                    ImportReplaceRuleDialog(url, true)
                )

                else -> {
                    viewModel.determineType(url, this::finallyDialog)
                }
            }

            else -> when (normalizedHost) {
                "booksource" -> showDialogFragment(
                    ImportBookSourceDialog(url, true)
                )

                "rsssource" -> showDialogFragment(
                    ImportRssSourceDialog(url, true)
                )

                else -> viewModel.determineType(url, this::finallyDialog)
            }
        }
    }

    private fun extractSrcUrl(uri: Uri): String? {
        val raw = uri.toString()
        val srcIndex = raw.indexOf("src=", ignoreCase = true)
        if (srcIndex >= 0) {
            val candidate = raw.substring(srcIndex + 4).trim()
            if (candidate.isNotEmpty()) {
                return if (
                    candidate.startsWith("http%3A", true) ||
                    candidate.startsWith("https%3A", true) ||
                    candidate.startsWith("%7B", true) ||
                    candidate.startsWith("%5B", true)
                ) {
                    runCatching { java.net.URLDecoder.decode(candidate, "UTF-8") }.getOrDefault(candidate)
                } else {
                    candidate
                }
            }
        }
        return uri.getQueryParameter("src")?.trim()
            ?: uri.getQueryParameter("url")?.trim()
    }

    private fun finallyDialog(title: String, msg: String) {
        alert(title, msg) {
            okButton()
            onDismiss {
                finish()
            }
        }
    }

    companion object {
        fun resolveImportUri(uri: Uri): Uri? {
            return when (uri.scheme?.lowercase()) {
                "legado", "yuedu" -> uri
                "intent" -> runCatching {
                    val intent = Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME)
                    val data = intent.data
                    if (data?.scheme?.lowercase() in setOf("legado", "yuedu")) data else null
                }.getOrNull()

                else -> null
            }
        }
    }

}
