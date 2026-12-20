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
ACCEPTED_HASH = "ec6d2c77c59dde9891904360aaa1e8500610ae02b12dd27bbceba0e219ed54dc"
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
    return replace_dex(stock, work / "services.jar", patched_dex.read_bytes())


def replace_dex(source, framework, patched):
    with ZipFile(framework, "w") as output:
        for entry in source.infolist():
            data = patched if entry.filename == "classes.dex" else source.read(entry)
            output.writestr(copy(entry), data)
    with ZipFile(framework) as built:
        if built.testzip() or built.namelist() != source.namelist() or any(
                built.read(name) != source.read(name) for name in source.namelist() if name != "classes.dex"):
            raise SystemExit("Unexpected change outside classes.dex")
    return framework.read_bytes()


def main():
    parser = argparse.ArgumentParser(description="Build a B6 screensaver or owner-frontlight framework update")
    parser.add_argument("--smali-libs", type=Path, required=True, help="Directory containing dexlib2 3.0.3 and its dependency JARs")
    parser.add_argument("--accepted-framework", type=Path, help="Build only the owner-frontlight trial using the verified 0.5 JAR as rollback")
    args = parser.parse_args()

    stock_bytes = STOCK.read_bytes()
    if sha256(stock_bytes) != STOCK_HASH:
        raise SystemExit("Stock services.jar does not match Bigme_V1.020260923")
    sdk_path = os.environ.get("ANDROID_SDK_ROOT") or os.environ.get("ANDROID_HOME")
    if not os.environ.get("JAVA_HOME") or (not args.accepted_framework and not sdk_path):
        raise SystemExit("Set JAVA_HOME and, for the screensaver build, ANDROID_HOME")
    jdk = Path(os.environ["JAVA_HOME"]).resolve() / "bin"
    required = [jdk / "java", jdk / "javac"]
    if not args.accepted_framework:
        sdk = Path(sdk_path).resolve()
        android = sdk / "platforms/android-34/android.jar"
        d8 = sdk / "build-tools/34.0.0/d8"
        required.extend((android, d8))
    jars = sorted(args.smali_libs.resolve().rglob("*.jar"))
    if not any(jar.name == "smali-dexlib2-3.0.3.jar" for jar in jars):
        raise SystemExit("Missing smali-dexlib2-3.0.3.jar in --smali-libs")
    libraries = os.pathsep.join(map(str, jars))
    env = os.environ.copy()
    env["PATH"] = os.pathsep.join([str(jdk), env["PATH"]])
    for tool in required:
        if not tool.is_file():
            raise SystemExit(f"Required build tool not found: {tool}")

    helper = ROOT / "src" / HELPER_PATH
    scripts = {name: ROOT / "guard" / name for name in ("post-fs-data.sh", "watchdog.sh")}
    for script in scripts.values():
        run("sh", "-n", script)
    with tempfile.TemporaryDirectory() as temp:
        work = Path(temp)
        original_dex = work / "original.dex"
        checks = work / "checks"
        run(jdk / "javac", "-d", checks, *sorted((ROOT / "check").rglob("*.java")), helper)
        run(jdk / "java", "-cp", checks, "RouteCheck")
        tools = work / "tools"
        run(jdk / "javac", "-cp", libraries, "-d", tools, ROOT / "Patch.java")
        classpath = os.pathsep.join([str(tools), libraries])
        if args.accepted_framework:
            rollback = args.accepted_framework.read_bytes()
            if sha256(rollback) != ACCEPTED_HASH:
                raise SystemExit("Rollback input must match the accepted 0.5 services.jar")
            with ZipFile(BytesIO(rollback)) as accepted:
                original_dex.write_bytes(accepted.read("classes.dex"))
                patched = work / "owner-frontlight.dex"
                run(jdk / "java", "-cp", classpath, "Patch", original_dex, "owner-frontlight", patched)
                framework = replace_dex(accepted, work / "services.jar", patched.read_bytes())
            modules = [("b6-owner-frontlight-update.zip", 6, 600, framework, rollback)]
        else:
            with ZipFile(BytesIO(stock_bytes)) as stock:
                original_dex.write_bytes(stock.read("classes.dex"))
                fallback = build_framework(ROOT / "previous" / HELPER_PATH, work / "previous",
                                           stock, original_dex, jdk, android, d8, classpath, env)
                if sha256(fallback) != PREVIOUS_HASH:
                    raise SystemExit("Rebuilt fallback does not match the device-tested services.jar")
                payload = build_framework(helper, work / "updated", stock, original_dex, jdk, android, d8, classpath, env)
            modules = [("b6-rollback-to-accepted-check.zip", 3, 75, fallback, fallback),
                       ("b6-child-screensaver-policy-update.zip", 5, 600, payload, fallback)]

    build = ROOT / "build"
    build.mkdir(exist_ok=True)
    for name, version, delay, framework, rollback in modules:
        module = build / name
        with ZipFile(module, "w", ZIP_DEFLATED) as archive:
            archive.writestr("module.prop", "id=b6_native_screensaver\nname=B6 native screensaver\n"
                             f"version=0.{version}\nversionCode={version}\nauthor=Local\n"
                             "description=Screensaver routing trial with rollback to the previously accepted framework.\n")
            archive.writestr("customize.sh", "".join(f'set_perm "$MODPATH/{script}" 0 0 0755\n' for script in scripts))
            archive.writestr("timeout-seconds", f"{delay}\n")
            for script, path in scripts.items():
                data = path.read_text()
                if script == "post-fs-data.sh":
                    data = data.replace(f"OLD_HASH={PREVIOUS_HASH}", f"OLD_HASH={sha256(rollback)}")
                archive.writestr(script, data)
            archive.writestr("payload/services.jar", framework)
            archive.writestr("rollback/services.jar", rollback)
        with ZipFile(module) as archive:
            if archive.testzip():
                raise SystemExit(f"Generated module ZIP failed verification: {module}")
        print(f"Magisk module: {module} (framework SHA-256: {sha256(framework)})")


if __name__ == "__main__":
    main()
