# Device checks

## Tested configuration

- Bigme B6 Color; Android reports the model as `HiBreak`.
- Android 14, MT6765, board `k65v1_64_bsp`.
- Firmware display ID `Bigme_V1.020260923`.
- Magisk 31.1.
- Owner user 0 and restricted child user 10.

`HiBreak` alone does not identify compatible hardware. Do not apply another Bigme model's boot image or calibration data.

## Before deployment

1. Confirm the model, firmware, root access, and user IDs.
2. Keep a working USB ADB connection and an owner credential.
3. Keep original boot images and device-specific calibration backups outside Git.
4. Inspect existing scripts, modules, and user settings before changing them.
5. Test changes separately, then verify them after reboot.

```sh
python3 scripts/inspect-device.py --serial "$ADB_SERIAL" --root
```

The script only reads properties and interfaces. It does not modify the device.

## Portability limits

The charge-control path is MediaTek-specific and must be verified on each device. The app uses a hidden Android framework API and a privileged permission; a future firmware may change either.

The kit supports only owner user 0 and restricted child user 10. A different child ID requires changes to the app, scripts, and configuration.

## Firmware updates

Static inspection found that this firmware's real A/B updater automatically schedules a reboot about two seconds after update-engine status `UPDATED_NEED_REBOOT`. Do not assume there is time to manually install Magisk to the inactive slot.

For a future firmware OTA, inspect the actual package and update behavior first. A/B partitions alone do not guarantee that a modified boot image passes an incremental update's source checks.
