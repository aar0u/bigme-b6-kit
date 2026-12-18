# Bigme Assistant

**Bigme 助手** exposes the same menu in owner user 0 and child user 10. Other users cannot open it. The switch button always targets the other supported user and does not unlock the owner. Legacy shortcuts still open this menu. Press a physical key assigned to the assistant again to close its current panel and return to the previous app. The separate, permission-free B6 Home APK handles the child's fourth physical key and has no launcher icon.

- **亮度调节** previews frontlight changes while dragging and saves on release. Use `−` or `+` beside either slider to change that light by one level and save immediately for the current user.
- **Wi-Fi** toggles the radio. If Android blocks the toggle in airplane mode, the assistant opens the owner's full WLAN settings page, which has the Wi-Fi switch. The child gets a message instead of access to Settings. The assistant does not change airplane mode or sleep settings.
- **Wi-Fi 传书** opens Bigme WiFi Import for the current user. Both users share TCP port `58888`. To avoid `Address already in use`, finish the transfer and close WiFi Import before switching users. The assistant does not stop another user's transfer.
- **回到桌面** opens the current user's Android Home from the menu.
- **最近任务** shows the app icon and name in a divided list. Tap the name or overlapping windows to switch, or the separate circled × to stop the app. The list stays open after stopping an app unless no tasks remain. Stopping an app can interrupt its downloads and notifications. The list has no thumbnails or tasks from another user. Home and WiFi Import are excluded.

The module allowlists `MANAGE_USERS`, `REAL_GET_TASKS`, and `FORCE_STOP_PACKAGES`. The app also declares `REORDER_TASKS`, Wi-Fi state permissions, and `WRITE_SETTINGS`. Intent extras cannot pick a user, task, or setting.

The Magisk module does not run a daemon, grant root, or change Magisk's multiuser root policy. Its B6-only SELinux rule allows privileged apps to send the two frontlight commands to `xrz_device`. On the tested firmware, only `/dev/lm3630a` has that character-device label. Recheck the label and commands after a firmware update.

## Build

Requirements:

- Python 3.9 or newer.
- JDK 17.
- Android SDK platform 34 and Build Tools 34.0.0.
- A private signing directory outside the repository.

```sh
export JAVA_HOME="/path/to/jdk"
export ANDROID_HOME="/path/to/android-sdk"
export B6_SIGNING_DIR="/path/to/private-signing"
```

Keep `signing.p12` and `signing-password` together in an encrypted backup on persistent storage. Restore the same pair for upgrades.

Only for a new signing identity:

```sh
python3 bigme-assistant/build.py --generate-key
```

For later builds:

```sh
python3 bigme-assistant/build.py
```

`AAPT_BINARY` can override `aapt` on hosts using a separate native build-tools package. `ANDROID_BUILD_TOOLS` can select another installed Build Tools version. SDK platform 34 is still required.

The build checks user and task routing, signs and verifies both APKs, and writes `bigme-assistant/build/bigme-assistant-module.zip`.

## First deployment

Keep a working ADB fallback. Do not use this app until the owner has a private PIN/password.

Use Magisk's installer so it includes the frontlight rule in its boot policy. Copying the module directory by hand does not do that.

```sh
adb -s "$ADB_SERIAL" push bigme-assistant/build/bigme-assistant-module.zip /data/local/tmp/bigme-assistant-module.zip
adb -s "$ADB_SERIAL" shell 'su -c "magisk --install-module /data/local/tmp/bigme-assistant-module.zip"'
adb -s "$ADB_SERIAL" reboot
```

After boot, verify both packages:

```sh
adb -s "$ADB_SERIAL" shell dumpsys package dev.local.b6userswitch
adb -s "$ADB_SERIAL" shell pm path --user 10 dev.local.b6keyhome
```

Look for `/system/priv-app/B6UserSwitch`, `PRIVILEGED`, and grants for `MANAGE_USERS`, `REAL_GET_TASKS`, and `FORCE_STOP_PACKAGES`. From a root device shell, enable the settings app op for both users:

```sh
for user in 0 10; do
  cmd appops set --user "$user" dev.local.b6userswitch WRITE_SETTINGS allow
done
```

Add **Bigme 助手** to both home screens. Rename the existing inkOS entry if it has a custom label. The APK package and Magisk module ID are unchanged.

## Checks

1. Switch accounts in both directions and confirm the owner still needs its credential.
2. In each user, verify the physical frontlight changes during the drag. Lock and wake the device and confirm the level is retained without changing the other user's settings.
3. With USB ADB connected, check that the Wi-Fi switch reconnects to a saved network, including after deep sleep.
4. Open different apps in both users. Switch to a child task and stop its app from the assistant. Confirm the owner's task is neither listed nor stopped.
5. In the child account, while reading, press key 5 to open the assistant. Press key 5 again to return to the same book. Repeat with the recent-task panel open.

Read current user without changing it:

```sh
adb -s "$ADB_SERIAL" shell am get-current-user
```

## Upgrade and remove

Reuse the signing key. Increment the module version and the version of each changed APK. Follow the same deployment and app-op checks as above.

If the old signing key is gone, remove the old module and reboot before following the first-deployment steps with a new key.

See [recovery](recovery.md#disable-the-switch-module) to disable the module.
