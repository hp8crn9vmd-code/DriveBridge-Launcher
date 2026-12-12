#!/usr/bin/env bash
set -euo pipefail

mkdir -p icon-evidence
adb shell getprop ro.build.version.sdk | tee icon-evidence/android-api.txt
grep -Fx '36' icon-evidence/android-api.txt
adb install launcher/app/build/outputs/apk/debug/app-debug.apk
adb install -t launcher/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -r com.drivebridge.launcher.test/com.drivebridge.launcher.qa.IconQueueProbe \
  | tee icon-evidence/runtime.txt
for check in saturated_placeholders rejected_ticket_retries stale_package_completion_ignored \
  current_package_completion_delivered unrelated_package_kept rebound_view_kept shutdown_ignores_completion; do
  grep -Fx "VERIFIED $check" icon-evidence/runtime.txt
done
grep -Fx 'INSTRUMENTATION_CODE: -1' icon-evidence/runtime.txt
