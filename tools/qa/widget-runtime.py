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
DEFAULT = "v3;CLOCK,1,0;NAVIGATION,1,0;FAVORITES,1,1;WEATHER,0,0;MUSIC,0,1;VOICE,0,0"
REORDERED = "v3;FAVORITES,1,1;CLOCK,1,0;NAVIGATION,1,0;WEATHER,0,0;MUSIC,0,1;VOICE,0,0"
LEGACY = "v1;FAVORITES,1,1;CLOCK,1,0;NAVIGATION,1,0;WEATHER,0,0"
MUSIC = REORDERED.replace("MUSIC,0,1", "MUSIC,1,1")
LEGACY_V2 = MUSIC.replace("v3;", "v2;", 1).replace(";VOICE,0,0", "")
VOICE = MUSIC.replace("VOICE,0,0", "VOICE,1,0")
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


def read_layout():
    # An absent file is normal before the first write. A failed run-as,
    # unreadable file, or invalid XML is an error, never a successful absence.
    command = "run-as " + PKG + " sh -c 'if [ -f shared_prefs/launcher.xml ]; then cat shared_prefs/launcher.xml; else printf DB_LAYOUT_ABSENT; fi'"
    result=adb("shell", command, check=False)
    if result.returncode:
        raise AssertionError("Preference read failed: " + result.stderr.decode(errors="replace")[:300])
    raw=result.stdout.strip()
    if raw==b"DB_LAYOUT_ABSENT":
        return None
    try:
        root=ET.fromstring(raw)
    except ET.ParseError as exc:
        raise AssertionError("Invalid preference data: " + repr(raw[:160])) from exc
    assert root.tag=="map", "Unexpected preference root"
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
    # The education overlay can appear after the first successful launcher lookup,
    # so every subsequent selector also handles that exact SystemUI overlay.
    find("Edit workspace", wait=35)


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

    # Verify responsive geometry from actual accessibility bounds on three viewports.
    # Do not infer physical screen support from the emulator's logical size.
    for name, size, wide in [
        ("portrait", "600x1100", False),
        ("landscape", "1280x900", True),
        ("square", "900x900", True),
    ]:
        shell("am", "force-stop", PKG)
        shell("wm", "size", size)
        time.sleep(1)
        open_launcher()
        expect_layout(DEFAULT)
        shot("04-" + name + "-home")
        open_editor()
        clock = find(preview("Clock"), desc=True)
        nav = find(preview("Navigation"), desc=True)
        fav = find(preview("Favorites"), desc=True)
        if wide:
            assert abs(clock[1] - nav[1]) <= 2 and clock[2] <= nav[0], (name, clock, nav)
            assert fav[1] >= max(clock[3], nav[3]), (name, fav)
        else:
            assert clock[3] <= nav[1] and nav[3] <= fav[1], (name, clock, nav, fav)
        shot("05-" + name + "-editor")
        tap("Cancel")
        expect_layout(DEFAULT)
        mark("responsive_" + name + "_layout_and_persistence")


    # Seed the exact prior production schema as a test fixture, not a UI action.
    shell("am","force-stop",PKG)
    shell("wm","size","1280x900")
    data=('<map><string name="home_widget_layout">'+LEGACY+'</string></map>').encode()
    proc=subprocess.run(["adb","shell","run-as "+PKG+" sh -c 'mkdir -p shared_prefs; cat > shared_prefs/launcher.xml'"],
        input=data,capture_output=True,timeout=30)
    assert proc.returncode==0,proc.stderr.decode(errors="replace")
    expect_layout(LEGACY)
    open_launcher()
    open_editor()
    fav=find(preview("Favorites"),desc=True)
    clock=find(preview("Clock"),desc=True)
    assert fav[1]<clock[1] or (fav[1]==clock[1] and fav[0]<clock[0]),(fav,clock)
    expect_layout(LEGACY)
    tap("Save layout")
    expect_layout(REORDERED)
    mark("legacy_v1_migrates_on_save_without_losing_order")

    open_editor()
    # The new optional fifth item lies below the fold; use actual swipes.
    def reveal(label):
        for _ in range(7):
            try:
                return find(label,wait=2)
            except AssertionError as exc:
                if "not found" not in str(exc): raise
                shell("input","swipe","640","740","640","300","500")
        return find(label,wait=5)
    x,y=point(reveal("Music"))
    shell("input","tap",str(x),str(y))
    time.sleep(.6)
    expect_layout(REORDERED)
    tap("Save layout")
    expect_layout(MUSIC)
    mark("music_enabled_through_editor_and_saved")
    shell("am","force-stop",PKG)
    open_launcher()
    expect_layout(MUSIC)
    reveal("Music requires an active DriveBridge session with music access.")
    visible=list(tree().iter("node"))
    assert not any(n.get("package")==PKG and n.get("content-desc") in
        ("Previous track","Play or pause","Next track") and n.get("enabled")=="true" for n in visible), "Standalone media controls must not be exposed"
    shot("06-music-widget-no-host")
    mark("music_persists_and_no_host_controls_are_hidden")


    # Preserve an enabled music widget when upgrading a real v2 preference fixture.
    shell("am","force-stop",PKG)
    data=('<map><string name="home_widget_layout">'+LEGACY_V2+'</string></map>').encode()
    proc=subprocess.run(["adb","shell","run-as "+PKG+" sh -c 'cat > shared_prefs/launcher.xml'"],
        input=data,capture_output=True,timeout=30)
    assert proc.returncode==0,proc.stderr.decode(errors="replace")
    expect_layout(LEGACY_V2)
    open_launcher()
    open_editor()
    find(preview("Music"),desc=True)
    tap("Save layout")
    expect_layout(MUSIC)
    mark("legacy_v2_music_configuration_preserved")

    open_editor()
    x,y=point(reveal("Voice app"))
    shell("input","tap",str(x),str(y))
    time.sleep(.6)
    expect_layout(MUSIC)
    tap("Save layout")
    expect_layout(VOICE)
    mark("voice_widget_enabled_through_editor")
    shell("am","force-stop",PKG)
    open_launcher()
    expect_layout(VOICE)
    x,y=point(reveal("Choose a voice app in Settings"))
    shell("input","tap",str(x),str(y))
    find("Settings")
    heading=reveal("Voice app shortcut")
    # Locate the unconfigured row between the exact voice heading and its explanatory text.
    candidates=[n for n in tree().iter("node") if n.get("package")==PKG and n.get("text")=="None"]
    rows=[]
    for n in candidates:
        b=list(map(int,re.findall(r"\d+",n.get("bounds",""))))
        if len(b)==4 and b[1]>=heading[3] and b[3]>b[1]:
            rows.append(b)
    assert rows,"Voice app row not visible"
    x,y=point(min(rows,key=lambda b:b[1]))
    shell("input","tap",str(x),str(y))
    find("Choose voice app")
    # Use an actual installed app visible in the chooser; not a fake Gemini fixture.
    options=[n for n in tree().iter("node") if n.get("package")==PKG
             and n.get("resource-id")=="android:id/text1"
             and n.get("text") not in ("","None",None) and n.get("enabled")=="true"]
    assert options,"No installed launchable app in chooser"
    chosen=options[0].get("text")
    b=list(map(int,re.findall(r"\d+",options[0].get("bounds",""))))
    assert len(b)==4 and b[3]>b[1]
    x,y=point(b)
    shell("input","tap",str(x),str(y))
    time.sleep(.75)
    root=ET.fromstring(adb("shell","run-as "+PKG+" cat shared_prefs/launcher.xml").stdout)
    selected=root.find("./string[@name='voice_app']")
    assert selected is not None and "/" in selected.text, "No saved component"
    assert "No activity found" not in shell("cmd","package","resolve-activity","--brief","-n",selected.text)
    expect_layout(VOICE)
    shell("am","force-stop",PKG)
    open_launcher()
    expect_layout(VOICE)
    x,y=point(reveal("Open "+chosen))
    shot("07-selected-voice-app")
    mark("real_voice_app_selection_and_persistence")
    shell("input","tap",str(x),str(y))
    find("Open this launcher from DriveBridge: Profile, then DriveBridge Launcher.")
    mark("voice_shortcut_refuses_unconnected_host")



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
