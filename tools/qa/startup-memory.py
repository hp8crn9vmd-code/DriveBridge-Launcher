#!/usr/bin/env python3
"""Controlled standalone Launcher regression, not projected app latency or DriveDeck performance."""
import csv,json,math,re,statistics,subprocess,time
from pathlib import Path
OUT=Path("benchmark-evidence")
OUT.mkdir(exist_ok=True)
PKG="com.drivebridge.launcher"
COMP=PKG+"/.LauncherActivity"
rows=[]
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
def memory(label):
    raw=shell("dumpsys","meminfo",PKG)
    (OUT/(label+"-meminfo.txt")).write_text(raw)
    pss=re.search(r"TOTAL PSS:\s*([\d,]+)",raw)
    rss=re.search(r"TOTAL RSS:\s*([\d,]+)",raw)
    assert pss,raw
    return {"pss_kib":int(pss.group(1).replace(",","")),
            "rss_kib":int(rss.group(1).replace(",","")) if rss else None}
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
        time.sleep(5)
        for i in range(1,6):
            label=f"{block}-{variant}-{i}"
            shell("am","force-stop",PKG)
            assert not pid(),"Process was not stopped"
            cold=launch(label+"-cold")
            process=pid()
            assert process,"Launcher process missing"
            time.sleep(5)
            cold.update(memory(label+"-cold"))
            rows.append(dict(block=block,variant=variant,sample=i,phase="process_cold",**cold))
            shell("input","keyevent","KEYCODE_HOME")
            time.sleep(2)
            assert pid()==process,"Retained-process test lost its process"
            warm=launch(label+"-retained")
            assert pid()==process,"Retained-process launch restarted"
            time.sleep(5)
            warm.update(memory(label+"-retained"))
            rows.append(dict(block=block,variant=variant,sample=i,phase="process_retained",**warm))
            print("SAMPLE",json.dumps(rows[-2]),json.dumps(rows[-1]),flush=True)
        (OUT/(f"{block}-{variant}.png")).write_bytes(adb("exec-out","screencap","-p").stdout)
    assert len(rows)==40
    summary=[]
    for variant in ("baseline","current"):
        for phase in ("process_cold","process_retained"):
            group=[r for r in rows if r["variant"]==variant and r["phase"]==phase]
            assert len(group)==10
            result={"variant":variant,"phase":phase,"samples":len(group),"reported_launch_states":{}}
            for row in group:
                state=row["launch_state"]
                result["reported_launch_states"][state]=result["reported_launch_states"].get(state,0)+1
            for metric in ("total_ms","wait_ms","pss_kib","rss_kib"):
                values=sorted(r[metric] for r in group if r[metric] is not None)
                result[metric]={"n":len(values),"p50":statistics.median(values),"p95_nearest_rank":values[math.ceil(.95*len(values))-1],"max":max(values)} if values else {"n":0}
            summary.append(result)
    (OUT/"summary.json").write_text(json.dumps({"scope":"Standalone debug Launcher; Android am start -W TotalTime/WaitTime and five-second settled process PSS/RSS; no usable projected-frame latency, host, physical car or DriveDeck comparison. Small sample p95 is nearest rank.", "results":summary},indent=2))
    print("VERIFIED 40 standalone startup and memory samples",flush=True)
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
