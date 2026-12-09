#!/usr/bin/env python3
"""Verify isolated guest HOME on a disposable API37 SDK emulator."""
import json,pathlib,re,subprocess,sys,time,xml.etree.ElementTree as ET
OUT=pathlib.Path("guest-home-evidence");OUT.mkdir(exist_ok=True)
PKG="com.drivebridge.launcher.guestlab"
HOME=PKG+"/com.drivebridge.launcher.LauncherActivity"
def adb(*args,binary=False):
    r=subprocess.run(["adb",*args],capture_output=True,check=True,timeout=40)
    return r.stdout if binary else r.stdout.decode(errors="replace").strip()
def shell(*args):return adb("shell",*args)
def capture(name):
    data=adb("exec-out","screencap","-p",binary=True)
    assert data.startswith(b"\x89PNG\r\n\x1a\n")
    (OUT/(name+".png")).write_bytes(data)
def wait_activity(pkg):
    for _ in range(20):
        s=shell("dumpsys","activity","activities")
        if any(pkg+"/" in l for l in s.splitlines() if re.search(r"mResumedActivity|topResumedActivity|ResumedActivity",l)):return
        time.sleep(1)
    raise RuntimeError("Activity not resumed: "+pkg)
def wait_visible(pkg, labels, name):
    """Require focused/resumed activity and rendered accessibility labels."""
    def normalize(v):
        return " ".join(v.casefold().split())
    for attempt in range(20):
        try:
            shell("uiautomator","dump","/sdcard/guest-home-lab.xml")
            raw=shell("cat","/sdcard/guest-home-lab.xml")
            (OUT/(name+"-last-ui.xml")).write_text(raw)
            root=ET.fromstring(raw)
            values=[normalize(v) for n in root.iter("node") if n.get("package")==pkg
                    for v in (n.get("text"),n.get("content-desc")) if v]
            state=shell("dumpsys","activity","activities")
            focus_lines=[l for l in state.splitlines() if "mFocusedApp=" in l]
            resumed_lines=[l for l in state.splitlines() if "topResumedActivity=" in l]
            focused=any(pkg+"/" in l for l in focus_lines)
            resumed=any(pkg+"/" in l for l in resumed_lines)
            matched={label:any(normalize(label) in v for v in values) for label in labels}
            (OUT/(name+"-last-check.json")).write_text(json.dumps({
                "attempt":attempt,"focused":focused,"resumed":resumed,"labels":matched,
                "focus":focus_lines,"top_resumed":resumed_lines},indent=2)+"\n")
            if focused and resumed and all(matched.values()):
                time.sleep(1)
                capture(name)
                (OUT/(name+".xml")).write_text(raw)
                (OUT/(name+"-focus.txt")).write_text("\n".join(focus_lines+resumed_lines)+"\n")
                return
        except (subprocess.SubprocessError, ET.ParseError) as exc:
            (OUT/(name+"-last-error.txt")).write_text(str(exc)[:500]+"\n")
        time.sleep(1)
    raise RuntimeError("Rendered focused content not verified: "+pkg+" "+str(labels))


