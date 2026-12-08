#!/usr/bin/env python3
"""Read-only, local Gemini/DriveBridge field evidence. No screenshots, audio or raw dumps."""
import argparse
import datetime
import json
import re
import subprocess

PACKAGES = (
    "com.google.android.apps.bard",
    "com.google.android.googlequicksearchbox",
    "com.drivebridge.launcher",
    "com.headswap.desk",
)
SCENARIOS = ("before", "widget", "text", "live-start", "live-panel-off",
             "live-locked", "return", "reconnect")
STATES = ("ON", "OFF", "DOZE", "DOZE_SUSPEND", "ON_SUSPEND", "UNKNOWN")

def adb_read(*args):
    try:
        p = subprocess.run(["adb", "shell", *args], capture_output=True,
                           text=True, timeout=15, check=False)
        return p.stdout if p.returncode == 0 else ""
    except (OSError, subprocess.TimeoutExpired):
        return ""

def display_states(raw):
    # DisplayInfo format varies by OS; report only explicit ID/state pairs.
    states = {}
    for line in raw.splitlines():
        if "DisplayInfo{" not in line:
            continue
        ident = re.search(r"\bdisplayId[ =]+(\d+)\b", line)
        state = re.search(r"\bstate[ =]+([A-Z_]+)\b", line)
        if ident and state and state.group(1) in STATES:
            states.setdefault(int(ident.group(1)), set()).add(state.group(1))
    return {str(i): next(iter(values)) if len(values) == 1 else "AMBIGUOUS"
            for i, values in sorted(states.items())}

def resumed_packages(raw):
    # Only emit allowlisted package name and numeric display ID, never raw activity,
    # arguments, intent, task title, unrelated package or account information.
    display = None
    observed = set()
    for line in raw.splitlines():
        header = re.search(r"^\s*Display #(\d+)\b", line)
        if header:
            display = int(header.group(1))
        if display is None or not re.search(r"\b(?:topResumedActivity|mResumedActivity)\s*[:=]", line):
            continue
        for pkg in PACKAGES:
            if re.search(r"(?<![\w.])" + re.escape(pkg) + r"/", line):
                observed.add((display, pkg))
    return [{"display": d, "package": p} for d, p in sorted(observed)]

def wakefulness(raw):
    match = re.search(r"^\s*mWakefulness=(Awake|Asleep|Dreaming|Dozing)\s*$", raw, re.M)
    return match.group(1) if match else "UNKNOWN"

def compare_panel_snapshots(before, after, display_id):
    """Compare explicit state readbacks only, not conversation or session continuity."""
    if display_id <= 0:
        raise ValueError("Secondary display ID must be positive")
    if before.get("schema") != 1 or after.get("schema") != 1:
        raise ValueError("Unsupported snapshot schema")
    if before.get("android_api") != after.get("android_api") or not isinstance(before.get("android_api"), int):
        raise ValueError("Android API mismatch or unavailable")
    if before.get("scenario") != "live-start" or after.get("scenario") != "live-panel-off":
        raise ValueError("Expected live-start then live-panel-off snapshots")
    t0 = datetime.datetime.fromisoformat(before["utc"])
    t1 = datetime.datetime.fromisoformat(after["utc"])
    if t0.tzinfo is None or t1.tzinfo is None or t1 <= t0:
        raise ValueError("Snapshots must be timezone-aware and chronological")
    def state(snapshot, ident):
        return snapshot.get("display_states", {}).get(str(ident), "UNKNOWN")
    def gemini(snapshot):
        return any(item.get("display") == display_id and item.get("package") == PACKAGES[0]
                   for item in snapshot.get("allowlisted_resumed_packages", []))
    checks = {
        "primary_before_on": state(before, 0) == "ON",
        "primary_after_off": state(after, 0) == "OFF",
        "secondary_before_on": state(before, display_id) == "ON",
        "secondary_after_on": state(after, display_id) == "ON",
        "gemini_resumed_before": gemini(before),
        "gemini_resumed_after": gemini(after),
    }
    return {
        "schema": 1, "secondary_display_id": display_id,
        "elapsed_snapshot_seconds": (t1 - t0).total_seconds(),
        "checks": checks,
        "outcome": "READBACK_MATCH" if all(checks.values()) else "NOT_ESTABLISHED",
        "limitations": "Two snapshots only. Same device/session must be confirmed manually. Not proof of continuous Live, audio, secure lock or actual car rendering.",
    }

