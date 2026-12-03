# 绘光 · COUI 设计契约

> 本文档定义「绘光（Hikari）」UI 层的设计令牌、组件边界、页面布局规范、导航模型与代码审查基线。涉及界面布局或视觉组件的修改均须遵循本契约与上游 COUI-Kit 官方文档。

---

## 1. 技术基线与版本矩阵

| 项 | 值 | 说明 |
| --- | --- | --- |
| UI 组件库 | `com.github.itoseo.coui-kit:coui:0.0.1-alpha24` | 纯 COUI 原生模式，不引入 `coui-material3` |
| 图标库 | `com.github.itoseo.coui-kit:coui-icons:0.0.1-alpha24` + `com.composables:icons-lucide:1.1.0` | COUI 系统图标优先；通用操作图标统一使用 Lucide（1.4dp 线宽） |
| AGP / Gradle | `9.4.1` / `9.8.0` | 与 COUI-Kit 基线保持一致 |
| Kotlin / Compose 编译器 | `2.4.20` / `2.4.20` | AGP 内置 Kotlin |
| Compose BOM | `androidx.compose:compose-bom-alpha:2026.08.01` | 对齐 Compose `1.13.0` |
| compileSdk / targetSdk | `37.1` / `37` | 满足 COUI-Kit `minCompileSdk` 要求 |
| minSdk | `34` | 底栏、FAB、顶栏按钮、ChipTab 与阴影渲染均需 Android 14+ |
| Java 字节码 | `17` | 跨模块统一 |
| 网络 / 图片 / 异步 | `okhttp:5.5.0`、`coil:3.6.3`、`coroutines:1.11.0` | 全应用共享网络与图片客户端 |

**升级原则**：COUI-Kit 处于 alpha 阶段，公开 API 可能存在破坏性调整。升级前须对照上游变更说明并在 `design/` 适配层集中完成迁移，随后运行全量单元测试与 Lint 验证。

---

## 2. 设计令牌（Tokens）

### 2.1 色彩（源自 `CouiPresets`）

| 角色 | 日间 | 夜间 | 用途 |
| --- | --- | --- | --- |
| `accent` | `#0080FF` | `#1A8CFF` | 链接、光标、菜单选中态、阅读进度高亮 |
| `controlAccent` | 同 `accent` | 同 `accent` | 开关、滑条、单选框、弹窗主操作、默认主操作按钮 |
| `onAccent` | `#FFFFFF` | `#FFFFFF` | 强调色表面上的文字与图标 |
| `background` | `#F0F1F2` | `#000000` | 页面底色（`CouiPageDefaults.themeColors().background`） |
| `surface` | `#FFFFFF` | `#1E1E1E` | 基础表面与弹窗承载面 |
| `container` / `card` | `#FFFFFF` | `#333333` / `#1AFFFFFF` | 分组卡片与容器底色 |
| `onSurface` | `#E6000000` | `#E6FFFFFF` | 主文字（`title`） |
| `onSurfaceVariant` | `#8A000000` | `#8AFFFFFF` | 次要文字、分组标题（`summary`） |
| `outlineVariant` | `#1F000000` | `#33FFFFFF` | 分隔线、描边与骨架屏占位底色 |

### 2.2 排版（`CouiTextKind`）

常规界面文字一律使用 COUI `Text(kind = …)`，不绕过类型系统写死字号：

| `kind` | 字号 / 字重 | 典型用途 |
| --- | --- | --- |
| `HomeTitle` | `40sp / 700` | 库内置大标题（首页顶栏使用紧凑定制标题，不混用） |
| `TopBar` | `18sp / 550` | 二级页面顶栏标题 |
| `ItemTitle` | `16sp / 500` | 列表行主标题、详情字段标签 |
| `ItemSummary` | `13sp / 400` | 行副标题、作者名称、卡片标题 |
| `ItemValue` | `14sp / 400` | 行右侧数值 |
| `GroupTitle` | `12sp / 500` | 设置分组标题 |
| `GroupFooter` | `12sp / 400` | 分组底部脚注 |
| `Search` | `15sp / 400` | 搜索输入与占位提示 |

> **例外**：小说阅读器正文需支持动态字号（`13sp–23sp`）、多种字重、字体切换、行距及精细分词/注音排版，因此采用 `BasicText` 配合受控 `TextStyle` 与 `PlatformTextStyle(includeFontPadding = true)`。

### 2.3 尺寸与形状

| 令牌 | 基准值 |
| --- | --- |
| 页面水平边距 | `16dp` |
| 列表行内边距与最小高度 | `16dp` 内边距；最小高度 `48dp` |
| 列表图标规范 | `24dp`，与正文间距 `16dp` |
| 分组卡片圆角 | `CouiShape(24.dp, cornerWeight = 3f)` |
| 分组垂直间距 | `16dp`（带标题组顶部 `12dp`） |
| 顶栏默认高度 | `52dp` |
| 分隔线高度 | `0.33dp` |
| 媒体卡 / 缩略图圆角 | `CachedCouiShape` 平滑圆角（或高频裁剪场景使用硬件 `RoundedCornerShape`），遵循同心圆角递减规律 |

