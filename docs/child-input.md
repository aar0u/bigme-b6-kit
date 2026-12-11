# Child input

Use edge swipe for Back. The fourth physical key requests inkOS Home, but may
leave the previous app in front. Bottom-center swipe is not a supported Home
action in the child profile.

| Physical key | Child mapping |
| --- | --- |
| 1 | Bigme bookshelf |
| 2 | WeRead |
| 3 | Dictionary |
| 4 | inkOS Home |
| 5 | Back |

The fifth key is not a reliable Back control. Map it to Back anyway: its
factory action opens Android Settings, and the vendor backend can crash when
Settings is blocked. After that crash, the other keys stop working for the
child until the backend restarts.

The firmware broadcasts shortcut events to all users. The owner backend can
respond in the background, and its Home request can keep the child's desktop
from staying in front. The owner credential is still required to enter the
owner account. Do not grant vendor apps cross-user permissions to work around
this behavior.

## Configure the vendor backend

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

Restore from the same state file:

```sh
python3 scripts/configure-child-keys.py --serial "$ADB_SERIAL" \
  --restore --state /private/path/child-keys-before.json
```
