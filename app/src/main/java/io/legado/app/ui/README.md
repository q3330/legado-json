# 界面层（`io.legado.app.ui`）

Reading NG 界面层基于 Jetpack Compose + NG 视觉体系（透明玻璃 / 液态玻璃 / 墨水屏）构建，并兼容部分存量 View 页面。详细组件规范与复用索引请参阅仓库根目录 `PROJECT_MAP.md`（零.10）及 `docs/READING_NG_UI_STYLE.md`。

## 设计系统与公共组件
- `design/`：NG 主题解析（`NgThemeResolver` / `NgAppTheme`）、视觉表面（`NgGlassSurface` / `NgVisualSurface`）与全部公共 `Ng*` 组件（`design/components/`）
- `source/`：跨模块（书源 / 订阅源 / 替换规则 / 目录规则）复用的管理列表、弹窗、校验配置与调试脚手架
- `widget/`：自定义 View 控件、底栏、标题栏与手势组件

## 核心业务界面包
- `main/`：主界面框架（书架 `bookshelf/`、发现 `explore/`、订阅 `rss/`、我的 `my/` 与共享顶栏 `MainSourceTopBar`）
- `book/`：阅读与书籍全链路（正文阅读 `read/`、漫画 `manga/`、听书 `listen/`、有声书 `audio/`、背景音乐 `bgm/`、书籍详情 `info/`、搜索 `search/`、换源 `changesource/`、换封面 `changecover/`、目录 `toc/`、书签 `bookmark/`、角色卡 `character/`、书源管理/编辑/调试 `source/`、本地导入 `import/`、浏览记录 `readRecord/` 等）
- `video/`：Media3 + IJKPlayer 双内核原生视频播放器与控制面板
- `rss/`：订阅阅读、收藏（`favorites/`）、规则订阅（`subscription/`）与订阅源管理/编辑/调试
- `ai/`：AI 助手对话、提供商与模型配置、技能（Skills）管理与本地记忆
- `config/`：应用设置、主题与外观、备份恢复、译文管理（分类字典 + 翻译记录）、缓存清理、TTS 引擎与发音人配置
- `association/`：外部链接（`yuedu://` / `legado://`）与文件关联导入抽屉（共用 `SourceImportDrawer`）
- `replace/` / `dict/` / `font/` / `code/` / `browser/` / `file/` / `login/` / `pet/` / `about/` / `qrcode/` / `resource/`：替换规则、字典、字体、代码高亮、内置浏览器、文件选择、源登录、AI 桌宠与关于等专项页面