def self_test():
    assert display_states('mDisplayInfo=DisplayInfo{"Built-in", displayId 0, state OFF}\n'
                          'mDisplayInfo=DisplayInfo{"Virtual", displayId 4, state ON}') == {"0": "OFF", "4": "ON"}
    assert display_states('DisplayInfo{displayId 0, state ON}\nDisplayInfo{displayId 0, state OFF}') == {"0": "AMBIGUOUS"}
    assert display_states("state OFF") == {}
    assert resumed_packages("Display #4 (activities from top to bottom):\n"
                            "topResumedActivity=ActivityRecord{123 u0 com.google.android.apps.bard/.Main t5}\n"
                            "mResumedActivity: ActivityRecord{123 u0 com.google.android.apps.bard.fake/.Main t5}\n"
                            "Display #0:\n"
                            "topResumedActivity=ActivityRecord{123 u0 other.private/.Main t1}") == [
                                {"display": 4, "package": "com.google.android.apps.bard"}]
    assert resumed_packages("topResumedActivity=com.google.android.apps.bard/.Main") == []
    assert wakefulness("  mWakefulness=Awake\n") == "Awake"
    assert wakefulness("unrecognized") == "UNKNOWN"
    before = {"schema": 1, "android_api": 37, "scenario": "live-start",
              "utc": "2026-12-08T12:00:00+00:00", "display_states": {"0": "ON", "4": "ON"},
              "allowlisted_resumed_packages": [{"display": 4, "package": PACKAGES[0]}]}
    after = dict(before, scenario="live-panel-off", utc="2026-12-08T12:00:10+00:00",
                 display_states={"0": "OFF", "4": "ON"})
    assert compare_panel_snapshots(before, after, 4)["outcome"] == "READBACK_MATCH"
    assert compare_panel_snapshots(before, dict(after, display_states={"0": "DOZE", "4": "ON"}), 4)["outcome"] == "NOT_ESTABLISHED"
    assert compare_panel_snapshots(before, dict(after, allowlisted_resumed_packages=[]), 4)["outcome"] == "NOT_ESTABLISHED"
    assert compare_panel_snapshots(before, dict(after, allowlisted_resumed_packages=[{"display": 0, "package": PACKAGES[0]}]), 4)["outcome"] == "NOT_ESTABLISHED"
    assert compare_panel_snapshots(before, dict(after, display_states={"0": "OFF", "4": "UNKNOWN"}), 4)["outcome"] == "NOT_ESTABLISHED"
    for invalid in (dict(after, android_api=36), dict(after, utc=before["utc"]), dict(after, scenario="widget")):
        try:
            compare_panel_snapshots(before, invalid, 4)
        except ValueError:
            pass
        else:
            raise AssertionError("Invalid snapshot pair accepted")
    print("PASS: 15 parser/comparison assertions (synthetic inputs, not a device test)")

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--scenario", choices=SCENARIOS)
    parser.add_argument("--self-test", action="store_true")
    parser.add_argument("--compare-panel", nargs=2, metavar=("BEFORE", "AFTER"))
    parser.add_argument("--display-id", type=int)
    args = parser.parse_args()
    if args.compare_panel:
        if args.display_id is None:
            parser.error("--display-id is required with --compare-panel")
        try:
            with open(args.compare_panel[0], encoding="utf-8") as source:
                before = json.load(source)
            with open(args.compare_panel[1], encoding="utf-8") as source:
                after = json.load(source)
            print(json.dumps(compare_panel_snapshots(before, after, args.display_id), indent=2, sort_keys=True))
        except (OSError, ValueError, TypeError, KeyError, AttributeError) as error:
            parser.error("Invalid snapshot input: " + type(error).__name__)
        return
    if args.self_test:
        self_test()
        return
    if not args.scenario:
        parser.error("--scenario is required")
    sdk = adb_read("getprop", "ro.build.version.sdk").strip()
    if not sdk.isdecimal():
        parser.error("ADB device not available; connect exactly one authorized device")
    displays = display_states(adb_read("dumpsys", "display"))
    package_paths = adb_read("pm", "path", PACKAGES[0])
    result = {
        "schema": 1, "scenario": args.scenario,
        "utc": datetime.datetime.now(datetime.timezone.utc).isoformat(),
        "android_api": int(sdk), "display_states": displays,
        "primary_panel_state": displays.get("0", "UNKNOWN"),
        "wakefulness": wakefulness(adb_read("dumpsys", "power")),
        "allowlisted_resumed_packages": resumed_packages(adb_read("dumpsys", "activity", "activities")),
        "gemini_package_path_observed": bool(re.search(r"^package:", package_paths, re.M)),
        "limitations": "Snapshot only; secure lock, widget render, conversation, microphone, audio route and continued operation require separate observation. Empty lists mean no parsed evidence, not failure.",
    }
    print(json.dumps(result, indent=2, sort_keys=True))

if __name__ == "__main__":
    main()
