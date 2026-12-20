# YORU 皮肤规范 · 石青 / 生宣

新增两套皮肤，与现有「黑场 / NOIR」共用同一套 token 结构。换皮肤只换数值，界面代码零改动。

## 1. 不变量（三套皮肤都不许动）

| 项 | 值 |
|---|---|
| 字号阶梯 | Display 42 / ScreenTitle 34 / SectionTitle 22 / RowTitle 17 / CardTitle 19 / Body 13 / BodySmall 11 / Meta 9.5（字距 2.4sp） |
| 字体 | 中文衬线做标题与片名，无衬线做正文，等宽只做时间码 |
| 圆角 | 恒定 2dp（`Shapes` 全部 2dp，这是识别点） |
| 分隔线 | 恒定 1px，靠 alpha 分层，不靠颜色 |
| 边距 | 手机 24dp / 平板 48dp；内容最大宽 1000dp，首页 1120dp |
| 层次 | 由主文字色的 6 级 alpha 阶梯承担：.72 / .56 / .40 / .26 / .14 / .08 |
| accent 用途 | 只允许三处：进度、序号（01 02…）、选中态。禁止用 accent 填按钮底色 |
| 暖色印章 | 每屏最多两处（删除确认、续播刻度、暂停印章），多一处就掉价 |

## 2. 皮肤 A「石青 / AZURITE」

靛墨蓝夜色 + 石青 + 朱砂。定位：默认夜间皮肤，与黑场使用姿势完全兼容，但比纯黑耐看，SMB 视频的黑边不至于死黑。

```kotlin
// ui/theme/Skins.kt
val Azurite = SkinPalette(
    id = SkinId.AZURITE, dark = true, stageDark = true,
    black = Color(0xFF070C14),        // Noir.Black
    deeper = Color(0xFF04070D),       // Noir.Deeper
    surface = Color(0xFF0D1522),      // Noir.Surface
    surfaceRaised = Color(0xFF132134),// Noir.SurfaceRaised
    ink = Color(0xFFE3EAF3),          // Noir.Bone（冷瓷白，阶梯比例不变）
    accent = Color(0xFF63C3BC),       // Noir.Champagne → 石青
    accentSoft = Color(0x3363C3BC),   // Noir.ChampagneSoft
    ambient = Color(0xFF16306E),      // Noir.Amber → 群青，只做环境光
    danger = Color(0xFFD8503C),       // Noir.Danger
    seal = Color(0xFFD8503C),         // 朱砂：印章 / 续播刻度
    grainAlpha = 0.022f,              // 黑场是 .035；蓝底噪点显脏，必须减半
    hairlineAlpha = 0.10f,
    hairlineStrongAlpha = 0.22f
)
```

要点：

- 底色带蓝（不是纯黑），暗部层次靠 `surface / surfaceRaised` 的蓝度递增，而不是靠提亮。
- 进度条保留 `accentDeep → accent` 的横向渐变 + 10px 外发光，这是石青最有辨识度的一个动作。
- 颗粒减半、hairline 用冷瓷白 10%，与黑场同 alpha，不需重算。

## 3. 皮肤 B「生宣 / XUAN PAPER」

瓷白纸底 + 松烟墨 + 赭石 + 花青。定位：白天与平板连页看漫画；纯黑底在日光下像漏光的展厅。

```kotlin
val Xuan = SkinPalette(
    id = SkinId.XUAN, dark = false, stageDark = true,
    black = Color(0xFFF2EEE4),        // 纸底
    deeper = Color(0xFFE7E1D3),       // 页脚 / 底栏
    surface = Color(0xFFFBF9F4),
    surfaceRaised = Color(0xFFFFFDF8),
    ink = Color(0xFF1B1A17),          // 松烟墨；阶梯仍按 .72/.56/.40/.26/.14/.07
    accent = Color(0xFF8F5220),       // 赭石（压深后过 AA，见 §5）
    accentSoft = Color(0x2E8F5220),
    ambient = Color(0xFF2F4B7C),      // 花青，只当水渍，alpha ≤ .06
    danger = Color(0xFFB4342A),
    seal = Color(0xFFB4342A),
    grainAlpha = 0.050f,              // 纸纤维是这套皮肤的识别点，颗粒反而要加重
    hairlineAlpha = 0.13f,            // 白底上墨线要加 alpha 才看得见
    hairlineStrongAlpha = 0.26f,
    stage = Color(0xFF080B10)         // 画面区恒暗，不随皮肤
)
```

硬规则：**视频与图片舞台区永远保持暗底**（`stage` 独立字段）。浅色皮肤只做 UI 外壳，否则黑边会被灰成一块脏纸，观感直接掉档。配套三件事：

