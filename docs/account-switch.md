# Bigme 助手

助手只支持机主账号 `0` 和儿童账号 `10`。切换账号不会替你解锁机主；交给儿童前，请先给机主设置 PIN 或密码。

## 安装和升级

把 `bigme-assistant-module.zip` 放到机主的 `Download` 目录。在 **Magisk → 模块 → 从本地安装** 选中 ZIP，装完重启。不要单装 APK：模块同时安装第 4 键用的 Home 应用、系统权限和前光 SELinux 规则。模块不运行后台服务，也不给助手 Root。

用原签名升级时，提高模块和有改动的 APK 的版本号，直接用新版 ZIP 覆盖即可。丢失原签名时，先移除旧模块并重启，再用新签名安装。需要停用时，见[恢复手册](recovery.md#disable-the-switch-module)。

也可以用 ADB 安装。先确认[恢复通道](adb.md)并固定设备序列号，再运行：

```sh
adb -s "$ADB_SERIAL" push bigme-assistant/build/bigme-assistant-module.zip /data/local/tmp/bigme-assistant-module.zip
adb -s "$ADB_SERIAL" shell 'su -c "magisk --install-module /data/local/tmp/bigme-assistant-module.zip"'
adb -s "$ADB_SERIAL" reboot
```

## 构建

需要 Python 3.9+、JDK 17、Android SDK Platform 34 和 Build Tools 34.0.0。`ANDROID_BUILD_TOOLS` 可指定其他版本，`AAPT_BINARY` 可指定单独安装的 `aapt`。

```sh
export JAVA_HOME="/path/to/jdk"
export ANDROID_HOME="/path/to/android-sdk"
export B6_SIGNING_DIR="/path/to/private-signing"
python3 bigme-assistant/build.py
```

首次生成签名时加 `--generate-key`。把 `signing.p12` 和 `signing-password` 一起加密备份在仓库之外，后续升级继续用同一套签名。输出文件是 `bigme-assistant/build/bigme-assistant-module.zip`。

## 使用

- **亮度调节**：拖动时预览，松手时保存；按 `−` 或 `+` 立即保存一档。两个账号都修改机主当前的灯光预设，与原厂控制中心共用。唤醒也要用同一套值时，需装 [0.6 固件补丁](restore-setup.md#全局前光)。
- **Wi-Fi**：飞行模式下若系统拒绝直接切换，机主会跳到 WLAN 设置，儿童只收到提示。助手不改飞行模式或休眠策略。
- **Wi-Fi 传书**：打开当前账号的原厂传书界面。两个账号共用端口 `58888`；遇到 `Address already in use` 时，回到占用端口的账号结束传书并退出界面。助手不会强停另一账号的传书。
- **最近任务**：只列当前账号的应用，不列 Home 和传书。点应用切换，点 `×` 停止；停止可能中断下载或通知。
- **回到桌面**：返回当前账号的桌面。儿童第 4 键走独立 Home 应用。第 5 键打开助手，再按一次关闭并返回原应用。

## 安装后检查

重启后确认助手安装在 `/system/priv-app/B6UserSwitch/`，儿童账号能找到 `dev.local.b6keyhome`。若亮度不能保存，从 Root Shell 给机主助手授权：

```sh
cmd appops set --user 0 dev.local.b6userswitch WRITE_SETTINGS allow
```

在两个账号分别试调光，检查控制中心和助手档位一致，唤醒后也保留同一套亮度。确认最近任务不跨账号，回机主仍要求凭据。让儿童在书里连续按两次第 5 键，确认能打开助手并回原书；在最近任务面板里也试一次。测试关闭 Wi-Fi 前，先确认有 USB ADB 等恢复通道。
