# 绘光 · Hikari

一款基于原生 Jetpack Compose 与 [COUI-Kit](https://github.com/ItosEO/COUI-Kit)（`17.0.1`）构建的第三方 Pixiv Android 客户端。全应用遵循纯 COUI 视觉与交互规范，不依赖 Material 3，提供插画、漫画、小说及 Pixivision 特辑的完整浏览、搜索、收藏、下载与离线阅读体验。

- **当前版本**：`0.3.3`
- **项目仓库**：[silorny/Hikari-Pixiv](https://github.com/silorny/Hikari-Pixiv)（MPL-2.0）
- **应用包名**：`moe.huiguang.pixiv`
- **支持系统**：Android 14 及以上（`minSdk = 34`，`compileSdk = 37.1`，`targetSdk = 37`）
- **UI 与构建基线**：Kotlin `2.4.20` + AGP `9.4.1` + Gradle `9.8.0` + Jetpack Compose BOM `2026.08.01`

---

## 功能概览

- **首页推荐流与内容过滤**：支持「推荐」「排行榜」「关注新作」三大分区、静默刷新与一键回顶，排行榜顶部集成 Pixivision 横向特辑区；未登录时提供精选标签兜底，按账号隔离本地离线首屏缓存（`HomeFeedCache`），并支持列表/大图画质分级与 R-18 / R-18G / AI 内容过滤策略。
- **搜索、多标签组合与外部链接**：支持插画 / 漫画 / 小说 / 作者四分区搜索与结果页行内搜索框，提供多标签气泡输入与包含/排除（`-`）切换、智能标签/作者/作品联想、热门排序、收藏数筛选（100+ 至 10000+）、AI 筛选与时间范围过滤（登录态可用）；支持长按划词「用绘光打开」及从外部直接接收 Pixiv / Pixivision / `pixiv.me` 短链接并可在设置「外链」分组统一管理。
- **插画 / 漫画详情与大图查看器**：支持多页浏览、标签跳转、作者详情与关注状态同步，支持点击用户与作者头像/背景封面进入全屏大图查看；全屏大图查看器支持纵向连续浏览与左右翻页切换、列表点击进入单图查看、多段双击缩放、双指缩放与原图保存；已下载作品支持在断网或进程重启后离线浏览详情与本地原图。
- **下载中心与归档管理**：在「设置 → 网络与存储 → 下载功能」中提供实时任务进度、网速、暂停/继续/重试/取消、系统「打开方式」、下载记录管理、自定义文件命名格式、自动分类文件夹规则与并发任务数配置。
- **小说详情、系列与沉浸式阅读器**：支持字数与阅读时长估算、官方系列上下话连读与章节目录、`[chapter:]` / `[newpage]` / `[[rb:]]` / 内嵌插图排版；底部浮动工具栏整合目录/系列切换、中心段落书签、收藏、日夜切换与设定半高弹窗，支持全文关键词搜索、中文简繁转换、日语振假名显隐、字号/字体/字重/行距/段落边距/页面四周边距/音量键翻页设置，以及滚动与精确分页双模式、进度自动保存与 TXT 全文导出。
- **个人域与偏好定制**：支持通过系统浏览器 / Chrome Custom Tabs 进行 Pixiv 官方 OAuth2 PKCE 授权（并支持授权回调链接与 Refresh Token 导入）、云端收藏同步与浏览历史管理；支持应用内实时切换语言（跟随系统 / 简体中文 / 繁體中文（香港） / English / 日本語）、主题外观（跟随系统 / 浅色 / 深色）、「视觉效果」轮廓光独立开关以及「惯用左手」悬浮操作栏适配；「关于」页提供 GitHub、Telegram 群组与频道、Discord 社区入口及四语版本更新说明。

---

## 隐私、安全与合规设计

- **启动隐私门禁**：首次启动须确认用户协议与隐私声明后才放行网络加载与后台通知轮询；拒绝则退出应用。
- **会话凭证加密与零备份**：通过系统浏览器 / Chrome Custom Tabs 完成 Pixiv 官方 OAuth2 授权，应用不读取或保存账号密码；OAuth2 访问令牌、刷新令牌、账号标识与兼容会话凭证均通过 `AndroidKeyStore`（AES-256-GCM）加密后存储在私有存储中，退出登录时同步清除本地加密凭证、通知基线、本地收藏与关注缓存、账号缓存及图片/更新缓存；关闭 `allowBackup` 与跨设备云端数据迁移（`dataExtractionRules`）。
- **网络域边界隔离与白名单校验**：Pixiv Web `Cookie` 严格限定仅发送至 `pixiv.net`、`www.pixiv.net` 与 `touch.pixiv.net`，OAuth 与 App 令牌仅发往对应 Pixiv 官方 HTTPS 端点（OAuth 禁用重定向并锁死官方域），跨站重定向或非目标主机时自动剥离 `Cookie`、`Authorization`、`Referer`、`Accept-Language`、`Origin` 与 `X-Csrf-Token`；外部链接、API 接口与媒体下载均实施官方主机白名单校验；「关于」页展示开发者公开资料、手动点击「检查更新」及后台开启版本更新通知时均使用无状态独立客户端（`AppUpdateService.publicHttp`）匿名只读访问 GitHub（`api.github.com` / `github.com` / `*.githubusercontent.com`），不携带 Pixiv `Referer`、Cookie 或语言/设备标识头；浏览历史、下载记录、已下载作品离线元数据及个人偏好仅保存在本机私有存储。
- **开源协议内置展示**：应用内「设置 → 关于 → 开放源代码许可」提供本项目（`Hikari`）及所有运行时第三方组件（含 `COUI-Kit`、`Lucide Icons`、`Compose Icons`、`AndroidX / Browser / Room / SQLite / WorkManager`、`AndroidX Navigation 3`、`JetBrains Compose Multiplatform / Multiplatform AndroidX` 等）的许可信息及协议原文（包括 `MPL-2.0`、`Apache-2.0`、`BSD-3-Clause`、`ISC`、`MIT` 与 `COUI-Kit NOTICE`），完整说明亦可见根目录 [`NOTICE`](NOTICE)。

---

## 环境与源码构建

### 环境要求

- **JDK**：17 及以上（构建前确保 `JAVA_HOME` 指向有效 JDK 17+ 安装目录）
- **Android SDK**：Platform 37、Build-Tools 36

### 调试构建与校验

在仓库根目录执行：

```powershell
$env:JAVA_HOME = "<path-to-jdk17>"

# 1. 运行单元测试
.\gradlew.bat :data:testDebugUnitTest :app:testDebugUnitTest

# 2. 运行 Release Android Lint 静态检查与 Debug 构建
.\gradlew.bat :app:lintRelease :app:assembleDebug
```

> 首次构建需要联网下载 Gradle 9.8.0、AGP 与依赖缓存；依赖缓存就绪后可附加 `--offline` 进行离线复现。

---

## Release 签名与正式包构建

`app/build.gradle.kts` 在 `release` 变体中默认开启 R8 代码压缩/混淆（`isMinifyEnabled = true`）与资源裁剪（`isShrinkResources = true`），并通过以下两种方式读取正式签名配置（均已在 [`.gitignore`](.gitignore) 中忽略，不会提交到 Git）：

### 方式一：通过 `signing.properties`（推荐用于本地发布）

1. 使用 JDK 自带的 `keytool` 生成签名密钥库：

```powershell
New-Item -ItemType Directory -Force -Path "signing" | Out-Null
keytool -genkeypair `
  -v `
  -storetype PKCS12 `
  -keystore "signing\huiguang-release.jks" `
  -alias huiguang `
  -keyalg RSA `
  -keysize 2048 `
  -validity 10000
```

2. 复制 [`signing.properties.example`](signing.properties.example) 为根目录 `signing.properties`，并填入密钥路径与密码（Windows 路径请使用正斜杠 `/`）：

```properties
KEYSTORE_FILE=signing/huiguang-release.jks
KEYSTORE_PASSWORD=<your-keystore-password>
KEYSTORE_ALIAS=huiguang
KEYSTORE_ALIAS_PASSWORD=<your-key-password>
```

### 方式二：通过环境变量（适合 CI 环境）

设置以下四个环境变量后直接执行构建即可（环境变量优先级高于 `signing.properties`）：
- `KEYSTORE_FILE`
- `KEYSTORE_PASSWORD`
- `KEYSTORE_ALIAS`
- `KEYSTORE_ALIAS_PASSWORD`

### 生成正式 APK

```powershell
$env:JAVA_HOME = "<path-to-jdk17>"
.\gradlew.bat :app:assembleRelease
```

输出位置：
- 已签名正式安装包：`app/build/outputs/apk/release/app-release.apk`（未配置签名时将产出未签名包 `app-release-unsigned.apk`，不会回退到调试签名）
- R8 混淆映射文件：`app/build/outputs/mapping/release/mapping.txt`

---

## 工程结构

```text
Hikari-Pixiv/
├── app/                         # 应用壳层、Compose 设计层与各功能页面（:app）
│   ├── src/main/assets/licenses # 内置开源协议与 COUI-Kit NOTICE 原文
│   ├── src/main/java/moe/huiguang/pixiv/
│   │   ├── design/              # COUI 适配封装、GlowSurface 等设计层组件
│   │   ├── nav/                 # Activity 路由、外部链接与划词打开入口
│   │   └── ui/                  # 首页 / 搜索 / 详情 / 查看器 / 下载 / 阅读器 / 个人域 / 设置 / 关于
│   └── proguard-rules.pro       # Release R8 混淆保留与日志裁剪规则
├── data/                        # 网络客户端、解析器、下载队列与本地加密/缓存存储（:data）
├── docs/
│   ├── design-contract.md       # 视觉基线与组件设计契约
│   └── data-layer.md            # 数据层接口说明与测试清单
├── LICENSE                      # Mozilla Public License 2.0 项目级开源协议
├── NOTICE                       # 版权声明、免责声明与第三方开源组件清单
├── signing.properties.example   # 本地 Release 签名配置模板
└── app/build.gradle.kts         # 应用版本、R8 优化与签名加载配置
```

---

## 许可与免责声明

- 本项目自有源代码基于 [Mozilla Public License 2.0（MPL-2.0）](LICENSE) 开源发布；依据 MPL-2.0 第 3.2(a) 条，对应版本源代码可通过上述官方仓库获取。
- 本项目为非官方第三方 Pixiv 客户端，仅供个人学习与技术研究使用，使用前请确认并遵守 Pixiv 社区服务条款。
- 本应用界面基于 [COUI-Kit](https://github.com/ItosEO/COUI-Kit)（MPL-2.0）构建，相关第三方组件的版权、许可协议与上游声明见 [`NOTICE`](NOTICE) 及 [`app/src/main/assets/licenses/`](app/src/main/assets/licenses/)。
