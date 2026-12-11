#!/usr/bin/env bash
set -euo pipefail
adb install app/build/outputs/apk/debug/app-debug.apk
adb install -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
adb shell am instrument -w -r com.drivebridge.launcher.test/com.drivebridge.launcher.qa.LazySettingsProbe | tee settings-evidence/runtime.txt
test "$(grep -c '^VERIFIED ' settings-evidence/runtime.txt)" -eq 8
grep -Fx 'ALL LAZY SETTINGS CHECKS PASSED' settings-evidence/runtime.txt
grep -Fx 'INSTRUMENTATION_CODE: -1' settings-evidence/runtime.txt
