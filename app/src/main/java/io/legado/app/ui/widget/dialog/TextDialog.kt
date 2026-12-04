package io.legado.app.ui.widget.dialog

import android.graphics.Color as AndroidColor
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StyleSpan
import android.view.View
import android.view.ViewGroup
import android.view.textclassifier.TextClassifier
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.help.CacheManager
import io.legado.app.help.IntentData
import io.legado.app.help.config.NgThemeRuntimeAssets
import io.legado.app.ui.code.CodeEditActivity
import io.legado.app.ui.design.components.compose.NgDialogSurface
import io.legado.app.ui.design.theme.NgAppTheme
import io.legado.app.ui.design.theme.NgTheme
import io.legado.app.ui.design.theme.NgInterfaceFontMarkwonPlugin
import io.legado.app.ui.widget.text.ScrollTextView
import io.legado.app.utils.dpToPx
import io.legado.app.utils.setHtml
import io.legado.app.utils.setMarkdown
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivity
import io.noties.markwon.Markwon
import io.noties.markwon.core.spans.EmphasisSpan
import io.noties.markwon.ext.tables.TablePlugin
import io.noties.markwon.html.HtmlPlugin
import io.noties.markwon.image.glide.GlideImagesPlugin
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 通用文本 / Markdown / HTML 弹窗（用于首次运行帮助、更新日志、错误详情等）。
 * 统一接入 BaseComposeDialogFragment + NgDialogSurface，自动跟随全局主题外观。
 */
class TextDialog() : BaseComposeDialogFragment() {

    enum class Mode {
        MD, HTML, TEXT
    }

    constructor(
        title: String,
        content: String?,
        mode: Mode = Mode.TEXT,
        time: Long = 0,
        autoClose: Boolean = false
    ) : this() {
        arguments = Bundle().apply {
            putString("title", title)
            putString("content", IntentData.put(content))
            putString("mode", mode.name)
            putLong("time", time)
        }
        isCancelable = false
        this.autoClose = autoClose
    }

    private var time = 0L
    private var autoClose: Boolean = false
    private var remainingSeconds by mutableIntStateOf(0)
    private var renderedMd by mutableStateOf<Pair<Markwon, Spanned>?>(null)

    override fun onStart() {
        super.onStart()
        applyNgDialogWindow(height = ngDialogMaxHeight())
    }

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
        val title = arguments?.getString("title").orEmpty()
        val content = IntentData.get<String>(arguments?.getString("content")) ?: ""
        val mode = arguments?.getString("mode") ?: Mode.TEXT.name
        time = arguments?.getLong("time", 0L) ?: 0L
        remainingSeconds = if (time > 0) (time / 1000).toInt() else 0

        if (mode == Mode.MD.name) {
            viewLifecycleOwner.lifecycleScope.launch {
                val pair = withContext(IO) {
                    val markwon = Markwon.builder(requireContext())
                        .usePlugin(NgInterfaceFontMarkwonPlugin(requireContext()))
                        .usePlugin(GlideImagesPlugin.create(Glide.with(requireContext())))
                        .usePlugin(HtmlPlugin.create())
                        .usePlugin(TablePlugin.create(requireContext()))
                        .build()
                    markwon to markwon.toMarkdown(content).withoutItalic()
                }
                renderedMd = pair
            }
        }

        (view as ComposeView).apply {
            setBackgroundColor(AndroidColor.TRANSPARENT)
            layoutParams = layoutParams.apply {
                width = ViewGroup.LayoutParams.MATCH_PARENT
                height = ViewGroup.LayoutParams.MATCH_PARENT
            }
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                NgAppTheme(updateSystemBars = false) {
                    TextDialogContent(
                        title = title,
                        content = content,
                        mode = mode,
                        renderedMd = renderedMd,
                        remainingSeconds = remainingSeconds,
                        onImageLongClick = { source ->
                            showDialogFragment(PhotoDialog(source))
                        },
                        onFullscreenEdit = {
                            val cacheKey = "code_text_${System.currentTimeMillis()}"
                            CacheManager.putMemory(cacheKey, content)
                            startActivity<CodeEditActivity> {
                                putExtra("cacheKey", cacheKey)
                                putExtra("title", title)
                                putExtra(
                                    "languageName",
                                    if (mode == Mode.MD.name) "text.html.markdown" else "text.html.basic",
                                )
                            }
                        },
                        onClose = { dismissAllowingStateLoss() },
                    )
                }
            }
        }

        if (time > 0) {
            lifecycleScope.launch {
                while (time > 0) {
                    delay(1000)
                    time -= 1000
                    remainingSeconds = (time / 1000).toInt().coerceAtLeast(0)
                    if (time <= 0) {
                        view.post {
                            dialog?.setCancelable(true)
                            if (autoClose) dialog?.cancel()
                        }
                    }
                }
            }
        } else {
            view.post {
                dialog?.setCancelable(true)
            }
        }
    }

    private fun Spanned.withoutItalic(): Spanned {
        val spannable = SpannableString(this)
        getSpans(0, length, EmphasisSpan::class.java).forEach { span ->
            spannable.removeSpan(span)
        }
        getSpans(0, length, StyleSpan::class.java).forEach { span ->
            when (span.style) {
                Typeface.ITALIC -> spannable.removeSpan(span)
                Typeface.BOLD_ITALIC -> {
                    val start = getSpanStart(span)
                    val end = getSpanEnd(span)
                    val flags = getSpanFlags(span)
                    spannable.removeSpan(span)
                    if (start >= 0 && end >= 0) {
                        spannable.setSpan(StyleSpan(Typeface.BOLD), start, end, flags)
                    }
                }
            }
        }
        return spannable
    }
}

