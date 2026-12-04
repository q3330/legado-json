package io.legado.app.ui.book.import.remote

import android.content.DialogInterface
import android.os.Bundle
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.constant.AppConst.DEFAULT_WEBDAV_ID
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.Server
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.design.components.NgDialogVariant
import io.legado.app.ui.design.components.compose.NgDialog
import io.legado.app.ui.design.components.compose.NgDialogTextActionButton
import io.legado.app.ui.design.theme.NgAppTheme
import io.legado.app.ui.design.theme.NgTheme
import io.legado.app.ui.widget.dialog.applyNgDialogWindow
import io.legado.app.ui.widget.dialog.ngDialogMaxHeight
import io.legado.app.utils.showDialogFragment
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

/**
 * 服务器配置
 */
class ServersDialog : BaseComposeDialogFragment() {

    val viewModel by viewModels<ServersViewModel>()
    private val callback get() = activity as? Callback
    private var servers by mutableStateOf<List<Server>>(emptyList())
    private var selectServerId by mutableLongStateOf(AppConfig.remoteServerId)

    override fun onStart() {
        super.onStart()
        applyNgDialogWindow(height = ngDialogMaxHeight(0.85f))
    }

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
        lifecycleScope.launch {
            appDb.serverDao.observeAll().catch {
                AppLog.put("服务器配置界面获取数据失败\n${it.localizedMessage}", it)
            }.flowOn(IO).collect {
                servers = it
            }
        }
        (view as ComposeView).apply {
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                NgAppTheme(updateSystemBars = false) {
                    var pendingDelete by remember { mutableStateOf<Server?>(null) }

                    NgDialog(
                        title = null,
                        variant = NgDialogVariant.LONG_CONTENT,
                        actions = {
                            NgDialogTextActionButton(
                                text = stringResource(R.string.text_default),
                                secondary = true,
                                onClick = {
                                    AppConfig.remoteServerId = DEFAULT_WEBDAV_ID
                                    dismissAllowingStateLoss()
                                },
                            )
                            Spacer(Modifier.weight(1f))
                            NgDialogTextActionButton(
                                text = stringResource(R.string.cancel),
                                secondary = true,
                                onClick = { dismissAllowingStateLoss() },
                            )
                            NgDialogTextActionButton(
                                text = stringResource(R.string.ok),
                                onClick = {
                                    AppConfig.remoteServerId = selectServerId
                                    dismissAllowingStateLoss()
                                },
                            )
                        },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.server_config),
                                modifier = Modifier.weight(1f),
                                color = Color(NgTheme.colors.onSurface),
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            IconButton(
                                onClick = { showDialogFragment(ServerConfigDialog()) },
                                modifier = Modifier.size(38.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_add),
                                    contentDescription = stringResource(R.string.add),
                                    tint = Color(NgTheme.colors.primary),
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        if (servers.isEmpty()) {
                            Text(
                                text = stringResource(R.string.empty),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp),
                                color = Color(NgTheme.colors.onSurfaceVariant),
                                fontSize = 14.sp,
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(servers, key = { it.id }) { server ->
                                    val selected = server.id == selectServerId
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 50.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(
                                                if (selected) {
                                                    Color(NgTheme.colors.primaryContainer)
                                                } else {
                                                    Color(NgTheme.colors.surfaceContainerLow)
                                                }
                                            )
                                            .selectable(
                                                selected = selected,
                                                role = Role.RadioButton,
                                                onClick = { selectServerId = server.id },
                                            )
                                            .padding(start = 10.dp, end = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        RadioButton(selected = selected, onClick = null)
                                        Text(
                                            text = server.name,
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(horizontal = 8.dp),
                                            color = Color(NgTheme.colors.onSurface),
                                            fontSize = 15.sp,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        IconButton(
                                            onClick = { showDialogFragment(ServerConfigDialog(server.id)) },
                                            modifier = Modifier.size(36.dp),
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_edit),
                                                contentDescription = stringResource(R.string.edit),
                                                tint = Color(NgTheme.colors.onSurfaceVariant),
                                            )
                                        }
                                        IconButton(
                                            onClick = { pendingDelete = server },
                                            modifier = Modifier.size(36.dp),
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_outline_delete),
                                                contentDescription = stringResource(R.string.delete),
                                                tint = Color(NgTheme.colors.error),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    pendingDelete?.let { target ->
                        Dialog(onDismissRequest = { pendingDelete = null }) {
                            NgDialog(
                                title = stringResource(R.string.draw),
                                variant = NgDialogVariant.CLASSIC_CONFIRMATION,
                                actions = {
                                    NgDialogTextActionButton(
                                        text = stringResource(R.string.no),
                                        secondary = true,
                                        onClick = { pendingDelete = null },
                                    )
                                    NgDialogTextActionButton(
                                        text = stringResource(R.string.yes),
                                        danger = true,
                                        onClick = {
                                            viewModel.delete(target)
                                            pendingDelete = null
                                        },
                                    )
                                },
                            ) {
                                Text(
                                    text = "${stringResource(R.string.sure_del)}\n${target.name}",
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

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        callback?.onDialogDismiss("serversDialog")
    }

    interface Callback {
        fun onDialogDismiss(tag: String)
    }
}
