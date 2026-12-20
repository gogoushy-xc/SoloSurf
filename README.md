<div align="center">

# 独映 · SoloSurf

**免服务端直连本机与家庭 NAS（SMB）的 Android 单手观影与漫画阅读器**

[![Release](https://img.shields.io/github/v/release/gogoushy-xc/SoloSurf?style=flat-square&color=111827)](https://github.com/gogoushy-xc/SoloSurf/releases/latest)
[![Platform](https://img.shields.io/badge/Platform-Android%207.0%2B-3DDC84?style=flat-square)](#下载与安装)
[![Stack](https://img.shields.io/badge/Built%20with-Kotlin%20%C2%B7%20Jetpack%20Compose%20%C2%B7%20ExoPlayer-24292F?style=flat-square)](#从源码构建)
[![License](https://img.shields.io/badge/License-MIT-16A34A?style=flat-square)](LICENSE)

[下载最新 APK](https://github.com/gogoushy-xc/SoloSurf/releases/latest) · [功能特性](#功能特性) · [界面预览](#界面预览) · [从源码构建](#从源码构建)

</div>

---

**独映（SoloSurf）** 是一款原生 Android 影音与漫画阅读器，基于 **Kotlin + Jetpack Compose + Media3 ExoPlayer** 构建。无需在家庭 NAS 部署任何服务端或刮削任务，通过 SMB2/3 直接按目录浏览并播放高清视频、图集与压缩包漫画，围绕大屏手机单手体验设计。

## 界面预览

<p align="center">
  <img src="docs/screenshots/library.png" alt="独映片库首页" width="31%" />
  &nbsp;
  <img src="docs/screenshots/browser.png" alt="独映单手目录浏览器" width="31%" />
  &nbsp;
  <img src="docs/screenshots/playback-settings.png" alt="独映播放与手势设置" width="31%" />
</p>
<p align="center">
  <sub>本机与 NAS 片库入口 · 单手目录浏览 · 播放与触屏手势设置</sub>
</p>

## 功能特性

### 直连 NAS 与机械盘友好设计
- **免服务端 SMB2/3 直连**：添加局域网 SMB 共享即可按原目录结构浏览，浏览与播放过程不向 NAS 写入缓存或刮削文件；仅在用户主动确认删除时执行操作，并内置路径边界校验防止越界误删。
- **低 I/O 缩略图与 HDR 识别**：不在浏览目录时批量探测远程视频文件头，而是结合缩略图采样与真实播放轨道信息回写本地缓存，减少对 NAS 机械盘的随机读压力。
- **压缩包免解压看漫画**：内置 `libarchive` 与 `jsoup`，支持流式直读 **ZIP / CBZ / 7z / RAR5 / EPUB**，无需解压占用手机空间；支持条漫无缝竖排与单/双页翻页，并按单本记忆阅读方向。

### 单一播放器引擎与格式兼容
- **无缝多形态切换**：全局共享单一 `ExoPlayer` 实例，全屏播放、上下滑信息流（Feed）与悬浮小窗切换时直接衔接进度，不黑屏重载。
- **HDR 与软解兜底**：HDR10 / HLG / Dolby Vision 片源自动切 `SurfaceView` 直通输出；集成 Jellyfin `media3-ffmpeg-decoder`，补齐 MPEG-2 视频与 AC-3 / E-AC-3 / DTS / MP2 音轨解码支持。

### 单手交互与主题系统
- **高频操作沉底**：目录页的返回、搜索、排序、媒体筛选与视图切换集中于底部拇指区；首页与片库各自保留独立返回栈，切换不丢失位置。
- **防误触播放手势**：支持双击缩放（与暂停区分）、长按边缘临时倍速松手恢复、左右半屏滑动调节亮度与音量。
- **双层视觉架构**：默认采用午夜影院暗房主题，同时提供 3 套浅色外壳（瓷白钴蓝 / 浅灰松青 / 钛灰朱砂）自由切换；进入播放与漫画阅读界面自动切入纯黑观影舞台。

## 下载与安装

1. 前往 [Releases 页面](https://github.com/gogoushy-xc/SoloSurf/releases/latest) 下载最新的 `SoloSurf-v*-android-release.apk`。
2. 在 Android 设备上直接安装（可使用同页面的 `SoloSurf-SHA256SUMS.txt` 校验文件完整性）。

> 系统要求：Android 7.0（API 24）及以上。

## 从源码构建

### 环境依赖
- JDK 21、Android SDK（`compileSdk = 37`，`minSdk = 24`）
- Gradle 9.x（可通过本机 Gradle 或 Android Studio 打开项目）

### 编译与测试

在根目录创建 `local.properties` 配置 `sdk.dir` 后执行：

```powershell
# 运行 JVM 单元测试
gradle :app:testDebugUnitTest --no-daemon

# 构建 Release APK（未配置正式签名时自动回退为 Debug 签名便于本地安装）
gradle :app:assembleRelease --no-daemon
```

> 如需使用自有正式签名构建，可通过环境变量 `YORU_KEYSTORE_PROPS` 指向本地 `keystore.properties` 文件。

## 项目结构

```text
app/src/main/java/com/xichen/yoru/
├── data/               本机与 SMB2/3 数据源、删除路径校验、缩略图与 HDR 缓存、压缩包流式解析
├── player/             全局单一 ExoPlayer 引擎、FFmpeg 软解装配、播放控制与进度记忆
├── ui/                 首页、片库、单手目录浏览器、播放器与小窗、视频流、漫画阅读器、设置
└── util/               HDR 格式与降级判定规则
app/src/test/           JVM 单元测试
docs/screenshots/       界面预览截图
```

## 开源协议

本项目基于 [MIT License](LICENSE) 开源。
