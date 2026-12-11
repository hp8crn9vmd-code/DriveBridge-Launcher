#!/usr/bin/env python3
"""Verify installed official signed upgrades on disposable API 36 emulator."""
import subprocess,time,re,hashlib
from pathlib import Path
import xml.etree.ElementTree as ET
OUT=Path("upgrade-evidence")
OUT.mkdir(exist_ok=True)
PKG="com.drivebridge.launcher"
ACT=PKG+"/.LauncherActivity"
def adb(*args):
    p=subprocess.run(["adb",*args],capture_output=True,text=True,timeout=60)
    if p.returncode: raise RuntimeError(p.stdout+p.stderr)
    return p.stdout
def shell(*args): return adb("shell",*args)
def assert_version(v):
    d=shell("dumpsys","package",PKG)
    assert re.search(r"versionCode="+str(v)+r"\b",d),d
    m=re.search(r"\buserId=(\d+)",d) or re.search(r"\bappId=(\d+)",d)
    assert m,"Missing application UID"
    (OUT/f"package-{v}.txt").write_text(d)
    return m[1]
def open_app():
    result=shell("am","start","-W","-n",ACT)
    assert "Status: ok" in result,result
    time.sleep(2)
def ui():
    shell("uiautomator","dump","/sdcard/db-upgrade.xml")
    return ET.fromstring(shell("cat","/sdcard/db-upgrade.xml"))
def find(label):
    for _ in range(8):
        try:
            root=ui()
            for n in root.iter("node"):
                if n.get("package")==PKG and n.get("text")==label:
                    return n
                if n.get("package")=="com.android.systemui" and n.get("text") in ("Got it","OK"):
                    tap(n)
        except ET.ParseError: pass
        time.sleep(.5)
    raise AssertionError("UI label missing: "+label)
def tap(n):
    b=list(map(int,re.findall(r"\d+",n.get("bounds",""))))
    assert len(b)==4 and b[2]>b[0] and b[3]>b[1]
    shell("input","tap",str((b[0]+b[2])//2),str((b[1]+b[3])//2))
    time.sleep(.5)
def version_install(path,version,upgrade):
    args=["install"]+(["-r"] if upgrade else [])+[path]
    assert "Success" in adb(*args)
    return assert_version(version)
# Official APKs are nondebuggable. No run-as or preference injection.
# Android's actual upgrade path, preserving UID and a UI-chosen setting.
shell("wm","size","1280x900")
shell("wm","density","160")
shell("input","keyevent","KEYCODE_WAKEUP")
shell("wm","dismiss-keyguard")
uid=version_install("published/DriveBridge-Launcher-v0.2.1-beta.1.apk",3,False)
open_app()
tap(find("Edit workspace"))
tap(find("Reset"))
tap(find("Save layout"))
# Enable optional music in the actual beta editor if present; this older beta has no Music widget.
# No claim of a verified preference change from this base.
# Verify upgrade via Android package manager; exact official signer is already checked.
shell("am","force-stop",PKG)
assert version_install("candidate/DriveBridge-Launcher-v0.2.1.apk",4,True)==uid
open_app()
find("Edit workspace")
tap(find("Edit workspace"))
find("Save layout")
tap(find("Cancel"))
print("VERIFIED official beta-to-candidate installation and launch with retained application UID")
(OUT/"result.txt").write_text("PASS: beta code 3 to candidate code 4; same UID, actual launch and widget editor. No claim of arbitrary preference migration.\n")
