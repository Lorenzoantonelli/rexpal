# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Stack

Native Android with Kotlin, Jetpack Compose (Material Design 3), OkHttp for WebSocket/TLS transport, and a minimal C/JNI bridge to `libghostty-vt` (MIT) for Ghostty terminal emulation and `GHOSTSNP` snapshot decoding. No embedded Tailscale daemon, no Rust, no Go.

## Users

Developers and engineers using [Superlogical Rex](https://www.superlogical.com/rex) on a Mac or Linux host who want to check on running coding agents (Claude, Codex, etc.), inspect builds, and perform quick shell or editor tasks from their Android phone on the move (mixed daylight and evening/night lighting), with clean adaptive support on tablets.

## Product Purpose

RexPal is an open-source, native Android client for Rex designed around one-handed mobile speed, tactile clarity, and zero transport bloat. It connects directly over the device's already-configured external Tailscale Android app (MagicDNS `*.ts.net` HTTPS) or trusted LAN, streams live Ghostty terminal snapshots and updates, and lets the user navigate hosts, sessions, windows/tabs, and split panes with fluid Android gestures, predictive back, and haptic feedback.

## Positioning

A lean, unmistakably native Android (Material Design 3) Rex client that delegates tailnet routing entirely to the official external Tailscale app—eliminating embedded VPN/tsnet complexity and heavy native runtimes—while delivering first-class gesture navigation, predictive back, tactile haptics, and out-of-the-box offline JetBrains Mono Nerd Font rendering.

## Operating Context

- Connected to remote Rex hosts via the external Tailscale Android VPN app (`https://<host>.ts.net`) or local network (`http://<ip>:7297`).
- Frequently used alongside an active desktop Rex client: mobile navigation stays local to the phone so switching tabs or panes never hijacks the desktop's active view, and pane ownership (`session.own_block`) can be released or taken over on demand.
- Used in portrait one-handed mode most of the time, occasionally rotated or opened on a tablet/foldable.

## Capabilities and Constraints

- **Tailscale external-only:** Requires the official Tailscale Android app installed and connected for tailnet hosts; detects VPN/Tailscale state and provides a one-tap shortcut to open Tailscale when inactive. No built-in `tsnet`.
- **Rex protocol (`rex.control.v1` + `rex.data.terminal.v1` + `rex.data.bytes.v1`):** Live event-driven host/session/window/pane sync, local pane focus, explicit ownership take/release, `GHOSTSNP` snapshot + live VT stream with byte-offset resume, Kitty graphics support, and file/image uploads (Rex API revision 11+).
- **Bundled JetBrains Mono Nerd Font Mono:** Packaged directly in the APK for immediate offline rendering of code, box-drawing characters, and Nerd Font prompt/status glyphs.
- **Native Android ergonomics:** Edge-to-edge insets, Android 14+ predictive back gesture, gesture-based pane/tab navigation, pinch-to-zoom font sizing, smooth scrollback, IME-aware tactile quick-key bar, and configurable haptics.
- **Open-source attribution:** Released under the MIT License on GitHub; explicitly credits Superlogical Rex, Rexling (Apache 2.0), RexPocket, Ghostty (`libghostty-vt`, MIT), and JetBrains Mono / Nerd Fonts (SIL OFL 1.1) in both `README.md` and the in-app About screen.

## Brand Commitments

- **Name:** RexPal (`com.rexpal`)
- **License:** MIT License
- **Design independence:** Original visual identity and interaction structure; never mimics or copies Rexling or RexPocket.

## Product Principles

1. **The tool disappears into the terminal.** Chrome stays calm, restrained, and fast to dismiss so terminal output and prompt input own the screen.
2. **One-handed reach and tactile certainty.** Primary navigation, pane switching, and modifier keys sit within thumb reach and confirm state changes with crisp, purposeful haptics.
3. **Native Android without apology.** Material Design 3 components, tonal elevation, edge-to-edge insets, system Back / predictive back, and adaptive tablet layouts feel built for Android from the ground up.
4. **Peaceful coexistence with the desktop.** Switching tabs or panes on mobile stays local; taking or releasing PTY ownership is always transparent and reversible.
5. **Lean engineering.** Pure Kotlin + OkHttp + minimal `libghostty-vt` C/JNI shim; zero unused abstractions or bundled VPN stacks.

## Accessibility & Inclusion

- Minimum 48×48 dp touch targets across navigation, host/session rows, quick-key controls, and sheet actions.
- All UI typography uses `sp` roles mapped to the Material 3 type scale to respect Android system font scaling.
- WCAG AA contrast (≥4.5:1 body, ≥3:1 large text and status indicators) across both Dark and Light themes and all bundled terminal palettes.
- Respects Android's Remove Animations / animator duration scale and provides a master toggle for haptic feedback.
