#!/usr/bin/env python3
"""Builds libghostty-vt (MIT) and RexPal's JNI bridge into librexpal_ghostty.so."""

from __future__ import annotations

import argparse
import json
import os
import platform
import shutil
import subprocess
import sys
import tarfile
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CACHE_DIR = ROOT / "native" / ".cache"
BUILD_DIR = ROOT / "native" / ".build"
JNI_SRC = ROOT / "native" / "ghostty_jni.c"
ANDROID_OUT = ROOT / "app" / "src" / "main" / "jniLibs" / "arm64-v8a" / "librexpal_ghostty.so"

ZIG_VERSION = "0.15.2"
GHOSTTY_COMMIT = "573c4a21e02311ae87844af26b6a7a179f82858e"
GHOSTTY_URL = f"https://github.com/ghostty-org/ghostty/archive/{GHOSTTY_COMMIT}.tar.gz"
EXTRA_ZIG_DEPS = [
    (
        "N-V-__8AAB0eQwD-0MdOEBmz7intriBReIsIDNlukNVoNu6o",
        "https://deps.files.ghostty.org/zlib-1220fed0c74e1019b3ee29edae2051788b080cd96e90d56836eea857b0b966742efb.tar.gz",
    ),
]


def host_zig_triple() -> str:
    sys_name = platform.system().lower()
    machine = platform.machine().lower()
    arch = "aarch64" if machine in ("arm64", "aarch64") else "x86_64"
    os_name = "macos" if sys_name == "darwin" else "linux"
    return f"{arch}-{os_name}"


def download(url: str, dest: Path) -> None:
    dest.parent.mkdir(parents=True, exist_ok=True)
    tmp = dest.with_suffix(dest.suffix + ".part")
    print(f"Downloading {url} -> {dest.name}")
    req = urllib.request.Request(url, headers={"User-Agent": "RexPal-Builder/1.0"})
    with urllib.request.urlopen(req, timeout=120) as resp, open(tmp, "wb") as out:
        shutil.copyfileobj(resp, out)
    tmp.replace(dest)


def ensure_zig(version: str) -> Path:
    triple = host_zig_triple()
    zig_dir = CACHE_DIR / f"zig-{triple}-{version}"
    zig_bin = zig_dir / "zig"
    if zig_bin.is_file():
        return zig_bin

    archive = CACHE_DIR / f"zig-{triple}-{version}.tar.xz"
    if not archive.is_file():
        url = f"https://ziglang.org/download/{version}/zig-{triple}-{version}.tar.xz"
        download(url, archive)

    print(f"Extracting {archive.name}...")
    with tarfile.open(archive, "r:xz") as tf:
        tf.extractall(CACHE_DIR)
    if not zig_bin.is_file():
        raise RuntimeError(f"Expected zig binary at {zig_bin}")
    return zig_bin


def ensure_ghostty() -> Path:
    src_dir = CACHE_DIR / f"ghostty-{GHOSTTY_COMMIT}"
    if (src_dir / "build.zig").is_file():
        return src_dir

    archive = CACHE_DIR / f"ghostty-{GHOSTTY_COMMIT}.tar.gz"
    if not archive.is_file():
        download(GHOSTTY_URL, archive)

    print(f"Extracting {archive.name}...")
    with tarfile.open(archive, "r:gz") as tf:
        tf.extractall(CACHE_DIR)

    # Copy MIT license into Android assets for in-app attribution
    license_src = src_dir / "LICENSE"
    license_dst = ROOT / "app" / "src" / "main" / "assets" / "licenses" / "Ghostty-MIT.txt"
    if license_src.is_file():
        license_dst.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(license_src, license_dst)

    return src_dir


