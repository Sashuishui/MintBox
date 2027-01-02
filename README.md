# 万象盒 MintBox

[![Release](https://img.shields.io/github/v/release/Sashuishui/MintBox?label=release)](https://github.com/Sashuishui/MintBox/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/Sashuishui/MintBox/total)](https://github.com/Sashuishui/MintBox/releases)
![Platform](https://img.shields.io/badge/Android-13%2B-3ddc84)
[![License](https://img.shields.io/badge/license-AGPL--3.0-blue)](./LICENSE)

一个纯本地运行的安卓工具应用：**记账 + 视频下载 + 媒体工坊 + 离线工具箱**。

> **官网（GitHub Pages）**：<https://sashuishui.github.io/MintBox/>
>
> **直接安装**：[下载最新版 APK](https://github.com/Sashuishui/MintBox/releases/latest)（Android 13 及以上，无需 root，无需登录）

- 目标平台：Android 16（API 36），最低 Android 13（API 33）
- 权限只有三个：`INTERNET`、`ACCESS_NETWORK_STATE`（下载与检查更新）、`REQUEST_INSTALL_PACKAGES`（自动更新时唤起系统安装器，系统仍会二次确认）
- 除下载功能外，其余功能**全部离线运行**，账本数据只存在本机 SQLite
- UI：Jetpack Compose + Material 3，遵循 Apple HIG 的扁平纯色风格；全应用使用矢量图标，不使用表情符号、渐变与发光

## 功能

### 记账
- 账户管理（现金 / 银行卡 / 电子钱包 / 信用卡，支持归档）
- 支出 / 收入 / 转账三类流水，分类网格、日期时间选择
- 月度统计、分类占比、预算进度；均收支卡片（圆环 + 曲线）支持日均 / 周均 / 月均 / 年均与收入 / 支出切换
- 账单搜索：先选时间范围（本月 / 近 3 月 / 今年 / 全部），再按备注、分类、账户、金额模糊匹配
- 账本导出 CSV（UTF-8 BOM，可直接用 Excel / WPS 打开）；导出格式也能原样导回来
- 日历视图（v2.2 新增）：记账首页按天显示收入（绿）与支出（红），可翻月，点某一天看当天合计
- 分类与账户支持拖动排序（v2.2 新增）：按住行右侧拖动柄上下拖动，松手即保存，记账页与首页按同一顺序显示

### 自定义分类（v1.3 新增）
- 支出 / 收入分类可以自由新增、改名、换图标（内置 56 个常用图标）
- 已经被流水用过的分类**不允许删除**，会提示「有 N 笔流水在用」，避免历史统计断掉
- 分类页显示每个分类被多少笔流水引用，一眼看出哪些能清理

### 外部账单导入（v1.3 新增）
- 支持薄荷记账等导出的 CSV / TSV 账单，编码自动识别（UTF-16LE/BE、UTF-8、GBK/GB18030）
- 列名兼容中英文别名（日期/类型/金额/分类/账户/付款/收款/备注/标签…），分隔符自动判定 Tab 还是逗号
- 支出、收入、转账三类都能转成 App 的模型；转账按「付款账户 → 收款账户」建档
- 遇到不存在的分类和账户**自动创建**（按名字猜图标和账户类型），导入后可去分类页改名
- **去重靠指纹**（时间 + 类型 + 金额 + 收付账户 + 备注），同一份文件再导一次全部跳过；同一分钟两笔一模一样的账也能各留一份
- 导入前有预览：多少笔可导、多少笔重复、时间范围、按月分布、将新建哪些分类和账户
- 整个导入在一个数据库事务里完成，中途失败不会写半份数据

### 视频下载
- 视频解析采用云析（YunX）方案：抖音、哔哩哔哩（含分 P）、快手、小红书、微博、AcFun、Pixiv、微信公众号，以及 m3u8、直链与国内外主流网页视频
- 全平台搜索：默认全网聚合，跨源轮询混排去重，每页 5 条可翻页，每条结果标注来源平台
- 可选下载视频 / 音频 / 图文，可选画质与音质
- B 站 DASH 的分离音视频**自动无损合并**成一个 mp4（`MediaExtractor` + `MediaMuxer` 搬轨道，不转码）
- 抖音图文可选去水印、勾选要保存的图片
- 文件名格式：`日期-标题-画质.mp4`
- 保存位置：视频 → `Movies/万象盒`，音频 → `Music/万象盒`，图片 → `Pictures/万象盒`（走 MediaStore，**不需要任何存储权限**）

### 媒体工坊（v1.1 新增）
- **音视频分离**：任意视频拆成「纯视频轨」和「纯音频轨」两个文件，零转码
- **视频换容器**：MP4 / M4V / 3GP / WebM 互转，只重新封装
- **音频互转**：输出 M4A(AAC) / OGG(Opus) / WAV / AAC 裸流
- **图片互转**：JPG / PNG / WEBP
- **文档转换**：图片 → PDF、文本 → PDF、PDF → 图片（可指定页码与清晰度）

### 工具箱
二维码生成与相册识别、单位换算（长度/重量/面积/存储/温度 + 2/8/10/16 进制换算含运算步骤）、日期计算、文本工具、房贷、油耗、BMI、抽签骰子。

### 外观与设置（v2.2 新增）
- 「我的 → 设置」：外观模式（浅色 / 深色 / 跟随系统）、主题风格（浅水蓝、马尔斯绿、莫兰迪粉、琥珀橙、雾紫）、字号大小（小 / 标准 / 大 / 特大）
- 改动即时生效并记在本机；「恢复默认外观」一键还原
- 记账首页的日历视图卡片可在设置里开关

### 自动更新（v1.2 新增）
- 启动时静默检查一次 `releases/latest`（12 小时内不重复查，失败静默，不影响使用）
- 有新版本时，「我的」页出现「有新版本」标记，底部「我的」标签带小圆点
- 用户点击后才下载 APK（带进度），下载完交给系统安装器；可以「稍后」或「跳过此版本」
- 更新包与本机签名一致才能覆盖安装，账本数据不受影响
- 数据库升级只做「加列」不做重建（v1 → v2 只给流水表加 `import_hash`），老账本原样保留

接口只用 GitHub 公开的 Releases API，不携带任何用户信息，也不上传任何数据。

## 能力边界（平台限制，非缺陷）

| 项 | 说明 |
|---|---|
| 视频格式 | 只能无损换容器（MP4 / M4V / 3GP / WebM）。AVI / MKV / MOV / FLV 需要转码，本工程未内置 FFmpeg |
| 音频编码 | 输出 M4A / OGG / WAV / AAC。Android 平台没有 MP3 编码器，MP3 只能作为输入 |
| 文档 | 图片→PDF、文本→PDF、PDF→图片可用；Word / Excel / PPT → PDF 需要 Office 引擎，未实现 |
| 平台解析 | B 站 / 抖音解析依赖对方公开页面结构，随时可能失效 |

## 构建

环境要求：

- JDK 21（AGP 8.13 不支持 JDK 25）
- Android SDK Platform 36、Build-Tools 36.0.0、Platform-Tools
- Gradle 8.14.x

```bash
export JAVA_HOME=/path/to/jdk21
export ANDROID_HOME=/path/to/Android/sdk
./gradlew assembleDebug      # 调试包
./gradlew assembleRelease    # 正式包（需自备签名，见下）
```

### 关于签名

仓库**不包含任何签名文件**。`app/build.gradle.kts` 会在存在 `keystore.properties` 时自动启用 release 签名，该文件格式：

```properties
storeFile=/absolute/path/to/your.jks
storePassword=******
keyAlias=your_alias
keyPassword=******
```

没有该文件时 `assembleRelease` 产出的是未签名包，需要自己用 `apksigner` 签名。

### 自动构建（GitHub Actions）

`.github/workflows/release.yml` 在**推送 `v*` tag** 时自动构建签名 APK 并挂到对应 Release，也可以在 Actions 页面手动填 tag 重跑。

签名库不进仓库，放在仓库的加密 Secrets 里：

| Secret | 内容 |
|---|---|
| `KEYSTORE_BASE64` | `base64 -i your.jks \| pbcopy` 的产物（GitHub 上不可见，只有 Actions 能读） |
| `KEYSTORE_PASSWORD` | storePassword |
| `KEY_ALIAS` | keyAlias |
| `KEY_PASSWORD` | keyPassword |

```bash
gh secret set KEYSTORE_BASE64 < <(base64 -i 盒记签名.jks)
gh secret set KEYSTORE_PASSWORD --body '……'
gh secret set KEY_ALIAS --body 'heji'
gh secret set KEY_PASSWORD --body '……'
```

发布新版本的完整流程：改 `versionCode` / `versionName` → 提交 → `git tag v1.2.1 && git push origin v1.2.1` → Actions 自动出包。

### 落地页

`docs/` 是 GitHub Pages 的静态页（`main` 分支 `/docs`），首页会自动读取 `releases/latest` 显示版本号与下载按钮。改文案直接改 `docs/index.html`。

## 技术栈

Kotlin 2.2 · AGP 8.13 · Jetpack Compose（BOM 2026.06）· Material 3 · 原生 `SQLiteOpenHelper`（不用 Room/KSP）· OkHttp 4.12 · ZXing 3.5 · MediaExtractor / MediaMuxer / MediaCodec / PdfDocument / PdfRenderer

## 目录结构

```
app/src/main/java/com/mintbox/app/
├── core/        工具函数（日期、金额、文件名）
├── data/        SQLite 表结构与仓库层
├── download/    下载队列、音视频合并、媒体库写入、书源与图书检索
│   └── video/   多平台视频/图集解析（移植自 YunX，AGPL-3.0）
├── media/       音视频分离、换容器、音频转码、图片转换、PDF 处理
├── update/      自动更新（GitHub Releases 检查、下载、唤起系统安装器）
└── ui/          Compose 界面（记账 / 下载 / 工具 / 我的）
```

## 隐私

- 记账数据：本机 SQLite（`mintbox.db`），不上传、不联网同步
- 下载与解析：仅请求目标平台公开接口
- 无第三方统计、无广告、无账号体系、无云端

## 免责声明

1. 本应用全部功能均在本机运行。除下载功能需联网获取公开链接外，开发者不收集、不上传、不共享任何用户数据。
2. 视频 / 图文下载仅用于个人已合法获得访问权限内容的本地离线备份。请自行遵守各平台用户协议与《中华人民共和国著作权法》等法律法规，不得用于二次传播、商业使用、付费内容规避或其他侵权场景。
3. 解析能力依赖第三方平台公开页面结构，可能随时失效，不构成任何可用性承诺。
4. 使用本应用产生的一切后果由使用者自行承担，开发者不承担任何直接或间接责任。
5. 若权利人认为本仓库存在侵权内容，请联系作者，核实后及时处理。

## 许可与致谢

本仓库以 **GNU Affero General Public License v3.0（AGPL-3.0）** 发布，完整条款见 [LICENSE](./LICENSE)。

- 视频 / 图集解析模块（`app/src/main/java/com/mintbox/app/download/video/`）移植自开源项目 [云析 YunX](https://github.com/CYQawa/YunX)（Copyright © 2026 CYQawa，AGPL-3.0），仅移植视频解析部分，未使用其网盘解析与下载实现；各文件保留原始版权头。
- 界面图标使用 [Material Icons](https://fonts.google.com/icons)（Apache-2.0）。
- 其余依赖：Jetpack Compose / Material 3 / OkHttp / ZXing 等，均为 Apache-2.0 或 MIT 许可。

## 版权

© 2026 小庄　本项目按 AGPL-3.0 授权发布，仅供个人学习、研究与交流使用，无任何商业行为。
