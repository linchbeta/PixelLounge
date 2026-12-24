# Pixel Lounge

An offline, controller-friendly Android TV library and player. The interface is in Simplified Chinese. Android 8.0 or later is required. [Download the APK](https://github.com/linchbeta/PixelLounge/releases/latest) or [build from source](BUILD.md).

## Bring your own library

No games, BIOS files, game screenshots or download services are included. Only use content you are entitled to use. The release includes the RetroArch runtime, FCEUmm, mGBA and Geargrafx.

1. On a computer, create a games directory. Add any of FC (.nes), GB (.gb), GBC (.gbc), GBA (.gba) and PCE (.pce) as uppercase folders. Put uncompressed cartridge images inside. File stems become titles. Optional subfolders provide categories.
2. Run `python pack.py games` with Python 3.10+. See [library specification](LIBRARY.md) for the UTF-8 manifest and content-addressed ZIP structure.
3. Copy PixelLounge.zip to the TV and open it in the app. Without a system file picker, place it under `Android/media/org.pixellounge.tv/` and reopen the app. Each import replaces the catalog. Include all games you intend to keep.
4. Select a game with OK or A. Use LB/RB for tabs, X to favorite and Y to search. Hold Back or Start for about one second and release for the game menu. Back or B dismisses menus.

Each game supports two player-specific button layouts, foreground play time, three manual save slots and an exit slot. Open 存档管理 in the details page to back up, delete or restore snapshots. Copy the entire Backups folder under the app's media directory to another location before uninstalling. Snapshots do not include battery saves or library preferences. Only restore backups you trust.

No account or network permission is required. No analytics, ads or cloud storage. FC was tested on a first-generation Mi Box S running Android 12 with a 32-bit app environment. Other platforms and controllers may behave differently.

Project code is GPL-3.0-or-later. Upstream components retain their own licenses. [Notices and corresponding source](../NOTICE.md).
