# 构建 Pixel Lounge

需要 Python 3.10+、JDK 21、Android SDK Platform 35 和 Build Tools 35.0.0。设置 ANDROID_HOME，确保 java、javac、jar 和 keytool 在 PATH 中。源码自带生成好的美术资源，常规构建不依赖 Gradle、第三方 Python 库或网络。

## 运行库

Java 前端从本仓库源码编译。NDK 组件按 [native-lock.json](../native-lock.json) 固定。可以从同一版本的 [Releases](https://github.com/linchbeta/PixelLounge/releases/tag/v5.0.0) 下载 APK 放到仓库外。构建脚本只读取校验匹配的 16 个共享库，不会复用旧 DEX、Java 资源或签名。

也可自己提供 native/lib/<ABI>/ 目录，每个目录下放入 libretroarch-activity.so、libfceumm_libretro_android.so、libmgba_libretro_android.so 和 libgeargrafx_libretro_android.so，构建时使用 `--native ../native` 代替 `--from-apk` 及其参数。ABI 列表和文件摘要见锁文件。

[NOTICE.md](../NOTICE.md) 列出各上游的源码提交及构建脚本。自行编译原生组件时应递归获取其子模块，依各提交的 Android 构建说明使用 NDK 编译对应平台，保留 JNI 包名和接口。不同工具链会改变摘要。若维护自己的发行版，应先核对来源和许可，再更新锁文件及组件声明。以下步骤验证前端构建，不保证不同 NDK 能逐字节复现上游产物。

## 构建和签名

下面以 PowerShell 为例。签名密钥请放在源代码目录外，保留备份，后续更新需要同一把密钥。密钥密码经进程环境变量传递，不写入脚本。

```powershell
$secret = Read-Host "Keystore password" -AsSecureString
try {
    $env:PIXEL_KEY_PASS = [System.Net.NetworkCredential]::new("", $secret).Password
    # 仅第一次运行下行，已有密钥时跳过
    keytool -genkeypair -alias pixellounge -keyalg RSA -keysize 3072 -validity 10000 -storetype PKCS12 -keystore ../local.p12 -storepass:env PIXEL_KEY_PASS -dname "CN=Android Local Build"
    python build.py --from-apk ../PixelLounge-5.0.0.apk --keystore ../local.p12
} finally {
    Remove-Item Env:PIXEL_KEY_PASS -ErrorAction SilentlyContinue
}
```

输出到 dist/PixelLounge.apk。脚本会校验 APK 签名及 ZIP 对齐。也可用 `--tools <目录>` 指定包含 aapt2、zipalign、android.jar、r8.jar 和 apksigner.jar 的独立工具目录，Windows 可执行文件带 .exe 后缀。自签名 APK 无法直接覆盖不同签名的安装，卸载前请保护自己的数据。

## 验证

```sh
python -B tests/test_pack.py
mkdir -p dist/test
javac -encoding UTF-8 --release 8 -d dist/test app/src/local/brick/player/QuickStates.java tests/QuickStatesTest.java
java -cp dist/test local.brick.player.QuickStatesTest dist/test
```

测试请使用全新的空目录。pack.py 覆盖目录结构、文件过滤与重复检测。Java 用合成状态文件验证位置隔离、备份、删除、损坏拒绝与恢复。测试不需要游戏。

如需重新生成界面素材，安装 Pillow 9.5 或更新版并在项目根目录执行 `python tools/art.py`。该脚本还会用 profiles 中的配置和绘制的画框生成 app/assets/runtime.zip。该文件仅包含显示素材与按键配置。
