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

    def test_apk_contracts(self):
        assistant = ROOT / "bigme-assistant"
        spec = importlib.util.spec_from_file_location("build_assistant", assistant / "build.py")
        build = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(build)
        build.check_permissions()

        app = ET.parse(assistant / "AndroidManifest.xml").getroot().find("application")
        self.assertEqual(app.get(NS + "allowBackup"), "false")
        entries = [(category.get(NS + "name"), node.get(NS + "name")) for node in app
                   for category in node.findall("intent-filter/category")]
        self.assertEqual(entries, [("android.intent.category.LAUNCHER", ".MainActivity")])

        home = ET.parse(assistant / "KeyHomeManifest.xml").getroot()
        categories = [node.get(NS + "name") for node in home.findall(".//intent-filter/category")]
        self.assertEqual(categories, ["android.intent.category.INFO"])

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
