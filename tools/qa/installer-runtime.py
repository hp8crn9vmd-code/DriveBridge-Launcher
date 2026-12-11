#!/usr/bin/env python3
"""Real installer test. ADB simulates user taps only on the platform confirmation.
Never install the candidate via adb; only the old release and test runner are installed that way."""
import subprocess,time,re,xml.etree.ElementTree as ET
from pathlib import Path
OUT=Path("integrity-evidence")
PKG="com.drivebridge.launcher"
COMP=PKG+".test/"+PKG+".settings.InstallProbe"
def adb(*args,check=True,timeout=45):
    return subprocess.run(["adb",*args],capture_output=True,check=check,timeout=timeout).stdout
def shell(*args):
    return adb("shell",*args).decode(errors="replace").strip()
def probe(mode):
    raw=adb("shell","am","instrument","-w","-r","-e","mode",mode,COMP,timeout=130).decode(errors="replace")
    (OUT/(mode+".txt")).write_text(raw)
    print(raw,flush=True)
    if mode=="handoff":
        for marker in ("handoff_permission_granted","handoff_real_candidate_verified","handoff_owns_real_staged_session","close_transfers_undelivered_session","undelivered_real_session_abandoned","closed_handoff_rejects_late_worker","late_real_session_abandoned","handoff_cleanup_never_installs"):
            assert raw.splitlines().count("VERIFIED "+marker)==1,marker
    assert "ALL INSTALL PROBE CHECKS PASSED" in raw and "INSTRUMENTATION_CODE: -1" in raw and "FAILED " not in raw,mode
def running_probe(mode):
    output=open(OUT/(mode+".txt"),"wb")
    process=subprocess.Popen(["adb","shell","am","instrument","-w","-r","-e","mode",mode,COMP],stdout=output,stderr=subprocess.STDOUT)
    return process,output
def logs():
    return adb("logcat","-d","-s","DBInstallQA:I","*:S",check=False).decode(errors="replace")
def wait_log(marker,seconds=35):
    end=time.monotonic()+seconds
    while time.monotonic()<end:
        value=logs()
        if "FAILED " in value: raise AssertionError(value)
        if marker in value:return
        time.sleep(.5)
    raise AssertionError("Missing "+marker+"\n"+logs())
def ui():
    shell("uiautomator","dump","/sdcard/db-install-ui.xml")
    raw=adb("exec-out","cat","/sdcard/db-install-ui.xml")
    return raw,ET.fromstring(raw)
def consent(action):
    expected={"com.google.android.packageinstaller","com.android.packageinstaller","com.google.android.permissioncontroller","com.android.permissioncontroller"}
    end=time.monotonic()+30
    while time.monotonic()<end:
        try:
            raw,root=ui()
            buttons=[n for n in root.iter("node") if n.get("package") in expected and n.get("text","").casefold() in action
                    and n.get("enabled")=="true" and n.get("clickable")=="true"]
            # Refuse to click arbitrary permission or third-party overlays.
            if len(buttons)==1:
                node=buttons[0]
                coords=list(map(int,re.findall(r"\d+",node.get("bounds",""))))
                assert len(coords)==4 and coords[2]>coords[0] and coords[3]>coords[1]
                label=node.get("text")
                name="cancel" if "cancel" in action else "approve"
                (OUT/(name+"-confirmation.xml")).write_bytes(raw)
                (OUT/(name+"-confirmation.png")).write_bytes(adb("exec-out","screencap","-p"))
                print("VERIFIED platform confirmation control",node.get("package"),label,flush=True)
                shell("input","tap",str((coords[0]+coords[2])//2),str((coords[1]+coords[3])//2))
                return
        except (ET.ParseError,subprocess.SubprocessError):pass
        time.sleep(.5)
    raise AssertionError("Expected Android confirmation control not visible: "+str(action))
def version():
    return shell("dumpsys","package",PKG)
try:
    assert shell("getprop","ro.build.version.sdk")=="36"
    adb("install",str(OUT/"installed.apk"))
    adb("install",str(OUT/"probe.apk"))
    shell("input","keyevent","KEYCODE_WAKEUP")
    shell("wm","dismiss-keyguard")
    shell("appops","set",PKG,"REQUEST_INSTALL_PACKAGES","deny")
    probe("deny")
    shell("appops","set",PKG,"REQUEST_INSTALL_PACKAGES","allow")
    probe("handoff")
    for mode in ("cancel","approve"):
        adb("logcat","-c")
        process,output=running_probe(mode)
        try:
            wait_log("VERIFIED system_confirmation_opened")
            assert "VERIFIED confirmation_consumed_once" in logs()
            assert re.search(r"versionCode=2\b",version()),"Update applied without user consent"
            consent({"cancel"} if mode=="cancel" else {"update","install"})
            if mode=="cancel":
                process.wait(timeout=100)
                raw=(OUT/(mode+".txt")).read_text(errors="replace")
                print(raw,flush=True)
                assert "ALL INSTALL PROBE CHECKS PASSED" in raw and "INSTRUMENTATION_CODE: -1" in raw
                assert "VERIFIED android_reported_cancelled" in raw
                assert re.search(r"versionCode=2\b",version())
            else:
                deadline=time.monotonic()+90
                while time.monotonic()<deadline and not re.search(r"versionCode=3\b",version()):time.sleep(1)
                assert re.search(r"versionCode=3\b",version()),"Approved update did not install"
                print("VERIFIED candidate installed through platform consent",flush=True)
        finally:
            (OUT/(mode+"-logcat.txt")).write_text(logs())
            if process.poll() is None:
                process.terminate()
                process.wait(timeout=10)
            output.close()
    # Self-updates may kill the old instrumentation process. A separate fresh
    # probe of the upgraded package is required for success.
    probe("check")
    (OUT/"installed-package-after.txt").write_text(version())
    print("ALL ANDROID INSTALLER RUNTIME CHECKS PASSED",flush=True)
finally:
    (OUT/"final-logcat.txt").write_bytes(adb("logcat","-d","-t","2500",check=False))
