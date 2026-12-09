#!/usr/bin/env python3
"""Check the embedded VM host entry on a disposable Android SDK emulator."""
import json
from pathlib import Path
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET


PACKAGE = "com.drivebridge.launcher.guestvmlab"
ACTIVITY = f"{PACKAGE}/com.qubevm.main.QubeEmuActivity"


def run(*args, binary=False, timeout=25):
    result = subprocess.run(args, capture_output=True, timeout=timeout, check=True)
    return result.stdout if binary else result.stdout.decode(errors="replace").strip()


def deny_notification_prompt(adb):
    path = "/data/local/tmp/launcher-guest-host.xml"
    adb("shell", "uiautomator", "dump", path)
    root = ET.fromstring(adb("shell", "cat", path))
    for package in ("com.android.permissioncontroller", "com.google.android.permissioncontroller"):
        nodes = [node for node in root.iter("node") if node.get("package") == package]
        # The Google package retains the AOSP resource namespace.
        ids = {"com.android.permissioncontroller:id/", package + ":id/"}
        messages = {prefix + "permission_message" for prefix in ids}
        if not any(node.get("resource-id") in messages and
                   "drivebridge launcher to send you notifications" in node.get("text", "").casefold()
                   for node in nodes):
            continue
        deny_ids = {prefix + "permission_deny_button" for prefix in ids}
        deny = [node for node in nodes if node.get("resource-id") in deny_ids and node.get("enabled") == "true"]
        if len(deny) == 1:
            bounds = list(map(int, re.findall(r"\d+", deny[0].get("bounds", ""))))
            if len(bounds) == 4 and bounds[2] > bounds[0] and bounds[3] > bounds[1]:
                adb("shell", "input", "tap", str((bounds[0] + bounds[2]) // 2), str((bounds[1] + bounds[3]) // 2))


def main(apk, output):
    output.mkdir(exist_ok=False)
    report = {
        "scope": "x86 Android SDK host entry and initial rendering",
        "host_entry_verified": False,
        "guest_boot_verified": False,
    }
    def save():
        (output / "report.json").write_text(json.dumps(report, indent=2) + "\n")
    def require(condition, message):
        if not condition:
            raise RuntimeError(message)
    adb = None
    try:
        devices = run("adb", "devices").splitlines()[1:]
        require(len(devices) == 1 and re.fullmatch(r"emulator-[0-9]+\s+device", devices[0]),
                "Expected exactly one disposable SDK emulator")
        serial = devices[0].split()[0]
        def adb(*args, **kwargs):
            return run("adb", "-s", serial, *args, **kwargs)
        def shell(*args):
            return adb("shell", *args)
        report["host"] = {
            "qemu": shell("getprop", "ro.kernel.qemu"),
            "abi": shell("getprop", "ro.product.cpu.abi"),
            "sdk": shell("getprop", "ro.build.version.sdk"),
            "selinux": shell("getenforce"),
        }
        require(report["host"] == {"qemu": "1", "abi": "x86_64", "sdk": "37", "selinux": "Enforcing"},
                "Unexpected SDK emulator identity")
        installed = adb("install", str(apk), timeout=180).splitlines()
        require(installed and installed[-1] == "Success", "Lab APK installation failed")
        resolved = shell("cmd", "package", "resolve-activity", "--brief",
                         "-a", "android.intent.action.MAIN", "-c", "android.intent.category.LAUNCHER", PACKAGE)
        require(ACTIVITY in resolved.splitlines(), "Unexpected Launcher icon activity")
        start = shell("am", "start", "-W", "-a", "android.intent.action.MAIN",
                      "-c", "android.intent.category.LAUNCHER", "-n", ACTIVITY)
        (output / "activity-start.txt").write_text(start + "\n")
        print(start, flush=True)
        require("Status: ok" in start.splitlines(), "Embedded VM host did not start")
        for _ in range(10):
            activities = shell("dumpsys", "activity", "activities")
            focus = [line.strip() for line in activities.splitlines()
                     if "mFocusedApp=" in line or "topResumedActivity=" in line]
            (output / "focus.txt").write_text("\n".join(focus) + "\n")
            if all(any(line.startswith(field) and f" {ACTIVITY} " in line for line in focus)
                   for field in ("mFocusedApp=", "topResumedActivity=")):
                break
            print("Foreground observation:", focus, flush=True)
            try:
                deny_notification_prompt(adb)
            except (subprocess.SubprocessError, ET.ParseError) as exc:
                print("Notification observation unavailable:", str(exc)[:180], flush=True)
            time.sleep(2)
        else:
            raise RuntimeError("Embedded VM host activity never became focused and resumed")
        log = shell("logcat", "-d", "-s", "QubeApplication:D", "*:S")
        (output / "qube-init.txt").write_text(log + "\n")
        require("Qemu Version: 11.1.3" in log, "Pinned QEMU frontend metadata initialization missing")
        screenshot = adb("exec-out", "screencap", "-p", binary=True)
        require(screenshot.startswith(b"\x89PNG\r\n\x1a\n"), "Host screenshot unavailable")
        (output / "launcher-embedded-host.png").write_bytes(screenshot)
        report["host_entry_verified"] = True
        print("LAUNCHER_EMBEDDED_VM_HOST_ENTRY_VERIFIED", flush=True)
    except Exception as exc:
        report["error"] = str(exc)[:500]
        if adb is not None:
            for label, args in (
                ("windows.txt", ("shell", "dumpsys", "window", "windows")),
                ("activity-state.txt", ("shell", "dumpsys", "activity", "activities")),
                ("startup-logcat.txt", ("shell", "logcat", "-d", "-s", "AndroidRuntime:E", "QubeApplication:D", "*:S")),
                ("last-view.xml", ("shell", "cat", "/data/local/tmp/launcher-guest-host.xml")),
                ("last-display.png", ("exec-out", "screencap", "-p")),
            ):
                try:
                    data = adb(*args, binary=True, timeout=15)
                    (output / label).write_bytes(data)
                except subprocess.SubprocessError:
                    continue
        raise
    finally:
        save()


if __name__ == "__main__":
    main(Path(sys.argv[1]), Path(sys.argv[2]))
