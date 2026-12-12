#!/system/bin/sh

MODDIR=$1
BOOT_ID=$2
BB=/data/adb/magisk/busybox
TIMEOUT=$("$BB" cat "$MODDIR/timeout-seconds") || exit 1
case "$TIMEOUT" in 75|600) ;; *) exit 1 ;; esac
[ "$("$BB" cat "$MODDIR/armed")" = "$BOOT_ID" ] || exit 0
printf '%s\n' "$BOOT_ID" > "$MODDIR/ready" || exit 1
printf 'Ready on boot %s; rollback after %s seconds without approval.\n' "$BOOT_ID" "$TIMEOUT"

"$BB" sleep "$TIMEOUT"
[ "$("$BB" cat /proc/sys/kernel/random/boot_id)" = "$BOOT_ID" ] || exit 0
mv "$MODDIR/armed" "$MODDIR/expired" 2>/dev/null || exit 0
printf 'Unconfirmed boot %s; requested reboot to restore the previous framework.\n' "$BOOT_ID"
/system/bin/sync
/system/bin/setprop sys.powerctl reboot
