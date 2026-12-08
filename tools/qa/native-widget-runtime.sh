#!/usr/bin/env bash
set -euo pipefail
mkdir -p widget-evidence
adb shell getprop ro.build.version.sdk | tr -d '\r' > widget-evidence/api.txt
test "$(cat widget-evidence/api.txt)" = "$1"
adb install app/build/outputs/apk/debug/app-debug.apk
adb install -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
report=widget-evidence/runtime.txt
timeout -k 5s 90s adb shell am instrument -w -r com.drivebridge.launcher.test/com.drivebridge.launcher.widgets.NativeWidgetRuntimeProbe > "$report" 2>&1
cat "$report"
grep -Eq '^INSTRUMENTATION_CODE: -1[[:space:]]*$' "$report"
for marker in abandonedAllocationReleased unboundWidgetRejected missingBindingHidden; do
  grep -Fq "INSTRUMENTATION_RESULT: $marker=true" "$report"
done
grep -Fq 'INSTRUMENTATION_RESULT: hostLifecycleCycles=10' "$report"
! grep -Eq '^INSTRUMENTATION_(RESULT: (error|shortMsg)=|FAILED|ABORTED)' "$report"
