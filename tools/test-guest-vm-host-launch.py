#!/usr/bin/env python3
"""Check the embedded VM host entry on a disposable Android SDK emulator."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import subprocess
import time
import xml.etree.ElementTree as ET

from guest_setup_screen import language_screen, visible_lines, welcome_start


PACKAGE = "com.drivebridge.launcher.guestvmlab"
ACTIVITY = f"{PACKAGE}/com.qubevm.main.QubeEmuActivity"
ARCHIVE_NAME = "UTM-VM-lineage-24.0-20261129-jqssun-virtio_arm64only.zip"
ARCHIVE_SHA = "a3f70a6fb2b354fe15a18daeaaeae55617d0436c5e4a1e40b710adf51fcc2480"
DISKS = {
    "vda.qcow2": "f65e2a3b878b211d6dacec4a18398cc791d8a411c9a82446c9a61f6f9c3627ef",
    "vdb.qcow2": "de001102cbc8ff7aa8eb6c69d750cf22b94104935a0de6277ec5f24509927745",
}
DOCUMENTS = {"com.android.documentsui", "com.google.android.documentsui"}


def run(*args, binary=False, timeout=25):
    result = subprocess.run(args, capture_output=True, timeout=timeout, check=True)
    return result.stdout if binary else result.stdout.decode(errors="replace").strip()


def ui_nodes(adb):
    path = "/data/local/tmp/launcher-guest-host.xml"
    adb("shell", "rm", "-f", path)
    adb("shell", "uiautomator", "dump", path)
    root = ET.fromstring(adb("shell", "cat", path))
    return list(root.iter("node"))


def tap_node(adb, nodes):
    if len(nodes) != 1 or nodes[0].get("enabled") != "true":
        return False
    bounds = list(map(int, re.findall(r"\d+", nodes[0].get("bounds", ""))))
    if len(bounds) != 4 or bounds[2] <= bounds[0] or bounds[3] <= bounds[1]:
        return False
    adb("shell", "input", "tap", str((bounds[0] + bounds[2]) // 2), str((bounds[1] + bounds[3]) // 2))
    return True


def deny_notification_prompt(adb, visible=None):
    if visible is None:
        visible = ui_nodes(adb)
    for package in ("com.android.permissioncontroller", "com.google.android.permissioncontroller"):
        nodes = [node for node in visible if node.get("package") == package]
        # The Google package retains the AOSP resource namespace.
        ids = {"com.android.permissioncontroller:id/", package + ":id/"}
        messages = {prefix + "permission_message" for prefix in ids}
        if not any(node.get("resource-id") in messages and
                   "drivebridge launcher to send you notifications" in node.get("text", "").casefold()
                   for node in nodes):
            continue
        deny_ids = {prefix + name for prefix in ids for name in (
            "permission_deny_button", "permission_deny_and_dont_ask_again_button",
        )}
        return tap_node(adb, [node for node in nodes if node.get("resource-id") in deny_ids])
    return False


def matches_label(node, package, label):
    return node.get("package") in package and label in (node.get("text"), node.get("content-desc"))


def select_control(adb, predicate, timeout, name):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        try:
            if tap_node(adb, [node for node in ui_nodes(adb) if predicate(node)]):
                print("Selected:", name, flush=True)
                return
        except (subprocess.SubprocessError, ET.ParseError):
            pass
        time.sleep(2)
    raise RuntimeError("Expected unique visible control: " + name)


def import_and_start(adb, archive, output, report, save, samples, guest, verify_welcome_touch):
    archive_name, archive_sha, disks = ARCHIVE_NAME, ARCHIVE_SHA, DISKS
    if guest == "x86_64":
        profile = json.loads(Path(__file__).with_name("android17-x86-guest.json").read_text())
        archive_name = profile["url"].rsplit("/", 1)[-1]
        archive_sha = profile["sha256"]
        disks = {name: spec["sha256"] for name, spec in profile["disks"].items()}
        report["configured_guest_vcpus"] = profile["vcpus"]
    with archive.open("rb") as guest_source:
        if hashlib.file_digest(guest_source, "sha256").hexdigest() != archive_sha:
            raise RuntimeError("Local Android 17 guest image digest mismatch")
    remote = f"/sdcard/Download/{archive_name}"
    adb("shell", "mkdir", "-p", "/sdcard/Download")
    adb("push", str(archive), remote, timeout=600)
    if adb("shell", "sha256sum", remote, timeout=180).split()[0] != archive_sha:
        raise RuntimeError("Staged guest image digest mismatch")
    report["archive_staged"] = True
    save()

    launcher = {PACKAGE}
    prepare = f"Prepare Android 17 {'x86_64' if guest == 'x86_64' else 'ARM64'} LAB"
    labels = {prepare, prepare.upper()}
    deadline = time.monotonic() + 90
    while time.monotonic() < deadline:
        try:
            visible = ui_nodes(adb)
            help_dialog = any(node.get("package") == PACKAGE and node.get("text", "").startswith(
                "Welcome to Qube Emulator, a port of QEMU for Android devices.") for node in visible)
            if help_dialog:
                tap_node(adb, [node for node in visible if node.get("resource-id") == "android:id/button2"
                               and node.get("text") == "OK"])
            elif tap_node(adb, [node for node in visible if any(matches_label(node, launcher, label) for label in labels)]):
                break
            else:
                tap_node(adb, [node for node in visible if matches_label(node, launcher, "More options")])
        except (subprocess.SubprocessError, ET.ParseError):
            pass
        time.sleep(2)
    else:
        raise RuntimeError("Launcher Android 17 import action was never available")

    deadline = time.monotonic() + 60
    while time.monotonic() < deadline:
        try:
            visible = ui_nodes(adb)
            if tap_node(adb, [node for node in visible if matches_label(node, DOCUMENTS, archive_name)]):
                break
            downloads = [node for node in visible if matches_label(node, DOCUMENTS, "Downloads")]
            if not tap_node(adb, downloads):
                tap_node(adb, [node for node in visible if matches_label(node, DOCUMENTS, "Show roots")])
        except (subprocess.SubprocessError, ET.ParseError):
            pass
        time.sleep(2)
    else:
        raise RuntimeError("Android document picker did not open the exact guest archive")
    report["document_selected"] = True
    save()

    deadline = time.monotonic() + 420
    while time.monotonic() < deadline:
        try:
            visible = ui_nodes(adb)
        except (subprocess.SubprocessError, ET.ParseError):
            time.sleep(2)
            continue
        if any(matches_label(node, launcher, "Android 17 import failed") for node in visible):
            raise RuntimeError("Launcher rejected the selected guest archive")
        if any(matches_label(node, launcher, "Android 17 ready") for node in visible):
            if any(node.get("resource-id") == "android:id/button1"
                   and matches_label(node, launcher, "Open Android 17") for node in visible):
                break
        time.sleep(2)
    else:
        raise RuntimeError("Launcher did not report verified guest disks")

    for name, expected in disks.items():
        observed = adb("shell", "run-as", PACKAGE, "sha256sum",
                       f"{guest_private_dir(guest)}/{name}", timeout=180).split()
        if not observed or observed[0] != expected:
            raise RuntimeError("Launcher private VM disk digest mismatch: " + name)
    report["private_guest_disks_verified"] = True
    print("LAUNCHER_ANDROID17_PRIVATE_DISKS_VERIFIED", flush=True)
    save()

    # Close only the disposable host app before any guest start or disk writes.
    select_control(adb, lambda node: node.get("resource-id") == "android:id/button2"
                   and matches_label(node, launcher, "Later"), 30, "defer the first guest start")
    adb("shell", "am", "force-stop", PACKAGE)
    start = adb("shell", "am", "start", "-W", "-a", "android.intent.action.MAIN",
                "-c", "android.intent.category.LAUNCHER", "-n", ACTIVITY)
    (output / "workspace-icon-start.txt").write_text(start + "\n")
    if "Status: ok" not in start.splitlines():
        raise RuntimeError("Launcher icon did not reopen the prepared workspace")
    report["guest_start_requested"] = True
    report["cold_launcher_icon_requested"] = True
    save()
    expected_activity = f"{PACKAGE}/com.max2idea.android.qube.main.QubeQGEActivity"
    deadline = time.monotonic() + 90
    while time.monotonic() < deadline:
        activity = adb("shell", "dumpsys", "activity", "activities")
        if any("topResumedActivity=" in line and expected_activity in line for line in activity.splitlines()):
            report["guest_display_activity_observed"] = True
            report["guest_display_opened_from_icon"] = True
            print("LAUNCHER_ANDROID17_GUEST_DISPLAY_OPENED_FROM_ICON", flush=True)
            save()
            break
        try:
            visible = ui_nodes(adb)
            emulator = "x86_64" if guest == "x86_64" else "aarch64"
            graphics_error = f"qemu-system-{emulator}: The console requires a GL context."
            if any(matches_label(node, launcher, graphics_error) for node in visible):
                raise RuntimeError(graphics_error)
            if deny_notification_prompt(adb, visible):
                report["notification_dialog_dismissed_after_icon"] = True
                save()
        except (subprocess.SubprocessError, ET.ParseError):
            pass
        time.sleep(2)
    else:
        raise RuntimeError("Guest display activity did not become foreground from the Launcher icon")
    start_sent = False
    for index in range(samples):
        time.sleep(30)
        if index < 3:
            try:
                visible = ui_nodes(adb)
                if any(node.get("resource-id") == "com.android.systemui:id/immersive_cling_title"
                       and node.get("text") == "Viewing full screen" for node in visible):
                    tap_node(adb, [node for node in visible if node.get("resource-id") == "com.android.systemui:id/ok"
                                   and node.get("text") == "Got it"])
            except (subprocess.SubprocessError, ET.ParseError):
                pass
        activity = adb("shell", "dumpsys", "activity", "activities")
        guest_foreground = any("topResumedActivity=" in line and expected_activity in line
                               for line in activity.splitlines())
        if guest_foreground:
            report["guest_display_activity_observed"] = True
        frame = adb("exec-out", "screencap", "-p", binary=True)
        if frame.startswith(b"\x89PNG\r\n\x1a\n"):
            (output / f"guest-frame-{index:02d}.png").write_bytes(frame)
            if verify_welcome_touch and guest_foreground:
                try:
                    lines = visible_lines(frame)
                except subprocess.TimeoutExpired:
                    report["guest_ocr_timeout_count"] = report.get("guest_ocr_timeout_count", 0) + 1
                    lines = {}
                if start_sent and language_screen(lines):
                    report["guest_welcome_touch_verified"] = True
                    (output / "guest-language-screen.png").write_bytes(frame)
                    print("LAUNCHER_ANDROID17_SETUP_TOUCH_VERIFIED", flush=True)
                    break
                target = welcome_start(lines)
                if target is not None and not start_sent:
                    (output / "guest-welcome-before-touch.png").write_bytes(frame)
                    adb("shell", "input", "tap", *map(str, target))
                    start_sent = True
                    report["guest_welcome_touch_sent"] = True
                    save()
        if index % 6 == 0 or index == samples - 1:
            try:
                snapshot = adb("shell", "dumpsys", "meminfo", PACKAGE)
                (output / f"host-memory-{index:02d}.txt").write_text(snapshot[:65536] + "\n")
            except subprocess.SubprocessError as exc:
                print("Memory observation unavailable:", str(exc)[:180], flush=True)
        save()
    if not report.get("guest_display_activity_observed"):
        raise RuntimeError("Launcher guest display activity was never observed")
    if verify_welcome_touch and not report.get("guest_welcome_touch_verified"):
        raise RuntimeError("Guest welcome screen touch and Language transition were not observed")
    print("LAUNCHER_ANDROID17_GUEST_FRAMES_REQUIRE_REVIEW", flush=True)


def guest_private_dir(guest):
    return "files/drivebridge-x86-guest" if guest == "x86_64" else "files/drivebridge-arm64-guest"


def copy_guest_serial(adb, output, guest):
    private_dir = guest_private_dir(guest)
    names = adb("shell", "run-as", PACKAGE, "ls", private_dir).splitlines()
    logs = [name for name in names if re.fullmatch(r"guest-uart--?\d+\.log", name)]
    if len(logs) != 1:
        return
    serial = adb("exec-out", "run-as", PACKAGE, "tail", "-c", "262144",
                 f"{private_dir}/{logs[0]}", binary=True, timeout=20)
    if serial:
        (output / "guest-serial-tail.log").write_bytes(serial)


def main(apk, output, archive=None, samples=36, guest="arm64", verify_welcome_touch=False):
    output.mkdir(exist_ok=False)
    report = {
        "scope": "x86 Android SDK host entry and initial rendering",
        "guest_architecture": guest,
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
        report["host_gles_version"] = shell("getprop", "ro.opengles.version")
        report["host_online_cpus"] = shell("cat", "/sys/devices/system/cpu/online")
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
        save()
        if archive is not None:
            import_and_start(adb, archive, output, report, save, samples, guest, verify_welcome_touch)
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
        if archive is not None and adb is not None and report.get("guest_start_requested"):
            try:
                copy_guest_serial(adb, output, guest)
            except subprocess.SubprocessError as exc:
                print("Guest serial observation unavailable:", str(exc)[:180], flush=True)
        save()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path)
    parser.add_argument("output", type=Path)
    parser.add_argument("--archive", type=Path)
    parser.add_argument("--guest", choices=("arm64", "x86_64"), default="arm64")
    parser.add_argument("--verify-welcome-touch", action="store_true")
    parser.add_argument("--samples", type=int, choices=range(1, 49), default=36)
    arguments = parser.parse_args()
    if arguments.verify_welcome_touch and (arguments.guest != "x86_64" or arguments.archive is None):
        parser.error("--verify-welcome-touch requires the x86_64 guest archive")
    main(arguments.apk, arguments.output, arguments.archive, arguments.samples, arguments.guest,
         arguments.verify_welcome_touch)
