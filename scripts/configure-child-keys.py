import argparse
import json
import shlex
import subprocess
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]


def plan(config):
    if config["package"] != "com.xrz.settings" or config["user"] != 10:
        raise ValueError("Only the tested child vendor backend is supported")
    package = config["package"]
    commands = [
        f"pm disable --user 10 {shlex.quote(package + '/' + activity)}"
        for activity in config["activities"]
    ]
    commands += [
        "settings --user 10 put system " + shlex.quote(key) + " " + shlex.quote(value)
        for key, value in config["system_settings"].items()
    ]
    return commands + [
        "settings --user 10 put secure xrz_setup_complete 1",
        f"pm unhide --user 10 {package}",
        f"am broadcast --user 10 -a dev.local.b6.INPUT_BACKEND_INIT -n {package}/.MyReceive",
    ]


def main():
    parser = argparse.ArgumentParser(description="Child-only vendor shortcut-key configuration")
    parser.add_argument("--serial", required=True)
    parser.add_argument("--apply", action="store_true")
    parser.add_argument("--restore", action="store_true")
    parser.add_argument("--state", type=Path, help="Private rollback JSON outside the repository")
    args = parser.parse_args()
    if args.apply and args.restore:
        parser.error("Use either --apply or --restore")
    if (args.apply or args.restore) and not args.state:
        parser.error("--state is required for changes")
    if args.state:
        args.state = args.state.expanduser().resolve()
        if args.state.is_relative_to(ROOT):
            parser.error("Keep rollback state outside the repository")
    config = json.loads((ROOT / "config/child-key-backend.json").read_text())
    commands = plan(config)

    def shell(command, root=False):
        if root:
            command = "su -c " + shlex.quote(command)
        result = subprocess.run(
            ["adb", "-s", args.serial, "shell", command],
            check=True, capture_output=True, text=True, timeout=30,
        )
        if result.stderr.strip():
            raise RuntimeError(result.stderr.strip())
        return result.stdout.strip()

    def restore(snapshot):
        expected = {
            "system": set(config["system_settings"]),
            "secure": {"xrz_setup_complete"},
        }
        if (set(snapshot) != set(expected)
                or set(snapshot["secure"]) != expected["secure"]
                or set(snapshot["system"]) not in (expected["system"], expected["system"] - {"menu_3_user_app"})):
            raise ValueError("Rollback state does not match the supported settings")
        # Snapshots made before the separate Home APK did not record its package binding.
        if "menu_3_user_app" not in snapshot["system"]:
            if shell("settings --user 10 get system menu_3_user_app") == "dev.local.b6keyhome":
                snapshot["system"]["menu_3_user_app"] = "null"
        undo = ["pm hide --user 10 com.xrz.settings"]
        for table, values in snapshot.items():
            for key, value in values.items():
                if not isinstance(value, str):
                    raise ValueError("Invalid setting value")
                if value == "null":
                    undo.append(f"settings --user 10 delete {table} {key}")
                else:
                    undo.append(f"settings --user 10 put {table} {key} {shlex.quote(value)}")
        undo += [
            f"pm default-state --user 10 {shlex.quote(config['package'] + '/' + activity)}"
            for activity in config["activities"]
        ]
        shell("set -e\n" + "\n".join(undo), root=True)
        for table, values in snapshot.items():
            for key, value in values.items():
                if shell(f"settings --user 10 get {table} {key}") != value:
                    raise RuntimeError("Rollback setting verification failed")
        print("PASS: restored child vendor backend and settings")

    fingerprint = shell("sha256sum " + shlex.quote(config["apk_path"])).split()
    if not fingerprint or fingerprint[0] != config["apk_sha256"]:
        raise SystemExit("Vendor APK changed; revalidate its complete activity list first")
    if args.apply or args.restore:
        users = shell("dumpsys user")
        child = users.partition("UserInfo{10:")[2].split("UserInfo{", 1)[0]
        if "android.os.usertype.full.RESTRICTED" not in child:
            raise SystemExit("User 10 is not a native restricted user")
    if args.restore:
        restore(json.loads(args.state.read_text()))
        return
    if not args.apply:
        print("\n".join(commands))
        print("Read-only plan. Owner duplicate responses remain a known limitation.")
        return
    if shell("am get-current-user") != "10":
        raise SystemExit("Keep the configured child foreground during installation")
    home = config["system_settings"]["menu_3_user_app"]
    resolved = shell("cmd package resolve-activity --brief --user 10 -a android.intent.action.MAIN "
                     "-c android.intent.category.INFO -p " + shlex.quote(home))
    if not any(line.startswith(home + "/") for line in resolved.splitlines()):
        raise SystemExit("Install the Bigme Assistant module with the Home shortcut first")
    dump = shell("dumpsys package com.xrz.settings")
    block = dump.split("    User 10:", 1)[1].split("\nQueries:", 1)[0]
    if "hidden=true" not in block or any(
        marker in block for marker in ("disabledComponents:", "enabledComponents:")
    ):
        raise SystemExit("Expected a hidden backend with default activity states")
    snapshot = {
        "system": {
            key: shell(f"settings --user 10 get system {key}")
            for key in config["system_settings"]
        },
        "secure": {
            "xrz_setup_complete": shell("settings --user 10 get secure xrz_setup_complete")
        },
    }
    with args.state.open("x") as stream:
        json.dump(snapshot, stream, indent=2)
    args.state.chmod(0o600)
    try:
        shell("set -e\n" + "\n".join(commands), root=True)
        dump = shell("dumpsys package com.xrz.settings")
        block = dump.split("    User 10:", 1)[1].split("\nQueries:", 1)[0]
        if "hidden=false" not in block or not all(
            activity in block.split("disabledComponents:", 1)[1]
            for activity in config["activities"]
        ):
            raise RuntimeError("Child activity isolation verification failed")
        for key, value in config["system_settings"].items():
            if shell(f"settings --user 10 get system {key}") != value:
                raise RuntimeError("Child key mapping verification failed")
    except BaseException:
        restore(snapshot)
        raise
    print("PASS: child backend active, settings UI disabled, key mappings applied")


if __name__ == "__main__":
    main()
