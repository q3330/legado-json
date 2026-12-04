package io.legado.app.ui.book.toc.rule

import io.legado.app.ui.association.BaseOnlineImportDialog

class TxtTocRuleOnlineImportDialog : BaseOnlineImportDialog() {

    private val callback get() = (parentFragment as? Callback) ?: activity as? Callback

    override val cacheKey: String = "tocRuleUrl"

    override fun onImportConfirmed(text: String) {
        callback?.onTxtTocRuleOnlineImportConfirmed(text)
    }

    interface Callback {
        fun onTxtTocRuleOnlineImportConfirmed(text: String)
    }
}
