# Design System — RexPal

## Mode & Physical Scene

**Mode:** Operate (task-first native Android application, code-led).

**Physical scene:** A developer checking running coding agents or terminal sessions on a phone during a commute or away from the desk, moving between bright daylight and dim evening rooms, navigating primarily with one thumb.

## Visual World: Mineral Slate & Engineering Cobalt

An unmistakable Material Design 3 tonal surface architecture tuned for long terminal reading sessions—never neon-on-black hacker clichés and never warm editorial cream.

### Color Strategy: Restrained + Semantic State Vocabulary

Color does real operational work: neutral tonal layers establish hierarchy, a restrained engineering cobalt carries primary actions and active selection, emerald signals live/connected activity, amber signals programs waiting for user attention, and crimson is reserved strictly for errors and destructive actions.

- **Optional Dynamic Color (Material You):** Supported on Android 12+ via Settings toggle; defaults to RexPal's curated Mineral Slate scheme so contrast and terminal pairing are consistent out of the box.

#### Dark Scheme (First-class)
- `background` / `surface`: `#101318` (deep mineral slate)
- `surfaceContainerLowest`: `#0B0E12`
- `surfaceContainerLow`: `#161A21`
- `surfaceContainer`: `#1C212A`
- `surfaceContainerHigh`: `#242A35`
- `surfaceContainerHighest`: `#2E3543`
- `onSurface`: `#E6ECF5`
- `onSurfaceVariant`: `#9AA6B8`
- `outline`: `#495366` / `outlineVariant`: `#2A313E`
- `primary`: `#82B1FF` (`onPrimary`: `#08244E`, `primaryContainer`: `#163A6E`, `onPrimaryContainer`: `#D6E4FF`)
- `secondary`: `#9DB2CE` (`secondaryContainer`: `#273447`)
- Semantic status:
  - Connected / Working: `#34D399` (container `#103227`)
  - Waiting / Attention: `#FBBF24` (container `#3B2B0E`)
  - Error / Offline: `#F87171` (container `#3E1719`)

#### Light Scheme (First-class)
- `background` / `surface`: `#F5F7FA` (crisp cool alabaster)
- `surfaceContainerLowest`: `#FFFFFF`
- `surfaceContainerLow`: `#EEF1F6`
- `surfaceContainer`: `#E7ECF3`
- `surfaceContainerHigh`: `#DDE3EC`
- `surfaceContainerHighest`: `#D3DBE6`
- `onSurface`: `#141922`
- `onSurfaceVariant`: `#505C6F`
- `outline`: `#7A8699` / `outlineVariant`: `#CDD5E1`
- `primary`: `#1A56DB` (`onPrimary`: `#FFFFFF`, `primaryContainer`: `#D8E6FF`, `onPrimaryContainer`: `#092252`)
- `secondary`: `#475A75` (`secondaryContainer`: `#DCE5F2`)
- Semantic status:
  - Connected / Working: `#0F7B55` (container `#D4F5E7`)
  - Waiting / Attention: `#B45309` (container `#FEF0C7`)
  - Error / Offline: `#C53030` (container `#FDE2E2`)

### Material 3 Expressive & Frosted Mineral Chrome

RexPal uses `MaterialExpressiveTheme` (`MotionScheme.expressive()`, rounded-pill & `20–28.dp` squircle shapes, and tight-tracked headline/title typography) paired with purposeful translucency and hardware backdrop blur via Haze (Android 12+ `RenderEffect`, with clean translucent fallback on API 28–30):

- **Frosted scrolling headers:** Hub and Settings top app bars float over scrolling content with `20.dp` backdrop blur, a `72–78%` tinted Mineral Slate veil, and an animated `0.75.dp` hairline divider once scrolled.
- **Frosted terminal HUD overlays:** Zoom HUD, stream status banner, text selection copy pill, and the scrollback "Live" button blur live terminal output behind `22.dp` frost + specular hairline border while keeping the terminal grid itself completely unobstructed.
- **Modal depth:** Opening bottom sheets or confirmation dialogs softly blurs the underlying workspace (`10.dp` on API 31+) behind a translucent `28.dp`-rounded sheet.

### Bundled Terminal Color Palettes

1. **Match App** — Seamlessly pairs with the active Light or Dark app surface (`#101318` dark / `#FAFBFD` light) so the terminal blends edge-to-edge with zero hard seam.
2. **Obsidian** — Deep carbon `#0B0D11` with balanced high-legibility ANSI 16 tones.
3. **Alabaster Light** — Daylight paper `#FBFBF9` with crisp ink ANSI 16 tones.
4. **Nordic** — Polar slate `#2E3440` with frost blues and soft aurora accents.
5. **Gruvbox Dark** — Warm matte `#1D2021` with earthy ochre, sage, and rust tones.
6. **Catppuccin Mocha** — Studio midnight `#1E1E2E` with pastel readability.

## Typography

- **UI Chrome:** Android system Roboto mapped strictly to Material 3 Type Scale roles (`headlineMedium`, `titleMedium`, `titleSmall`, `bodyLarge`, `bodyMedium`, `labelLarge`, `labelMedium`, `labelSmall`) using `sp` units.
- **Terminal & Technical Identifiers:** **JetBrains Mono Nerd Font Mono** (Regular, Bold, Italic, BoldItalic) bundled in `app/src/main/assets/fonts/` for guaranteed 0.6em fixed-advance grid rendering, full Nerd Font icons, and crisp mono display of host addresses, working directories, and grid dimensions (`92×38`).

## Navigation, Gestures & Motion Grammar

- **Edge-to-Edge:** `enableEdgeToEdge()` throughout; status bar, navigation bar, display cutout, and IME insets handled cleanly.
- **Adaptive Structure:**
  - Compact (`< 840dp`): Flat 3-surface stack — **Hub** → **Terminal Workspace** and **Hub** → **Settings & About**.
  - Expanded (`>= 840dp`): Two-pane layout keeping the **Hub** list beside the active **Terminal Workspace**.
- **Predictive Back (`PredictiveBackHandler` + `enableOnBackInvokedCallback="true"`):**
  - Terminal Workspace and Settings support continuous edge-swipe progress with subtle scale-down (`1.0f → 0.94f`) and rounded-corner preview revealing the Hub underneath, with haptic confirmation on commit.
- **Gesture-Based Navigation in Terminal:**
  - **Pane Switching:** Horizontal swipe on the compact bottom pane pill/indicator bar (or 2-finger horizontal swipe over the terminal) transitions between split panes, briefly surfacing a proportional corner **Layout Mini-Map** derived from Rex's window layout tree.
  - **Tab & Action Sheet:** Vertical drag down on the top workspace header pill (or tap) opens the Material 3 `ModalBottomSheet` for switching/creating tabs, splitting panes, uploading files/images, and managing session lifecycle.
  - **Direct Terminal Touch:** Single tap focuses IME; vertical drag scrolls scrollback (or forwards SGR wheel events when active) with momentum fling; pinch zooms font size (`9sp..24sp`) with live HUD badge; long-press opens link sheet on URLs/OSC-8 hyperlinks or starts text selection.
- **Motion:** Fast, purposeful Material 3 transitions (`150–220ms`, standard emphasized decelerate easing). No decorative entrance choreography.
- **Haptics:** Unified `RexHaptics` controller using Android `HapticFeedbackConstants` (`CLOCK_TICK`, `KEYBOARD_TAP`, `CONTEXT_CLICK`, `CONFIRM`, `LONG_PRESS`, `GESTURE_THRESHOLD_ACTIVATE`, `SEGMENT_FREQUENT_TICK`) with graceful API-level fallbacks and a user setting to disable.
