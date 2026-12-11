# Recovery and maintenance

Keep a tested USB ADB fallback before changing launchers, profiles, or privileged modules.

## Return to owner

From an authorized computer:

```sh
adb -s "$ADB_SERIAL" shell am switch-user 0
```

Unlock the owner on the device. Do not store the owner's credential in scripts.

## Restore the child's original Home

From a root shell, enable only the child's original launcher activity and select it:

```sh
pm enable --user 10 com.android.launcher3/.Launcher
pm set-home-activity --user 10 com.android.launcher3/.Launcher
```

This does not modify owner user 0. Recommended app placeholders may return with the original launcher.

To undo a package visibility change, inspect its user state first, then use `pm unhide --user 10 PACKAGE`. Do not enable every disabled component indiscriminately.

## Disable the switch module

Use Magisk's module toggle, or from an authorized ADB connection:

```sh
adb -s "$ADB_SERIAL" shell 'su -c "touch /data/adb/modules/b6_user_switch/disable"'
adb -s "$ADB_SERIAL" reboot
```

The original system partitions are not rewritten by this module. Child home entries that refer to the removed APK need to be removed or reassigned.

If a later app was installed as a data-partition update to this system APK, removing the module may leave that update behind. This project deploys its APK through the module directory instead of `adb install -r`.

## Resume charging

Follow [the charge-limit shutdown steps](charging.md#disable) to stop the running process and prevent it from pausing charging again.

## Before publishing

Review all untracked and changed files. Run the local checks and build tests. Confirm that no personal captures, partition images, third-party APKs, device identifiers, or signing files are included.

This project contains deployment source and configuration examples, not a complete device backup.
