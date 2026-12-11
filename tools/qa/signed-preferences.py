#!/usr/bin/env python3
"""Two independent signed upgrades, actual UI preference writes, no run-as."""
import subprocess,time,re
from pathlib import Path
import xml.etree.ElementTree as ET
OUT=Path("upgrade-evidence")
OUT.mkdir(exist_ok=True)
PKG="com.drivebridge.launcher"
ACT=PKG+"/.PhoneSettingsActivity"
def adb(*args):
    p=subprocess.run(["adb",*args],capture_output=True,text=True,timeout=60)
    if p.returncode: raise RuntimeError(p.stdout+p.stderr)
    return p.stdout
def shell(*args): return adb("shell",*args)
def version(v,label):
    d=shell("dumpsys","package",PKG)
    assert re.search(r"versionCode="+str(v)+r"\b",d),d
    m=re.search(r"\buserId=(\d+)",d) or re.search(r"\bappId=(\d+)",d)
    assert m,"Application UID missing"
    (OUT/f"{label}-package.txt").write_text(d)
    return m[1]
def open_phone():
    r=shell("am","start","-W","-n",ACT)
    assert "Status: ok" in r,r
    time.sleep(3)
def clock(label):
    for i in range(12):
        try:
            shell("uiautomator","dump","/sdcard/db-clock.xml")
            xml=shell("cat","/sdcard/db-clock.xml")
            root=ET.fromstring(xml)
            matches=[n for n in root.iter("node") if n.get("package")==PKG and n.get("class")=="android.widget.Switch" and n.get("text")=="24-hour clock"]
            if len(matches)==1:
                n=matches[0]
                assert n.get("checked") in ("true","false")
                (OUT/f"{label}.xml").write_text(xml)
                return n
        except (ET.ParseError,RuntimeError): pass
        if i in (3,7): shell("input","swipe","640","740","640","350","450")
        time.sleep(.5)
    raise AssertionError("24-hour clock switch missing: "+label)
def set_clock(expected,label):
    node=clock(label+"-before")
    if node.get("checked")!=expected:
        b=list(map(int,re.findall(r"\d+",node.get("bounds",""))))
        assert len(b)==4 and b[2]>b[0] and b[3]>b[1]
        shell("input","tap",str((b[0]+b[2])//2),str((b[1]+b[3])//2))
        time.sleep(1)
    assert clock(label+"-written").get("checked")==expected
    shell("am","force-stop",PKG)
    open_phone()
    assert clock(label+"-reopened").get("checked")==expected
shell("wm","size","1280x900")
shell("wm","density","160")
shell("settings","put","system","time_12_24","12")
shell("input","keyevent","KEYCODE_WAKEUP")
shell("wm","dismiss-keyguard")
results=[]
for tag,code,expected in [("v0.2.0",2,"true"),("v0.2.1-beta.1",3,"true")]:
    assert "Success" in adb("install","published/DriveBridge-Launcher-"+tag+".apk")
    uid=version(code,tag+"-old")
    open_phone()
    set_clock(expected,tag+"-old")
    shell("am","force-stop",PKG)
    assert "Success" in adb("install","-r","candidate/DriveBridge-Launcher-v0.2.1.apk")
    assert version(4,tag+"-new")==uid
    open_phone()
    assert clock(tag+"-upgraded").get("checked")==expected
    set_clock("false",tag+"-new")
    results.append(tag+" -> v0.2.1: same UID, retained explicit 24-hour setting, new setting persists after restart")
    (OUT/"result.txt").write_text("\n".join(results)+"\n")
    print("VERIFIED "+results[-1],flush=True)
    assert "Success" in adb("uninstall",PKG)
assert len(results)==2
