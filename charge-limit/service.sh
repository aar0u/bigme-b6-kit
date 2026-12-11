#!/system/bin/sh

decide() {
    if [ "$1" -ge 80 ]; then
        echo 1
    elif [ "$1" -le 75 ]; then
        echo 0
    else
        echo "$2"
    fi
}

if [ "${1:-}" = "--self-test" ]; then
    [ "$(decide 80 0)" = 1 ] &&
    [ "$(decide 90 0)" = 1 ] &&
    [ "$(decide 75 1)" = 0 ] &&
    [ "$(decide 20 1)" = 0 ] &&
    [ "$(decide 78 0)" = 0 ] &&
    [ "$(decide 78 1)" = 1 ] || exit 1
    echo "PASS: 80% stop, 75% resume, hysteresis"
    exit 0
fi

control=/proc/mtk_battery_cmd/current_cmd
capacity=/sys/class/power_supply/battery/capacity

restore() {
    echo '0 0' > "$control"
}

trap restore EXIT
trap 'exit 0' HUP INT TERM

update_limit() {
    level=$(cat "$capacity") || return 1
    case "$level" in
        ''|*[!0-9]*) return 1 ;;
    esac
    [ "$level" -le 100 ] || return 1
    read -r unlimited disabled < "$control" || return 1
    case "$unlimited:$disabled" in
        0:0|0:1|1:0|1:1) ;;
        *) return 1 ;;
    esac
    next=$(decide "$level" "$disabled")
    if [ "$next" != "$disabled" ]; then
        # The proc handler parses each write; toybox printf can split the command.
        echo "$unlimited $next" > "$control" || return 1
    fi
    return 0
}

# Magisk can start service scripts before battery interfaces are ready.
until [ "$(getprop sys.boot_completed)" = 1 ]; do
    sleep 2
done

while :; do
    update_limit || restore
    sleep 20
done
