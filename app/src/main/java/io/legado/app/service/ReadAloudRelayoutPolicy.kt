package io.legado.app.service

internal enum class ReadAloudRelayoutAction {
    /** Not actively reading this book/chapter; use default curPageChanged behavior. */
    DEFAULT,

    /** Seamlessly swap chapter reference and pageIndex without interrupting playback. */
    SEAMLESS_SWAP,

    /** Content or page-split semantics changed; rebuild playback preserving exact char offset. */
    REBUILD_PRESERVING_POSITION,
}

internal object ReadAloudRelayoutPolicy {

    fun decide(
        serviceRunning: Boolean,
        activeBookUrl: String?,
        activeChapterIndex: Int?,
        loadedBookUrl: String?,
        loadedChapterIndex: Int,
        readAloudByPage: Boolean,
        contentUnchanged: Boolean,
    ): ReadAloudRelayoutAction {
        if (!serviceRunning ||
            activeBookUrl.isNullOrEmpty() ||
            activeBookUrl != loadedBookUrl ||
            activeChapterIndex == null ||
            activeChapterIndex != loadedChapterIndex
        ) {
            return ReadAloudRelayoutAction.DEFAULT
        }
        return if (!readAloudByPage && contentUnchanged) {
            ReadAloudRelayoutAction.SEAMLESS_SWAP
        } else {
            ReadAloudRelayoutAction.REBUILD_PRESERVING_POSITION
        }
    }

    fun shouldPreserveLiveProgressOnUpData(
        serviceRunning: Boolean,
        activeBookUrl: String?,
        incomingBookUrl: String?,
    ): Boolean {
        return serviceRunning &&
            !activeBookUrl.isNullOrEmpty() &&
            activeBookUrl == incomingBookUrl
    }
}
