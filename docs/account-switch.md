# Account shortcuts

The app exposes two launcher aliases:

| Account | Visible entry | Fixed target |
| --- | --- | --- |
| Owner 0 | 儿童账号 | Child 10 |
| Child 10 | 家长账号 | Owner 0 |

Every other origin/component combination is rejected. Intent extras cannot choose a user or shell command.

The app requests only `MANAGE_USERS`. This is a privileged user-management permission, not a narrowly scoped switch-only permission. The app limits its exposed behavior to the two fixed routes.

The Magisk module supplies a privileged system-app path and the matching permission allowlist. It does not run a daemon, grant the app root, or change Magisk's multiuser root policy.

## Build

Requirements:

- Python 3.9 or newer.
- A JDK.
- Android SDK platform 34 and Build Tools 34.0.0.
- A private signing directory outside the repository.

```sh
export JAVA_HOME="/path/to/jdk"
export ANDROID_HOME="/path/to/android-sdk"
export B6_SIGNING_DIR="$HOME/.local/share/bigme-b6-kit/signing"
```

Keep `signing.p12` and `signing-password` together in an encrypted backup on persistent storage. Restore the same pair for upgrades.

Only for a new signing identity:

```sh
python3 user-switch/build.py --generate-key
```

For later builds:

```sh
python3 user-switch/build.py
```

`AAPT_BINARY` can override `aapt` on hosts using a separate native build-tools package. `ANDROID_BUILD_TOOLS` can select another installed Build Tools version. SDK platform 34 is still required.

The build runs the Java routing checks, signs the APK, and verifies its signature. Output is `user-switch/build/module/`.

This directory is an ADB deployment payload, not a ZIP installer for Magisk's "Install from storage" button.

## First deployment

Keep a working ADB fallback. Do not use this app until the owner has a private PIN/password.

```sh
adb -s "$ADB_SERIAL" push user-switch/build/module /data/local/tmp/b6-user-switch-module
adb -s "$ADB_SERIAL" shell
```

In the root device shell:

```sh
su
test ! -e /data/adb/modules/b6_user_switch || exit 1
cp -R /data/local/tmp/b6-user-switch-module /data/adb/modules/b6_user_switch
chown -R 0:0 /data/adb/modules/b6_user_switch
find /data/adb/modules/b6_user_switch -type d -exec chmod 755 {} \;
find /data/adb/modules/b6_user_switch -type f -exec chmod 644 {} \;
reboot
```

After boot, verify:

```sh
adb -s "$ADB_SERIAL" shell dumpsys package dev.local.b6userswitch
```

Look for `/system/priv-app/B6UserSwitch`, `usesNonSdkApi=true`, `PRIVILEGED`, and `android.permission.MANAGE_USERS: granted=true`.

Disable the unused shortcut in each account from a root shell:

```sh
pm disable --user 0 dev.local.b6userswitch/.ToOwner
pm disable --user 10 dev.local.b6userswitch/.ToChild
```

Add one owner-home entry for `ToChild` and one child-home entry for `ToOwner` if they are not already present.

## Checks

1. From owner, launch the child entry and confirm current user 10.
2. From child, launch the parent entry and confirm current user 0.
3. Confirm the parent keyguard still requires its credential. The app must not unlock it.
4. Check edge-back navigation after switching in both directions.
5. Reboot and repeat the checks.

Read current user without changing it:

```sh
adb -s "$ADB_SERIAL" shell am get-current-user
```

## Upgrade and remove

Reuse the signing key and increment both APK and module versions. Back up the existing module outside the active module directory. Replace its APK atomically and reboot; do not rewrite a mounted APK in place.

See [recovery](recovery.md#disable-the-switch-module) to disable the module.
