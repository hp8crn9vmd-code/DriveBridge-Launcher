#!/usr/bin/env python3
"""Actual official signed beta upgrade, visible non-default widget layout retention."""
import json
import re
import subprocess
import time
import xml.etree.ElementTree as ET
from pathlib import Path

PKG = "com.drivebridge.launcher"
OUT = Path("upgrade-evidence")
OUT.mkdir(exist_ok=True)
DEFAULT = "v1;CLOCK,1,0;NAVIGATION,1,0;FAVORITES,1,1;WEATHER,0,0"
REORDERED = "v1;FAVORITES,1,1;CLOCK,1,0;NAVIGATION,1,0;WEATHER,0,0"
STEPS = []


def adb(*args, timeout=30, check=True):
    return subprocess.run(["adb", *args], check=check, capture_output=True, timeout=timeout)


def shell(*args):
    return adb("shell", *args).stdout.decode(errors="replace").strip()


def tree():
    shell("rm", "-f", "/sdcard/db-widget-ui.xml")
    shell("uiautomator", "dump", "/sdcard/db-widget-ui.xml")
    xml = adb("exec-out", "cat", "/sdcard/db-widget-ui.xml").stdout
    return ET.fromstring(xml)


def immersive_button(nodes):
    # Match the observed API 36 SystemUI resource IDs, never arbitrary dialogs.
    system = "com.android.systemui"
    title = [n for n in nodes if n.get("package") == system
             and n.get("resource-id") == system + ":id/immersive_cling_title"]
    if not title:
        return None
    buttons = [n for n in nodes if n.get("package") == system
               and n.get("resource-id") == system + ":id/ok"
               and n.get("clickable") == "true" and n.get("enabled") == "true"]
    if len(title) != 1 or len(buttons) != 1:
        raise AssertionError("Immersive education has ambiguous controls")
    coords = list(map(int, re.findall(r"\d+", buttons[0].get("bounds", ""))))
    if len(coords) != 4 or coords[2] <= coords[0] or coords[3] <= coords[1]:
        raise AssertionError("Immersive education button is not visible")
    return coords


def dismiss_education(nodes):
    bounds = immersive_button(nodes)
    if bounds is None:
        return False
    x, y = point(bounds)
    print("Dismiss exact SystemUI immersive education", flush=True)
    shell("input", "tap", str(x), str(y))
    time.sleep(.75)
    return True


def find(label, *, desc=False, wait=25):
    key = "content-desc" if desc else "text"
    deadline = time.monotonic() + wait
    while time.monotonic() < deadline:
        try:
            visible = list(tree().iter("node"))
            if dismiss_education(visible):
                continue
            nodes = [n for n in visible if n.get("package") == PKG
                     and n.get(key, "").casefold() == label.casefold()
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
    # The education overlay can appear after the first successful launcher lookup,
    # so every subsequent selector also handles that exact SystemUI overlay.
    find("Edit workspace", wait=35)


def open_editor():
    tap("Edit workspace")
    find("Layout preview")
    find(preview("Clock"),desc=True)
    find(preview("Favorites"),desc=True)



def version(v,label):
    dump=shell("dumpsys","package",PKG)
    assert re.search(r"versionCode="+str(v)+r"\b",dump),dump
    match=re.search(r"\buserId=(\d+)",dump) or re.search(r"\bappId=(\d+)",dump)
    assert match,"Missing application UID"
    (OUT/(label+"-package.txt")).write_text(dump)
    return match[1]

def verify_reordered():
    fav=find(preview("Favorites"),desc=True)
    clock=find(preview("Clock"),desc=True)
    assert fav[1]<clock[1] or (fav[1]==clock[1] and fav[0]<clock[0]),(fav,clock)

try:
    assert shell("getprop","ro.build.version.sdk")=="36"
    shell("wm","size","1280x900")
    shell("wm","density","160")
    shell("settings","put","system","accelerometer_rotation","0")
    shell("settings","put","system","user_rotation","0")
    shell("input","keyevent","KEYCODE_WAKEUP")
    shell("wm","dismiss-keyguard")
    assert "Success" in adb("install","published/DriveBridge-Launcher-v0.2.1.apk").stdout.decode()
    uid=version(4,"previous")
    open_launcher()
    open_editor()
    # Known exact UI gesture from the earlier successful beta UI regression.
    a=point(find(preview("Favorites"),desc=True))
    b=point(find(preview("Clock"),desc=True),.2)
    shell("input","draganddrop",str(a[0]),str(a[1]),str(b[0]),str(b[1]),"1400")
    time.sleep(1)
    verify_reordered()
    tap("Save layout")
    shell("am","force-stop",PKG)
    open_launcher()
    open_editor()
    verify_reordered()
    shot("01-previous-saved-layout")
    tap("Cancel")
    mark("previous_nondefault_widget_order_saved_and_reopened")
    shell("am","force-stop",PKG)
    assert "Success" in adb("install","-r","candidate/DriveBridge-Launcher-v0.2.2.apk").stdout.decode()
    assert version(5,"candidate")==uid
    mark("official_candidate_installed_over_previous_same_uid")
    open_launcher()
    open_editor()
    verify_reordered()
    shot("02-upgraded-layout")
    tap("Save layout")
    shell("am","force-stop",PKG)
    open_launcher()
    open_editor()
    verify_reordered()
    shot("03-upgraded-saved-reopened")
    tap("Cancel")
    mark("nondefault_widget_order_retained_and_resaved_after_upgrade")
    assert len(STEPS)==3
    (OUT/"result.json").write_text(json.dumps({"status":"PASS","verified":STEPS},indent=2))
except BaseException as exc:
    (OUT/"result.json").write_text(json.dumps({"status":"FAIL","verified":STEPS,"error":str(exc)},indent=2))
    try:
        shot("failure")
        (OUT/"failure-ui.xml").write_bytes(ET.tostring(tree()))
    except Exception: pass
    raise
finally:
    (OUT/"logcat.txt").write_bytes(adb("logcat","-d","-t","2500",check=False).stdout)