@Composable
private fun TextDialogContent(
    title: String,
    content: String,
    mode: String,
    renderedMd: Pair<Markwon, Spanned>?,
    remainingSeconds: Int,
    onImageLongClick: (String) -> Unit,
    onFullscreenEdit: () -> Unit,
    onClose: () -> Unit,
) {
    val onSurface = NgTheme.colors.onSurface
    val primary = NgTheme.colors.primary
    val sectionColor = Color(NgTheme.colors.surfaceContainerLow).copy(
        alpha = if (NgTheme.snapshot.isEInk) 1f else 0.45f
    )
    val sectionShape = RoundedCornerShape(dimensionResource(R.dimen.ng_radius_l))
    NgDialogSurface(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .padding(start = 18.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    modifier = Modifier.weight(1f),
                    color = Color(onSurface),
                    fontSize = 20.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (remainingSeconds > 0) {
                    Surface(
                        modifier = Modifier.padding(end = 6.dp),
                        shape = CircleShape,
                        color = Color(NgTheme.colors.selectedContainer),
                    ) {
                        Text(
                            text = "${remainingSeconds}s",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            color = Color(primary),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clickable(onClick = onFullscreenEdit),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_code),
                        contentDescription = stringResource(R.string.edit_content),
                        modifier = Modifier.size(22.dp),
                        tint = Color(onSurface),
                    )
                }
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 44.dp)
                        .clickable(onClick = onClose)
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.close),
                        color = Color(primary),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(
                        start = dimensionResource(R.dimen.ng_dialog_padding),
                        end = dimensionResource(R.dimen.ng_dialog_padding),
                        bottom = dimensionResource(R.dimen.ng_dialog_padding),
                    )
                    .background(sectionColor, sectionShape)
                    .padding(4.dp),
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        ScrollTextView(ctx, null).apply {
                            val pad = 8.dpToPx()
                            setPadding(pad, pad, pad, pad)
                            setTextIsSelectable(true)
                            isVerticalScrollBarEnabled = true
                            scrollBarStyle = View.SCROLLBARS_INSIDE_INSET
                            setTextColor(onSurface)
                            setLinkTextColor(primary)
                            NgThemeRuntimeAssets.applyAppTypeface(ctx, this)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && mode == TextDialog.Mode.MD.name) {
                                setTextClassifier(TextClassifier.NO_OP)
                            }
                        }
                    },
                    update = { tv ->
                        tv.setTextColor(onSurface)
                        tv.setLinkTextColor(primary)
                        when (mode) {
                            TextDialog.Mode.MD.name -> {
                                renderedMd?.let { (markwon, spanned) ->
                                    if (tv.tag !== spanned) {
                                        tv.tag = spanned
                                        tv.setMarkdown(
                                            markwon,
                                            spanned,
                                            imgOnLongClickListener = onImageLongClick,
                                        )
                                    }
                                }
                            }
                            TextDialog.Mode.HTML.name -> {
                                if (tv.tag != content) {
                                    tv.tag = content
                                    tv.setHtml(content)
                                }
                            }
                            else -> {
                                val displayText = if (content.length >= 32 * 1024) {
                                    content.take(32 * 1024) + "\n\n数据太大，无法全部显示…"
                                } else {
                                    content
                                }
                                if (tv.tag != displayText) {
                                    tv.tag = displayText
                                    tv.text = displayText
                                }
                            }
                        }
                    },
                )
            }
        }
    }
}
