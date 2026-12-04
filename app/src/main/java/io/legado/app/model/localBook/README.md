# 本地书籍导入解析（`io.legado.app.model.localBook`）

- `BaseLocalBookParse.kt`：本地书籍解析统一接口
- `LocalBook.kt`：本地书籍导入与解析总入口
- `BookImportProgress.kt`：导入进度回调与状态模型
- `TextFile.kt`：TXT 分章与文本解析
- `EpubFile.kt`：EPUB 解析
- `MobiFile.kt`：MOBI / AZW 解析
- `PdfFile.kt`：PDF 纯图片形式解析
- `UmdFile.kt`：UMD 解析
- `LocalBookCoverRebuild.kt` / `LocalBookCoverUpdates.kt`：本地书籍封面重建与批量更新