def tap(label,kind="content-desc",klass=None):
    for _ in range(15):
        shell("uiautomator","dump","/sdcard/guest-home-lab.xml")
        raw=shell("cat","/sdcard/guest-home-lab.xml")
        (OUT/"last-ui.xml").write_text(raw)
        root=ET.fromstring(raw)
        # Android's ordinary first-use immersive tutorial can appear asynchronously.
        # Dismiss only the exact SystemUI tutorial confirmed by artifact 16265253632.
        titles=[n for n in root.iter("node") if n.get("package")=="com.android.systemui" and n.get("resource-id")=="com.android.systemui:id/immersive_cling_title" and n.get("text")=="Viewing full screen"]
        buttons=[n for n in root.iter("node") if n.get("package")=="com.android.systemui" and n.get("resource-id")=="com.android.systemui:id/ok" and n.get("text")=="Got it" and n.get("enabled")=="true" and n.get("clickable")=="true"]
        if len(titles)==1 and len(buttons)==1:
            capture("immersive-tutorial")
            x1,y1,x2,y2=map(int,re.findall(r"\d+",buttons[0].get("bounds")))
            shell("input","tap",str((x1+x2)//2),str((y1+y2)//2))
            print("SYSTEMUI_IMMERSIVE_TUTORIAL_ACKNOWLEDGED",flush=True)
            time.sleep(2)
            continue
        nodes=[n for n in root.iter("node") if n.get(kind)==label and n.get("package")==PKG and n.get("enabled")=="true" and (klass is None or n.get("class")==klass)]
        if len(nodes)==1:
            x1,y1,x2,y2=map(int,re.findall(r"\d+",nodes[0].get("bounds")))
            shell("input","tap",str((x1+x2)//2),str((y1+y2)//2));return
        time.sleep(1)
    raise RuntimeError("Unique launcher control unavailable: "+label)
report={"scope":"Direct SDK37 x86 emulator; not nested VM, physical phone or CarLife proof","home_verified":False,"local_app_launch_verified":False,"home_return_verified":False}
try:
    ds=[x.split() for x in adb("devices").splitlines()[1:] if x.strip()]
    assert len(ds)==1 and re.fullmatch(r"emulator-\d+",ds[0][0]) and ds[0][1:]==["device"]
    assert shell("getprop","ro.kernel.qemu")=="1" and shell("getprop","ro.build.version.sdk")=="37"
    assert shell("getenforce")=="Enforcing" and shell("getprop","sys.boot_completed")=="1"
    assert shell("settings","get","secure","user_setup_complete")=="1"
    assert shell("settings","get","global","device_provisioned")=="1"
    assert adb("install",sys.argv[1]).endswith("Success")
    selection=shell("cmd","package","set-home-activity",HOME)
    (OUT/"home-selection.txt").write_text(selection+"\n")
    resolved=shell("cmd","package","resolve-activity","--brief","-a","android.intent.action.MAIN","-c","android.intent.category.HOME")
    assert HOME in resolved or PKG+"/.LauncherActivity" in resolved,resolved
    shell("input","keyevent","KEYCODE_HOME")
    wait_activity(PKG);time.sleep(2);capture("guest-home")
    report["home_verified"]=True
    tap("Apps",klass="android.widget.ImageButton")
    time.sleep(2);capture("guest-apps")
    # AppTile exposes its accessible label as content-desc on the parent, not a guaranteed
    # separately exposed TextView. Select the exact app tile after filtering the app drawer.
    # The reviewed unfiltered drawer already contains the exact Settings tile.
    # Avoid IME focus and search-induced layout changes in this launch test.
    tap("Settings",kind="content-desc",klass="android.widget.LinearLayout")
    wait_activity("com.android.settings")
    wait_visible("com.android.settings",["Network & internet","Connected devices"],"guest-settings")
    logs= shell("logcat","-d","-s","GuestHomeLab:I","*:S")
    assert "drawer-click com.android.settings/" in logs and "launch-submitted com.android.settings/" in logs, logs
    report["local_app_launch_verified"]=True
    shell("input","keyevent","KEYCODE_HOME")
    wait_activity(PKG)
    wait_visible(PKG,["Home","Apps"],"guest-home-return")
    report["home_return_verified"]=True
    report["rendered_content_verified"]=True
    report["outcome"]="GUEST_HOME_LOCAL_APP_RUNTIME_VERIFIED"
    print(report["outcome"],flush=True)
except Exception as exc:
    report["error"]=str(exc)[:500]
    try:capture("last-state")
    except Exception:pass
    raise
finally:
    (OUT/"report.json").write_text(json.dumps(report,indent=2)+"\n")
    try:
        (OUT/"guest-launch-log.txt").write_text(shell("logcat","-d","-s","GuestHomeLab:I","*:S")+"\n")
        (OUT/"activity-state.txt").write_text(shell("dumpsys","activity","activities")+"\n")
    except Exception as exc:
        (OUT/"diagnostic-error.txt").write_text(str(exc)[:500]+"\n")
