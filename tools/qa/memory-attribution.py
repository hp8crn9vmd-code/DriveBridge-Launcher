#!/usr/bin/env python3
"""Controlled standalone Launcher regression, not projected app latency or DriveDeck performance."""
import csv,json,math,re,statistics,subprocess,time
from pathlib import Path
OUT=Path("benchmark-evidence")
OUT.mkdir(exist_ok=True)
PKG="com.drivebridge.launcher"
COMP=PKG+"/.LauncherActivity"
rows=[]
CATEGORIES=("Java Heap","Native Heap","Code","Stack","Graphics","Private Other","System")
METRICS=("total_ms","wait_ms","pss_kib","rss_kib","apk_mmap_pss_kib","app_contexts")+tuple(k.lower().replace(" ","_")+"_kib" for k in CATEGORIES)
def adb(*args,check=True,timeout=45):
    return subprocess.run(["adb",*args],capture_output=True,check=check,timeout=timeout)
def shell(*args,check=True):
    return adb("shell",*args,check=check).stdout.decode(errors="replace").strip()
def pid():
    return shell("pidof",PKG,check=False)
def launch(label):
    raw=shell("am","start","-W","-n",COMP)
    (OUT/(label+"-launch.txt")).write_text(raw)
    assert re.search(r"^Status: ok\s*$",raw,re.M),raw
    total=re.search(r"^TotalTime: (\d+)\s*$",raw,re.M)
    state=re.search(r"^LaunchState: (\w+)\s*$",raw,re.M)
    wait=re.search(r"^WaitTime: (\d+)\s*$",raw,re.M)
    # A hot launch may not expose TotalTime; never substitute WaitTime for it.
    assert wait,raw
    return {"total_ms":int(total.group(1)) if total else None,
            "wait_ms":int(wait.group(1)),"launch_state":state.group(1) if state else "UNREPORTED"}
