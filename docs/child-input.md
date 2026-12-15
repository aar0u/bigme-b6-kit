# Child input

Use edge swipe for Back. The fourth physical key opens the separate B6 Home
shortcut, which requests Android Home for the child. Bottom-center swipe is
not a supported Home action in the child profile.

| Physical key | Child mapping |
| --- | --- |
| 1 | Bigme bookshelf |
| 2 | KOReader |
| 3 | Dictionary |
| 4 | B6 Home (inkOS) |
| 5 | Bigme Assistant menu |

The fifth key opens the assistant instead of the factory Settings action.
When Settings is blocked, the factory action can crash the vendor backend
and leave the other keys inactive until it restarts.

The firmware broadcasts shortcut events to all users. The owner backend can
respond in the background and its Home request can still interfere with the
child's desktop. This does not unlock the owner. Do not grant vendor apps
cross-user permissions to work around it.

## Configure the vendor backend

Install the Bigme Assistant module first so both shortcut APKs are available.
The tool restores `com.xrz.settings` for the child with all of its activities
disabled, so settings, OTA, and app-management screens stay blocked. It sets
the vendor `xrz_setup_complete` flag and the child mappings above.

Preview:

```sh
python3 scripts/configure-child-keys.py --serial "$ADB_SERIAL"
```

For a first installation, keep user 10 foreground and use a private state file
outside this repository:

```sh
python3 scripts/configure-child-keys.py --serial "$ADB_SERIAL" \
  --apply --state /private/path/child-keys-before.json
```

The tool checks the vendor APK hash before applying the activity blocklist.
Revalidate the blocklist after an OTA or system-app update. The tool refuses to
overwrite a state file or replace non-default activity states.

## If the keys do not respond after reboot

After unlocking the child, check whether its vendor backend is running. On the
tested firmware, it can be missing after a reboot even though the settings
persist. With the child foreground, re-send the initialization broadcast:

```sh
adb -s "$ADB_SERIAL" shell ps -A -o USER,NAME
adb -s "$ADB_SERIAL" shell am broadcast --user 10 \
  -a dev.local.b6.INPUT_BACKEND_INIT -n com.xrz.settings/.MyReceive
```

Check for `u10_system com.xrz.settings` and retry the physical keys. The broadcast
does not enable any Settings activity. Do not rerun `--apply` against an already
configured backend.

## Restore

Restore from the same state file:

```sh
python3 scripts/configure-child-keys.py --serial "$ADB_SERIAL" \
  --restore --state /private/path/child-keys-before.json
```
