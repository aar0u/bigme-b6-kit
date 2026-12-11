import importlib.util
import json
import subprocess
import unittest
import xml.etree.ElementTree as ET
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
NS = "{http://schemas.android.com/apk/res/android}"


class KitTests(unittest.TestCase):
    def test_charge_boundaries_and_hysteresis(self):
        script = ROOT / "charge-limit/service.sh"
        subprocess.run(["sh", "-n", str(script)], check=True, timeout=5)
        result = subprocess.run(
            ["sh", str(script), "--self-test"],
            check=True, capture_output=True, text=True, timeout=5,
        )
        self.assertIn("PASS:", result.stdout)

    def test_permission_boundary(self):
        manifest = ET.parse(ROOT / "user-switch/AndroidManifest.xml").getroot()
        permissions = {node.get(NS + "name") for node in manifest.findall("uses-permission")}
        self.assertEqual(permissions, {"android.permission.MANAGE_USERS"})
        self.assertFalse(manifest.findall(".//service"))
        self.assertFalse(manifest.findall(".//receiver"))
        app = manifest.find("application")
        self.assertEqual(app.get(NS + "allowBackup"), "false")
        for activity in app.findall("activity"):
            self.assertEqual(activity.get(NS + "exported"), "false")
        aliases = {node.get(NS + "name") for node in app.findall("activity-alias")}
        self.assertEqual(aliases, {".ToChild", ".ToOwner"})

        policy = ET.parse(
            ROOT / "user-switch/module/system/etc/permissions/privapp-permissions-b6-user-switch.xml"
        ).getroot().find("privapp-permissions")
        self.assertEqual(policy.get("package"), manifest.get("package"))
        self.assertEqual({node.get("name") for node in policy}, permissions)

    def test_whitelist_plan_preserves_backends(self):
        spec = importlib.util.spec_from_file_location("configure_child", ROOT / "scripts/configure-child.py")
        module = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(module)
        config = json.loads((ROOT / "config/child-apps.json").read_text())
        components = [
            "com.xrz.ebook.shelf/ebook.xrz.company.ui.MainActivity",
            "com.ebook.wifitransferbook/com.main.MainAcitivyt",
            "com.android.launcher3/.Launcher",
            "com.xrz.input/com.keanbin.pinyinime.SettingsActivity",
            "com.xrz.file.manager/ebook.xrz.company.ui.MainActivity",
            "com.android.vending/.AssetBrowserActivity",
        ]
        self.assertCountEqual(module.plan(components, config, 10), [
            "pm disable --user 10 com.android.launcher3/.Launcher",
            "pm disable --user 10 com.xrz.input/com.keanbin.pinyinime.SettingsActivity",
            "pm hide --user 10 com.xrz.file.manager",
            "pm hide --user 10 com.android.vending",
        ])
        self.assertLessEqual({"no_install_apps", "no_add_user"}, set(config["restrictions"]))
        for user in (0, -1, 11):
            with self.assertRaises(ValueError):
                module.plan(components, config, user)
        with self.assertRaises(ValueError):
            module.plan(["package/.Activity;reboot"], config, 10)


if __name__ == "__main__":
    unittest.main()
