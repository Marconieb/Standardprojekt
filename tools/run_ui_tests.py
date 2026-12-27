"""Run Compose instrumentation with push installation on a private test emulator."""
import os
import re
import socket
import subprocess
import sys
import tempfile
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ANDROID = ROOT / "PlaylistSync"
AVD = "dev36_default_x86_64_Pixel_2"


def sdk_path():
    local = ANDROID / "local.properties"
    if local.exists():
        for line in local.read_text(encoding="utf-8-sig").splitlines():
            if line.startswith("sdk.dir="):
                return Path(line.split("=", 1)[1].replace(chr(92) + ":", ":")
                            .replace(chr(92) * 2, chr(92)))
    value = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    if not value:
        raise RuntimeError("Android SDK fehlt. sdk.dir in PlaylistSync/local.properties setzen.")
    return Path(value)


def available_port():
    for port in range(5560, 5580, 2):
        try:
            with socket.socket() as first, socket.socket() as second:
                first.bind(("127.0.0.1", port))
                second.bind(("127.0.0.1", port + 1))
            return port
        except OSError:
            continue
    raise RuntimeError("Kein freies Emulator-Portpaar verfügbar.")


def main():
    sdk = sdk_path()
    image = sdk / "system-images/android-36/default/x86_64/source.properties"
    if not image.exists():
        raise RuntimeError("Android 36 Default x86_64 fehlt. Siehe docs/quality-workflow.md.")
    windows = os.name == "nt"
    wrapper = ANDROID / ("gradlew.bat" if windows else "gradlew")
    subprocess.run([str(wrapper), ":app:assembleDebug", ":app:assembleDebugAndroidTest",
                    ":app:pixel2api36Setup", "--offline", "--console=plain"],
                   cwd=ANDROID, check=True)
    suffix = ".exe" if windows else ""
    adb = str(sdk / ("platform-tools/adb" + suffix))
    emulator = str(sdk / ("emulator/emulator" + suffix))
    port = available_port()
    serial = f"emulator-{port}"

    def device(*args, timeout=600):
        return subprocess.run([adb, "-s", serial, *map(str, args)], capture_output=True,
                              text=True, timeout=timeout)

    env = os.environ.copy()
    home = Path(env.get("ANDROID_USER_HOME", str(Path.home() / ".android")))
    env["ANDROID_AVD_HOME"] = str(home / "avd/gradle-managed")
    flags = subprocess.CREATE_NO_WINDOW if windows else 0
    with tempfile.TemporaryFile() as log:
        proc = subprocess.Popen([emulator, "-avd", AVD, "-port", str(port),
                                 "-no-window", "-no-audio", "-no-boot-anim",
                                 "-no-snapshot", "-read-only", "-gpu", "swiftshader_indirect"],
                                env=env, stdout=log, stderr=subprocess.STDOUT,
                                creationflags=flags)
        try:
            deadline = time.monotonic() + 600
            while time.monotonic() < deadline:
                if proc.poll() is not None:
                    raise RuntimeError("Test-Emulator wurde vorzeitig beendet.")
                try:
                    if device("shell", "getprop", "sys.boot_completed", timeout=15).stdout.strip() == "1":
                        break
                except subprocess.TimeoutExpired:
                    pass
                time.sleep(5)
            else:
                raise RuntimeError("Zeitlimit beim Start des Test-Emulators.")
            if AVD not in device("emu", "avd", "name", timeout=30).stdout:
                raise RuntimeError("Unerwartetes Testgerät.")
            print("Test-Emulator gestartet.", flush=True)
            # Aeltere Installationen im AVD koennen mit einem anderen Debug-
            # Schluessel signiert sein; Installieren scheitert dann mit
            # INSTALL_FAILED_UPDATE_INCOMPATIBLE. Vorher sauber entfernen.
            for package in ("com.example.playlistsync",
                            "com.example.playlistsync.test"):
                device("uninstall", package, timeout=120)
            apks = ANDROID / "app/build/outputs/apk"
            for apk in (apks / "debug/app-debug.apk",
                        apks / "androidTest/debug/app-debug-androidTest.apk"):
                result = device("install", "--no-streaming", "-r", "-t", apk, timeout=900)
                if result.returncode or "Success" not in result.stdout:
                    raise RuntimeError(f"Installation fehlgeschlagen: {result.stdout} {result.stderr}")
            result = device("shell", "am", "instrument", "-w", "-r",
                            "com.example.playlistsync.test/androidx.test.runner.AndroidJUnitRunner",
                            timeout=600)
            print(result.stdout, flush=True)
            if result.returncode or not re.search(r"OK \([1-9][0-9]* tests?\)", result.stdout):
                raise RuntimeError(f"UI-Tests fehlgeschlagen. {result.stderr}")
        finally:
            # Only shut down the device if it identifies itself as our test AVD.
            try:
                if AVD in device("emu", "avd", "name", timeout=15).stdout:
                    device("emu", "kill", timeout=30)
            except (OSError, subprocess.TimeoutExpired):
                pass
            try:
                proc.wait(timeout=30)
            except subprocess.TimeoutExpired:
                proc.terminate()
                proc.wait(timeout=30)


if __name__ == "__main__":
    try:
        main()
    except (RuntimeError, OSError, subprocess.SubprocessError) as exc:
        print(f"UI-Test blockiert: {exc}", file=sys.stderr)
        sys.exit(1)
