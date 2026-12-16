# <img src="docs/icon.png" alt="RexPal app icon" width="38" height="38" align="absmiddle"> RexPal

Native Android client for [Superlogical Rex](https://www.superlogical.com/rex), built with Jetpack Compose and `libghostty-vt`.

<p align="center">
  <img src="docs/screenshot-hub.png" alt="RexPal Hub screen" width="250" />
  &nbsp;&nbsp;
  <img src="docs/screenshot-splits.png" alt="RexPal live tiled splits" width="250" />
  &nbsp;&nbsp;
  <img src="docs/screenshot-settings.png" alt="RexPal Settings screen" width="250" />
</p>

## Features

- **External Tailscale or LAN** — Connects to `*.ts.net` hosts through the official [Tailscale Android app](https://play.google.com/store/apps/details?id=com.tailscale.ipn) (no embedded VPN daemon) or directly over LAN (`:7297`).
- **Native Ghostty terminal** — Powered by `libghostty-vt` with `GHOSTSNP` snapshots, truecolor, scrollback, OSC-8 hyperlinks, SGR mouse tracking, Kitty graphics, and bundled JetBrains Mono Nerd Font.
- **Live tiled splits** — See every pane of a tab at once, however many there are. 2-finger swipe to split right/down, double-tap to zoom.
- **Program status** — Shows which agents need input, are running, failed or finished ([OSC 7501](https://www.superlogical.com/rex/docs/build/program-status)), with what they are asking at the top of the Hub.
- **One-handed gestures** — Global left-to-right swipe to go back, scroll up to dismiss the keyboard, pinch-to-zoom font size, pull-down workspace sheet, and configurable haptics.
- **Desktop coexistence** — Tab/pane switching stays local to your phone, with a one-tap switch between phone and desk terminal size and file/image uploads.
- **Adaptive Material 3** — Collapsible sessions, light/dark themes, optional Material You dynamic color, 6 terminal palettes, and a two-pane tablet layout.

## Requirements

- A running [Rex](https://www.superlogical.com/rex) server on macOS or Linux.
- Official **Tailscale** Android app for `*.ts.net` hosts, or `rex server start --extra-listen :7297 --allow-anonymous` on a trusted LAN.

## Build from source

Requires Android SDK (API 36 + NDK), JDK 17+, and [`uv`](https://docs.astral.sh/uv/).

```sh
uv run python tools/fetch_fonts.py
./gradlew :core:test :app:testDebugUnitTest :app:assembleDebug
```

Output APK: `app/build/outputs/apk/debug/app-debug.apk`.

## Acknowledgements

RexPal is an original codebase and UI design licensed under MIT, built on or informed by:

- [Superlogical Rex](https://www.superlogical.com/rex) — terminal multiplexer and wire protocol
- [Rexling](https://github.com/shulhi/rexling) (Apache 2.0) & [RexPocket](https://github.com/leizhiyuan/rexpocket) — open-source protocol references
- [Ghostty (`libghostty-vt`)](https://github.com/ghostty-org/ghostty) (MIT) — terminal emulation and snapshot decoding
- [JetBrains Mono](https://github.com/JetBrains/JetBrainsMono) & [Nerd Fonts](https://github.com/ryanoasis/nerd-fonts) (OFL 1.1 / MIT), [Schibsted Grotesk](https://github.com/schibsted/schibsted-grotesk) and [Noto Sans Symbols 2](https://fonts.google.com/noto/specimen/Noto+Sans+Symbols+2) (OFL 1.1)
- [Haze](https://github.com/chrisbanes/haze), [OkHttp](https://square.github.io/okhttp/), Jetpack Compose, and Material 3 (Apache 2.0)

## License

MIT — see [LICENSE](LICENSE).
