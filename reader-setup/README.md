# B6 阅读配置

这些文件用于 B6 的机主账号。不包含书籍、各本书的 `.sdr` 阅读记录或阅读历史。

## KOReader

1. 下载官方 [LXGWWenKaiMono-Medium.ttf（v1.530）](https://github.com/lxgw/LxgwWenKai/releases/download/v1.530/LXGWWenKaiMono-Medium.ttf)，复制到 `/sdcard/koreader/fonts/`。同一家族只保留 Medium，以免 KOReader 把不同字重显示成同一个名称。
2. 完全退出 KOReader。如果 `/sdcard/koreader/settings.reader.lua` 不存在，把 `KOReader-initial-settings.lua` 复制过去并改名为 `settings.reader.lua`。如果文件已存在，只合并模板里的设置；`gesture_reader` 和 `footer` 只合并各自的子项，不要替换整张表。如果已有设置文件但没有 `footer`，就在 KOReader 的「状态栏」菜单里打开「锁定状态栏」。
3. 重新打开 KOReader。模板设置书库主目录、默认正文字体、TXT 自动检测布局，移除阅读界面左下角的前光快捷动作，并锁定原生状态栏，避免底部轻触切换它。单本书保存过的字体和排版设置优先。如果自动检测把某本 TXT 的正文误认成标题，可以只对这本书关闭自动检测，或用 [TXT 转 EPUB 脚本](../README.md#txt-转-epub)转换。

仓库不附带字体文件。Medium 在 KOReader 中的家族名仍是 `LXGW WenKai Mono`，与 Lua 配置一致。字体使用 [SIL Open Font License 1.1](https://github.com/lxgw/LxgwWenKai/blob/v1.530/OFL.txt)。SHA-256：`87edc1b6e2a5a6aae1f91b0a600538f3b2924e0f69c0080b97e50cd6f8763546`。

## Bookends（可选）

全新安装或重置后，先在 `/sdcard/koreader/plugins/` 安装 [Bookends v5.31.0](https://github.com/AndyHazz/bookends.koplugin/releases/tag/v5.31.0)，再在 KOReader 完全退出时，把 `Bookends-initial-settings.lua` 复制为 `/sdcard/koreader/settings/bookends.lua`。如已有同名配置或 `bookends_presets/`，先一起备份并移出原目录，不要混用旧预设。

重新打开书籍后，底部显示无章节刻度的全书进度条、左侧本章剩余页数、中间全书页码和右侧时钟。关闭了 Bookends 的定时刷新，并隐藏原生状态栏，避免重复显示。

## MiXplorer

在 MiXplorer 中打开文件并选择「导入」，顺序如下：

1. `MiXplorer-B6-Ink-Settings.mic`：恢复应用设置，包括关闭动画、关闭滚动时自动隐藏工具栏。
2. `MiXplorer-B6-Ink.mit`：应用 B6 Ink 主题。

导入 `.mic` 可能覆盖当前的应用设置。两个文件都不会改变 B6 墨水屏中心的设置，也不需要 Root。
