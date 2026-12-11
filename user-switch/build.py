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
    for path in (android, aapt, jdk / "bin/javac", tools / "d8", tools / "apksigner"):
        if not path.is_file():
            raise SystemExit(f"Required build tool not found: {path}")

    manifest = ET.parse(ROOT / "AndroidManifest.xml").getroot()
    permissions = {node.get(NS + "name") for node in manifest.findall("uses-permission")}
    if permissions != {"android.permission.MANAGE_USERS"} or manifest.findall(".//service") or manifest.findall(".//receiver"):
        raise SystemExit("Unexpected APK permission or background component")
    policy = ET.parse(
        ROOT / "module/system/etc/permissions/privapp-permissions-b6-user-switch.xml"
    ).getroot()
    if (policy.find("privapp-permissions").get("package") != manifest.get("package")
            or {node.get("name") for node in policy.findall(".//permission")} != permissions):
        raise SystemExit("Privileged permission policy does not match the APK")

    BUILD.mkdir(exist_ok=True)
    classes = BUILD / "classes"
    dex = BUILD / "dex"
    test_classes = BUILD / "test-classes"
    for directory in (classes, dex, test_classes):
        directory.mkdir(exist_ok=True)
    for path in classes.rglob("*.class"):
        path.unlink()
    env = os.environ.copy()
    env["PATH"] = os.pathsep.join([str(jdk / "bin"), env["PATH"]])
    run([
        aapt, "package", "-f", "-M", ROOT / "AndroidManifest.xml",
        "-I", android, "-F", BUILD / "unsigned.apk",
    ], env)
    run([
        jdk / "bin/javac", "-encoding", "UTF-8", "-source", "8", "-target", "8",
        "-bootclasspath", android, "-d", classes, *sorted((ROOT / "src").rglob("*.java")),
    ], env)
    run([
        jdk / "bin/javac", "-encoding", "UTF-8", "-cp", classes,
        "-d", test_classes, *sorted((ROOT / "tests").rglob("*.java")),
    ], env)
    run([
        jdk / "bin/java", "-cp", os.pathsep.join([str(classes), str(test_classes)]),
        "dev.local.b6userswitch.RoutePolicyTest",
    ], env)
    run([
        tools / "d8", "--min-api", "26", "--lib", android, "--output", dex,
        *sorted(classes.rglob("*.class")),
    ], env)
    with zipfile.ZipFile(BUILD / "unsigned.apk", "a", zipfile.ZIP_DEFLATED) as archive:
        archive.write(dex / "classes.dex", "classes.dex")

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
    apk = BUILD / "B6UserSwitch.apk"
    run([
        tools / "apksigner", "sign", "--ks", key, "--ks-pass", "env:B6_SIGNING_PASSWORD",
        "--ks-key-alias", "b6", "--out", apk, BUILD / "unsigned.apk",
    ], env)
    run([tools / "apksigner", "verify", apk], env)

    module = BUILD / "module"
    expected = {
        Path("module.prop"),
        Path("system/etc/permissions/privapp-permissions-b6-user-switch.xml"),
        Path("system/priv-app/B6UserSwitch/B6UserSwitch.apk"),
    }
    if {path.relative_to(module) for path in module.rglob("*") if path.is_file()} - expected:
        raise SystemExit("Unexpected files in the generated module; inspect the build directory")
    shutil.copytree(ROOT / "module", module, dirs_exist_ok=True)
    app_dir = module / "system/priv-app/B6UserSwitch"
    app_dir.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(apk, app_dir / apk.name)
    print("PASS: APK signature and module permission policy")
    print("APK SHA-256:", hashlib.sha256(apk.read_bytes()).hexdigest())
    print("Module payload:", module)


if __name__ == "__main__":
    main()
