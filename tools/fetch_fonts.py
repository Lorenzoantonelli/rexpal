#!/usr/bin/env python3
"""Fetches the bundled OFL fonts (JetBrains Mono Nerd Font Mono v3.4.0, Schibsted Grotesk) into Android assets."""

from __future__ import annotations

import shutil
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
FONTS_DIR = ROOT / "app" / "src" / "main" / "assets" / "fonts"
LICENSES_DIR = ROOT / "app" / "src" / "main" / "assets" / "licenses"

NERD_FONTS_TAG = "v3.4.0"
BASE_URL = f"https://github.com/ryanoasis/nerd-fonts/raw/{NERD_FONTS_TAG}/patched-fonts/JetBrainsMono/Ligatures"

FONT_FILES = [
    ("Regular/JetBrainsMonoNerdFontMono-Regular.ttf", "JetBrainsMonoNerdFontMono-Regular.ttf"),
    ("Bold/JetBrainsMonoNerdFontMono-Bold.ttf", "JetBrainsMonoNerdFontMono-Bold.ttf"),
    ("Italic/JetBrainsMonoNerdFontMono-Italic.ttf", "JetBrainsMonoNerdFontMono-Italic.ttf"),
    ("BoldItalic/JetBrainsMonoNerdFontMono-BoldItalic.ttf", "JetBrainsMonoNerdFontMono-BoldItalic.ttf"),
]

EXTRA_FONT_FILES = [
    (
        "https://github.com/google/fonts/raw/main/ofl/notosanssymbols2/NotoSansSymbols2-Regular.ttf",
        "NotoSansSymbols2-Regular.ttf",
    ),
    (
        "https://github.com/google/fonts/raw/main/ofl/schibstedgrotesk/SchibstedGrotesk%5Bwght%5D.ttf",
        "SchibstedGrotesk-Variable.ttf",
    ),
]

LICENSE_FILES = [
    (
        f"https://github.com/ryanoasis/nerd-fonts/raw/{NERD_FONTS_TAG}/LICENSE",
        LICENSES_DIR / "NerdFonts-MIT.txt",
    ),
    (
        "https://raw.githubusercontent.com/JetBrains/JetBrainsMono/master/OFL.txt",
        LICENSES_DIR / "JetBrainsMono-OFL.txt",
    ),
    (
        "https://github.com/google/fonts/raw/main/ofl/notosanssymbols2/OFL.txt",
        LICENSES_DIR / "NotoSansSymbols2-OFL.txt",
    ),
    (
        "https://github.com/google/fonts/raw/main/ofl/schibstedgrotesk/OFL.txt",
        LICENSES_DIR / "SchibstedGrotesk-OFL.txt",
    ),
]


def download(url: str, dest: Path) -> None:
    if dest.is_file() and dest.stat().st_size > 100:
        print(f"Cached: {dest.name} ({dest.stat().st_size:,} bytes)")
        return
    dest.parent.mkdir(parents=True, exist_ok=True)
    tmp = dest.with_suffix(dest.suffix + ".part")
    print(f"Downloading {dest.name}...")
    req = urllib.request.Request(url, headers={"User-Agent": "RexPal-FontFetcher/1.0"})
    with urllib.request.urlopen(req, timeout=120) as resp, open(tmp, "wb") as out:
        shutil.copyfileobj(resp, out)
    tmp.replace(dest)
    print(f"Saved: {dest.name} ({dest.stat().st_size:,} bytes)")


def main() -> None:
    for rel_url, out_name in FONT_FILES:
        download(f"{BASE_URL}/{rel_url}", FONTS_DIR / out_name)
    for url, out_name in EXTRA_FONT_FILES:
        download(url, FONTS_DIR / out_name)
    for url, dest in LICENSE_FILES:
        download(url, dest)


if __name__ == "__main__":
    main()
