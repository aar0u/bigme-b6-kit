import importlib.util
import json
import subprocess
import unittest
from pathlib import Path
from unittest.mock import patch


ROOT = Path(__file__).resolve().parents[1]


class ChildInputTests(unittest.TestCase):
    def setUp(self):
        spec = importlib.util.spec_from_file_location(
            "child_keys", ROOT / "scripts/configure-child-keys.py"
        )
        self.module = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(self.module)
        self.config = json.loads((ROOT / "config/child-key-backend.json").read_text())

    def test_backend_plan(self):
        config = self.config
        commands = self.module.plan(config)
        self.assertEqual(
            sum(command.startswith("pm disable --user 10 ") for command in commands),
            len(config["activities"]),
        )
        self.assertFalse(any("--user 0 " in command for command in commands))
        unhide = commands.index("pm unhide --user 10 com.xrz.settings")
        self.assertTrue(all(
            commands.index(
                "pm disable --user 10 com.xrz.settings/" + activity
            ) < unhide for activity in config["activities"]
        ))
        self.assertIn("settings --user 10 put system menu_1_user_app org.koreader.launcher", commands)
        allowlist = json.loads((ROOT / "config/child-apps.json").read_text())["allowed_apps"]
        self.assertIn(config["system_settings"]["menu_1_user_app"], allowlist)
        self.assertIn("settings --user 10 put system menu_3_func 1", commands)
        self.assertIn("settings --user 10 put system menu_3_user_app dev.local.b6keyhome", commands)
        self.assertIn("settings --user 10 put system menu_4_func 1", commands)
        self.assertIn("settings --user 10 put system menu_4_user_app dev.local.b6userswitch", commands)
        config["user"] = 0
        with self.assertRaises(ValueError):
            self.module.plan(config)

    def test_restore_checks_firmware_before_running_device_changes(self):
        args = ["configure-child-keys.py", "--serial", "test", "--restore",
                "--state", "/tmp/b6-test-unused-state.json"]
        for responses, error in (
            (["different-hash"], "Vendor APK changed"),
            ([self.config["apk_sha256"], "UserInfo{10:Child:10} Type: full.SECONDARY"],
             "not a native restricted user"),
        ):
            with self.subTest(error=error), patch("sys.argv", args), patch(
                "subprocess.run", side_effect=[subprocess.CompletedProcess([], 0, s, "") for s in responses]
            ) as adb:
                with self.assertRaisesRegex(SystemExit, error):
                    self.module.main()
                self.assertEqual(adb.call_count, len(responses))

    def test_apply_requires_the_home_shortcut_before_changes(self):
        args = ["configure-child-keys.py", "--serial", "test", "--apply",
                "--state", "/tmp/b6-test-unused-state.json"]
        responses = [self.config["apk_sha256"], "UserInfo{10:Child:10} android.os.usertype.full.RESTRICTED",
                     "10", "No activity found"]
        with patch("sys.argv", args), patch(
            "subprocess.run", side_effect=[subprocess.CompletedProcess([], 0, s, "") for s in responses]
        ) as adb:
            with self.assertRaisesRegex(SystemExit, "Install the Bigme Assistant module"):
                self.module.main()
        self.assertEqual(adb.call_count, len(responses))


if __name__ == "__main__":
    unittest.main()
