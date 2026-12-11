# Bigme B6 kit

Device configuration and small tools tested on a rooted Bigme B6 with Android 14 and the MT6765 platform.

This repository does not unlock the bootloader, root a device, or install firmware updates.

Start with [device checks](docs/device-checks.md) and read-only inspection. The kit supports owner user 0 and restricted child user 10:

```sh
python3 scripts/inspect-device.py --serial "$ADB_SERIAL"
python3 scripts/inspect-device.py --serial "$ADB_SERIAL" --root
```

`ADB_SERIAL` is an authorized USB serial or the device's current `IP:port`. Do not expose port 5555 to the internet.

| Setup | What it uses |
| --- | --- |
| [Persistent ADB](docs/adb.md) | Android's `persist.adb.tcp.port` property |
| [Charge limit](docs/charging.md) | Magisk script; stops at 80% and resumes at 75% |
| [Account shortcuts](docs/account-switch.md) | Privileged APK supplied through a Magisk module |
| [Child profile](docs/child-profile.md) | Restricted user, app allowlist, and inkOS |
| [Child input](docs/child-input.md) | Bigme key settings and edge Back |

Keep the [recovery instructions](docs/recovery.md) available during setup.

## Local checks

The tests check the child configuration plans, the account helper's permissions, and the charge-limit script's built-in self-test. No device or third-party Python packages are needed:

```sh
python3 -m unittest discover -s tests -v
```

Building the APK additionally requires a JDK and Android SDK. See [the account helper guide](docs/account-switch.md). The build runs the Java routing checks before signing.

## Public-repository boundaries

Do not commit partition backups, third-party APKs, account data, captures, device identifiers, or signing material.

The signing key and its password must be kept together in private storage outside this repository. Keep them on persistent storage, not only a RAM disk. Future APK updates must use the same signing key.

Third-party software is referenced, not bundled:

- [Magisk](https://github.com/topjohnwu/Magisk)
- [inkOS](https://github.com/gezimos/inkOS), tested with the official v0.6 APK

No license has been selected for this repository yet.
