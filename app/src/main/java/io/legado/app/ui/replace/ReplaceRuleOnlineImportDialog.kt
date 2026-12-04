package io.legado.app.ui.replace

import io.legado.app.ui.association.BaseOnlineImportDialog

class ReplaceRuleOnlineImportDialog : BaseOnlineImportDialog() {

    private val callback get() = activity as? Callback

    override val cacheKey: String = "replaceRuleRecordKey"

    override fun onImportConfirmed(text: String) {
        callback?.onReplaceRuleOnlineImportConfirmed(text)
    }

    interface Callback {
        fun onReplaceRuleOnlineImportConfirmed(text: String)
    }
}
