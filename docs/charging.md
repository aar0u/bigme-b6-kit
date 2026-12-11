# Charge limit

`charge-limit/service.sh` stops charging at or above 80%, resumes at or below 75%, and keeps the previous state between those thresholds.

It checks every 20 seconds while scheduled. Android sleep can delay checks. This is not a hardware-enforced exact 80% ceiling, and it does not actively discharge a battery already above 80%.

## Required device interface

The tested device exposes:

```text
/proc/mtk_battery_cmd/current_cmd
/proc/mtk_battery_cmd/en_power_path
/proc/mtk_battery_cmd/en_safety_timer
/sys/class/power_supply/battery/capacity
```

For this firmware, `current_cmd` accepts two integers:

- `0 0`: allow normal charging.
- `0 1`: stop battery charging without changing the input power path.

The first integer controls USB-current-unlimited behavior. The script preserves its current value.

Do not copy these values to an unverified charger driver. A matching filename alone does not prove matching semantics.

## Verified behavior

Manual stop changed status to `Not charging` and reduced battery current to near zero. Restoring the control resumed charging. A later reboot started the Magisk script automatically and paused charging above the threshold.

The script does not alter temperature protection, the safety timer, or `en_power_path`. Disabling the input power path can make the device drain its battery while plugged in.

The proc handler parses each individual write. On this device, a toybox `printf` command produced fragmented writes and parser errors. Use the tested `echo` command.

## Install

Check for an existing controller first. Do not run this alongside ACC or another charge-limiting daemon.

If the destination already exists, inspect it and stop its running process before replacement. Keep backups outside `service.d`; executable backup files there can also run at boot.

For a first installation:

```sh
adb -s "$ADB_SERIAL" push charge-limit/service.sh /data/local/tmp/b6-charge-limit.sh
adb -s "$ADB_SERIAL" shell
```

In the device shell:

```sh
su
mkdir -p /data/adb/service.d
test ! -e /data/adb/service.d/b6-charge-limit.sh || exit 1
cp /data/local/tmp/b6-charge-limit.sh /data/adb/service.d/b6-charge-limit.sh
chmod 700 /data/adb/service.d/b6-charge-limit.sh
sh /data/adb/service.d/b6-charge-limit.sh --self-test
reboot
```

After reconnecting, inspect the running process, capacity, status, and `current_cmd`. Magisk `service.d` scripts have no module-list entry or foreground notification.

## Disable

Make the script non-executable to prevent the next boot launch:

```sh
chmod 600 /data/adb/service.d/b6-charge-limit.sh
```

Inspect `ps -A -o PID,ARGS`, identify only this script's process, and terminate that PID. Restore charging from a root shell:

```sh
echo '0 0' > /proc/mtk_battery_cmd/current_cmd
```

Verify that charging resumes when a charger is connected. `SIGKILL` does not run the script's restore trap.
