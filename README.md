# 盒记 MintNote

[![Release](https://img.shields.io/github/v/release/Sashuishui/MintBox?label=release)](https://github.com/Sashuishui/MintBox/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/Sashuishui/MintBox/total)](https://github.com/Sashuishui/MintBox/releases)
![Platform](https://img.shields.io/badge/Android-13%2B-3ddc84)

一个纯本地运行的安卓工具应用：**记账 + 视频下载 + 媒体工坊 + 离线工具箱**。

> **直接安装**：[下载最新版 APK](https://github.com/Sashuishui/MintBox/releases/latest)（Android 13 及以上，无需 root，无需登录）

- 目标平台：Android 16（API 36），最低 Android 13（API 33）
- 权限只有两个：`INTERNET`、`ACCESS_NETWORK_STATE`（仅下载功能使用）
- 除下载功能外，其余功能**全部离线运行**，账本数据只存在本机 SQLite
- UI：Jetpack Compose + Material 3，薄荷绿白配色

## 功能

### 记账
- 账户管理（现金 / 银行卡 / 电子钱包 / 信用卡，支持归档）
- 支出 / 收入 / 转账三类流水，分类网格、日期时间选择
- 月度统计、分类占比、每日柱状图、预算进度
- 账单搜索：先选时间范围（本月 / 近 3 月 / 今年 / 全部），再按备注、分类、账户、金额模糊匹配
- 账本导出 CSV（UTF-8 BOM，可直接用 Excel / WPS 打开）

### 视频下载
- 支持 B 站（含分 P）、抖音（视频与图文）、m3u8、直链
- 可选下载视频 / 音频 / 图文，可选画质与音质
- B 站 DASH 的分离音视频**自动无损合并**成一个 mp4（`MediaExtractor` + `MediaMuxer` 搬轨道，不转码）
- 抖音图文可选去水印、勾选要保存的图片
- 文件名格式：`日期-标题-画质.mp4`
- 保存位置：视频 → `Movies/盒记`，音频 → `Music/盒记`，图片 → `Pictures/盒记`（走 MediaStore，**不需要任何存储权限**）

### 媒体工坊（v1.1 新增）
- **音视频分离**：任意视频拆成「纯视频轨」和「纯音频轨」两个文件，零转码
- **视频换容器**：MP4 / M4V / 3GP / WebM 互转，只重新封装
- **音频互转**：输出 M4A(AAC) / OGG(Opus) / WAV / AAC 裸流
- **图片互转**：JPG / PNG / WEBP
- **文档转换**：图片 → PDF、文本 → PDF、PDF → 图片（可指定页码与清晰度）

### 工具箱
二维码生成与相册识别、单位换算（长度/重量/面积/存储/温度 + 2/8/10/16 进制换算含运算步骤）、日期计算、文本工具、房贷、油耗、BMI、抽签骰子。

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

## 技术栈

Kotlin 2.2 · AGP 8.13 · Jetpack Compose（BOM 2026.06）· Material 3 · 原生 `SQLiteOpenHelper`（不用 Room/KSP）· OkHttp 4.12 · ZXing 3.5 · MediaExtractor / MediaMuxer / MediaCodec / PdfDocument / PdfRenderer

## 目录结构

```
app/src/main/java/com/mintbox/app/
├── core/        工具函数（日期、金额、文件名）
├── data/        SQLite 表结构与仓库层
├── download/    B站/抖音解析、下载队列、音视频合并、媒体库写入
├── media/       音视频分离、换容器、音频转码、图片转换、PDF 处理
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

## 版权

© 2026 小庄　保留所有权利。仅供个人学习、研究与交流使用，无任何商业行为。
