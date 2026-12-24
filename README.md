<p align="center"><img src="app/res/drawable-nodpi/banner.png" width="320" alt="Pixel Lounge"></p>

# 像素客厅 · Pixel Lounge

把自己的怀旧游戏带到电视上。用遥控器浏览、搜索和管理存档，接上蓝牙手柄就能玩。界面为简体中文，支持 Android TV 和 Google TV，最低 Android 8.0。

[下载 APK](https://github.com/linchbeta/PixelLounge/releases/latest) · [游戏包格式](docs/LIBRARY.md) · [从源码构建](docs/BUILD.md) · [English](docs/EN.md) · [第三方源码与许可](NOTICE.md)

<p align="center"><img src="app/assets/poster-fc.webp" width="22%" alt="FC"> <img src="app/assets/poster-gb.webp" width="22%" alt="GB"> <img src="app/assets/poster-gba.webp" width="22%" alt="GBA"> <img src="app/assets/poster-pce.webp" width="22%" alt="PCE"></p>

## 第一次使用

1. 从 Releases 安装 APK。已内置模拟器运行库和三个核心，不需要单独安装 RetroArch。项目不提供游戏、BIOS、游戏截图或下载源。
2. 在电脑上建一个 games 文件夹，按下表添加自己有权使用的游戏。下载仓库根目录的 [pack.py](pack.py)，使用 Python 3.10 或更新版本执行 `python pack.py games`。在当前目录得到 PixelLounge.zip。
3. 将 ZIP 复制到电视，进入应用选择文件。缺少文件选择器的电视可以将 ZIP 放到内置存储的 `Android/media/org.pixellounge.tv/PixelLounge.zip`，打开应用按提示导入。导入完成后可移走这个 ZIP。
4. 选中游戏，按 OK 或 A 进入详情，再选择开始。手柄 ≡ 可从列表快速启动。游戏中长按返回或 ≡ 约一秒后松开，打开游戏菜单。

| 文件夹 | 文件扩展名 | 核心 |
| --- | --- | --- |
| FC | .nes | FCEUmm |
| GB、GBC、GBA | .gb、.gbc、.gba | mGBA |
| PCE | .pce | Geargrafx |

导入新包会替换整个游戏目录，请在一个包里放入希望保留的全部游戏。改名不改变存档关联。详情见[打包说明](docs/LIBRARY.md)。

## 客厅操作

| 位置 | 操作 |
| --- | --- |
| 首页 | LB / RB 循环切换七个栏目。遥控器向上进入栏目，向下进入最近游玩。 |
| 游戏列表 | 左右翻页，X 或菜单键收藏，Y 搜索。可按拼音首字母、平台或标题查找。 |
| 游戏详情 | 显示最近的存档画面、游玩时长和按键布局。游戏菜单及后台时间不计入时长，异常中止可能丢失最近约 30 秒的统计。 |
| 独立按键 | 选择玩家一或二，依次选择两个 RetroPad 输入位置交换功能，最后保存。只影响这款游戏，重新启动游戏后生效。 |
| 游戏内 | 标准位置下 Xbox B 对应 RetroPad A，Xbox A 对应 B。遥控器 OK 对应 A，短按返回对应 B。双人游戏建议配对两只手柄再启动。 |
| 游戏菜单 | 可发送 START、SELECT，保存或读取即时存档，也可以保存退出或直接退出。按系统主页不会触发存档。 |

## 存档与备份

每款游戏有 3 个手动位置、1 个退出位置。首页「存档」按最近保存时间排序。可根据缩略图和时间续玩，也可以从头开始。游戏内自带的保存功能仍可用。

在「游戏详情 → 存档管理」备份、删除或还原某个位置。删除会先创建并校验一份新备份。恢复已有位置也会先备份当前版本。即时存档 ZIP 存放在 `Android/media/org.pixellounge.tv/Backups/<游戏 ID>/`，可将整个 Backups 文件夹复制到电脑保管，恢复时放回原目录并导入同一游戏。**卸载或清除应用数据前请另存备份。** 这些 ZIP 只包括即时存档和可用的截图，不包括游戏、原生电池存档、收藏、时长或按键。只加载可信的自用存档，跨版本或跨核心的兼容性不保证。

## 隐私和兼容性

应用无需账号，未声明网络权限，不含广告、统计 SDK、云同步或在线内容服务。文件和统计保存在设备上。系统输入法和文件选择器由设备提供。分享游戏包和存档时请留意标题、分类、截图及个人进度。

通用 APK 包含 armeabi-v7a、arm64-v8a、x86 和 x86_64。已在一代 Mi Box S 的 Android 12、32 位应用环境下验证 FC 的首次导入、启动、存取档、备份、删除及恢复。其余平台、其他 Android 版本、PS 手柄和双实体手柄尚未全部实机验证。部分电视没有可用的系统文件选择器。为电视遥控器和手柄设计，未优化触屏。

## 许可

Pixel Lounge 项目代码按 [GPL-3.0-or-later](LICENSE) 发布。第三方代码、核心及附属组件遵循各自的许可。见[变更说明、原始许可和对应源码](NOTICE.md)。提交问题时请勿上传 ROM、BIOS、签名材料或包含敏感信息的日志。
