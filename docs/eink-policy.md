# E Ink 应用策略

适用于 Bigme B6 Color `Bigme_V1.020260923`。大我把应用策略存在 `/data/system/disp_policy.db` 的 `policy_org` 表里。它按 Android 包名索引，不按账号隔离。卸载 App 不会删除策略，打开设置面板或批量操作也可能为已安装但没打开过的 App 新建默认记录。

## 添加或切换策略

在目标 App 前台打开 Eink 中心，选档位或进入「自定义」修改。一般不需要手动新增数据库记录。在线「优化推荐」是按包名取得的分享配置，不是固件内置预设；点「应用」前先备份当前策略。

- `dumpsys xrz_display_policy_service` 的 `Policy list` 是保存的策略。
- `xrz.framework.manager.IDisplayPolicyManager.getPolicyByPackage(packageName)` 返回按当前档位解析后的策略。只读数据库无法判断当前生效的值。例如普通档可显示 `20 / 30 / 20`，而自定义档仍保留另一套对比度、鲜艳增强和色彩亮度。

## 恢复一个 App 的值

只想恢复当前效果时，在 Eink 中心选「默认」。这不会擦除存下的自定义值。要逐字段恢复到备份，使用系统的 `xrz_display_policy_service`，不必重启，也不要写正在使用的 SQLite 文件：

1. 比对备份里目标包名的单条记录和当前记录，只恢复有差异的字段。
2. 用 `setColorModeForPackage(packageName, 4)` 暂时切到「自定义」。服务仅在此档位保存刷新模式、对比度、鲜艳增强、亮度等自定义字段。
3. 用对应的 `setRefreshModeForPackage`、`setContrastForPackage`、`setColorEnhanceForPackage`、`setBrightnessLevelForPackage` 等方法写回备份值。检查返回值，并在完成或失败后切回原档位；默认档的代码是 `0`。
4. 比对数据库完整记录和服务解析后的策略。不要把备份里的 `-1` 或 `0` 当作所有设备、所有 App 的面板默认值。

## 删除指定 App 的策略记录

此固件的显示策略服务没有单条删除接口。只在确实要移除保存的记录时用以下方法；不要为了返回默认档而做。先固定 ADB 序列号并确认可以在重启后恢复连接。

1. 确认 SQLite 的 `-journal`、`-wal` 和 `-shm` 都不存在或为空。备份当前数据库到电脑的持久磁盘，核对设备和备份的 SHA-256，运行 `PRAGMA integrity_check`。
2. 用 SQLite 的备份接口生成副本。只对副本执行参数化 `DELETE FROM policy_org WHERE package_name IN (...)`，参数用完整包名。核对每个目标包正好删除一行、其他记录逐字段不变、数据库结构和完整性不变。记录新旧文件的 SHA-256。
3. 用一次性的 Magisk `post-fs-data.d` 脚本，在 `system_server` 启动前替换数据库。脚本先禁用自身，再重新验证固件、旧库和副本的哈希、SQLite 旁文件、原库属主和 SELinux 标签。不匹配就退出，不修改原库。新文件使用原库的 `1000:1000`、权限 `0660` 和 `u:object_r:system_data_file:s0`，在同一目录建临时文件再原子改名。
4. 重启后确认脚本已停用，核对目标记录消失、其他记录未动。要回滚，用同样的启动前机制恢复备份；先比对当前库是否有重启后应保留的新改动，不直接覆盖。仍安装的 App 之后可能重新生成默认记录，这不是删除失败。

不要用 `pm clear` 清 Settings 或系统控制，也不要删除在线数据库或恢复出厂来清单个 App 的策略。