def dismiss_immersive(label):
    import xml.etree.ElementTree as ET
    system="com.android.systemui"
    try:
        shell("rm","-f","/sdcard/memory-probe.xml")
        dump=shell("uiautomator","dump","/sdcard/memory-probe.xml")
        raw=adb("exec-out","cat","/sdcard/memory-probe.xml").stdout
        (OUT/(label+"-education.raw")).write_bytes(raw)
        (OUT/(label+"-education-dump.txt")).write_text(dump)
        nodes=list(ET.fromstring(raw).iter("node"))
        titles=[n for n in nodes if n.get("package")==system and n.get("resource-id")==system+":id/immersive_cling_title"]
        buttons=[n for n in nodes if n.get("package")==system and n.get("resource-id")==system+":id/ok" and n.get("enabled")=="true" and n.get("clickable")=="true"]
        if not titles:return False
        assert len(titles)==1 and len(buttons)==1,"Ambiguous immersive education controls"
        bounds=list(map(int,re.findall(r"\d+",buttons[0].get("bounds",""))))
        assert len(bounds)==4 and bounds[2]>bounds[0] and bounds[3]>bounds[1]
        shell("input","tap",str((bounds[0]+bounds[2])//2),str((bounds[1]+bounds[3])//2))
        print("Dismissed exact SystemUI immersive education",label,flush=True)
        return True
    except (ET.ParseError,subprocess.SubprocessError):
        return False

def foreground(label,expected):
    # Verify the top-resumed activity AND focused window, not merely process survival.
    deadline=time.monotonic()+45
    while time.monotonic()<deadline:
        activities=shell("dumpsys","activity","activities")
        windows=shell("dumpsys","window")
        top=[line for line in activities.splitlines() if "topResumedActivity=" in line]
        focus=[line for line in windows.splitlines() if "mCurrentFocus=" in line]
        if expected and any("ImmersiveModeConfirmation" in line for line in focus):
            dismiss_immersive(label)
            time.sleep(.75)
            continue
        if len(top)==1 and len(focus)==1:
            launcher=PKG+"/.LauncherActivity"
            is_top=launcher in top[0] or PKG+"/"+PKG+".LauncherActivity" in top[0]
            is_focus=launcher in focus[0] or PKG+"/"+PKG+".LauncherActivity" in focus[0]
            # For background measurement require a real, non-launcher focused activity.
            if (expected and is_top and is_focus) or (not expected and not is_top and not is_focus and "null" not in focus[0]):
                (OUT/(label+"-activity.txt")).write_text(activities)
                (OUT/(label+"-window.txt")).write_text(windows)
                (OUT/(label+"-process.txt")).write_text(shell("dumpsys","activity","processes"))
                return
        time.sleep(.5)
    (OUT/(label+"-activity.txt")).write_text(activities)
    (OUT/(label+"-window.txt")).write_text(windows)
    raise AssertionError("Foreground/focus mismatch: "+label+" "+str(top)+" "+str(focus))

def memory(label):
    raw=shell("dumpsys","meminfo",PKG)
    (OUT/(label+"-meminfo.txt")).write_text(raw)
    pss=re.search(r"TOTAL PSS:\s*([\d,]+)",raw)
    rss=re.search(r"TOTAL RSS:\s*([\d,]+)",raw)
    assert pss,raw
    result={"pss_kib":int(pss.group(1).replace(",","")),
            "rss_kib":int(rss.group(1).replace(",","")) if rss else None}
    # Parse only App Summary, whose first numeric column is PSS.
    summary=raw.split("App Summary",1)
    assert len(summary)==2,raw
    for category in CATEGORIES:
        match=re.search(r"^\s*"+re.escape(category)+r":\s*([\d,]+)",summary[1],re.M)
        assert match,"Missing PSS category "+category+" in "+raw
        result[category.lower().replace(" ","_")+"_kib"]=int(match.group(1).replace(",",""))
    apk=re.search(r"^\s*\.apk mmap\s+([\d,]+)",raw,re.M)
    contexts=re.search(r"AppContexts:\s*([\d,]+)",raw)
    assert apk and contexts,"Missing APK mmap or AppContexts: "+raw
    result["apk_mmap_pss_kib"]=int(apk.group(1).replace(",",""))
    result["app_contexts"]=int(contexts.group(1).replace(",",""))
    return result
def run():
    assert shell("getprop","ro.build.version.sdk")=="36"
    shell("wm","size","1280x900")
    shell("wm","density","160")
    shell("settings","put","system","accelerometer_rotation","0")
    shell("settings","put","system","user_rotation","0")
    shell("input","keyevent","KEYCODE_WAKEUP")
    shell("wm","dismiss-keyguard")
    (OUT/"device.txt").write_text(shell("getprop")+"\n"+shell("wm","size")+"\n"+shell("wm","density"))
    # Balanced ABBA order limits monotonic runner drift; independent fresh installs.
    for block,variant in enumerate(("baseline","current","current","baseline"),1):
        apk=Path(variant)/"app/build/outputs/apk/debug/app-debug.apk"
        adb("uninstall",PKG,check=False)
        assert "Success" in adb("install",str(apk)).stdout.decode()
        assert "Success" in shell("pm","clear",PKG)
        launch(f"{block}-{variant}-warmup")
        # Wait for a valid, freshly dumped hierarchy and the actual Launcher UI.
        import xml.etree.ElementTree as ET
        deadline=time.monotonic()+45
        sysui="com.android.systemui"
        ready=False
        while time.monotonic()<deadline:
            try:
                shell("rm","-f","/sdcard/memory-probe.xml")
                dump=shell("uiautomator","dump","/sdcard/memory-probe.xml")
                raw=adb("exec-out","cat","/sdcard/memory-probe.xml").stdout
                (OUT/(f"{block}-{variant}-warmup-ui.raw")).write_bytes(raw)
                (OUT/(f"{block}-{variant}-warmup-dump.txt")).write_text(dump)
                nodes=list(ET.fromstring(raw).iter("node"))
                if any(n.get("resource-id")==sysui+":id/immersive_cling_title" and n.get("package")==sysui for n in nodes):
                    buttons=[n for n in nodes if n.get("resource-id")==sysui+":id/ok" and n.get("package")==sysui and n.get("enabled")=="true" and n.get("clickable")=="true"]
                    assert len(buttons)==1
                    bounds=list(map(int,re.findall(r"\d+",buttons[0].get("bounds",""))))
                    assert len(bounds)==4 and bounds[2]>bounds[0] and bounds[3]>bounds[1]
                    shell("input","tap",str((bounds[0]+bounds[2])//2),str((bounds[1]+bounds[3])//2))
                elif any(n.get("package")==PKG and n.get("text","").casefold()=="edit workspace" and n.get("enabled")=="true" for n in nodes):
                    ready=True
                    break
            except (ET.ParseError,subprocess.SubprocessError):
                pass
            time.sleep(.75)
        assert ready,"Valid visible Launcher hierarchy was not observed"
        foreground(f"{block}-{variant}-warmup",True)
        time.sleep(5)
        for i in range(1,6):
            label=f"{block}-{variant}-{i}"
            shell("am","force-stop",PKG)
            assert not pid(),"Process was not stopped"
            cold=launch(label+"-cold")
            process=pid()
            assert process,"Launcher process missing"
            foreground(label+"-cold",True)
            time.sleep(5)
            foreground(label+"-cold-sample",True)
            cold.update(memory(label+"-cold"))
            rows.append(dict(block=block,variant=variant,sample=i,phase="process_cold",**cold))
            shell("input","keyevent","KEYCODE_HOME")
            foreground(label+"-background",False)
            time.sleep(5)
            foreground(label+"-background-sample",False)
            assert pid()==process,"Retained-process test lost its process"
            rows.append(dict(block=block,variant=variant,sample=i,phase="background",total_ms=None,wait_ms=None,launch_state="BACKGROUND",**memory(label+"-background")))
            warm=launch(label+"-retained")
            assert pid()==process,"Retained-process launch restarted"
            foreground(label+"-retained",True)
            time.sleep(5)
            foreground(label+"-retained-sample",True)
            warm.update(memory(label+"-retained"))
            rows.append(dict(block=block,variant=variant,sample=i,phase="process_retained",**warm))
            print("SAMPLE",*(json.dumps(row) for row in rows[-3:]),flush=True)
        (OUT/(f"{block}-{variant}.png")).write_bytes(adb("exec-out","screencap","-p").stdout)
    assert len(rows)==60
    summary=[]
    for variant in ("baseline","current"):
        for phase in ("process_cold","background","process_retained"):
            group=[r for r in rows if r["variant"]==variant and r["phase"]==phase]
            assert len(group)==10
            result={"variant":variant,"phase":phase,"samples":len(group),"reported_launch_states":{}}
            for row in group:
                state=row["launch_state"]
                result["reported_launch_states"][state]=result["reported_launch_states"].get(state,0)+1
            for metric in METRICS:
                values=sorted(r[metric] for r in group if r[metric] is not None)
                result[metric]={"n":len(values),"p50":statistics.median(values),"p95_nearest_rank":values[math.ceil(.95*len(values))-1],"max":max(values)} if values else {"n":0}
            summary.append(result)
    (OUT/"summary.json").write_text(json.dumps({"scope":"Standalone debug Launcher; Android am start -W TotalTime/WaitTime and five-second settled process PSS/RSS and App Summary PSS categories with verified activity/focus; no usable projected-frame latency, host, physical car or DriveDeck comparison. Small sample p95 is nearest rank.", "results":summary},indent=2))
    print("VERIFIED 60 foreground/background memory attribution samples",flush=True)
    print(json.dumps(summary,indent=2),flush=True)
try:
    run()
finally:
    if rows:
        with (OUT/"samples.csv").open("w",newline="") as f:
            w=csv.DictWriter(f,fieldnames=list(rows[0]))
            w.writeheader()
            w.writerows(rows)
    (OUT/"logcat.txt").write_bytes(adb("logcat","-d","-t","2000",check=False).stdout)
