# Pixel Lounge 5.0 · Corresponding source

The Android TV interface, local library tools and application changes are provided under GPL-3.0-or-later. See [LICENSE](LICENSE). Copyright 2026 Pixel Lounge contributors. This is an independent project, unaffiliated with the upstream developers. No games, BIOS images or third-party box art are distributed.

## Exact upstream sources for the Android binaries

The APK contains unmodified native libraries from the Libretro Android distribution. [native-lock.json](native-lock.json) lists every ABI and SHA-256. The four source trees below contain the build scripts and sources for these components. Use the linked commit, including submodules. The license texts and additional notices are in [licenses](licenses) and in the APK at assets/licenses. Source is available at no charge.

| Component | Source and build scripts | License |
| --- | --- | --- |
| RetroArch 1.22.2 | [RetroArch 69a4f0e](https://github.com/libretro/RetroArch/tree/69a4f0ea1e8aaf442ae4858f2e7f2b31a1776576) | GPL v3 or later, see also retroarch-open-source-notices.txt |
| FCEUmm | [libretro-fceumm fb919fb](https://github.com/libretro/libretro-fceumm/tree/fb919fb6fa881aaa6279b765d480220579e5c606) | GPL v2 or later, see also fceumm-ntsc.txt |
| mGBA | [libretro/mgba 0756cfb](https://github.com/libretro/mgba/tree/0756cfb071bf1031b60777cfa02efa360a015c32) | MPL 2.0, see also mgba-inih.txt and mgba-libpng.txt |
| Geargrafx | [Geargrafx 9e87198](https://github.com/drhelius/Geargrafx/tree/9e871983493275a77c56829a33d432d940e18f39) | GPL v3, see also geargrafx-THIRD_PARTY.txt and geargrafx-PCECD_seek.txt |

The RetroArch frontend libraries originate from the upstream universal Android APK. The cores originate from the Libretro Android Buildbot. Binary version strings were matched to these upstream revisions. Rebuilding upstream projects with a different NDK or build configuration can change their checksums. The source build supports using the exact release libraries offline or updating the lock after independently building and checking native dependencies.

## Changes and credits

Pixel Lounge contributors adapted the Android activity bridge in 2026 from RetroArch 1.22.2 (RetroActivityCommon, RetroActivityFuture, camera stubs and launch logic). Changes include local-only initialization, a separate game process, the remote and gamepad menu, saves, timing and normal shutdown. The upstream Android Storage Access Framework VFS implementation retains its original license and credits. Native libraries remain unmodified. The launcher, generated interface art and library format are maintained in this repository.

For the complete frontend implementation, tools, source bundle and installation instructions see [Pixel Lounge v5.0.0](https://github.com/linchbeta/PixelLounge/tree/v5.0.0). For defects in these links please report an issue on that repository.
