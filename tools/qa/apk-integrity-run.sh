#!/usr/bin/env bash
set -euo pipefail
adb install integrity-evidence/installed.apk
adb install integrity-evidence/probe.apk
# -r explicitly emits the instrumentation result code. Preserve the raw output.
# Normalize CRLF only in the derived report; require the exact ten unique markers.
trap 'adb logcat -d -t 1500 > integrity-evidence/logcat.txt || true' EXIT
adb shell am instrument -w -r com.drivebridge.launcher.test/com.drivebridge.launcher.qa.UpdateProbe | tee integrity-evidence/runtime-raw.txt
tr -d '\r' < integrity-evidence/runtime-raw.txt > integrity-evidence/runtime.txt
python3 - <<'PY'
from pathlib import Path
from collections import Counter
lines = Path("integrity-evidence/runtime.txt").read_text().splitlines()
expected = [
    "installed_non_debuggable_v0_2_0",
    "real_same_signer_newer_apk",
    "real_wrong_signer_with_correct_checksum",
    "real_same_version_rejected",
    "release_tag_mismatch",
    "duplicate_checksum_rejected",
    "wrong_length_rejected",
    "tampered_bytes_original_checksum",
    "tampered_bytes_recomputed_checksum",
    "outside_private_cache_rejected",
]
assert Counter(x for x in lines if x.startswith("VERIFIED ")) == Counter("VERIFIED " + x for x in expected), lines
assert lines.count("ALL APK INTEGRITY CHECKS PASSED") == 1, lines
assert lines.count("INSTRUMENTATION_CODE: -1") == 1, lines
assert not any(x.startswith(("FAILED ", "INSTRUMENTATION_FAILED:", "INSTRUMENTATION_ABORTED:")) for x in lines), lines
print("VERIFIED: exact 10 security assertions and successful Android instrumentation result")
PY
