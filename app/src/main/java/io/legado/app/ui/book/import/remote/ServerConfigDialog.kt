package io.legado.app.ui.book.import.remote

import android.os.Bundle
import android.view.View
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.viewModels
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.data.entities.Server
import io.legado.app.ui.design.components.NgDialogVariant
import io.legado.app.ui.design.components.compose.NgDialog
import io.legado.app.ui.design.components.compose.NgDialogTextActionButton
import io.legado.app.ui.design.components.compose.NgFormField
import io.legado.app.ui.design.components.compose.NgFormSelectField
import io.legado.app.ui.design.components.compose.NgFormSelectOption
import io.legado.app.ui.design.theme.NgAppTheme
import io.legado.app.ui.widget.dialog.applyNgDialogWindow
import io.legado.app.utils.GSON

class ServerConfigDialog() : BaseComposeDialogFragment() {

    constructor(id: Long) : this() {
        arguments = Bundle().apply {
            putLong("id", id)
        }
    }

    private val viewModel by viewModels<ServerConfigViewModel>()
    private var serverName by mutableStateOf("")
    private var serverUrl by mutableStateOf("")
    private var username by mutableStateOf("")
    private var password by mutableStateOf("")

    override fun onStart() {
        super.onStart()
        applyNgDialogWindow()
    }

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
        viewModel.init(arguments?.getLong("id")) {
            val server = viewModel.mServer
            val config = server?.getConfigJsonObject()
            serverName = server?.name.orEmpty()
            serverUrl = config?.optString("url").orEmpty()
            username = config?.optString("username").orEmpty()
            password = config?.optString("password").orEmpty()
        }
        (view as ComposeView).apply {
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                NgAppTheme(updateSystemBars = false) {
                    NgDialog(
                        title = stringResource(R.string.server_config),
                        variant = NgDialogVariant.FORM_EDITOR,
                        actions = {
                            NgDialogTextActionButton(
                                text = stringResource(R.string.cancel),
                                secondary = true,
                                onClick = { dismissAllowingStateLoss() },
                            )
                            NgDialogTextActionButton(
                                text = stringResource(R.string.save),
                                onClick = ::saveServer,
                            )
                        },
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            NgFormSelectField(
                                label = "TYPE",
                                selectedValue = Server.TYPE.WEBDAV.name,
                                options = listOf(
                                    NgFormSelectOption("WebDAV", Server.TYPE.WEBDAV.name),
                                ),
                                onValueChange = {},
                                arrowIcon = painterResource(R.drawable.ic_arrow_drop_down),
                            )
                            NgFormField(
                                label = stringResource(R.string.name),
                                value = serverName,
                                onValueChange = { serverName = it },
                            )
                            NgFormField(
                                label = "url",
                                value = serverUrl,
                                onValueChange = { serverUrl = it },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            )
                            NgFormField(
                                label = "username",
                                value = username,
                                onValueChange = { username = it },
                            )
                            NgFormField(
                                label = "password",
                                value = password,
                                onValueChange = { password = it },
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            )
                        }
                    }
                }
            }
        }
    }

    private fun saveServer() {
        val server = viewModel.mServer?.copy() ?: Server()
        server.name = serverName
        server.type = Server.TYPE.WEBDAV
        server.config = GSON.toJson(
            hashMapOf(
                "url" to serverUrl,
                "username" to username,
                "password" to password,
            )
        )
        viewModel.save(server) {
            dismissAllowingStateLoss()
        }
    }
}
