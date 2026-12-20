# 恢复与换机手册

从零重建配置，不是把旧设备的数据分区还原到新设备。适用于已经 Root、可通过 ADB 管理的设备。

## 给新对话的指令

把包含 `screensaver/firmware/` 的仓库路径或链接和下面这段一起给 agent。全新安装不需要旧主机上的文件。不要在聊天中粘贴密钥、密码或设备备份。

> 请先读这个仓库里的 `docs/restore-setup.md`。目标是在已 Root 的设备上恢复大我 B6 配置。先只读检查型号、固件、ADB 恢复通道和 Android 用户；列出可以恢复和必须重新验证的项目。不要把旧固件的补丁套到其他型号或固件上。按手册逐项实施和验收，不改机主凭据，不放开儿童 Settings，不复制旧设备的账号数据。在重启、切换前台账号前先告诉我。

## 先区分设备

| 情况 | 做法 |
| --- | --- |
| 同一台 B6 重置，固件没变 | 核对实机后按下面顺序重建。重置会清掉用户和数据；检查 Magisk 模块和持久设置是否还在，不直接假定。 |
| 另一台同型号 B6、同一固件 | 也要核对固件和接口，不复制旧机的分区镜像、校准或账号数据。 |
| 不同型号或不同固件 | 把这套配置当作需求清单。重新验证用户类型、功能和接口，再决定移植哪些部分。不要安装旧屏保 ZIP，不要照搬旧 APK 的特权配置、按键组件列表、前光 SELinux 规则或充电写入命令。 |

对照[设备检查](device-checks.md)，固定 ADB 序列号，确认机主凭据和 USB ADB 恢复通道。已知环境是 B6 Color、Android 14、MT6765、`Bigme_V1.020260923`、机主 `0` 和原生限制用户 `10`。创建儿童用户后如果 ID 不是 `10`，先停下来。助手、Home 和脚本都固定了该 ID。

## 重建顺序

