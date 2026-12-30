# 大我 B6 配置工具包

适用于已 Root 的大我 B6 Color。实测环境为 Android 14、MT6765、`Bigme_V1.020260923`、Magisk 31.1。默认机主用户为 `0`，儿童限制用户为 `10`。本仓库不负责解锁、Root 或刷固件。

## 重置或换机

按[恢复与换机手册](docs/restore-setup.md)检查设备并重建配置。交给新对话里的 agent 时，提供仓库路径和手册里的指令。不同型号或固件不能直接套用。

## 功能

| 功能 | 说明 |
| --- | --- |
| [设备检查](docs/device-checks.md) | 识别设备、固件、用户和恢复通道 |
| [无线 ADB](docs/adb.md) | 使用 `persist.adb.tcp.port`；不要把 5555 端口暴露到互联网 |
| [充电限制](docs/charging.md) | 80% 暂停充电，75% 恢复 |
| [Bigme 助手](docs/account-switch.md) | 切换账号、调节冷暖前光、开关 Wi-Fi、回桌面、管理本账号最近任务 |
| [儿童账号](docs/child-profile.md) | Android 原生限制用户、应用白名单、inkOS 桌面、Wi-Fi 导书 |
| [儿童按键](docs/child-input.md) | 1 大我书架、2 KOReader、3 词典、4 回桌面、5 助手；从屏幕边缘滑动返回 |
| [E Ink 应用策略](docs/eink-policy.md) | 区分当前档位和保存值；恢复或删除单个 App 的策略 |
| [原厂屏保修复](docs/restore-setup.md#屏保是独立的固件补丁) | 独立 Magisk 模块 `b6_native_screensaver`；仅用于已验证的 `Bigme_V1.020260923` 原厂框架，不随助手安装 |
| [回滚与维护](docs/recovery.md) | 恢复桌面、停用模块和充电脚本 |

[机主阅读配置](reader-setup/README.md)包含 KOReader 初始化、字体下载和 MiXplorer 导入。

## TXT 转 EPUB

用 [脚本](scripts/txt-to-epub.py)把 TXT 转成带章节目录的 EPUB。不需要连接 B6，也不需要第三方 Python 库。

```sh
python3 scripts/txt-to-epub.py "小说.txt" "小说.epub"
```

默认按「第 1 章」「第一卷 第一章 标题」「卷二」「后记」等独立行分节。相邻的卷标题和章标题各有目录链接，但不会单独生成只有卷标题的一页。每行非空正文保留为一个段落。不修改 TXT，也不覆盖已有的 EPUB。编码先按 UTF-8 读取，失败时改用 GB18030（含 GBK）；其他编码用 `--encoding` 指定，例如 `--encoding big5`。标题格式不同时，用 `--chapter-pattern` 指定整行匹配的正则。省略输出路径会在原文件旁生成同名 EPUB。转换不迁移 KOReader 的阅读进度或批注。

在终端里运行时，脚本会用书名到起点、微信读书和豆瓣搜索封面，不够时用 Bing 图片补足。用 `--author` 指定作者可以排除同名书，结果更准。输入编号选择，填本地图片路径或图片 URL 使用别的图，或直接回车跳过。预览图需要 kitty 和 `ffmpeg`，否则只列出链接。用 `--no-cover` 跳过搜索，不加封面。JPEG 和 PNG 直接使用，其他格式由 `ffmpeg` 转成 JPEG。

## 本地检查

```sh
python3 -m unittest discover -s tests -v
```

测试不需要设备或第三方 Python 包。APK 构建要求见[助手构建说明](docs/account-switch.md#构建)。

## 换电脑构建

用仓库和常规构建工具即可重新生成两个模块，不必复制 `backups/` 或 `build/`。参见[助手构建说明](docs/account-switch.md#构建)和[屏保构建说明](docs/restore-setup.md#从源码构建深睡修复包)。助手初装可生成新签名；覆盖升级需要原签名。如需公开仓库，先确认厂商允许再分发其中的原厂 JAR。

第三方软件请从官方渠道获取。下载 APK 时用 24 个并行 HTTP Range 分段，合并后校验发布方提供的哈希，并验证 APK 签名。常用来源：[Magisk](https://github.com/topjohnwu/Magisk)、[inkOS](https://github.com/gezimos/inkOS)（实测官方 v0.6）。仓库尚未选定许可证。
