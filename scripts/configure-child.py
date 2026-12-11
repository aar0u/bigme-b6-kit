import argparse
import json
import re
import shlex
import subprocess
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]


def plan(components, config, user):
    if user <= 0 or user != config["child_user"]:
        raise ValueError("The target must match the configured non-owner child ID")
    allowed = set(config["allowed_apps"]) | {config["launcher"]}
    backends = set(config["retain_backends"])
    actions = []
    hidden = set()
    for component in components:
        if not re.fullmatch(r"[A-Za-z0-9_.]+/[A-Za-z0-9_.$]+", component):
            raise ValueError("Unexpected activity component")
        package = component.split("/", 1)[0]
        if package in backends:
            actions.append(f"pm disable --user {user} {shlex.quote(component)}")
        elif package not in allowed and package not in hidden:
            actions.append(f"pm hide --user {user} {shlex.quote(package)}")
            hidden.add(package)
    return actions


def main():
    parser = argparse.ArgumentParser(description="Review and apply the B6 child app whitelist")
    parser.add_argument("--serial", required=True)
    parser.add_argument("--user", required=True, type=int)
    parser.add_argument("--apply", action="store_true", help="Apply the printed plan; default is read-only")
    args = parser.parse_args()
    config = json.loads((ROOT / "config/child-apps.json").read_text())

    def shell(command, root=False):
        if root:
            command = "su -c " + shlex.quote(command)
        return subprocess.check_output(
            ["adb", "-s", args.serial, "shell", command], timeout=20, text=True,
        ).strip()

    if args.user <= 0 or args.user != config["child_user"]:
        raise SystemExit("Refusing an owner or unconfigured user ID")
    user_dump = shell("dumpsys user")
    match = re.search(
        rf"UserInfo\{{{args.user}:[\s\S]*?(?=\n  UserInfo\{{|\nDevice properties:)",
        user_dump,
    )
    if not match or "android.os.usertype.full.RESTRICTED" not in match[0]:
        raise SystemExit("Target is not a native restricted user")
    if "State: RUNNING_UNLOCKED" not in match[0]:
        raise SystemExit("Start and unlock the child in the background before planning")
    if args.apply and shell("am get-current-user") != str(config["owner_user"]):
        raise SystemExit("Keep the owner foreground while applying restrictions")

    def activities():
        output = shell(
            f"cmd package query-activities --brief --components --user {args.user} "
            "-a android.intent.action.MAIN -c android.intent.category.LAUNCHER"
        )
        return [
            line for line in output.splitlines()
            if re.fullmatch(r"[A-Za-z0-9_.]+/[A-Za-z0-9_.$]+", line)
        ]

    components = activities()
    installed = {
        line.removeprefix("package:")
        for line in shell(f"pm list packages --user {args.user}").splitlines()
    }
    required = set(config["allowed_apps"]) | {
        config["launcher"], config["reader_backend"], config["input_method"].split("/", 1)[0]
    }
    if not required <= installed:
        raise SystemExit("Install or unhide the required child apps first: " + ", ".join(sorted(required - installed)))
    if config["gesture_overlay"] not in shell(f"cmd overlay list --user {args.user}"):
        raise SystemExit("The configured gesture overlay is unavailable")
    actions = [
        f"pm set-home-activity --user {args.user} {shlex.quote(config['home_activity'])}",
        *plan(components, config, args.user),
        f"pm disable --user {args.user} dev.local.b6userswitch/.ToChild",
        f"ime enable --user {args.user} {shlex.quote(config['input_method'])}",
        f"ime set --user {args.user} {shlex.quote(config['input_method'])}",
    ]
    for package in ("com.xrz.ebook.shelf", config["reader_backend"]):
        for permission in ("READ_EXTERNAL_STORAGE", "WRITE_EXTERNAL_STORAGE"):
            actions.append(f"pm grant --user {args.user} {package} android.permission.{permission}")
    actions += [
        f"settings --user {args.user} put system SlideBackEnable 1",
        f"cmd overlay enable-exclusive --user {args.user} --category {shlex.quote(config['gesture_overlay'])}",
        f"settings --user {args.user} put secure user_setup_complete 1",
        *[
            f"pm set-user-restriction --user {args.user} {shlex.quote(restriction)} 1"
            for restriction in config["restrictions"]
        ],
    ]
    for action in actions:
        print(action, flush=True)
    if not args.apply:
        print("Read-only plan. Review it before adding --apply.")
        return
    for action in actions:
        shell(action, root=True)
    remaining = {component.split("/", 1)[0] for component in activities()}
    expected = set(config["allowed_apps"]) | {config["launcher"]}
    if remaining != expected:
        raise SystemExit(f"Child launcher verification failed: unexpected {sorted(remaining - expected)}; "
                         f"missing {sorted(expected - remaining)}")
    print("PASS: child launcher allowlist; owner packages were not modified")


if __name__ == "__main__":
    main()