1. 先用 USB 检查；可选[无线 ADB](adb.md)。机主在设备上设置并保管 PIN 或密码。可以先创建和配置限制用户，但机主凭据未设置时，不能防止儿童切回机主账号。恢复期间若息屏会断开无线 ADB，可临时延长机主的息屏时间，完成后改回原值。不改原厂深度休眠的 Wi-Fi 和飞行模式设置。
2. 按[儿童账号](child-profile.md)创建限制用户并安装官方 inkOS 和 KOReader。同固件恢复出厂后，书架、WiFi Import 和 ColorDict 仍在。
3. 按[Bigme 助手](account-switch.md)构建签名包，通过 Magisk 安装并重启。核对版本、两只 APK、机主的 `WRITE_SETTINGS` 和前光策略。
4. 在机主账号预览并应用儿童白名单。切到儿童账号后，[导入 inkOS 桌面预设](child-profile.md#inkos-home)并核对四个入口，再[配置按键](child-input.md)并保留回滚 JSON。
5. 重启后实按 1 到 5 键。打开词典后按 5、再按 4，确认中间不显示词典就回到 inkOS。确认最近任务不列其他账号的应用，停掉最后一个会退出。若按键没响应，按儿童按键文档初始化后台组件，不要开启 Settings。
6. [充电限制](charging.md)单独恢复。先确认 MediaTek 充电节点的行为，没有别的控制脚本，再装 80% 停、75% 恢复的脚本。
7. 恢复[机主阅读配置](../reader-setup/README.md)。书籍和词库按[账号分别恢复](child-profile.md#storage)。
8. 屏保放到最后，按下一节单独处理。用实体屏幕观察两边账号的息屏、唤醒和前台恢复；不要把日志或截图当作墨水屏实际刷新成功的证明。

## 恢复出厂后检查 Magisk

实测此固件通过系统恢复出厂后，修改过的 boot 和 Magisk 31.1 守护进程还在，但管理器、Shell 授权、`/data/adb/magisk`、模块和固定 ADB 端口都需恢复。先安装相同版本的官方管理器，由机主授权 Shell，用 `/debug_ramdisk/su -c id` 验证。重启前 `su` 可能不在 Shell 的 `PATH` 中。

`magisk --install-module` 报 `Incomplete Magisk install` 时，先检查 `/data/adb/magisk` 是否缺失。如果守护进程仍工作且只是运行文件缺失，用同版本同架构官方 APK 内的 `app_functions.sh` 中的 `fix_env` 补齐运行文件，然后运行 `env_check '31.1' 31100` 核对。`fix_env` 会替换目标目录内容，只对已确认缺失的目录使用这条恢复路径。不需要刷 boot。修复后恢复持久 ADB 端口和模块，再重启验证。

## 屏保是独立的固件补丁

独立模块 `b6_native_screensaver` 替换一份框架 JAR：原厂屏保按当前账号启动，唤醒关闭同一账号的屏保。新版还会在启动儿童屏保前纠正一项会导致深睡崩溃的设置。不随助手安装。

- 仅适用于 `Bigme_V1.020260923`。原厂 `/system/framework/services.jar` 的 SHA-256 为 `1aeebf91bc59e25c5b45b1b76846e2690f72c439e84eb78508db77f1ea716cdb`；原屏保补丁为 `e6430e6759d5b278731c1c69b527736f42a54eb7540bd6424c2d42b5bb24c19d`；深睡修复版为 `ec6d2c77c59dde9891904360aaa1e8500610ae02b12dd27bbceba0e219ed54dc`。不匹配就停，不手工改哈希绕过。
- 优先确认 USB ADB 等独立恢复通道。同固件也实测过用持久 Wi‑Fi ADB 完成诊断回退并重连；只有 Wi‑Fi 时，请让人在设备旁等候，不要只靠远程连接。用 Magisk 安装 `b6-rollback-to-accepted-check.zip`。诊断包的试用和回退都是已验收的原屏保补丁。不要确认诊断试用；等 75 秒超时并再次重启，检查 `rolled-back`、原屏保补丁哈希和 ADB 重连。诊断没通过就不要装正式包。
- 诊断通过后，用 Magisk 安装同一模块的 `b6-child-screensaver-policy-update.zip`，重启后有 600 秒确认窗口。超时会重启并恢复原屏保补丁；不会叠装模块。更新前确认暂存模块没有旧的 `accepted`、`armed`、`expired`、`rolled-back` 或 `disable`。不要直接覆盖 `/system/framework`。
- 核对已启动的框架哈希，确认原厂屏保能正常启停、实体屏能恢复。深睡修复版还要验证儿童息屏至少 90 秒、Wi-Fi 先关闭再恢复、唤醒回原应用。通过后才以 root 在 `/data/adb/modules/b6_native_screensaver/` 内把本次启动的 `armed` 原子改名为 `accepted`。确认 `armed` 等于本次 `/proc/sys/kernel/random/boot_id` 且不存在 `expired` 或 `disable`。到期不确认就让它回滚，不预先创建 `accepted`。
- 要停用时用 Magisk 的模块开关，重启并核对原厂 JAR 哈希。不要手动启动原厂 `ScreenSaveActivity` 来补救；它可能不走正常的退出流程。

### 全局前光

配合助手 1.31，在已验收的 0.5 上安装同模块的 `b6-owner-frontlight-update.zip`（0.6），让唤醒也使用机主亮度。600 秒内未确认则回到 0.5。

将已验收的 0.5 `services.jar` 从设备拉到仓库外，用 JDK 17 和相同的 smali 依赖构建：

```sh
adb -s "$ADB_SERIAL" pull /system/framework/services.jar /path/to/accepted-services.jar
python3 screensaver/build.py --smali-libs "$ANDROID_HOME/cmdline-tools/latest/lib" \
  --accepted-framework /path/to/accepted-services.jar
```

### 从源码构建深睡修复包

设置 `JAVA_HOME` 和 `ANDROID_HOME`。需要 JDK 17、Android SDK platform 34、Build Tools 34.0.0，以及含 `smali-dexlib2` 3.0.3 和依赖的目录。

```sh
python3 screensaver/build.py --smali-libs "$ANDROID_HOME/cmdline-tools/latest/lib"
```

构建校验仓库里的原厂 JAR，从源码生成旧版回退框架并核对其已验收的哈希，再构建新版并运行路由检查。两个 ZIP 都输出到 `screensaver/build/`。不需要私有备份中的旧 ZIP，也不需要助手签名。构建成功不代替实机试用。

### 儿童深睡后屏保不退出

儿童账号隐藏 Settings 后，原厂深睡定时器仍会尝试通过 `com.android.SettingProvider` 开飞行模式。这一步失败会让原厂屏保进程崩溃。深睡修复版在每次启动儿童屏保前，把 `deepsleep_open_airplane` 从 `1` 改回 `0`；可在 `B6LogoRouting` 日志里核对。开机后首次进入儿童账号时，读到 `1` 是正常的，要等实际息屏再确认。

如果还在用原屏保补丁，日志出现 `DeepSleepAlarm` 和 `Unknown authority com.android.SettingProvider` 时，可临时跳过儿童账号的飞行模式自动切换：

```sh
adb -s "$ADB_SERIAL" shell settings --user 10 put system deepsleep_open_airplane 0
```

这不开放 Settings，不改机主配置，也不改儿童的 Wi-Fi 或蓝牙设置。B6 上原厂 `com.xrz.settings` 的 `Application.onCreate()` 会在进程启动时把当前账号的值写回 `1`，不检查已有值。初始化广播本身不重置；如果它启动了尚未运行的后台，就会执行这段代码。重启后等 `u10_system com.xrz.settings` 出现，再查值并按需重设。

验收时让儿童保持息屏至少 90 秒，再按电源键；确认 Wi-Fi 恢复、屏保自行退出、原应用回到前台。要回滚，恢复记录的原设置值（本机为 `1`）。

### 可选：只给儿童换成狐狸图

第 4 键的图随 Home APK 安装。若要给儿童的原厂屏保也用同一张图，在上述固件验证通过后：

- 保持儿童屏保未打开。确认共用的 `/data/xrz/standby.png` 不存在；如果已存在，不删除或覆盖它。
- 把 `bigme-assistant/home-res/drawable-nodpi/home_fox.png` 放到 `/data/user_de/10/com.xrz.standby/files/bigme-home-fox.png`。在儿童的 `/data/user_de/10/com.xrz.standby/shared_prefs/xrz_settings.xml` 内设置 `screensaver_config_style`（整数 `1`）、`UpgradeSwitch`（布尔值 `false`）和 `screensaver_config_1`（字符串 `{"style":1,"imageStyle":0,"clock_type":1,"photo_path":["/data/user_de/10/com.xrz.standby/files/bigme-home-fox.png"]}`）。已有配置就先备份，只合并这些键。图片和 XML 归儿童 `com.xrz.standby` 数据目录的 UID/GID，权限 `0660`，并用 `restorecon` 校正文件标签。
- 重启后，验证儿童自动息屏显示新图、醒来回到原应用，机主仍用旧屏保。回滚时恢复儿童原先的配置，原来没有 `xrz_settings.xml` 就移出新建的文件，再重启。不改机主或共用路径。

## 需要备份的东西

- 若要覆盖升级已安装的助手，把原签名文件 `signing.p12` 和 `signing-password` 一起保存在仓库外的加密存储，构建时通过 `B6_SIGNING_DIR` 指定。没有原签名时按[重新部署步骤](account-switch.md#安装和升级)处理。
- 另存儿童按键回滚 JSON（如果通过脚本生成），以及各账号自己的书和词库。不要提交签名、分区镜像、第三方 APK、账号数据、截图或设备标识。机主 PIN 不写入脚本、文档或 Git。

遇到故障先按[回滚与维护](recovery.md)处理，再继续下一项。
