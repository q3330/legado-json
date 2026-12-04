package io.legado.app.ui.book.source.manage

import androidx.fragment.app.activityViewModels
import io.legado.app.data.appDb
import io.legado.app.ui.source.manage.BaseSourceGroupManageDialog
import kotlinx.coroutines.flow.Flow

/** 书源分组管理抽屉，复用公共分组抽屉 UI，仅保留书源 DAO 与 ViewModel 业务绑定。 */
class GroupManageDialog : BaseSourceGroupManageDialog() {

    private val viewModel: BookSourceViewModel by activityViewModels()

    override val logLabel: String = "书源分组管理抽屉"

    override fun flowGroups(): Flow<List<String>> = appDb.bookSourceDao.flowGroups()

    override fun onCreateGroup(name: String) = viewModel.addGroup(name)

    override fun onRenameGroup(oldName: String, newName: String) =
        viewModel.upGroup(oldName, newName)

    override fun onDeleteGroup(name: String) = viewModel.delGroup(name)
}
