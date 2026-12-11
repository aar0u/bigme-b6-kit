import argparse
import shlex
import subprocess


def main():
    parser = argparse.ArgumentParser(description="Read-only checks for the B6 kit")
    parser.add_argument("--serial", required=True, help="Authorized ADB device address or USB serial")
    parser.add_argument("--root", action="store_true", help="Also read root-only charging interfaces")
    args = parser.parse_args()
    command = (
        "getprop ro.product.model; getprop ro.board.platform; getprop ro.build.display.id; "
        "getprop ro.boot.flash.locked; getprop ro.boot.vbmeta.device_state; "
        "getprop persist.adb.tcp.port; am get-current-user; pm list users"
    )
    if args.root:
        checks = (
            "id; "
            "for p in /proc/mtk_battery_cmd/current_cmd "
            "/proc/mtk_battery_cmd/en_power_path /proc/mtk_battery_cmd/en_safety_timer "
            "/sys/class/power_supply/battery/capacity /sys/class/power_supply/battery/status; "
            'do echo "$p"; if [ -r "$p" ]; then cat "$p"; else echo unavailable; fi; done'
        )
        command += "; su -c " + shlex.quote(checks)
    try:
        result = subprocess.run(
            ["adb", "-s", args.serial, "shell", command],
            check=True,
            timeout=20,
            capture_output=True,
            text=True,
        )
    except (OSError, subprocess.CalledProcessError, subprocess.TimeoutExpired):
        raise SystemExit("ADB check failed. Check device selection, wake state, authorization, and root approval.")
    print(result.stdout, end="")


if __name__ == "__main__":
    main()
