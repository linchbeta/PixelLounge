# Pixel Lounge

**Install one APK, import your games and start with the TV remote.** Pixel Lounge is an offline library and player for Android TV and Google TV. It requires Android 8.0 or later. The interface is in Simplified Chinese.

[Download the APK and packer](https://github.com/linchbeta/PixelLounge/releases/latest) · [11 full-size screenshots](TOUR.md) · [Build from source](BUILD.md)

![The library carousel running on a first-generation Mi Box S](screenshots/library.png)

These 1080p captures show the public 5.0 release on a Mi Box S. The four examples and the lighthouse sailing scene were created for this demonstration. The demo programs are not bundled with the app.

## Controllers in 5.4

Install the new APK over the public 5.0 release to keep your library. In 设置 → 手柄管理, you can choose a preferred player-one model, test buttons, calibrate the left stick and remap buttons per model. Two controllers with the same Bluetooth name can occupy separate ports. Identical models share settings and may swap positions after reconnecting.

In the game details screen, 共享菜单按键 cycles through independent controls (default), forwarding player two's Select and Start to player one, and adding both pads' LB/RB as player one's B/A. Shoulder shortcuts stay active during gameplay. Hold Back or Start for a second, release and choose 输入诊断 to compare Android input, RetroPad mapping and the buttons sent to the core. [Controller guide with screenshots](CONTROLLERS.md)

## What gets easier on a TV?

- **Skip core setup.** The APK includes RetroArch and three cores. The player selects a core for each platform automatically.
- **Try a simple game before pairing a controller.** On the supported Xiaomi Bluetooth remote, use the direction pad to move, OK for RetroPad A and a short press of Back for B. Hold Back for about a second and release to reach Start, Select and saves. For simultaneous button presses or two players, use gamepads.
- **Resume by sight.** Choose a thumbnail instead of remembering a slot number. Save and exit keeps a separate snapshot, leaving your three manual slots intact.

| Search by title or pinyin initials | Pick up where you left off |
| --- | --- |
| ![Typing DT with the direction pad matches the lighthouse demo](screenshots/search.png) | ![Sunset, daylight and moonlight snapshots in the same game](screenshots/resume.png) |
| Enter just the first two initials of 灯塔夜航 to find the demo. | Select the moonlit bay to resume, or the sunset to revisit the first stage. |

| In-game menu | Controls for just one game |
| --- | --- |
| ![A remote-accessible overlay includes Start, Select, saves and exit](screenshots/menu.png) | ![Swapping A and B for player one](screenshots/buttons.png) |

## Bring your own library

No games, BIOS files or game download services are included. Only use content you are entitled to use. The included cores are FCEUmm, mGBA and Geargrafx.

1. On a computer, create a games directory. Add any of FC (.nes), GB (.gb), GBC (.gbc), GBA (.gba) and PCE (.pce) as uppercase folders. Put uncompressed cartridge images inside. File stems become titles. Optional subfolders provide categories.
2. Run `python pack.py games` with Python 3.10+. See [library specification](LIBRARY.md) for the UTF-8 manifest and content-addressed ZIP structure.
3. Copy PixelLounge.zip to the TV and open it in the app. Without a system file picker, place it under `Android/media/org.pixellounge.tv/` and reopen the app. Each import replaces the catalog. Include all games you intend to keep.
4. Select a game with OK or A. Use LB/RB for tabs, X to favorite and Y to search. Hold Back or Start for about one second and release for the game menu. Back or B dismisses menus.

Each game supports two player-specific button layouts, foreground play time, three manual save slots and an exit slot. Open 存档管理 in the details page to back up, delete or restore snapshots. Copy the entire Backups folder under the app's media directory to another location before uninstalling. Snapshots do not include battery saves or library preferences. Only restore backups you trust.

No account or network permission is required. No analytics, ads or cloud storage. FC and an original GBA demonstration were tested on a first-generation Mi Box S running Android 12 with a 32-bit app environment. The in-game remote profile targets Xiaomi RC (2717:32b9). Other remotes may only work in menus. With two gamepads connected at launch, the remote is reserved for menus.

Project code is GPL-3.0-or-later. Upstream components retain their own licenses. [Notices and corresponding source](../NOTICE.md).
