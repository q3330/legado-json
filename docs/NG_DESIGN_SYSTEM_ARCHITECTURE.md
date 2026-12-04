# NG Design System 架构

本文档定义 Reading NG 主题与组件体系的运行时边界。视觉规范继续以
`READING_NG_UI_STYLE.md` 为准；本文只说明主题数据怎样进入 View 与 Compose 组件。

## 目标

建立唯一的数据流：

```text
ThemeConfig / ThemeStore / NgManagedTheme (主题包与动态主题)
                    ↓
             NgThemeResolver
                    ↓
             NgThemeSnapshot
            ↙               ↘
     View/XML 组件         NgAppTheme
                              ↓
                       Compose Ng* 组件
```

业务页面不应自行从基础颜色推导卡片、描边、选中态、文字色或系统栏样式。

## 主题输入层与解析

`NgThemeResolver.resolve(context)` 统一消费当前运行时主题（兼容旧 `ThemeConfig`/`ThemeStore` 以及已落地的 `NgManagedTheme`、`NgThemeLibraryStore`、`NgThemePackageManager`、`Md3ThemeImportManager` 主题包体系）并生成不可变快照：

- Resolver 只读当前运行时主题，不写偏好、不决定主题选择、不执行隐式迁移。
- `accentColor` 映射为 NG 主操作色 `primary`。
- `primaryColor` 映射为 `topBarContainer`，不再与主操作色混用。
- `backgroundColor` 映射为页面背景，`bottomBackground` 作为基础 surface。
- 其余容器、文字、描边、视觉材质（透明玻璃 / 液态玻璃 / 墨水屏）和状态颜色由 Resolver 统一补齐。

视觉表面体系的材质路由与液态玻璃宿主细节见 `NG_VISUAL_SYSTEMS.md`，外部 MD3 主题包兼容矩阵见 `MD3_THEME_PACKAGE_COMPATIBILITY_MATRIX.md`。

## 运行时快照

`NgThemeSnapshot` 包含：

- `NgColorScheme`：Material 通用语义和 Reading NG 业务语义。
- `NgShapeTokens`：有限的圆角等级。
- `NgSpacingTokens`：页面、卡片和组件间距。
- `NgTypographyTokens`：稳定的文字层级。
- `NgEffectTokens`：透明度、模糊和动效能力。
- `NgSystemBarTokens`：状态栏、导航栏图标明暗。

墨水屏快照必须关闭模糊和动效，并移除容器透明度。

## Compose 边界

所有 Compose 页面使用 `NgAppTheme` 作为根主题：

- `NgAppTheme` 将同一快照映射为 Material 3 `ColorScheme` 和 `Shapes`。
- NG 扩展语义通过 `NgTheme` 的 CompositionLocal 读取。
- 系统栏图标由快照统一决定，页面不再固定指定明暗。
- Feature 内不得再创建私有的 `lightColorScheme`／`darkColorScheme`。

AI 聊天是首个接入页面；其原私有 `RikkaChatTheme` 已移除。

## View/XML 边界

旧页面可以继续使用现有 ThemeStore。新建或迁移的 NG View 组件应在组件内部通过
`NgThemeResolver.resolve(context)` 读取快照；Feature 页面只选择具名 Variant，不自行计算颜色。

在完整组件 API 出现前，不对旧页面做全仓库机械替换。

## 组件演进与复用约束

1. 以 `ng_ui_styles.xml`、`ng_ui_tokens.xml` 和真实生产页面为视觉基准，不从 Material 默认组件重新设计。
2. 以完整页面或独立弹窗为单位迁移和人工验收；不得把 `ComposeView` 塞进旧 `RecyclerView` item。
3. 页面验收同时冻结字号、图标尺寸、间距、圆角、描边、透明度、禁用／选中／错误状态，后续页面直接复用公共组件。
4. 跨模块同类页面（源管理、分组/排序/编辑弹窗、导入抽屉、换源弹窗、调试页、顶栏、校验配置等）须优先复用 `ui/design/components/` 与 `ui/source/` 等公共层组件，同时保持各自业务逻辑、ViewModel 与 DAO 完全独立（完整公共组件索引见 `PROJECT_MAP.md` 零.10）。
5. 迁移标准与发布门禁见 `COMPOSE_MIGRATION_STANDARD.md`；视觉细则见 `READING_NG_UI_STYLE.md`。

## 设计红线

- 不引入第三方组件库替代 `Ng*` 组件体系，不将单个视觉问题堆砌成无序布尔属性。
- 不新增旧主题、旧偏好或内部开发状态的隐式迁移。
- View 与 Compose 必须从同一个 `NgThemeSnapshot` 取得语义；亮色、暗色和墨水屏解析器须保持 JVM 回归测试覆盖。
- 调整 Resolver 不应要求修改业务页面；迁移页面必须与当前稳定 NG 页面和主题背景保持一致，不得通过修改主题系统掩盖组件偏差。
