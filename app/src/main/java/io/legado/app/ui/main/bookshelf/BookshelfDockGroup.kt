package io.legado.app.ui.main.bookshelf

import androidx.annotation.DrawableRes
import io.legado.app.R
import io.legado.app.data.entities.BookGroup

internal data class BookshelfDockGroup(
    val groupId: Long,
    val name: String,
)

@DrawableRes
internal fun BookshelfDockGroup.builtInIconRes(): Int? {
    return when (groupId) {
        BookGroup.IdAll -> R.drawable.ic_bookshelf_group_all
        BookGroup.IdNoGroup -> R.drawable.ic_bookshelf_dock_ungrouped
        BookGroup.IdLocal -> R.drawable.ic_bookshelf_dock_local
        BookGroup.IdAudio -> R.drawable.ic_bookshelf_dock_audio
        BookGroup.IdNovel -> R.drawable.ic_bookshelf_dock_novel
        BookGroup.IdManga -> R.drawable.ic_source_group_comic
        BookGroup.IdVideo -> R.drawable.ic_bookshelf_dock_video
        else -> null
    }
}
