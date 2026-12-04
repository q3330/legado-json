package io.legado.app.ui.replace

import androidx.fragment.app.activityViewModels
import io.legado.app.data.appDb
import io.legado.app.ui.source.manage.BaseSourceGroupManageDialog
import kotlinx.coroutines.flow.Flow

/** 替换净化分组管理抽屉，复用公共分组管理骨架，独立绑定 ReplaceRuleViewModel 与 DAO。 */
class GroupManageDialog : BaseSourceGroupManageDialog() {

    private val viewModel: ReplaceRuleViewModel by activityViewModels()

    override val logLabel: String = "替换净化分组管理抽屉"
    override val confirmDelete: Boolean = true

    override fun flowGroups(): Flow<List<String>> = appDb.replaceRuleDao.flowGroups()
    override fun onCreateGroup(name: String) = viewModel.addGroup(name)
    override fun onRenameGroup(oldName: String, newName: String) = viewModel.upGroup(oldName, newName)
    override fun onDeleteGroup(name: String) = viewModel.delGroup(name)
}