按钮、底栏、FAB 与搜索胶囊优先使用库自带 `CouiShape` / `CouiCapsuleShape`，不另造圆角规范。

---

## 3. 组件选型与红线约束

### 3.1 核心组件规范

- **页面宿主**：二级页面优先使用 COUI `Scaffold` 槽位（自动提供正文 `CouiBackdrop` 给顶栏与底栏）；首页三栏外壳在 `AppRoot` 中手动创建与分离动态正文源（`bodyBackdrop`）和静态平坦背景源（`staticBackdrop`），严禁将同一 `CouiBackdrop` 挂载到多个节点。
- **分组与列表项**：使用 `Group` / `Item` / `Divider` / `Footer`。仅带 `onClick` 的 `Item` 具备整行点击语义；开关/单选类 `Item` 使用 `toggleable` 或单选状态并把点击事件交由 `Item` 托管，不在内部子控件重复绑定点击。
- **自定义浮动 Chrome 封装（`design/components`）**：
  - `GlowSurface` / `GlowChip` / `CircleTopBarButton` / `StatCapsule` / `TagButton`：统一承载浮动材质、阴影/焦散、轮廓光、跟手光及触摸回弹。其 `backdrop` 必须是不透明**兄弟源**，严禁对自身父级容器自采样；平坦底色场景启用 `staticSurface = true` 冻结底图以降低 GPU 开销；按采样背景亮度（`isDarkBackdrop`）而非仅全局主题决定材质明暗。
  - `DetailActionBar` / `SwipeRevealRows`：使用 `CouiFloatingRenderer.pair()` 与 `Modifier.couiFloatingPair` 实现双主体粘滞分离/融合及独立轮廓阴影。
  - `LabeledFloatingToolbar`：基于 `CouiFloatingToolbarDefaults` 与 `couiFloatingSurface` 扩展带文本标签的阅读器悬浮底栏。
  - `PrimaryButton` / `SecondaryButton`、`ArtworkCard`、`WorkRow`、`UserCard`、`ExpandableText`、`IntroCard`、`LinkedWorksSection`、`SeriesSection`：全应用复用的通用视觉结构，保持一致的内边距与圆角比例。
- **弹层与反馈**：`Dialog` / `LoadingDialog` / `BottomSheet` 均通过 `visible` 参数保持常驻组合以保留进出场动画，禁止使用 `if (visible)` 强行卸载。`Menu` 配合 `ProvideCouiMenuBackdrop(isolateContent = false)` 使用。点按反馈统一接入 `couiButtonFeedback` 与系统标准触感常数。
- **滚动与列表**：普通 `Column` 使用 `couiVerticalScroll`；`LazyColumn` / `LazyVerticalStaggeredGrid` 传入 `overscrollEffect = rememberCouiOverscrollEffect()`，不额外嵌套 `couiVerticalScroll`。

### 3.2 禁止事项

1. **禁止引入 Material 3**：严禁出现 `androidx.compose.material3`、`MaterialTheme` 或 `coui-material3`。
2. **禁止 `Coui*` 命名越界**：项目自有类、函数与文件严禁以 `Coui` 开头（`Coui*` 仅限库本身 API）。
3. **禁止违反采样隔离**：不得将需要采样背景的组件（如 `ChipTabRow`、`SearchBar`、`GlowSurface`）置于非独立源的正文内部并自采样。
4. **禁止覆盖库渲染参数**：不手写模糊半径、阴影偏移或轮廓算法参数去替代组件 Defaults；例外仅限于设计层已收口的统一封装。
5. **禁止独立构建网络/图片客户端**：`:app` 层一律复用 `PixivApi.client` 与统一的 Coil `ImageLoader`，确保请求头、主机白名单与缓存策略一致。
6. **禁止丢失瞬态以外的配置状态**：跨屏幕旋转或进程重建必须恢复的关键 UI 状态（搜索词、当前 Tab、分页、阅读位置等）须交由 `rememberSaveable` 或 ViewModel 管理。

---

## 4. 导航与转场模型

应用导航完全遵循系统原生任务栈与 COUI-Kit 示例模型，不自绘页面级过渡动画：

