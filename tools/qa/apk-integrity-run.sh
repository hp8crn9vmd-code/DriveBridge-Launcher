#!/usr/bin/env bash
set -euo pipefail
adb install integrity-evidence/installed.apk
adb install integrity-evidence/probe.apk
adb shell am instrument -w com.drivebridge.launcher.test/com.drivebridge.launcher.qa.UpdateProbe | tee integrity-evidence/runtime.txt
grep -Fx 'ALL APK INTEGRITY CHECKS PASSED' integrity-evidence/runtime.txt
test "$(grep -c '^VERIFIED ' integrity-evidence/runtime.txt)" -eq 10
grep -Fx 'INSTRUMENTATION_CODE: -1' integrity-evidence/runtime.txt
adb logcat -d -t 1500 > integrity-evidence/logcat.txt
