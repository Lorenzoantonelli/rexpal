# Design System — RexPal

## Mode & Physical Scene

**Mode:** Operate (task-first native Android application, code-led).

**Physical scene:** A developer checking running coding agents or terminal sessions on a phone during a commute or away from the desk, moving between bright daylight and dim evening rooms, navigating primarily with one thumb.

## Visual World: Graphite

The interface is neutral graphite and has no accent colour. Primary is ink (near-white on dark, near-black on light). **Colour on screen means something is happening**: it is either program status or terminal output. Never neon-on-black hacker clichés, never warm editorial cream.

### Structure

Every screen outside the terminal follows the same four rules. Most of what makes a screen look untidy is one of them being broken.

1. **One container.** A group (`surfaceContainerLow`, 14dp corners, no border) holds one session, one waiting list or one settings section. Groups never nest and nothing else gets a box.
2. **One keyline.** Titles and group edges sit at 16dp, content inside a group at 32dp.
3. **One control column.** Trailing icons are 20dp, `onSurfaceVariant`, and share the same x from the top bar down.
4. **One row shape.** A tab is a pane map, a title and one line of detail, wherever it appears.

Hierarchy comes from type, in this order: screen 24sp, host 20sp, session or section 16sp semibold, row 16sp regular, detail 13sp. Separate facts with words or commas, not with a middle dot.

### Pane map

A tab is drawn as its real split layout, each pane a tile lit by what the program in it is doing. All maps share one outline so a column of them stays quiet. A pane that starts waiting blinks like a cursor four times, then holds. The map and the terminal use the same layout rule (`arrangePanes`), so they always agree.

### Color

Values live in `ui/theme/RexPalTheme.kt`.

| Status | Dark | Light | When |
|---|---|---|---|
| Needs input | `#F5B53D` | `#8F5600` | a program is blocked on the user |
| Error | `#FF7B6E` | `#B3302A` | a program failed, or a host is unreachable |
| Running | `#6CC98B` | `#1A7A45` | a program is working |
| Finished | `#7FB2F0` | `#1F5FB0` | work is done and its terminal has not been opened since |

When several apply to one pane or tab, the highest in this table wins. Status is always also written in text. Text and status colours keep at least 4.5:1 against their surface.

- **Terminal chrome** (header, key bar, overlays) is derived from the active terminal palette by `TerminalChromeTheme`, so it is always a shade of the terminal it frames.
- **Dynamic color (Material You)** is optional on Android 12+, off by default, and never changes status colours.

### Depth

Blur (Haze, with a translucent fallback on API 28–30) is only used where content passes underneath: scrolled top bars, overlays on live terminal output, and the screen behind a sheet or dialog.

### Bundled Terminal Color Palettes

1. **Match App** — Seamlessly pairs with the active Light or Dark app surface (`#121312` dark / `#F7F8F6` light) so the terminal blends edge-to-edge with zero hard seam.
2. **Obsidian** — Deep carbon `#0B0D11` with balanced high-legibility ANSI 16 tones.
3. **Alabaster Light** — Daylight paper `#F7F8F6` with crisp ink ANSI 16 tones.
4. **Nordic** — Polar slate `#2E3440` with frost blues and soft aurora accents.
5. **Gruvbox Dark** — Warm matte `#1D2021` with earthy ochre, sage, and rust tones.
6. **Catppuccin Mocha** — Studio midnight `#1E1E2E` with pastel readability.

## Typography

- **UI Chrome:** **Schibsted Grotesk** (variable, SIL OFL 1.1), bundled in `app/src/main/assets/fonts/` and mapped to Material 3 type roles in `sp`. Its I, l and 1 stay distinct, which matters for host and session names.
- **Terminal & Technical Identifiers:** **JetBrains Mono Nerd Font Mono** (Regular, Bold, Italic, BoldItalic) bundled in `app/src/main/assets/fonts/` for guaranteed 0.6em fixed-advance grid rendering, full Nerd Font icons, and for anything the user types literally. It is not used for secondary text in lists.

## Navigation, Gestures & Motion Grammar

- **Edge-to-Edge:** `enableEdgeToEdge()` throughout; status bar, navigation bar, display cutout, and IME insets handled cleanly.
- **Adaptive Structure:**
  - Compact (`< 840dp`): Flat 3-surface stack — **Hub** → **Terminal Workspace** and **Hub** → **Settings & About**.
  - Expanded (`>= 840dp`): Two-pane layout keeping the **Hub** list beside the active **Terminal Workspace**.
- **Predictive Back (`PredictiveBackHandler` + `enableOnBackInvokedCallback="true"`):**
  - Terminal Workspace and Settings support continuous edge-swipe progress with subtle scale-down (`1.0f → 0.94f`) and rounded-corner preview revealing the Hub underneath, with haptic confirmation on commit.
- **Gesture-Based Navigation in Terminal:**
  - **Splits:** All panes are live at once. Tap focuses, double-tap zooms, two-finger swipe splits. Rex's own layout is kept while every pane is readable; below 120×72dp it falls back to an even grid.
  - **Tab & Action Sheet:** Tap or drag down on the terminal header opens the Material 3 `ModalBottomSheet` for switching/creating tabs, splitting panes, uploading files/images, and managing session lifecycle.
  - **Direct Terminal Touch:** Single tap focuses IME; vertical drag scrolls scrollback (or forwards SGR wheel events when active) with momentum fling; pinch zooms font size (`9sp..24sp`) with live HUD badge; long-press opens link sheet on URLs/OSC-8 hyperlinks or starts text selection.
- **Motion:** Movement explains a change and nothing else. Zooming a split animates its frame from tile to full screen (spring, no bounce) while the text stays still; the terminal is resized once, at the end. Everything respects the system animation setting.
- **Discoverability:** Gestures without a visible control are listed in the terminal's own sheet, next to where they are used.
- **Connection:** A reconnect never clears the screen. The last known sessions and terminal output stay visible, and "Reconnecting…" appears only after 700 ms.
- **Haptics:** Unified `RexHaptics` controller using Android `HapticFeedbackConstants` (`CLOCK_TICK`, `KEYBOARD_TAP`, `CONTEXT_CLICK`, `CONFIRM`, `LONG_PRESS`, `GESTURE_THRESHOLD_ACTIVATE`, `SEGMENT_FREQUENT_TICK`) with graceful API-level fallbacks and a user setting to disable.
