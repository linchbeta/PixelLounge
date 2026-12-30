# Pixel Lounge 5.4 · Corresponding source

The Android TV interface, local library tools and application changes are provided under GPL-3.0-or-later. See [LICENSE](LICENSE). Copyright 2026 Pixel Lounge contributors. This is an independent project, unaffiliated with the upstream developers. No games, BIOS images or third-party box art are distributed.

## Exact upstream sources for the Android binaries

The APK contains a locally built RetroArch frontend with the Pixel Lounge input changes and three unmodified Libretro cores. [native-lock.json](native-lock.json) lists every ABI and SHA-256. The four source trees below contain the upstream sources and build scripts. Use the linked revisions, including any required submodules, together with the frontend patch and build script in this repository. The license texts and additional notices are in [licenses](licenses) and in the APK at assets/licenses. Source is available at no charge.

| Component | Source and build scripts | License |
| --- | --- | --- |
| RetroArch 1.22.2 | [RetroArch 69a4f0e](https://github.com/libretro/RetroArch/tree/69a4f0ea1e8aaf442ae4858f2e7f2b31a1776576), [Pixel Lounge patch](native/pixel-input.patch) and [build script](native/build.py) | GPL v3 or later, see also retroarch-open-source-notices.txt |
| FCEUmm | [libretro-fceumm fb919fb](https://github.com/libretro/libretro-fceumm/tree/fb919fb6fa881aaa6279b765d480220579e5c606) | GPL v2 or later, see also fceumm-ntsc.txt |
| mGBA | [libretro/mgba 0756cfb](https://github.com/libretro/mgba/tree/0756cfb071bf1031b60777cfa02efa360a015c32) | MPL 2.0, see also mgba-inih.txt and mgba-libpng.txt |
| Geargrafx | [Geargrafx 9e87198](https://github.com/drhelius/Geargrafx/tree/9e871983493275a77c56829a33d432d940e18f39) | GPL v3, see also geargrafx-THIRD_PARTY.txt and geargrafx-PCECD_seek.txt |

The release builds libretroarch-activity.so from the [v1.22.2 source archive](https://codeload.github.com/libretro/RetroArch/zip/refs/tags/v1.22.2) with Android NDK r27d and API 26. [Build instructions](docs/BUILD.md) record the archive digest, patch application, configuration and commands. The cores originate from the Libretro Android Buildbot and match the same core binaries shipped in Pixel Lounge 5.0. Their binary version strings were matched to the revisions above. Different toolchains or build configurations can change checksums.

## Changes and credits

Pixel Lounge contributors modified the RetroArch Android input driver, joypad driver, input dispatch and automatic configuration task in 2026. The patch adds two-player port selection and reconnection, device capabilities and key overrides, joystick calibration, shared menu buttons and input diagnostics. It also updates Android event polling for the build toolchain.

Pixel Lounge contributors adapted the Android activity bridge in 2026 from RetroArch 1.22.2 (RetroActivityCommon, RetroActivityFuture, camera stubs and launch logic). Changes include local-only initialization, a separate game process, the remote and gamepad menu, saves, timing and normal shutdown. The upstream Android Storage Access Framework VFS implementation retains its original license and credits. The launcher, generated interface art and library format are maintained in this repository.

For the complete frontend implementation, tools, source bundle and installation instructions see [Pixel Lounge v5.4.0](https://github.com/linchbeta/PixelLounge/tree/v5.4.0). For defects in these links please report an issue on that repository.
