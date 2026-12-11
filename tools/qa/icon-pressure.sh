#!/usr/bin/env bash
set -euo pipefail
adb install app/build/outputs/apk/debug/app-debug.apk
adb install -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -r com.drivebridge.launcher.test/com.drivebridge.launcher.qa.IconPressureProbe | tee pressure-evidence/runtime.txt
test "$(grep -c '^VERIFIED ' pressure-evidence/runtime.txt)" -eq 9
grep -Fx 'ALL ICON PRESSURE CHECKS PASSED' pressure-evidence/runtime.txt
grep -Fx 'INSTRUMENTATION_CODE: -1' pressure-evidence/runtime.txt