- **三栏主外壳（`MainActivity`）**：包含「首页」「搜索」「我的」三个根视图，通过状态切换并使用 `SaveableStateHolder` 保留各栏输入与滚动状态；`NavigationBar` 不展示左侧附加按钮。
- **二级页面（`PageActivity` 与独立入口 Activity）**：所有详情、浏览、下载管理、阅读与设置子页均以同任务栈标准 `Activity` 启动、`finish()` 退出，返回栈交由系统维护。
- **预测性返回**：`AndroidManifest.xml` 开启 `enableOnBackInvokedCallback="true"`，应用不覆盖 `windowAnimationStyle`，不使用自定义 `AnimatedContent` 替代系统转场，将窗口动画与预测性返回完整交由系统与 ROM 处理。
- **页面内分段切换**：页内维度的分段过滤（如首页推荐/排行榜/关注、历史/收藏分类）使用 `SlideSwitcher` / `SegmentedControl` / `HorizontalPager`，与跨页导航解耦。

---

## 5. 主要页面设计准则

- **首页 / 排行榜 / 关注新作**：顶栏集成应用标识与栏目切换 `SegmentedControl`，第二行浮动作品分类控件（随向下滚动优雅折叠收起，回顶恢复）；「全部」流采用混合编排，12 组「栏目 × 分类」组合独立保持滚动偏移；底部提供静默新内容刷新提示条，未登录时降级展示公开发现流并引导登录。
- **搜索与结果页**：常驻浮动搜索框支持 300ms 防抖、数字 PID 直达、Pixiv 链接解析、历史记录清理及热门标签快捷跳转；结果页支持插画/漫画/小说/作者多维展示，横屏与竖屏分别适配顶栏或底部浮动切换栏；列表右下角展示作品类型/页数/字数角标，左上角按过滤策略显示状态标签（模糊态居中提示）。
- **插画 / 漫画详情 & 大图查看器**：详情页封面避让状态栏与顶栏；底部 `DetailActionBar` 左侧集成下载/收藏/浏览器打开，右侧主按钮随滚动位置平滑在「查看大图」与「回顶」间粘滞切换。大图查看器支持纵向无缝浏览与左右翻页切换；纵向模式点击图片进入单图查看模式，支持多阶段双击缩放与双指自由缩放（缩放期间锁定外层翻页/滚动，加载指示器保持居中且不随底图放大），顶部控制栏采用渐进模糊并随底色切换材质。
- **小说详情 & 阅读器**：小说详情页顶部标题随页面上滑渐进吸顶，正文展示两段数据胶囊、简介展开卡、官方系列上下话连读及关联作品列表，底部主按钮直达阅读。阅读器全屏适配系统与纸面主题，支持滚动与基于 `TextMeasurer` 精确测算的分页阅读；底部悬浮工具栏提供目录/系列（支持同时存在时的分段切换、正倒序、序章/纯文本章节识别、当前章节定位、已读置灰、追更与批量下载）、中心段落书签（带摘要与浮动材质删除/标记按钮）、收藏、日夜切换及设定半高弹窗（字体、字号、字重、行距、段落边距、页面四周边距、首行缩进、音量键翻页）；右上角菜单按语种自动提供全文搜索、中文简繁转换、日语振假名显隐及详情/导出/分享功能。
- **作者 / 系列 / 历史 / 收藏**：作者页标题随滚动平顺过渡至顶栏，分类切换保持各自偏移；历史与收藏列表采用左滑显现操作的 `SwipeReveal` 行，支持快捷删除或公开/非公开切换。
- **登录 / 设置 / 我的 / 关于**：登录完全通过官方 `WebView` 完成并在验证后即时清理临时会话；设置页全面覆盖内容分级过滤、多级画质控制、下载路径（SAF/Download）与命名/分文件夹规则、界面语言（简中/繁中香港/English/日本語）、外观主题（跟随系统/浅色/深色）、轮廓光与惯用左手布局开关；「关于」页提供检查更新弹窗（支持四语更新日志解析与证书校验安装）、开源许可原文阅读与社区链接。

---

## 6. 质量与验收基线

每次合入或同步发布前须确认以下检查项通过：

| 检查维度 | 验收标准 |
| --- | --- |
| 依赖纯洁度 | `app/` 下无 `androidx.compose.material3` 与 `MaterialTheme` 引用；无多余非官方遥测或第三方追踪依赖 |
| 符号与命名 | 自有组件不以 `Coui` 开头；文档与注释仅使用规范术语，不留临时调试/设备或本机路径痕迹 |
| 视觉对比度与适老适配 | 亮/暗模式下正文对比度满足无障碍可读基准（≥ 4.5:1）；系统字号调至 `1.3×` 时无重叠与异常截断 |
| 状态与配置变更 | 旋转屏幕、切换深浅色、切换应用语言及进程重建后，关键导航与阅读/搜索状态完整保留 |
| 构建与测试验证 | `:data:testDebugUnitTest`、`:app:testDebugUnitTest`、`:app:lintRelease` 零阻断错误；`assembleRelease` 顺利产出签名包且无调试/诊断残余 |
