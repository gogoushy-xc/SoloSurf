# 独映 · SoloSurf — Design System Specification (`DESIGN.md`)

> 独立视觉定位：**Apple / Raycast 午夜影院暗房默认**（`SkinId.CYBERPUNK` 展示名「午夜影院」：午夜纯黑 `#0B0B0D` + 磨砂石墨 `#16161A` + 影院冰蓝 `#2997FF`），并保留瓷白钴蓝（`NOIR`）、浅灰松青（`AZURITE`）、钛灰朱砂（`XUAN`）3 套浅色外壳自由切换。

## 1. Dual-Layer Architecture & Color Tokens
- **Default Midnight Cinema Shell & Stage (`SkinId.CYBERPUNK` — 午夜影院)**:
  - `MidnightCanvas = #0B0B0D`, `MidnightDeeper = #070709`, `GraphiteSurface = #16161A`, `GraphiteRaised = #202026`, `GraphiteHairline = #2C2C34`
  - `InkPrimary = #F5F5F7`, `InkMuted = #9E9EA8`
  - `CinemaBlue = #2997FF` (primary CTA, playback progress, active filter; paired with `OnCinemaBlue = #09090B` for WCAG AA >= 4.5:1)
  - `StatusOk = #34D399`, `StatusWarn = #F59E0B`, `StatusDanger = #FF5A5F`
- **Light Shell Alternatives Preserved**: `NOIR` (瓷白钴蓝), `AZURITE` (浅灰松青), `XUAN` (钛灰朱砂), all verified WCAG AA >= 4.5:1 for ink/muted/accent/onAccent.
- **Stage Layer (Player / Feed / Manga / MiniWindow)**: Always `#09090B` obsidian darkroom stage via `forStage()`.

## 2. Typography & Rhythm
- System sans-serif only; single type scale `YoruType.T1`–`T7` with zero `copy(fontSize = ...)` calls anywhere in `app/src/main`.
- `YoruType.Time` enforces `FontFamily.Monospace` + `fontFeatureSettings = "tnum"` so playback timecodes never jitter.
- Interactive tap targets >= `36.dp`–`40.dp`; card corners `14.dp`, button corners `8.dp`, pill badges `CircleShape`.

## 3. Hardware-Grade HDR Badge Specification (`HdrBadge` & `PlaybackHdrBadge`)
- **Shape**: Full pill (`RoundedCornerShape(50)`), `1.dp` optical hairline border, leading `4.5dp`–`5dp` circular indicator dot (`ACTIVE` / `MUTED` / `DEGRADED`).
- **Dual-Surface Material**: `HdrBadgeSurface.SHELL` (`Noir.SurfaceRaised`) & `HdrBadgeSurface.STAGE` (`Color(0xB809090B)` smoked dark-glass).
- **Zero-Collision Placement**: `PlaybackHdrBadge` flashes for 3s at TopEnd with `statusBarsPadding().displayCutoutPadding()` when `controlsVisible == false`, and yields to `PlaybackInlineHdrBadge` when controls are visible.
