"""Check a settled, fully visible Launcher dock from UI Automator XML. Never print user text."""
import argparse
import math
import re
import sys
import xml.etree.ElementTree as ET

PREFIX = "com.drivebridge.launcher:id/db_"
RAIL = ("rail_voice", "rail_navigation", "rail_music", "rail_phone", "rail_apps")
REGULAR = ("dock_home", "dock_apps")


def check(root, mode, density):
    if not math.isfinite(density) or density <= 0:
        raise ValueError("Supply a positive display density (dpi / 160)")
    minimum = math.floor(48 * density + .5)
    expected = RAIL if mode == "receiver" else REGULAR
    found = {}
    for node in root.iter("node"):
        name = node.get("resource-id", "")
        if not name.startswith(PREFIX):
            continue
        key = name.removeprefix(PREFIX)
        if key not in RAIL + REGULAR:
            continue
        if key not in expected or key in found:
            raise ValueError(f"Unexpected or duplicate control: {key}")
        if node.get("clickable") != "true" or node.get("enabled") != "true":
            raise ValueError(f"Inactive control: {key}")
        bounds = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds", ""))
        if not bounds:
            raise ValueError(f"Invalid bounds: {key}")
        x, y, r, b = map(int, bounds.groups())
        if min(r-x, b-y) < minimum:
            raise ValueError(f"Clipped or undersized touch cell: {key}")
        found[key] = x, y, r, b
    if len(found) != len(expected):
        raise ValueError("Missing dock controls. Check the build, window and visible viewport.")
    for first, second in zip(expected, expected[1:]):
        x, y, r, b = found[first]
        left, top, right, bottom = found[second]
        if mode == "receiver" and (x != left or r != right or b > top):
            raise ValueError("Receiver rail columns, order or spacing differ")
        if max(x, left) < min(r, right) and max(y, top) < min(b, bottom):
            raise ValueError("Overlapping dock controls")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("mode", choices=("receiver", "regular"))
    parser.add_argument("--density", type=float, required=True)
    args = parser.parse_args()
    try:
        check(ET.parse(sys.stdin.buffer).getroot(), args.mode, args.density)
    except (ValueError, ET.ParseError) as error:
        sys.exit(f"Dock check failed: {error}")
    print(f"PASS: {args.mode} dock controls and visible bounds")
