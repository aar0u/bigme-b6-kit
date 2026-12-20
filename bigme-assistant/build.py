import argparse
import hashlib
import os
import secrets
import shutil
import subprocess
import xml.etree.ElementTree as ET
import zipfile
from pathlib import Path


ROOT = Path(__file__).resolve().parent
BUILD = ROOT / "build"
NS = "{http://schemas.android.com/apk/res/android}"


def run(args, env):
    subprocess.run([str(arg) for arg in args], env=env, check=True, timeout=60)


def check_permissions():
    manifest = ET.parse(ROOT / "AndroidManifest.xml").getroot()
    permissions = {node.get(NS + "name") for node in manifest.findall("uses-permission")}
    privileged = {"android.permission.MANAGE_USERS", "android.permission.REAL_GET_TASKS",
                  "android.permission.FORCE_STOP_PACKAGES", "android.permission.INTERACT_ACROSS_USERS"}
    expected = privileged | {"android.permission.WRITE_SETTINGS", "android.permission.ACCESS_WIFI_STATE",
                             "android.permission.CHANGE_WIFI_STATE", "android.permission.REORDER_TASKS"}
    if permissions != expected or manifest.findall(".//service") or manifest.findall(".//receiver"):
        raise SystemExit("Unexpected APK permission or background component")
    providers = manifest.findall(".//provider")
    if len(providers) != 1 or providers[0].attrib != {
        NS + "name": ".FrontlightSettings", NS + "authorities": "dev.local.b6userswitch.frontlight",
        NS + "exported": "false", NS + "singleUser": "true",
    }:
        raise SystemExit("Only the private owner frontlight provider is allowed")
    policy = ET.parse(
        ROOT / "module/system/etc/permissions/privapp-permissions-b6-user-switch.xml"
    ).getroot()
    if (policy.find("privapp-permissions").get("package") != manifest.get("package")
            or {node.get("name") for node in policy.findall(".//permission")} != privileged):
        raise SystemExit("Privileged permission policy does not match the APK")

    home_manifest = ET.parse(ROOT / "KeyHomeManifest.xml").getroot()
    if (home_manifest.get("package") != "dev.local.b6keyhome"
            or any(node.tag.startswith("uses-permission") or node.tag in {"receiver", "service", "provider"}
                   for node in home_manifest.iter())):
        raise SystemExit("The Home shortcut must not request permissions or declare background components")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--generate-key", action="store_true", help="Create a new private signing key")
    args = parser.parse_args()
    sdk_value = os.environ.get("ANDROID_SDK_ROOT") or os.environ.get("ANDROID_HOME")
    if not sdk_value or not os.environ.get("JAVA_HOME") or not os.environ.get("B6_SIGNING_DIR"):
        raise SystemExit("Set ANDROID_HOME, JAVA_HOME, and an external B6_SIGNING_DIR")
    sdk = Path(sdk_value).expanduser().resolve()
    jdk = Path(os.environ["JAVA_HOME"]).expanduser().resolve()
    signing = Path(os.environ["B6_SIGNING_DIR"]).expanduser().resolve()
    if signing.is_relative_to(ROOT.parent):
        raise SystemExit("B6_SIGNING_DIR must be outside the repository")
    android = sdk / "platforms/android-34/android.jar"
    tools = sdk / "build-tools" / os.environ.get("ANDROID_BUILD_TOOLS", "34.0.0")
    aapt = Path(os.environ.get("AAPT_BINARY", str(tools / "aapt")))
    for path in (android, aapt, jdk / "bin/javac", tools / "d8", tools / "zipalign", tools / "apksigner"):
        if not path.is_file():
            raise SystemExit(f"Required build tool not found: {path}")
    check_permissions()

    BUILD.mkdir(exist_ok=True)
    classes = BUILD / "classes"
    test_classes = BUILD / "test-classes"
    for directory in (classes, test_classes):
        directory.mkdir(exist_ok=True)
    for path in classes.rglob("*.class"):
        path.unlink()
    env = os.environ.copy()
    env["PATH"] = os.pathsep.join([str(jdk / "bin"), env["PATH"]])

    def package_resources(name, manifest, resources, *flags):
        if manifest.name != "AndroidManifest.xml":
            # AAPT requires this filename even when the caller supplies -M.
            destination = BUILD / name / "AndroidManifest.xml"
            destination.parent.mkdir(exist_ok=True)
            shutil.copyfile(manifest, destination)
            manifest = destination
        unsigned = BUILD / f"{name}-unsigned.apk"
        run([aapt, "package", "-f", "-M", manifest, "-I", android, "-F", unsigned, "-S", resources, *flags], env)
        return unsigned

    generated = BUILD / "generated"
    generated.mkdir(exist_ok=True)
    assistant = package_resources("B6UserSwitch", ROOT / "AndroidManifest.xml", ROOT / "res", "-m", "-J", generated)
    run([
        jdk / "bin/javac", "-encoding", "UTF-8", "--release", "8",
        "-classpath", android, "-sourcepath", generated, "-implicit:none", "-d", classes,
        *sorted((ROOT / "src").rglob("*.java")),
    ], env)
    run([
        jdk / "bin/javac", "-encoding", "UTF-8", "-cp", classes,
        "-d", test_classes, *sorted((ROOT / "tests").rglob("*.java")),
    ], env)
    run([
        jdk / "bin/java", "-cp", os.pathsep.join([str(classes), str(test_classes)]),
        "dev.local.b6userswitch.RoutePolicyTest",
    ], env)
    key = signing / "signing.p12"
    password_file = signing / "signing-password"
    if not key.exists() or not password_file.exists():
        if key.exists() or password_file.exists():
            raise SystemExit("Incomplete signing material; restore the matching key and password")
        if not args.generate_key:
            raise SystemExit("No signing key; restore it or explicitly use --generate-key for a new device")
        signing.mkdir(parents=True, mode=0o700, exist_ok=True)
        fd = os.open(password_file, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
        with os.fdopen(fd, "w") as stream:
            stream.write(secrets.token_urlsafe(32))
        env["B6_SIGNING_PASSWORD"] = password_file.read_text()
        run([
            jdk / "bin/keytool", "-genkeypair", "-keystore", key, "-storetype", "PKCS12",
            "-storepass:env", "B6_SIGNING_PASSWORD", "-alias", "b6", "-keyalg", "RSA",
            "-keysize", "3072", "-validity", "3650", "-dname", "CN=B6 local user switch", "-noprompt",
        ], env)
    for path in (key, password_file):
        path.chmod(0o600)
    env["B6_SIGNING_PASSWORD"] = password_file.read_text()

    def build_apk(name, unsigned, inputs):
        aligned = BUILD / f"{name}-aligned.apk"
        dex = BUILD / f"{name}-dex.zip"
        apk = BUILD / f"{name}.apk"
        run([tools / "d8", "--min-api", "26", "--lib", android, "--output", dex, *inputs], env)
        with zipfile.ZipFile(dex) as code, zipfile.ZipFile(unsigned, "a", zipfile.ZIP_DEFLATED) as archive:
            archive.writestr("classes.dex", code.read("classes.dex"))
        # Android 11+ requires the uncompressed resource table to be 4-byte aligned.
        run([tools / "zipalign", "-f", "4", unsigned, aligned], env)
        run([
            tools / "apksigner", "sign", "--ks", key, "--ks-pass", "env:B6_SIGNING_PASSWORD",
            "--ks-key-alias", "b6", "--out", apk, aligned,
        ], env)
        run([tools / "zipalign", "-c", "4", apk], env)
        run([tools / "apksigner", "verify", apk], env)
        return apk

    apk = build_apk("B6UserSwitch", assistant, sorted(classes.rglob("*.class")))
    home = package_resources("B6KeyHome", ROOT / "KeyHomeManifest.xml", ROOT / "home-res")
    home_apk = build_apk("B6KeyHome", home, [classes / "dev/local/b6userswitch/KeyHomeActivity.class"])
    payload = {
        Path("system/priv-app/B6UserSwitch/B6UserSwitch.apk"): apk,
        Path("system/app/B6KeyHome/B6KeyHome.apk"): home_apk,
    }
    module = BUILD / "module"
    expected = {
        Path("module.prop"),
        Path("sepolicy.rule"),
        Path("system/etc/permissions/privapp-permissions-b6-user-switch.xml"),
        *payload,
    }
    if {path.relative_to(module) for path in module.rglob("*") if path.is_file()} - expected:
        raise SystemExit("Unexpected files in the generated module; inspect the build directory")
    shutil.copytree(ROOT / "module", module, dirs_exist_ok=True)
    for path, artifact in payload.items():
        destination = module / path
        destination.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(artifact, destination)
    module_zip = BUILD / "bigme-assistant-module.zip"
    with zipfile.ZipFile(module_zip, "w", zipfile.ZIP_DEFLATED) as archive:
        for path in sorted(expected):
            archive.write(module / path, path.as_posix())
    print("PASS: APK signature and module permission policy")
    print("APK SHA-256:", hashlib.sha256(apk.read_bytes()).hexdigest())
    print("Magisk module:", module_zip)


if __name__ == "__main__":
    main()
