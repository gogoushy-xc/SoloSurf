# SoloSurf (独享 / YORU) — Design System Specification (`DESIGN.md`)

> Derived from `VoltAgent/awesome-design-md` (`apple/DESIGN.md` — Apple Porcelain light shell + `#09090B` darkroom media stage).

## 1. Dual-Layer Architecture
- **Shell Layer (Home / Browser / Settings / Sheets)**: Light Porcelain default (`#F5F5F7` canvas, `#FFFFFF` card, `#FAFAFC` raised surface, `#1D1D1F` primary ink, `#636368` muted ink, `#0066CC` single cobalt accent, `#C5221F` danger). Four switchable palettes (`NOIR`, `AZURITE`, `XUAN`, `CYBERPUNK`), all verified WCAG AA >= 4.5:1.
- **Stage Layer (Player / Feed / Manga / MiniWindow)**: Always `#09090B` obsidian darkroom stage via `forStage()`, with `#FFFFFF` primary ink, `#A1A1A6` muted ink, `#2997FF` stage accent, and `#FF6961` stage alert.

## 2. Typography & Rhythm
- Single type scale `YoruType.T1`–`T7`. Zero `copy(fontSize = ...)` calls anywhere in `app/src/main`.
- Interactive tap targets >= `36.dp`–`40.dp` (visual icon may stay delicate at `12.dp`–`22.dp` inside a larger transparent hitbox).

## 3. Hardware-Grade HDR Badge Specification (`HdrBadge` & `PlaybackHdrBadge`)
- **Shape**: Full pill (`RoundedCornerShape(50)`), `0.5dp` optical hairline border, leading `4.5dp`–`5dp` circular indicator dot (`ACTIVE` / `MUTED` / `DEGRADED`).
- **Dual-Surface Material**:
  - `HdrBadgeSurface.SHELL` (Home `NowShowingCard`, Browser `FileRow`): `#FAFAFC` (or `#202024` in darkroom skin) fill, `Noir.HairlineStrong` border, `Noir.Bone` text, `Noir.Champagne` dot.
  - `HdrBadgeSurface.STAGE` (Player, Feed, MiniWindow, Browser `FileTile` large-grid thumbnail overlay): Fixed `Color(0xB809090B)` smoked dark-glass fill, `20%` white hairline border, pure `#FFFFFF` text, `skin.accentStage` / `skin.sealStage` dot. Never turns white on light shells.
- **Three Density Tiers**:
  - `REGULAR`: Format + full `HdrRules.stateLabel(state)` (settings / color inspector panels).
  - `COMPACT`: Format + `HdrRules.compactStateLabel(state)` (omits redundant suffix when true HDR is `ENABLED` or `PENDING`; shows short `基础层` / `HDR10 层` / `已补全` / `SDR` / `降级·屏|解|缺` only when non-trivial).
  - `MICRO`: Dot + format only (`MiniWindow` & large-grid thumbnail overlay).
- **Zero-Collision Placement**:
  - Immersive playback (`controlsVisible == false`): `PlaybackHdrBadge` flashes for 3s at TopEnd with `statusBarsPadding().displayCutoutPadding().padding(top = 24.dp, end = 36.dp)` and fades away cleanly.
  - Controls visible (`controlsVisible == true`): Corner flash yields immediately; `PlaybackInlineHdrBadge` renders natively inside `PlayerTopBar` (between title and action icons) and `FeedOverlay` (inline on the top metadata row).
  - `MiniWindow`: Renders `MICRO` dark-glass badge at TopStart (`padding(6.dp)`) and auto-hides when `compactChrome` (`width < 160dp`).
