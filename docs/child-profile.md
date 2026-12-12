# Child profile

This is a native restricted Android user with an app allowlist. It is not a device-owner kiosk, content filter, screen-time system, or replacement for parental-control software.

The owner must have a private credential. Do not give child apps Magisk root. Keep authorized ADB computers under adult control.

## Create and prepare

From an authorized owner ADB session:

```sh
adb -s "$ADB_SERIAL" shell pm create-user --profileOf 0 --restricted Child
adb -s "$ADB_SERIAL" shell pm list users
```

Stop if the returned ID is not 10. The kit does not support a different child ID.

Start the profile in the background:

```sh
adb -s "$ADB_SERIAL" shell am start-user -w 10
```

Install or unhide the chosen apps for that user. The tested packages are in `config/child-apps.json`. Install the official inkOS APK only for the child:

```sh
adb -s "$ADB_SERIAL" install --user 10 /path/to/official-inkos.apk
```

If `no_install_apps` is already active, this is expected to fail. Do not weaken the restriction permanently. For an adult-approved installation, keep the owner foreground, temporarily remove that restriction, install only the approved package, and restore the restriction even if installation fails.

Do not bundle third-party APKs or reuse another account's application data.

## Preview the whitelist

After the account-switch module and required apps are installed, start and unlock the child once. Return to the owner before applying the whitelist:

```sh
python3 scripts/configure-child.py --serial "$ADB_SERIAL" --user 10
```

The default is read-only. It prints the exact proposed commands. It refuses owner user 0, non-restricted profiles, unavailable required apps, and unavailable navigation overlays.

Review every package and component before using `--apply`. Do not run the draft on another firmware without testing vendor dependencies.

The script:

- Selects inkOS as the child's home.
- Hides unapproved launchable packages only for the child.
- Disables launcher activities, rather than whole packages, for listed backend packages.
- Sets a working child input method.
- Grants the native bookshelf and reader storage permissions.
- Applies per-user installation and account-management restrictions.

It does not create a user, copy owner files, install packages, or change owner packages.

After configuring the app whitelist, configure the vendor keys using
[the child input guide](child-input.md).

## inkOS home

Configure four home entries:

| Label | Component |
| --- | --- |
| 大我阅读器 | `com.xrz.ebook.shelf/ebook.xrz.company.ui.MainActivity` |
| 微信读书 | `com.tencent.weread.eink/com.tencent.weread.LauncherActivity` |
| 词典 | `com.socialnmobile.colordict/.activity.Main` |
| Bigme 助手 | `dev.local.b6userswitch/.MainActivity` |

Use a light theme, keep Android navigation available, lock home-item editing, and disable web/settings/contact search and unnecessary gesture actions.

The original Bigme launcher generates recommended download entries. Hiding installed apps does not remove those placeholders. Disable its child launcher activities only after confirming that inkOS is the child's working Home; preserve the package's backend services.

## Storage

The whitelist script grants storage permissions to the child's bookshelf and reader.
Without them, the bookshelf can crash when scanning for books.

For local transfers, open **WiFi Import** from the Bigme bookshelf in the child
profile. On the same trusted Wi-Fi network, open the address shown on the B6 in
your browser. Close the import dialog when done. Both accounts imported and
opened test files from their own `Books` directories (`/data/media/0/Books` and
`/data/media/10/Books`). The file manager remains blocked in the child profile.

WeRead needs its own child login. Child dictionaries and books may need separate setup. Vendor applications can have their own storage behavior; verify isolation before placing sensitive owner files on a shared device.

## Acceptance checks

Check all of these before handing the device to a child:

1. Each allowed app opens and performs its main operation.
2. Book scanning and actual reading work, not just the launcher activity.
3. Browser/store/settings shortcuts cannot bypass the intended restrictions.
4. A normal installation attempt is blocked.
5. The child cannot add users or reset the device.
6. Returning to the parent requires the parent's credential.
7. Verify input, sleep/wake, edge Back, and the physical bookshelf key.
8. The configuration survives a reboot.

Recheck after firmware updates or system-app changes.
