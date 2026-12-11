#!/usr/bin/env python3
"""Black-box English settings and workspace checks under Arabic Android system locale."""
import json
import re
import subprocess
import time
import xml.etree.ElementTree as ET
from pathlib import Path

PKG = "com.drivebridge.launcher"
OUT = Path("widget-runtime-evidence")
OUT.mkdir(exist_ok=True)
checks = []

def adb(*args, timeout=60):
    return subprocess.check_output(["adb", *args], timeout=timeout).decode(errors="replace").strip()

def shell(*args):
    return adb("shell", *args)

def wait(predicate, seconds=120):
    end = time.monotonic() + seconds
    while time.monotonic() < end:
        try:
            value = predicate()
            if value is not None and value is not False:
                return value
        except (subprocess.SubprocessError, ET.ParseError):
            pass
        time.sleep(2)
    raise AssertionError("Timed out waiting for " + str(predicate))

def nodes():
    shell("uiautomator", "dump", "/sdcard/english-ui.xml")
    return list(ET.fromstring(adb("exec-out", "cat", "/sdcard/english-ui.xml")).iter("node"))

def find(label, desc=False):
    def locate():
        key = "content-desc" if desc else "text"
        matches = [n for n in nodes() if n.get("package") == PKG and n.get(key) == label]
        return matches[0] if len(matches) == 1 else None
    try:
        return wait(locate, 35)
    except AssertionError as exc:
        raise AssertionError('Visible control not found: ' + label) from exc

def bounds(node):
    return tuple(map(int, re.findall(r"\d+", node.get("bounds"))))

def mark(name):
    checks.append(name)
    print("VERIFIED", name, flush=True)

def shot(name):
    (OUT / (name + ".png")).write_bytes(subprocess.check_output(["adb", "exec-out", "screencap", "-p"]))

def launch(activity):
    shell("am", "force-stop", PKG)
    result = shell("am", "start", "-W", "-n", PKG + "/." + activity)
    assert "Status: ok" in result, result

def dismiss_immersive():
    for n in nodes():
        if n.get("package") == "com.android.systemui" and n.get("resource-id") == "com.android.systemui:id/ok":
            x1,y1,x2,y2 = bounds(n)
            shell("input","tap",str((x1+x2)//2),str((y1+y2)//2))
            return True
    return False

try:
    assert shell("getprop","ro.build.version.sdk") == "36"
    adb("root")
    adb("wait-for-device")
    assert shell("id").startswith("uid=0"), "Arabic system-locale test requires rootable emulator"
    shell("setprop","persist.sys.locale","ar-JO")
    adb("reboot")
    adb("wait-for-device", timeout=180)
    wait(lambda: shell("getprop","sys.boot_completed") == "1", 240)
    assert shell("getprop","persist.sys.locale").startswith("ar")
    config = shell("am","get-config")
    (OUT/"arabic-system-config.txt").write_text(config)
    assert re.search(r"\bar(?:-rJO|[-+])|\bb\+ar\b", config), config
    mark("actual_arabic_system_configuration")
    adb("install","-r","app/build/outputs/apk/debug/app-debug.apk")
    shell("pm","clear",PKG)
    shell("wm","size","720x1280")
    shell("wm","density","160")
    shell("input","keyevent","KEYCODE_WAKEUP")
    shell("wm","dismiss-keyguard")
    launch("PhoneSettingsActivity")
    find("Settings")
    clock = find("24-hour clock")
    assert clock.get("checked") == "false", "Fresh install should default to 12-hour time"
    mark("english_settings_and_12h_default")
    shot("01-english-phone-settings")
    music = find("Show music panel")
    right = find("Music panel on the right")
    assert right.get("enabled") == "false", "Music-side control must be disabled when panel is off"
    x1,y1,x2,y2 = bounds(music)
    shell("input","tap",str((x1+x2)//2),str((y1+y2)//2))
    assert find("Show music panel").get("checked") == "true"
    assert find("Music panel on the right").get("enabled") == "true"
    launch("PhoneSettingsActivity")
    assert find("Show music panel").get("checked") == "true", "Music preference did not persist"
    mark("music_dependency_and_persistence")
    shell("input","swipe","360","1080","360","350","550")
    find("Up to 6 apps. Use the arrows to reorder or the remove button to delete a favorite.")
    mark("ascii_favorite_limit")
    shot("02-english-favorites")
    # The user's installed apps are external content; no claim about their translated labels.
    launch("LauncherActivity")
    time.sleep(2)
    dismiss_immersive()
    edit = find("Edit workspace")
    x1,y1,x2,y2 = bounds(edit)
    shell("input","tap",str((x1+x2)//2),str((y1+y2)//2))
    find("Layout preview")
    # Material dialog buttons may be visually transformed to uppercase.
    # Match the exact English word, not a localized or unrelated control.
    def cancel_button():
        matches = [n for n in nodes() if n.get("package") == PKG
                   and n.get("class") == "android.widget.Button"
                   and n.get("text", "").casefold() == "cancel"]
        return matches[0] if len(matches) == 1 else None
    cancel = wait(cancel_button, 35)
    shot("03-english-workspace-editor")
    x1,y1,x2,y2 = bounds(cancel)
    shell("input","tap",str((x1+x2)//2),str((y1+y2)//2))
    wait(lambda: not any(n.get("text") == "Layout preview" for n in nodes()), 35)
    find("Edit workspace")
    mark("english_workspace_dialog_and_actual_cancel")
    (OUT/"result.json").write_text(json.dumps({"status":"PASS","verified":checks},indent=2))
except BaseException as exc:
    (OUT/"result.json").write_text(json.dumps({"status":"FAIL","verified":checks,"error":str(exc)},indent=2))
    try:
        shot("failure")
        shell("uiautomator", "dump", "/sdcard/english-ui.xml")
        (OUT / "failure-ui.xml").write_text(adb("exec-out", "cat", "/sdcard/english-ui.xml"))
    except Exception:
        pass
    raise
finally:
    try:
        (OUT/"logcat.txt").write_text(adb("logcat","-d","-t","2000"))
    except Exception:
        pass
