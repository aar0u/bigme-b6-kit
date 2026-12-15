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

Install or unhide the chosen apps for that user. The tested packages are in `config/child-apps.json`. Install the official inkOS and KOReader APKs for the child:

```sh
adb -s "$ADB_SERIAL" install --user 10 /path/to/official-inkos.apk
adb -s "$ADB_SERIAL" install --user 10 /path/to/official-koreader-arm64.apk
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
- Grants storage permissions to the native bookshelf, native reader and KOReader for the child only.
- Applies per-user installation and account-management restrictions.

It does not create a user, copy owner files, install packages, or change owner packages.

After configuring the app whitelist, configure the vendor keys using
[the child input guide](child-input.md).

## inkOS home

Selecting inkOS as Android Home does not configure its contents. On a fresh child profile with inkOS v0.6, put [the child preset](../config/inkos-child-v0.6.json) in the child's `Download` folder. In inkOS, open Settings → Advanced → Backup & restore and restore that JSON. This replaces inkOS settings, so export the current settings before importing on an existing profile. Do not import the child preset on the owner profile.

After restart, check for one light page with 大我阅读器, KOReader, 词典, and Bigme 助手, in that order. The preset locks home editing, keeps Android navigation and swipe-up for the app drawer, and disables web, Settings, and contact search.

The original Bigme launcher generates recommended download entries. Hiding installed apps does not remove those placeholders. Disable its child launcher activities only after confirming that inkOS is the child's working Home; preserve the package's backend services.

## Storage

The whitelist script grants the child's bookshelf and native reader storage permissions. Without them, the bookshelf can crash when scanning for books. It also enables KOReader's `MANAGE_EXTERNAL_STORAGE` app op for user 10. Without that permission, KOReader prompts to open Android Settings and can exit when the restricted profile blocks that screen. Do not expose Settings to grant it.

For local transfers, open **WiFi Import** from the Bigme bookshelf in the child
profile. On the same trusted Wi-Fi network, open the address shown on the B6 in
your browser. Close the import dialog when done. Both accounts imported and
opened test files from their own `Books` directories (`/data/media/0/Books` and
`/data/media/10/Books`). The file manager remains blocked in the child profile.

Restore `dict/` (ColorDict) and `Books/` separately under `/data/media/10/` for the child and `/data/media/0/` for the owner. Do not copy owner files into child storage. Setting the KOReader home directory to `Books` does not restrict browsing within the child's shared storage.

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
