# 独映 · SoloSurf

一个直接连手机存储和家庭 SMB/NAS 的 Android 原生看片与漫画阅读器（Kotlin + Jetpack Compose + Media3 ExoPlayer）。

在手机上看家里 NAS 里的电影、录屏、图集和漫画压缩包，常见工具各有一半短板：通用文件管理器浏览大图集卡、播放器手势简陋；Plex / Emby / Jellyfin 又要在 NAS 端部署服务端和刮削元数据，对散装目录和压缩包漫画反而很重。**独映（SoloSurf）**不需要任何服务端，直接按目录浏览，专注把「直连 NAS 不拖垮机械盘、单手顺手、视频和漫画统一体验」做好。

<p align="center">
  <img src="docs/screenshots/library.png" alt="SoloSurf 片库首页" width="31%" />
  &nbsp;
  <img src="docs/screenshots/browser.png" alt="SoloSurf 单手目录浏览器" width="31%" />
  &nbsp;
  <img src="docs/screenshots/playback-settings.png" alt="SoloSurf 播放与手势设置" width="31%" />
</p>
<p align="center">
  <sub>夜间深色主题实机截图：片库入口（本机 + NAS）、单手目录浏览、播放与触屏手势设置（当前代码已新增 3 套浅色外壳主题，播放与阅读界面保持深色背景）</sub>
</p>

---

## 主要功能与设计取舍

### 1. 直连 NAS，尽量不折腾机械盘
- **浏览与播放零写回**：通过 SMB2/3 直连家庭 NAS，浏览和播放过程不往 NAS 写缓存或刮削文件；仅在用户主动触发删除时执行删除，并经过基础路径校验（`data/DeleteSafety.kt`）防止空路径或越界路径误操作。
- **不为了 HDR 标签额外扫盘**：目录列表里的 HDR 标记不会对远程视频做批量文件头探测，而是在生成缩略图时顺手采样色域信息，真实播放读到轨道参数后再回写本地缓存，避免机械硬盘被并发随机读拖慢。
- **压缩包免解压直接看漫画**：集成 `libarchive` 与 `jsoup`，支持流式读取 ZIP / CBZ / 7z / RAR5 / EPUB，不用先解压占满手机存储，支持条漫无缝竖排和单/双页翻页，并按单本记忆阅读方向。

### 2. 单一播放器实例与格式兜底
- **多形态切换不重新缓冲**：全应用共用同一个 `ExoPlayer` 实例，在全屏播放、上下滑视频流（Feed）和悬浮小窗之间切换时直接衔接进度，不黑屏重载。
- **音视频轨软解兜底**：集成 Jellyfin `media3-ffmpeg-decoder`，补齐广电录制 TS 等常见文件中的 MPEG-2 视频与 AC-3 / E-AC-3 / DTS / MP2 音轨播放；HDR10 / HLG / Dolby Vision 片源自动切 `SurfaceView` 直通，并在控制栏唤出时将顶部 HDR 状态角标自动收进顶栏避免重叠。

### 3. 围绕单手操作打磨细节
- **双 Tab 各自保留返回栈**：首页（续播 / 收藏 / 搜索）与片库各自保存目录栈，切换不丢位置、不重刷远程列表。
- **高频操作沉底与防误触手势**：目录浏览器的返回、搜索、排序、视图切换和多选都放在底部拇指区，长文件名可直接弹层看全称；播放器支持双击缩放（不误触暂停）、长按边缘临时倍速（松手恢复）、左右半屏滑动调亮度与音量。
- **4 套内置配色**：默认提供 3 套浅色外壳（瓷白钴蓝 / 浅灰松青 / 钛灰朱砂）与 1 套夜间深色外壳（暗房石墨），进入播放器和漫画阅读自动切至深色背景。

---

## 本地构建与测试

- **环境**：JDK 21、Android SDK（`compileSdk = 37`、`minSdk = 24`）、Gradle 9.x（本仓库未提交 Gradle Wrapper，需本机已安装 Gradle 或通过 Android Studio 打开）。
- **SDK 与可选签名**：在 `local.properties` 配置 `sdk.dir`；未配置正式签名时，`assembleRelease` 自动使用 Debug 签名方便本地安装验证，正式签名可通过环境变量 `YORU_KEYSTORE_PROPS` 指向外部 `keystore.properties` 传入。

```powershell
# 运行全部 208 项 JVM 单元测试（29 个测试文件，覆盖压缩包解析、手势、小窗、HDR 规则、SMB 分段读取与删除校验）
gradle :app:testDebugUnitTest --no-daemon

# 构建 Release APK（开启 R8 代码压缩与资源裁剪）
gradle :app:assembleRelease --no-daemon

# Windows 一键验收（Release 编译、APK 元数据/签名校验与 JVM 单测；连接 adb 设备时可去掉 -SkipSmoke 跑启动冒烟）
.\verify.ps1 -SkipSmoke
```

---

## 代码结构

```text
app/src/main/java/com/xichen/yoru/
├── data/          本机与 SMB2/3 数据源、DeleteSafety 路径校验、缩略图与零额外盘读 HDR 缓存、压缩包流式解析
├── player/        全局唯一 ExoPlayer 引擎、FFmpeg 软解装配、播放控制与进度记忆
├── ui/            首页 / 片库 / 单手目录浏览器 / 播放器与小窗 / 视频流 / 漫画阅读器 / 主题与设置
└── util/          HDR 格式与降级状态判定规则
app/src/test/      29 个测试文件、208 项 JVM 单元测试
DESIGN.md          视觉与组件规范
verify.ps1         构建校验与冒烟脚本
```

采用 [MIT License](LICENSE)。
