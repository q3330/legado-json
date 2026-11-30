package io.legado.app.ui.config.translate

import android.content.Intent
import android.os.Bundle
import io.legado.app.base.BaseActivity
import io.legado.app.base.ComposeActivityBinding
import io.legado.app.ui.config.AiConfigFragment
import io.legado.app.ui.config.ConfigActivity
import io.legado.app.ui.config.ConfigTag
import io.legado.app.utils.viewbindingdelegate.viewBinding

/**
 * 兼容旧入口：所有翻译设置已迁移至「AI设置 → AI翻译」。
 */
class TranslateConfigActivity : BaseActivity<ComposeActivityBinding>(imageBg = false) {

    override val binding by viewBinding(ComposeActivityBinding::inflate)

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        startActivity(
            Intent(this, ConfigActivity::class.java).apply {
                putExtra("configTag", ConfigTag.AI_CONFIG)
                putExtra(AiConfigFragment.EXTRA_INITIAL_PAGE, AiConfigFragment.PAGE_TRANSLATE)
            }
        )
        finish()
    }
}
