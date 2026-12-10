"""Recognize the first two screens of the fresh, offline guest setup."""
import csv
import os
import re
import subprocess


def visible_lines(frame):
    result = subprocess.run(
        ["tesseract", "stdin", "stdout", "--psm", "11", "tsv"],
        input=frame, capture_output=True, check=True, timeout=15,
        env={**os.environ, "OMP_THREAD_LIMIT": "1"},
    )
    groups = {}
    for row in csv.DictReader(result.stdout.decode().splitlines(), delimiter="\t"):
        if row["level"] == "5" and row["text"].strip():
            key = tuple(row[field] for field in ("page_num", "block_num", "par_num", "line_num"))
            groups.setdefault(key, []).append(row)
    lines = {}
    for words in groups.values():
        if any(float(word["conf"]) < 70 for word in words):
            continue
        label = re.sub(r"[^a-z ]", "", " ".join(word["text"] for word in words).lower()).strip()
        if label:
            left = min(int(word["left"]) for word in words)
            top = min(int(word["top"]) for word in words)
            right = max(int(word["left"]) + int(word["width"]) for word in words)
            bottom = max(int(word["top"]) + int(word["height"]) for word in words)
            lines.setdefault(label, []).append(((left + right) // 2, (top + bottom) // 2))
    return lines


def welcome_start(lines):
    title = lines.get("welcome to lineageos", [])
    start = lines.get("start", [])
    if len(title) == len(start) == 1 and start[0][0] > title[0][0]:
        return start[0]
    return None


def language_screen(lines):
    return len(lines.get("language", [])) == len(lines.get("english united states", [])) == 1
