package io.legado.app.ui.dict.rule

import io.legado.app.ui.association.BaseOnlineImportDialog

class DictRuleOnlineImportDialog : BaseOnlineImportDialog() {

    private val callback get() = activity as? Callback

    override val cacheKey: String = "dictRuleUrls"

    override fun onImportConfirmed(text: String) {
        callback?.onDictRuleOnlineImportConfirmed(text)
    }

    interface Callback {
        fun onDictRuleOnlineImportConfirmed(text: String)
    }
}
