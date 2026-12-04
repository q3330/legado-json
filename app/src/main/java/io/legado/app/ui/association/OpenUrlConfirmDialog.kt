package io.legado.app.ui.association

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.net.toUri
import androidx.fragment.app.viewModels
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.constant.AppLog
import io.legado.app.ui.design.components.NgDialogVariant
import io.legado.app.ui.design.components.compose.NgDialog
import io.legado.app.ui.design.components.compose.NgDialogTextActionButton
import io.legado.app.ui.design.theme.NgAppTheme
import io.legado.app.ui.design.theme.NgTheme
import io.legado.app.ui.widget.dialog.applyNgDialogWindow
import io.legado.app.utils.toastOnUi
import splitties.init.appCtx

class OpenUrlConfirmDialog() : BaseComposeDialogFragment() {

    constructor(
        uri: String,
        mimeType: String?,
        sourceOrigin: String? = null,
        sourceName: String? = null,
        sourceType: Int
    ) : this() {
        arguments = Bundle().apply {
            putString("uri", uri)
            putString("mimeType", mimeType)
            putString("sourceOrigin", sourceOrigin)
            putString("sourceName", sourceName)
            putInt("sourceType", sourceType)
        }
    }

    val viewModel by viewModels<OpenUrlConfirmViewModel>()

    override fun onStart() {
        super.onStart()
        applyNgDialogWindow()
    }

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
        val args = arguments ?: run {
            dismiss()
            return
        }
        viewModel.initData(args)
        if (viewModel.uri.isBlank()) {
            dismiss()
            return
        }
        (view as ComposeView).apply {
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                NgAppTheme(updateSystemBars = false) {
                    var menuExpanded by remember { mutableStateOf(false) }
                    var confirmDeleteSource by remember { mutableStateOf(false) }
                    val hasSource = viewModel.sourceOrigin.isNotBlank()

                    NgDialog(
                        title = null,
                        variant = NgDialogVariant.CLASSIC_CONFIRMATION,
                        actions = {
                            NgDialogTextActionButton(
                                text = stringResource(R.string.cancel),
                                onClick = { dismiss() },
                                secondary = true,
                            )
                            NgDialogTextActionButton(
                                text = stringResource(R.string.ok),
                                onClick = {
                                    openUrl()
                                    dismiss()
                                },
                            )
                        },
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "跳转确认",
                                        color = Color(NgTheme.colors.onSurface),
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (viewModel.sourceName.isNotBlank()) {
                                        Text(
                                            text = viewModel.sourceName,
                                            color = Color(NgTheme.colors.onSurfaceVariant),
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                if (hasSource) {
                                    Box {
                                        IconButton(
                                            onClick = { menuExpanded = true },
                                            modifier = Modifier.size(36.dp),
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_more_vert),
                                                contentDescription = stringResource(R.string.more),
                                                tint = Color(NgTheme.colors.onSurfaceVariant),
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = menuExpanded,
                                            onDismissRequest = { menuExpanded = false },
                                            containerColor = Color(NgTheme.colors.cardContainer),
                                        ) {
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        stringResource(R.string.disable_source),
                                                        color = Color(NgTheme.colors.onSurface),
                                                    )
                                                },
                                                onClick = {
                                                    menuExpanded = false
                                                    viewModel.disableSource { dismiss() }
                                                },
                                            )
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        stringResource(R.string.delete_source),
                                                        color = Color(NgTheme.colors.error),
                                                    )
                                                },
                                                onClick = {
                                                    menuExpanded = false
                                                    confirmDeleteSource = true
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                            Text(
                                text = "正在请求跳转链接/应用，是否跳转？",
                                color = Color(NgTheme.colors.onSurface),
                                fontSize = 15.sp,
                                lineHeight = 21.sp,
                            )
                            Text(
                                text = viewModel.uri,
                                color = Color(NgTheme.colors.onSurfaceVariant),
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (confirmDeleteSource) {
                        Dialog(onDismissRequest = { confirmDeleteSource = false }) {
                            NgDialog(
                                title = stringResource(R.string.draw),
                                variant = NgDialogVariant.CLASSIC_CONFIRMATION,
                                actions = {
                                    NgDialogTextActionButton(
                                        text = stringResource(R.string.no),
                                        onClick = { confirmDeleteSource = false },
                                        secondary = true,
                                    )
                                    NgDialogTextActionButton(
                                        text = stringResource(R.string.yes),
                                        danger = true,
                                        onClick = {
                                            confirmDeleteSource = false
                                            viewModel.deleteSource { dismiss() }
                                        },
                                    )
                                },
                            ) {
                                Text(
                                    text = "${stringResource(R.string.sure_del)}\n${viewModel.sourceName}",
                                    color = Color(NgTheme.colors.onSurfaceVariant),
                                    fontSize = 15.sp,
                                    lineHeight = 21.sp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun openUrl() {
        try {
            val uri = viewModel.uri.toUri()
            val mimeType = viewModel.mimeType
            val targetIntent = Intent(Intent.ACTION_VIEW).apply {
                if (!mimeType.isNullOrBlank()) {
                    setDataAndType(uri, mimeType)
                } else {
                    data = uri
                }
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (targetIntent.resolveActivity(appCtx.packageManager) != null) {
                startActivity(targetIntent)
            } else {
                toastOnUi(R.string.can_not_open)
            }
        } catch (e: Exception) {
            AppLog.put("打开链接失败", e, true)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        activity?.finish()
    }

}