- 进度条在纸底**去掉发光**，改 3px 实线 + 端点圆；白底发光是塑料感。
- 状态栏图标极性反转（浅色内容 → 深色图标），`MainActivity.enableEdgeToEdge` 的 `SystemBarStyle` 要跟着皮肤走。
- 舞台上的文字必须跟着反相：`SkinPalette.forStage()` 在暗色舞台上把 `ink` 换回骨白、底色与
  hairline/grain 取黑场值，只保留本皮肤的 `accent`/`seal`——但换成过 AA 的那一档
  （赭石 `#8F5220`→`#D9A05B` 对 `#080B10` 实测 8.57:1；朱砂 `#B4342A`→`#E0685C` 5.92:1）。
  不做这一步，生宣的播放器标题就是黑底黑字。

## 4. 与代码的对应关系

| 现有 `Noir` 字段 | 皮肤字段 | 备注 |
|---|---|---|
| Black / Deeper / Surface / SurfaceRaised | 同名 | 直接替换 |
| Bone / Bone72…Bone08 | `ink` 派生 | 阶梯比例不动，只换底色，浅色皮肤自动变墨色 |
| Champagne / ChampagneSoft | `accent` / `accentSoft` | 语义不变：进度、序号、选中 |
| Amber | `ambient` | 只被 `AmberGlow()` 使用 |
| Danger | `danger` | 删除类操作 |
| Hairline / HairlineStrong | `hairlineAlpha` / `hairlineStrongAlpha` | 由 ink 派生 |
| —（新增） | `stage` / `stageDark` | 画面区恒定暗底 |
| GrainOverlay 的 `alpha` 参数 | `grainAlpha` | 目前散落在调用处，收进皮肤 |

## 5. 对比度实测（WCAG 相对亮度，脚本计算）

| 前景 / 背景 | 黑场 | 石青 | 生宣 |
|---|---|---|---|
| 正文 / 主底 | 15.92:1 | 16.17:1 | 15.02:1 |
| 正文 / 卡片底 | — | — | 16.54:1 |
| accent / 主底 | 8.82:1 | 9.39:1 | 5.34:1 |
| accent / 卡片底 | — | 8.77:1 | 5.88:1 |
| accent / 深底 | — | — | 4.74:1 |
| 次级文字 56% / 主底 | ≈6.3:1 | 6.32:1 | ≈6.4:1 |
| 警示 / 主底 | ≈5.4:1 | 4.79:1 | 5.23:1 |

全部 ≥4.5:1（AA 正文线）。两处修正过程记录：

- 生宣的赭石原取 `#A8642A`，对纸底只有 **4.01:1**，不过 AA → 压深到 `#8F5220`（5.34:1）。
- 石青的朱砂 `#D8503C` 为 4.79:1，刚过线 → 因此限定小面积使用，不做正文色。

## 6. 落地方案（1.25.0 已实现）

1. 新增 `ui/theme/Skins.kt`：`data class SkinPalette` + 三套常量 + `SkinId.palette()` + `forStage()`；
   `enum class SkinId` 放在 `model/Skin.kt`（和 `Orientation` 同层，皮肤是数据不是样式）。
2. `Noir` 保持 `object`，但每个字段改成 `@Composable @ReadOnlyComposable get()` 从 `LocalSkin` 取值，
   `Noir.Bone` 的调用写法不变 → 13 个界面文件里的 336 处 `Noir.` 引用零改动。唯一代价：`Canvas { }` 这类 DrawScope lambda
   里读不了 composable，需要把颜色提前 hoist 成局部 val（已改）。
3. `YoruTheme(skin: SkinId)` 把 palette 灌进 `darkColorScheme` / `lightColorScheme`，
   并用 `SideEffect` + `WindowCompat` 切状态栏极性。
4. `AppSettings` 增加 `skin: SkinId = SkinId.NOIR`，设置页「播放与视频 → 皮肤」行
   （`OptionSetting` + `YoruSheet(dialog = true)`）。
5. `MainActivity` 订阅 settings，把 `settings.skin` 传给 `YoruTheme`。
6. `YoruRoot` 对 Feed / Player / Manga 三类舞台屏套一层
   `CompositionLocalProvider(LocalSkin provides palette.forStage())`，提示条同样跟随。

## 7. 未验证项

- 石青/生宣在真实视频帧上的观感需真机验证：模拟器无高色准屏，蓝底与纸底在 OLED 上的偏色要实机看。
- 生宣在漫画连页下的长文可读性（444 张图连页滚动）未做实测。
- 主题图标（`<monochrome>`）在开启 Material You 单色图标的启动器上的观感未实测。
- 预览图中的字体用 Spectral / IBM Plex 近似 Compose 侧的 `FontFamily.Serif` / `SansSerif` / `Monospace`，实机会落到系统宋体与黑体，字重观感会有差异。
