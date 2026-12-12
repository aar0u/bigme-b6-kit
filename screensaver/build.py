import argparse
import hashlib
import os
import subprocess
import tempfile
from copy import copy
from io import BytesIO
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile


ROOT = Path(__file__).resolve().parent
STOCK = ROOT / "firmware/Bigme_V1.020260923/services.jar"
STOCK_HASH = "1aeebf91bc59e25c5b45b1b76846e2690f72c439e84eb78508db77f1ea716cdb"
PREVIOUS_HASH = "e6430e6759d5b278731c1c69b527736f42a54eb7540bd6424c2d42b5bb24c19d"
HELPER_PATH = Path("com/android/server/display/B6LogoRouting.java")


def run(*args, env=None):
    subprocess.run([str(arg) for arg in args], env=env, check=True, timeout=60)


def sha256(data):
    return hashlib.sha256(data).hexdigest()


def build_framework(source, work, stock, original_dex, jdk, android, d8, classpath, env):
    work.mkdir()
    classes = work / "classes"
    run(jdk / "javac", "--release", "8", "-classpath", android, "-d", classes, source)
    helper_dex = work / "helper.zip"
    run(d8, "--min-api", "34", "--lib", android, "--output", helper_dex,
        classes / HELPER_PATH.with_suffix(".class"), env=env)

    bridge, patched_dex = work / "bridge.dex", work / "patched.dex"
    with ZipFile(helper_dex) as dex:
        bridge.write_bytes(dex.read("classes.dex"))
    run(jdk / "java", "-cp", classpath, "Patch", original_dex, bridge, patched_dex)
    framework = work / "services.jar"
    patched = patched_dex.read_bytes()
    with ZipFile(framework, "w") as output:
        for entry in stock.infolist():
            data = patched if entry.filename == "classes.dex" else stock.read(entry)
            output.writestr(copy(entry), data)
    with ZipFile(framework) as built:
        if built.testzip() or built.namelist() != stock.namelist() or any(
                built.read(name) != stock.read(name) for name in stock.namelist() if name != "classes.dex"):
            raise SystemExit("Unexpected change outside classes.dex")
    return framework.read_bytes()


def main():
    parser = argparse.ArgumentParser(description="Build the B6 child screensaver framework update")
    parser.add_argument("--smali-libs", type=Path, required=True, help="Directory containing dexlib2 3.0.3 and its dependency JARs")
    args = parser.parse_args()

    stock_bytes = STOCK.read_bytes()
    if sha256(stock_bytes) != STOCK_HASH:
        raise SystemExit("Stock services.jar does not match Bigme_V1.020260923")
    sdk_path = os.environ.get("ANDROID_SDK_ROOT") or os.environ.get("ANDROID_HOME")
    if not sdk_path or not os.environ.get("JAVA_HOME"):
        raise SystemExit("Set ANDROID_HOME and JAVA_HOME")
    sdk, jdk = Path(sdk_path).resolve(), Path(os.environ["JAVA_HOME"]).resolve() / "bin"
    android = sdk / "platforms/android-34/android.jar"
    d8 = sdk / "build-tools/34.0.0/d8"
    jars = sorted(args.smali_libs.resolve().rglob("*.jar"))
    if not any(jar.name == "smali-dexlib2-3.0.3.jar" for jar in jars):
        raise SystemExit("Missing smali-dexlib2-3.0.3.jar in --smali-libs")
    libraries = os.pathsep.join(map(str, jars))
    env = os.environ.copy()
    env["PATH"] = os.pathsep.join([str(jdk), env["PATH"]])
    for tool in (android, d8, jdk / "java", jdk / "javac"):
        if not tool.is_file():
            raise SystemExit(f"Required build tool not found: {tool}")

    helper = ROOT / "src" / HELPER_PATH
    scripts = {name: ROOT / "guard" / name for name in ("post-fs-data.sh", "watchdog.sh")}
    for script in scripts.values():
        run("sh", "-n", script)
    with tempfile.TemporaryDirectory() as temp, ZipFile(BytesIO(stock_bytes)) as stock:
        work = Path(temp)
        original_dex = work / "original.dex"
        original_dex.write_bytes(stock.read("classes.dex"))
        checks = work / "checks"
        run(jdk / "javac", "-d", checks, *sorted((ROOT / "check").rglob("*.java")), helper)
        run(jdk / "java", "-cp", checks, "RouteCheck")
        tools = work / "tools"
        run(jdk / "javac", "-cp", libraries, "-d", tools, ROOT / "Patch.java")
        classpath = os.pathsep.join([str(tools), libraries])
        fallback = build_framework(ROOT / "previous" / HELPER_PATH, work / "previous",
                                   stock, original_dex, jdk, android, d8, classpath, env)
        if sha256(fallback) != PREVIOUS_HASH:
            raise SystemExit("Rebuilt fallback does not match the device-tested services.jar")
        payload = build_framework(helper, work / "updated", stock, original_dex, jdk, android, d8, classpath, env)

    build = ROOT / "build"
    build.mkdir(exist_ok=True)
    for name, version, delay, framework in (
            ("b6-rollback-to-accepted-check.zip", 3, 75, fallback),
            ("b6-child-screensaver-policy-update.zip", 5, 600, payload)):
        module = build / name
        with ZipFile(module, "w", ZIP_DEFLATED) as archive:
            archive.writestr("module.prop", "id=b6_native_screensaver\nname=B6 native screensaver\n"
                             f"version=0.{version}\nversionCode={version}\nauthor=Local\n"
                             "description=Screensaver routing trial with rollback to the previously accepted framework.\n")
            archive.writestr("customize.sh", "".join(f'set_perm "$MODPATH/{script}" 0 0 0755\n' for script in scripts))
            archive.writestr("timeout-seconds", f"{delay}\n")
            for script, path in scripts.items():
                archive.writestr(script, path.read_bytes())
            archive.writestr("payload/services.jar", framework)
            archive.writestr("rollback/services.jar", fallback)
        with ZipFile(module) as archive:
            if archive.testzip():
                raise SystemExit(f"Generated module ZIP failed verification: {module}")
        print(f"Magisk module: {module} (framework SHA-256: {sha256(framework)})")


if __name__ == "__main__":
    main()
