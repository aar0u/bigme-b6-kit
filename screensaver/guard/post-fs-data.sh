#!/system/bin/sh

MODDIR=${0%/*}
BB=/data/adb/magisk/busybox
ARMED=$MODDIR/armed
READY=$MODDIR/ready
PAYLOAD=$MODDIR/payload/services.jar
ROLLBACK=$MODDIR/rollback/services.jar
ACTIVE=$MODDIR/system/framework/services.jar
OLD_HASH=e6430e6759d5b278731c1c69b527736f42a54eb7540bd6424c2d42b5bb24c19d

[ ! -f "$MODDIR/accepted" ] || exit 0

matches() {
    printf '%s  %s\n' "$1" "$2" | "$BB" sha256sum -c -
}

restore_previous() {
    if matches "$OLD_HASH" "$ROLLBACK" && mkdir -p "${ACTIVE%/*}" \
        && cp "$ROLLBACK" "$MODDIR/restore.jar" && mv -f "$MODDIR/restore.jar" "$ACTIVE"; then
        touch "$MODDIR/rolled-back"
        echo 'Restored the previously accepted screensaver framework.' >> "$MODDIR/guard.log"
    else
        touch "$MODDIR/disable"
    fi
}

if [ "$(getprop ro.build.display.id)" != Bigme_V1.020260923 ] || [ ! -x "$BB" ] \
    || ! matches 1aeebf91bc59e25c5b45b1b76846e2690f72c439e84eb78508db77f1ea716cdb /system/framework/services.jar; then
    touch "$MODDIR/disable"
    exit 0
fi

# A second boot before approval must select the previous overlay, not re-arm the trial.
if [ -f "$MODDIR/rolled-back" ] || [ -f "$ARMED" ] || [ -f "$MODDIR/expired" ] || [ -e "$ACTIVE" ]; then
    if [ ! -f "$MODDIR/rolled-back" ] || ! matches "$OLD_HASH" "$ACTIVE"; then
        restore_previous
    fi
    exit 0
fi

if ! matches "$OLD_HASH" "$ROLLBACK"; then
    touch "$MODDIR/disable"
    exit 0
fi
BOOT_ID=$("$BB" cat /proc/sys/kernel/random/boot_id) || exit 0
[ -n "$BOOT_ID" ] || exit 0
printf '%s\n' "$BOOT_ID" > "$ARMED" || exit 0

"$BB" nohup "$BB" setsid "$BB" sh "$MODDIR/watchdog.sh" "$MODDIR" "$BOOT_ID" \
    </dev/null >>"$MODDIR/guard.log" 2>&1 &

# Do not mount the candidate before the detached watchdog replies.
i=0
while [ "$i" -lt 25 ]; do
    if [ "$("$BB" cat "$READY" 2>/dev/null)" = "$BOOT_ID" ]; then
        if ! mkdir -p "${ACTIVE%/*}" || ! mv "$PAYLOAD" "$ACTIVE"; then
            restore_previous
            mv "$ARMED" "$MODDIR/guard-not-started"
        fi
        exit 0
    fi
    "$BB" sleep 0.12
    i=$((i + 1))
done

restore_previous
mv "$ARMED" "$MODDIR/guard-not-started"
