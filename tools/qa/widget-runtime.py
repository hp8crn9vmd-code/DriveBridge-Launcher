#!/usr/bin/env python3
"""Black-box Launcher UI test on a clean API 36 emulator; no test-only production hooks."""
import json
import re
import subprocess
import time
import xml.etree.ElementTree as ET
from pathlib import Path

PKG = "com.drivebridge.launcher"
OUT = Path("widget-runtime-evidence")
OUT.mkdir(exist_ok=True)
DEFAULT = "v1;CLOCK,1,0;NAVIGATION,1,0;FAVORITES,1,1;WEATHER,0,0"
REORDERED = "v1;FAVORITES,1,1;CLOCK,1,0;NAVIGATION,1,0;WEATHER,0,0"
STEPS = []


def adb(*args, timeout=30, check=True):
    return subprocess.run(["adb", *args], check=check, capture_output=True, timeout=timeout)


def shell(*args):
    return adb("shell", *args).stdout.decode(errors="replace").strip()


def tree():
    shell("uiautomator", "dump", "/sdcard/db-widget-ui.xml")
    xml = adb("exec-out", "cat", "/sdcard/db-widget-ui.xml").stdout
    return ET.fromstring(xml)


def find(label, *, desc=False, wait=15):
    key = "content-desc" if desc else "text"
    deadline = time.monotonic() + wait
    while time.monotonic() < deadline:
        try:
            nodes = [n for n in tree().iter("node") if n.get(key, "").casefold() == label.casefold()
                     and n.get("enabled") == "true"]
            if nodes:
                if len(nodes) != 1:
                    raise AssertionError(f"Ambiguous UI selector {label}: {len(nodes)}")
                coords = list(map(int, re.findall(r"\d+", nodes[0].get("bounds", ""))))
                if len(coords) == 4 and coords[2] > coords[0] and coords[3] > coords[1]:
                    return coords
        except (ET.ParseError, subprocess.SubprocessError):
            pass
        time.sleep(.5)
    raise AssertionError(f"Visible UI control not found: {label}")


def point(bounds, fraction=.5):
    x1,y1,x2,y2 = bounds
    return (int(x1+(x2-x1)*fraction), (y1+y2)//2)


def tap(label, desc=False):
    x,y=point(find(label,desc=desc))
    shell("input", "tap", str(x), str(y))
    time.sleep(.5)


def preview(name):
    return name + ". Hold to move; tap to change width."


def read_layout():
    result=adb("exec-out", "run-as", PKG, "cat", "shared_prefs/launcher.xml", check=False)
    if result.returncode or not result.stdout.strip():
        return None
    root=ET.fromstring(result.stdout)
    node=root.find("./string[@name='home_widget_layout']")
    return node.text if node is not None else None


def expect_layout(expected):
    deadline=time.monotonic()+8
    while time.monotonic()<deadline:
        actual=read_layout()
        if actual==expected:
            return
        time.sleep(.25)
    raise AssertionError(f"Expected layout {expected!r}, got {actual!r}")


def shot(name):
    data=adb("exec-out","screencap","-p").stdout
    assert data.startswith(bytes.fromhex("89504e470d0a1a0a")), "Not PNG"
    (OUT/(name+".png")).write_bytes(data)


def mark(name):
    STEPS.append(name)
    print("VERIFIED",name,flush=True)


def open_launcher():
    response=shell("am","start","-W","-n",PKG+"/.LauncherActivity")
    assert "Status: ok" in response, response
    find("Edit workspace")


def open_editor():
    tap("Edit workspace")
    find("Layout preview")
    find(preview("Clock"),desc=True)
    find(preview("Favorites"),desc=True)


def run():
    assert shell("getprop","ro.build.version.sdk")=="36"
    adb("install","-r","app/build/outputs/apk/debug/app-debug.apk")
    assert "Success" in shell("pm","clear",PKG)
    shell("wm","size","1280x900")
    shell("wm","density","160")
    shell("settings","put","system","accelerometer_rotation","0")
    shell("settings","put","system","user_rotation","0")
    shell("input","keyevent","KEYCODE_WAKEUP")
    shell("wm","dismiss-keyguard")
    open_launcher()
    assert read_layout() is None, "Unexpected pre-existing user layout"
    open_editor()
    shot("01-default-editor")
    # Actual long-press/drag through Android input, not a direct call to WidgetLayout.drop.
    a=point(find(preview("Favorites"),desc=True))
    b=point(find(preview("Clock"),desc=True),.2)
    shell("input","draganddrop",str(a[0]),str(a[1]),str(b[0]),str(b[1]),"1400")
    time.sleep(1)
    fav=find(preview("Favorites"),desc=True)
    clock=find(preview("Clock"),desc=True)
    assert fav[1]<clock[1] or (fav[1]==clock[1] and fav[0]<clock[0]), (fav,clock)
    expect_layout(None)
    mark("real_drag_reordered_draft_without_persisting")
    shot("02-reordered-draft")
    # Tap width toggle, undo it, and save the reorder. Exact saved data proves
    # both the real drag operation and undo did not lose widget settings.
    before=find(preview("Clock"),desc=True)
    tap(preview("Clock"),desc=True)
    after=find(preview("Clock"),desc=True)
    assert after[2]-after[0]>before[2]-before[0], (before,after)
    tap("Undo")
    restored=find(preview("Clock"),desc=True)
    assert restored[2]-restored[0]==before[2]-before[0], (before,restored)
    expect_layout(None)
    mark("width_toggle_and_undo_observed")
    tap("Save layout")
    expect_layout(REORDERED)
    mark("save_persisted_exact_order_and_width")
    open_editor()
    tap("Reset")
    expect_layout(REORDERED)
    tap("Cancel")
    expect_layout(REORDERED)
    mark("reset_cancel_preserved_saved_layout")
    shell("am","force-stop",PKG)
    open_launcher()
    open_editor()
    fav=find(preview("Favorites"),desc=True)
    clock=find(preview("Clock"),desc=True)
    assert fav[1]<clock[1] or (fav[1]==clock[1] and fav[0]<clock[0]), (fav,clock)
    expect_layout(REORDERED)
    mark("process_restart_restored_exact_layout")
    shot("03-restored-editor")
    tap("Reset")
    tap("Save layout")
    expect_layout(DEFAULT)
    mark("reset_save_restored_defaults")


try:
    run()
    (OUT/"result.json").write_text(json.dumps({"status":"PASS","verified":STEPS,
        "scope":"Standalone Launcher UI on clean API 36 emulator; not projected touch or vehicle"},indent=2))
except BaseException as exc:
    (OUT/"result.json").write_text(json.dumps({"status":"FAIL","verified":STEPS,"error":str(exc)},indent=2))
    try:
        shot("failure")
        (OUT/"failure-ui.xml").write_bytes(ET.tostring(tree()))
    except Exception:
        pass
    raise
finally:
    (OUT/"logcat.txt").write_bytes(adb("logcat","-d","-t","2500",check=False).stdout)