def find_ndk() -> Path:
    for env_key in ("ANDROID_NDK_HOME", "ANDROID_NDK_ROOT"):
        val = os.environ.get(env_key)
        if val and Path(val).is_dir():
            return Path(val)
    sdk = Path(os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT") or Path.home() / "Library/Android/sdk")
    ndk_root = sdk / "ndk"
    if ndk_root.is_dir():
        versions = sorted([p for p in ndk_root.iterdir() if p.is_dir()])
        if versions:
            return versions[-1]
    raise RuntimeError("Android NDK not found; install via Android Studio SDK Manager.")


def find_ndk_clang(ndk: Path) -> Path:
    sys_name = platform.system().lower()
    host_tag = "darwin-x86_64" if sys_name == "darwin" else "linux-x86_64"
    clang = ndk / "toolchains" / "llvm" / "prebuilt" / host_tag / "bin" / "aarch64-linux-android28-clang"
    if not clang.is_file():
        raise RuntimeError(f"NDK clang not found at {clang}")
    return clang


def detect_zig_version(ghostty_dir: Path) -> str:
    zon = ghostty_dir / "build.zig.zon"
    if zon.is_file():
        for line in zon.read_text(encoding="utf-8").splitlines():
            if "minimum_zig_version" in line:
                parts = line.split('"')
                if len(parts) >= 2:
                    return parts[1]
    return ZIG_VERSION


def extract_strip_one(archive: Path, dest_dir: Path) -> None:
    tmp_dir = dest_dir.with_name(dest_dir.name + ".tmp")
    if tmp_dir.exists():
        shutil.rmtree(tmp_dir)
    tmp_dir.mkdir(parents=True, exist_ok=True)
    with tarfile.open(archive, "r:*") as tf:
        for member in tf.getmembers():
            parts = Path(member.name).parts
            if len(parts) <= 1:
                continue
            rel = Path(*parts[1:])
            if rel.is_absolute() or ".." in rel.parts:
                continue
            member.name = str(rel)
            tf.extract(member, tmp_dir, filter="data")
    if dest_dir.exists():
        shutil.rmtree(dest_dir)
    tmp_dir.rename(dest_dir)


def prepare_zig_system_dir(ghostty_dir: Path) -> Path:
    deps_dir = CACHE_DIR / "zig-deps"
    sys_dir = CACHE_DIR / "zig-system"
    deps_dir.mkdir(parents=True, exist_ok=True)
    sys_dir.mkdir(parents=True, exist_ok=True)

    pairs: list[tuple[str, str]] = list(EXTRA_ZIG_DEPS)
    manifest = ghostty_dir / "deps" / "libghostty-vt-third-party.json"
    if manifest.is_file():
        data = json.loads(manifest.read_text(encoding="utf-8"))
        for item in data.get("third_party", []):
            if item.get("kind") == "zig-package" and item.get("hash") and item.get("url"):
                pairs.append((item["hash"], item["url"]))

    for pkg_hash, url in pairs:
        target = sys_dir / pkg_hash
        if target.is_dir():
            continue
        fname = url.rsplit("/", 1)[-1]
        archive = deps_dir / fname
        if not archive.is_file():
            download(url, archive)
        print(f"Extracting {fname} -> zig-system/{pkg_hash[:24]}...")
        extract_strip_one(archive, target)
    return sys_dir


def build_android(zig: Path, ghostty_dir: Path) -> None:
    prefix = BUILD_DIR / "ghostty-android-arm64"
    lib_a = prefix / "lib" / "libghostty-vt.a"
    if not lib_a.is_file():
        print("Building libghostty-vt.a for aarch64-linux-android.28...")
        env = os.environ.copy()
        env["ZIG_GLOBAL_CACHE_DIR"] = str(CACHE_DIR / "zig-global")
        sys_dir = prepare_zig_system_dir(ghostty_dir)
        subprocess.run(
            [
                str(zig),
                "build",
                "-Demit-lib-vt",
                "-Demit-macos-app=false",
                "-Demit-xcframework=false",
                "-Doptimize=ReleaseFast",
                "-Dtarget=aarch64-linux-android.28",
                "--system",
                str(sys_dir),
                "--prefix",
                str(prefix),
            ],
            cwd=ghostty_dir,
            env=env,
            check=True,
        )

    if not JNI_SRC.is_file():
        raise RuntimeError(f"JNI source missing: {JNI_SRC}")

    ndk = find_ndk()
    clang = find_ndk_clang(ndk)
    ANDROID_OUT.parent.mkdir(parents=True, exist_ok=True)
    print(f"Linking {ANDROID_OUT.name}...")
    subprocess.run(
        [
            str(clang),
            "-shared",
            "-O2",
            "-fPIC",
            "-fvisibility=hidden",
            "-Wall",
            "-Wextra",
            f"-I{prefix / 'include'}",
            str(JNI_SRC),
            str(lib_a),
            "-llog",
            "-lm",
            "-Wl,-z,max-page-size=16384",
            "-Wl,--strip-debug",
            "-o",
            str(ANDROID_OUT),
        ],
        check=True,
    )
    print(f"Built {ANDROID_OUT} ({ANDROID_OUT.stat().st_size:,} bytes)")


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--fetch-only", action="store_true", help="Only fetch Ghostty and Zig sources.")
    args = parser.parse_args()

    ghostty_dir = ensure_ghostty()
    zig_ver = detect_zig_version(ghostty_dir)
    zig = ensure_zig(zig_ver)
    print(f"Ready: Ghostty at {ghostty_dir}, Zig {zig_ver} at {zig}")
    if args.fetch_only:
        return
    build_android(zig, ghostty_dir)


if __name__ == "__main__":
    main()
