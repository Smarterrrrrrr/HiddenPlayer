# 隐曜 · HiddenPlayer

<p align="center">
  <img src="assets/icon.png" alt="隐曜" width="112">
</p>

<p align="center">
  <a href="https://github.com/Smarterrrrrrr/HiddenPlayer/releases"><img src="https://img.shields.io/github/v/release/Smarterrrrrrr/HiddenPlayer" alt="Release"></a>
  <a href="app/build.gradle.kts"><img src="https://img.shields.io/badge/Android-11%2B-3DDC84?logo=android&amp;logoColor=white" alt="Android 11+"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-blue" alt="GPL-3.0"></a>
</p>

[English](README.en.md)

一个开源、免费、**完全离线**的 Android 隐藏文件夹媒体浏览器与播放器。

名字取自范仲淹《岳阳楼记》——「日星隐曜，山岳潜形」：把最亮眼的东西藏起来，只给知道入口的人看。

应用只读取你指定的、以 `.` 开头的隐藏文件夹（含子文件夹），把里面的**图片、Live 图（动态照片）和视频**收进同一个网格，用上下滑动的方式连续浏览和播放。它没有申请网络权限，不联网、不需要账号、不上传任何文件。

<p align="center">
  <a href="https://github.com/Smarterrrrrrr/HiddenPlayer/releases/latest"><img src="https://img.shields.io/badge/%E4%B8%8B%E8%BD%BD%E6%9C%80%E6%96%B0%E7%89%88-v0.3.1-2F81F7?style=for-the-badge&amp;logo=github&amp;logoColor=white" alt="下载最新版"></a>
</p>

## 功能

### 浏览与筛选

- **直读隐藏文件夹**：通过「所有文件访问」权限直接扫描以 `.` 开头的文件夹及其子文件夹，MediaStore 索引不到的隐藏目录也能正常浏览。
- **混合网格**：图片、Live 图和视频按日期分组显示，也可以切换为平铺；每一项都带类型标记、已看 / 收藏状态与文件大小。
- **两行筛选**：状态（全部 / 未看 / 已看 / 收藏）与类型（全部类型 / 图片 / Live / 视频）可以自由叠加，每个标签实时显示数量。
- **排序与乱序**：支持按日期（新→旧 / 旧→新）、大小、名称排序，也可以开启「乱序」随机浏览，随时重新洗牌。
- **搜索**：按文件名实时筛选。
- **侧边快速拖动条**：在网格右侧拖动即可快速定位，气泡会显示所在日期分组或「序号 / 总数」；内容不足一屏时自动隐藏。
- **回到顶部**：进入相册或切回「全部」筛选时自动回到最上方。
- **多选管理**：长按进入多选，可批量收藏 / 取消收藏、移入回收站、移入或移回收藏文件夹。
- **收藏文件夹**：可以指定一个真实存在的隐藏目录作为收藏夹，里面的媒体自动视为已收藏；开启「收藏时自动移动文件」后，点收藏即把文件移入其中。

### 播放

- **竖屏信息流**：上下滑动连续浏览图片、Live 图和视频，相邻页面提前预加载，切换不等待。
- **不记播放位置**：视频每次都从头播放，也不记忆上次浏览到哪里。
- **图片缩放**：支持双击 / 双指缩放（最高 5 倍），放大期间不会误触翻页。
- **横竖屏切换**：播放页底部可一键在竖屏与横屏之间切换。
- **自动连播**：在主界面顶栏开启。图片停留时间可在设置中调为 1～20 秒（默认 3 秒），视频和 Live 图播完一轮后自动下滑；手动暂停、放大图片或正在滑动时不会触发，到最后一项停住。
- **Live 图播放方式**：自动播放一次 / 循环播放 / 仅显示封面、点击播放，三选一。
- **底部操作栏**：标记已看 / 未看、收藏、竖屏 / 横屏、移动到收藏文件夹、移入回收站。
- **画面文字颜色**：底部的文件名与扩展名可分别设置颜色。

### 隐私与安全

- **应用锁**：九宫格图案解锁（至少 4 个点，加盐 SHA-256 存储），可叠加指纹解锁；开启期间禁止截屏，最近任务中不显示画面。
- **应用内回收站**：删除的文件先进入回收站，可恢复或永久清空。
- **备份与恢复**：在当前隐藏文件夹内导出 / 读取 `.hiddenplayer_backup_*.json`，包含收藏、观看记录、颜色与各项设置（不含应用锁图案）。

### 外观

- 19 种主题强调色，背景、卡片、按钮和图标会整体跟随变化。
- 自适应启动图标「月牙 · 日冕」，并提供 Android 13+ 的单色主题图标。

### 性能

- 缩略图内存 / 磁盘两级缓存，快速滚动时延迟生成。
- 观看记录使用独立追加日志（`watch_records.txt`），由单写线程按序落盘；冷启动读取与旧数据迁移全部放在 IO 线程。
- 播放器双档缓冲（当前页 40 MB / 预加载 12 MB），离开的页面错峰缩容。
- Release 构建开启 R8 混淆与资源压缩，APK 约 4.3 MB。

## 下载

前往 [Releases](https://github.com/Smarterrrrrrr/HiddenPlayer/releases/latest) 下载最新 APK（当前 v0.3.1）。

- 系统要求：Android 11 及以上（minSdk 30）。
- Release 包与历史版本使用同一签名，可直接覆盖安装；若手机上装的是其他签名版本，请先卸载旧版。

## 使用

1. 安装并打开「隐曜」，按提示授予「所有文件访问」权限（读取以 `.` 开头的隐藏文件夹所必需）。
2. 选择一个隐藏文件夹作为媒体目录。
3. 在网格中浏览、筛选、搜索；点击任意一项进入播放页，上下滑动连续切换。
4. 主界面顶栏的播放按钮控制「自动连播」，图片停留时长、Live 图播放方式、主题颜色、应用锁等都在「设置」中。

## 权限与隐私

| 权限 | 用途 |
|---|---|
| `MANAGE_EXTERNAL_STORAGE`（所有文件访问） | 读取以 `.` 开头的隐藏文件夹及其子文件夹中的媒体文件。MediaStore 不会索引这类目录，只能直接访问文件系统。 |

- 应用**未申请** `INTERNET` 权限，没有任何联网能力。
- 应用锁图案、观看记录、收藏与设置都只保存在本机。
- 备份文件写入你选择的隐藏文件夹，不会上传到任何地方。

## 构建

需要 JDK 17 与 Android SDK 36：

```sh
./gradlew :app:assembleDebug
# 或 Release（R8 混淆 + 资源压缩，约 4.3 MB）
./gradlew :app:assembleRelease
```

Windows 使用 `gradlew.bat`。APK 输出至 `app/build/outputs/apk/`。

Release 构建当前复用 debug 签名（见 `app/build.gradle.kts`），方便自用或从旧版本直接覆盖安装；如需公开分发请换成自己的正式签名。

技术栈：Kotlin 2.1、Jetpack Compose（Material 3）、Media3 ExoPlayer 1.6、Coil 2.7、AGP 8.10 / Gradle 8.11，minSdk 30 / targetSdk 36。

## 目录结构

```
app/src/main/java/com/log/hiddenplayer/
├── data/   扫描、缓存、存储、观看记录、Live 图解析
├── ui/     相册、播放流、设置、锁屏、回收站等 Compose 界面
└── util/   缩略图缓存、尺寸与格式化工具
```

## 许可

[GPL-3.0](LICENSE)。仅供学习与合法个人使用，请尊重版权与隐私。
