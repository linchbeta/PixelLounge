# 构建 Pixel Lounge

需要 Python 3.10+、JDK 21、Android SDK Platform 35 和 Build Tools 35.0.0。设置 ANDROID_HOME，确保 java、javac、jar 和 keytool 在 PATH 中。源码自带生成好的美术资源，常规构建不依赖 Gradle、第三方 Python 库或网络。

## 运行库

Java 前端从本仓库源码编译。NDK 组件按 [native-lock.json](../native-lock.json) 固定。可以从 [5.4.0 发布页](https://github.com/linchbeta/PixelLounge/releases/tag/v5.4.0) 下载 APK 放到仓库外。构建脚本只读取校验匹配的 16 个共享库，不会复用旧 DEX、Java 资源或签名。

也可自己提供 `../pl-native/lib/<ABI>/` 目录，每个目录下放入 libretroarch-activity.so、libfceumm_libretro_android.so、libmgba_libretro_android.so 和 libgeargrafx_libretro_android.so。构建时使用 `--native ../pl-native` 代替 `--from-apk` 及其参数。ABI 列表和文件摘要见锁文件。

### 重建修改过的 RetroArch 前端

5.4 的手柄路由、校准和诊断依赖修改过的 `libretroarch-activity.so`。本仓库的 [补丁](../native/pixel-input.patch) 包含全部四个 C 文件的修改。[构建脚本](../native/build.py) 使用上游 Android 的单一编译单元入口 `griffin.c`，保留 Java 与 JNI 接口。直接替换成旧版前端会丢失这些功能。

1. 安装 Git 和 [Android NDK r27d](https://github.com/android/ndk/releases/tag/r27d)（27.3.13750724）。发布包使用 Windows 版工具链、Android API 26，目标为 armeabi-v7a、arm64-v8a、x86、x86_64。
2. 下载 [RetroArch v1.22.2 源码 ZIP](https://codeload.github.com/libretro/RetroArch/zip/refs/tags/v1.22.2)，保存为 `../RetroArch-1.22.2.zip`。对应提交为 [69a4f0e](https://github.com/libretro/RetroArch/tree/69a4f0ea1e8aaf442ae4858f2e7f2b31a1776576)，ZIP 的 SHA-256 为 `6964adf2fc7cffbf0710ba0486ae8d505a0c7f6497e11fcc0f5dedb5dfc87824`。脚本在解压前核对摘要。
3. 在仓库根目录执行下方命令。输出目录必须尚未创建，建议使用短路径、避开空格。只查看修改后的源码可用 `--prepare-only`，无需 NDK。

```powershell
python native/build.py --source ../RetroArch-1.22.2.zip --ndk ../android-ndk-r27d --out ../pl-native --cores-from ../PixelLounge-5.4.0.apk
```

脚本将 `SOURCE_DATE_EPOCH` 设为本版原生库的编译日期，避免 RetroArch 的 `__DATE__` 随重编日期变化。脚本保留解压打补丁后的源码、编译产物和摘要检查结果。可选参数 `--cores-from` 仅从 APK 提取通过摘要校验的 12 个核心库，不会读取 APK 内的 RetroArch 前端库。省略此参数时，请自行补齐核心库。之后在下节签名示例中使用 `python build.py --native ../pl-native --keystore ../local.p12`。

[NOTICE.md](../NOTICE.md) 列出三个未修改核心的上游提交及许可证。独立构建核心时请按各提交说明递归获取所需子模块，并使用各自的 Android 构建脚本。工具链或编译选项不同可能导致输出摘要变化。脚本报告差异后会保留产物。自行维护发行版时，请先核对源码、构建差异及许可证，再更新本地锁文件和组件声明。

## 构建和签名

下面以 PowerShell 为例。签名密钥请放在源代码目录外，保留备份，后续更新需要同一把密钥。密钥密码经进程环境变量传递，不写入脚本。

```powershell
$secret = Read-Host "Keystore password" -AsSecureString
try {
    $env:PIXEL_KEY_PASS = [System.Net.NetworkCredential]::new("", $secret).Password
    # 仅第一次运行下行，已有密钥时跳过
    keytool -genkeypair -alias pixellounge -keyalg RSA -keysize 3072 -validity 10000 -storetype PKCS12 -keystore ../local.p12 -storepass:env PIXEL_KEY_PASS -dname "CN=Android Local Build"
    python build.py --from-apk ../PixelLounge-5.4.0.apk --keystore ../local.p12
} finally {
    Remove-Item Env:PIXEL_KEY_PASS -ErrorAction SilentlyContinue
}
```

输出到 dist/PixelLounge.apk。脚本会校验 APK 签名及 ZIP 对齐。也可用 `--tools <目录>` 指定包含 aapt2、zipalign、android.jar、r8.jar 和 apksigner.jar 的独立工具目录，Windows 可执行文件带 .exe 后缀。自签名 APK 无法直接覆盖不同签名的安装，卸载前请保护自己的数据。

## 验证

```sh
python -B tests/test_pack.py
python -B tests/test_pad_settings.py
mkdir -p dist/test
javac -encoding UTF-8 --release 8 -d dist/test app/src/local/brick/player/QuickStates.java tests/QuickStatesTest.java
java -cp dist/test local.brick.player.QuickStatesTest dist/test
```

测试请使用全新的空目录。pack.py 覆盖目录结构、文件过滤与重复检测。手柄测试使用模拟设备验证按键、校准和分配逻辑。Java 用合成状态文件验证位置隔离、备份、删除、损坏拒绝与恢复。测试不需要游戏或实体手柄。

如需重新生成界面素材，安装 Pillow 9.5 或更新版并在项目根目录执行 `python tools/art.py`。该脚本还会用 profiles 中的配置和绘制的画框生成 app/assets/runtime.zip。该文件仅包含显示素材与按键配置。
