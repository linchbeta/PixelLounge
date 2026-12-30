#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Rebuild the four Pixel Lounge RetroArch Android frontend libraries offline."""

import argparse
import hashlib
import json
import os
from pathlib import Path
import subprocess
import zipfile


HERE = Path(__file__).resolve().parent
ARCHIVE = "6964adf2fc7cffbf0710ba0486ae8d505a0c7f6497e11fcc0f5dedb5dfc87824"
ABIS = ("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
FRONTEND = "libretroarch-activity.so"
# RetroArch embeds __DATE__ in the frontend. Use the release build date
# independent of the local time zone and the day a rebuild is performed.
SOURCE_DATE_EPOCH = "1798588800"  # 2026-12-30 UTC
FLAGS = (
    "-Wno-error=implicit-function-declaration -Wno-error=incompatible-function-pointer-types "
    "-Wno-error=int-conversion -Wno-error=incompatible-pointer-types -Wno-invalid-source-encoding"
)


def prepare(archive, out):
    # Check the exact release archive before extracting any files.
    if hashlib.sha256(archive.read_bytes()).hexdigest() != ARCHIVE:
        raise ValueError("Expected the pinned v1.22.2 source ZIP from docs/BUILD.md")
    out.mkdir(parents=True, exist_ok=False)
    with zipfile.ZipFile(archive) as z:
        z.extractall(out)
    tree = out / "RetroArch-1.22.2"
    subprocess.run(
        ["git", "-c", "core.autocrlf=false", "-c", "core.eol=lf",
         "apply", "--no-index", str(HERE / "pixel-input.patch")],
        cwd=tree, env={**os.environ, "GIT_CEILING_DIRECTORIES": str(out)}, check=True,
    )
    return tree


def build(ndk, tree, jobs):
    runner = ndk / ("ndk-build.cmd" if os.name == "nt" else "ndk-build")
    project = tree / "pkg/android/phoenix-common"
    subprocess.run([
        str(runner), f"-j{jobs}", "APP_ABI=" + " ".join(ABIS),
        "NDK_OUT=obj-54", "NDK_LIBS_OUT=libs-54", "APP_PLATFORM=android-26",
        "APP_SUPPORT_FLEXIBLE_PAGE_SIZES=true", "HAVE_LOGGER=0", "GIT_VERSION=",
        # Discard local debug paths before lld computes the GNU build ID.
        "APP_LDFLAGS=-Wl,--strip-debug", "APP_SHORT_COMMANDS=true", "APP_CFLAGS=" + FLAGS,
    ], cwd=project, env={**os.environ, "SOURCE_DATE_EPOCH": SOURCE_DATE_EPOCH}, check=True)
    return project / "libs-54"


def collect(libs, out, apk):
    lock = json.loads((HERE.parent / "native-lock.json").read_text(encoding="utf-8"))
    different = []
    for abi in ABIS:
        name = f"lib/{abi}/{FRONTEND}"
        data = (libs / abi / FRONTEND).read_bytes()
        path = out / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(data)
        digest = hashlib.sha256(data).hexdigest()
        print(digest, name)
        if digest != lock[name]:
            different.append(name)
    if apk:
        with zipfile.ZipFile(apk) as z:
            for name, expected in lock.items():
                if name.endswith("/" + FRONTEND):
                    continue
                data = z.read(name)
                if hashlib.sha256(data).hexdigest() != expected:
                    raise ValueError("Core checksum mismatch: " + name)
                (out / name).write_bytes(data)
    if different:
        raise SystemExit("Frontend differs from native-lock.json: " + ", ".join(different))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source", required=True, type=Path, help="RetroArch v1.22.2 ZIP")
    parser.add_argument("--out", required=True, type=Path, help="A new directory")
    parser.add_argument("--ndk", type=Path, help="Android NDK r27d directory")
    parser.add_argument("--cores-from", type=Path, help="Reuse only checksum-verified cores from an APK")
    parser.add_argument("--jobs", type=int, default=6)
    parser.add_argument("--prepare-only", action="store_true", help="Only extract the archive and apply the patch")
    args = parser.parse_args()
    if args.jobs < 1:
        parser.error("Expected a positive --jobs value")
    if not args.prepare_only and not args.ndk:
        parser.error("Specify --ndk or --prepare-only")
    out = args.out.resolve()
    tree = prepare(args.source, out)
    if not args.prepare_only:
        libs = build(args.ndk.resolve(), tree, args.jobs)
        collect(libs, out, args.cores_from)


if __name__ == "__main__":
    main()
