# <img src="docs/icon.png" alt="RexPal app icon" width="40" height="40" align="absmiddle"> RexPal

An open-source, native Android client for [Superlogical Rex](https://www.superlogical.com/rex), built with **Jetpack Compose (Material Design 3)**, **libghostty-vt**, and bundled **JetBrains Mono Nerd Font**.

RexPal is designed to feel unmistakably native on Android: lean architecture, zero embedded VPN daemon, fluid gesture navigation, Android 14+ predictive back transitions, and crisp haptic feedback.

## Highlights

- **External Tailscale VPN — zero embedded daemon.** RexPal connects to your `*.ts.net` Rex hosts directly over HTTPS/WSS using the official external [Tailscale Android app](https://play.google.com/store/apps/details?id=com.tailscale.ipn) already configured on your device (as well as direct LAN hosts on port `7297`). It detects Tailscale VPN status and provides a one-tap shortcut to open Tailscale if disconnected.
- **Native Ghostty terminal (`libghostty-vt`).** Decodes Rex's `GHOSTSNP` binary snapshots and live VT stream natively, supporting 256-color/truecolor, scrollback, OSC-8 hyperlinks, SGR mouse tracking, and Kitty graphics.
- **Bundled JetBrains Mono Nerd Font Mono.** Regular, Bold, Italic, and Bold Italic faces are packaged directly in the APK for immediate offline rendering of code, box-drawing characters, and Nerd Font glyphs.
- **Gesture-first navigation, live tiled splits & predictive back.**
  - Android 14+ **predictive back** edge-swipe animation from the Terminal and Settings back to the Hub.
  - **True tiled split view** renders a window's split panes simultaneously according to Rex's layout tree, with a crisp focus border and one-tap switching.
  - **2-finger swipe right** to split right, **2-finger swipe down** to split down — with a live split preview divider and haptic threshold detent (avoiding Android edge-back and 3-finger screenshot gestures).
  - **Double-tap any split pane** (or tap the header zoom pill) to **zoom** it full screen and hide the other splits; double-tap again to restore the tiled layout.
  - **Pull down** the compact workspace header pill (or tap it) for the Tabs & Split Actions sheet.
  - **Pinch-to-zoom** font sizing with live grid HUD (`13sp · 92×38`), momentum scrollback fling, and long-press URL detection or drag text selection.
- **Tactile haptics.** Subtle, configurable haptic confirmation for quick keys, modifier locks, pane swipes, font steps, scroll snap-to-live, and predictive back commits.
- **Desktop-friendly coexistence.** Tab and pane navigation stays local to your phone without hijacking a connected desktop client, with a one-tap `Phone` / `Desk` ownership toggle (`session.own_block` / `session.disown_block`).
- **File & image uploads.** Attach files or screenshots straight into any active pane (Rex API revision 11+).
- **Adaptive Android UI.** Phone-first one-handed layout with automatic two-pane sidebar navigation on tablets and unfolded foldables (`>= 840dp`), Light/Dark/System themes, optional Material You dynamic color (Android 12+), and 6 curated terminal color palettes.

## Requirements

1. A running [Rex](https://www.superlogical.com/rex) server on macOS or Linux.
2. For remote tailnet access: the official **Tailscale** Android app installed and connected on your phone, and Rex's Tailscale HTTPS listener enabled on your host.
3. For trusted LAN access: `rex server start --extra-listen :7297 --allow-anonymous`.

## Building from source

Requires:
- Android SDK (platform 36, build-tools 36.1.0) + Android NDK
- JDK 17+ (Android Studio's bundled JBR works out of the box)
- [`uv`](https://docs.astral.sh/uv/) (for running the Python build scripts)

```sh
# 1. Fetch bundled JetBrains Mono Nerd Font Mono assets (if not already present)
uv run python tools/fetch_fonts.py

# 2. Run unit tests and build the debug APK (automatically compiles libghostty-vt)
./gradlew :core:test :app:testDebugUnitTest :app:assembleDebug
```

The APK is produced at `app/build/outputs/apk/debug/app-debug.apk` (arm64-v8a, 16 KB page-aligned).

## Project structure

- `core/` — Pure Kotlin/JVM Rex wire protocol client (`rex.control.v1`, `rex.data.terminal.v1`, `rex.data.bytes.v1`), address resolver, nonce-authenticated APC scanner, and unit tests.
- `native/` — Clean-room C JNI bridge (`ghostty_jni.c`) against official `libghostty-vt`.
- `app/` — Jetpack Compose Material 3 Android application, `TerminalSurfaceView`, bundled JetBrains Mono Nerd Font Mono, haptics engine, and adaptive screens.
- `tools/` — Reproducible `uv`-compatible Python build scripts for `libghostty-vt` and Nerd Font assets.

## Acknowledgements & Disclosures

RexPal is an independent, original open-source codebase and UI design, released under the **MIT License**. We gratefully acknowledge the following projects:

- **[Superlogical Rex](https://www.superlogical.com/rex)** — the terminal multiplexer, session model, and wire protocol.
- **[Rexling](https://github.com/shulhi/rexling)** by Shulhi Sapli and contributors (Apache License 2.0) — referenced to understand the Rex wire protocol and connection flow. No source code or UI design was copied.
- **[RexPocket](https://github.com/leizhiyuan/rexpocket)** by Lei Zhiyuan and contributors — referenced to understand the Rex wire protocol and connection flow. No source code or UI design was copied.
- **[Ghostty / `libghostty-vt`](https://github.com/ghostty-org/ghostty)** by Mitchell Hashimoto and contributors (MIT License) — terminal emulation and `GHOSTSNP` snapshot decoding, compiled from upstream `vt-1.0.2`.
- **[JetBrains Mono](https://github.com/JetBrains/JetBrainsMono)** & **[Nerd Fonts](https://github.com/ryanoasis/nerd-fonts)** (SIL Open Font License 1.1 / MIT License) — bundled monospace typeface (`JetBrainsMonoNerdFontMono` v3.4.0).
- **[Noto Sans Symbols 2](https://fonts.google.com/noto/specimen/Noto+Sans+Symbols+2)** (SIL Open Font License 1.1) — bundled Unicode symbol fallback for technical/TUI glyphs.
- **[Haze](https://github.com/chrisbanes/haze)** by Chris Banes (Apache License 2.0) — hardware-accelerated Compose backdrop blur on Android 12+ with translucent fallback.
- **[OkHttp](https://square.github.io/okhttp/)**, **Jetpack Compose**, and **Material 3** (Apache License 2.0).

## License

MIT License — see [LICENSE](LICENSE).
