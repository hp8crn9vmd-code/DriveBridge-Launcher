#!/usr/bin/env bash
set -euo pipefail
mkdir -p widget-evidence
adb shell getprop ro.build.version.sdk | tr -d '\r' > widget-evidence/api.txt
test "$(cat widget-evidence/api.txt)" = "$1"
adb install app/build/outputs/apk/debug/app-debug.apk
adb install -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
# Test-only shell grant on the fresh disposable emulator; never part of production.
hardware="$(adb shell getprop ro.hardware | tr -d '\r')"
case "$hardware" in ranchu|goldfish) ;; *) echo "Disposable emulator required"; exit 1;; esac
trap 'adb shell appwidget revokebind --package com.drivebridge.launcher --user 0 || true' EXIT
adb shell appwidget grantbind --package com.drivebridge.launcher --user 0
report=widget-evidence/runtime.txt
timeout -k 5s 150s adb shell am instrument -w -r com.drivebridge.launcher.test/com.drivebridge.launcher.widgets.NativeWidgetRuntimeProbe > "$report" 2>&1
cat "$report"
grep -Eq '^INSTRUMENTATION_CODE: -1[[:space:]]*$' "$report"
for marker in abandonedAllocationReleased unboundWidgetRejected missingBindingHidden googleSearchBound boundSecondaryHostView boundHostStopCleared boundAllocationReleased providerResourceObserved secondaryPixelsChanged boundWidgetRetainedWhilePanelOff repeatedSleepWakeRetained; do
  grep -Fq "INSTRUMENTATION_RESULT: $marker=true" "$report"
done
grep -Fq 'INSTRUMENTATION_RESULT: hostLifecycleCycles=10' "$report"
grep -Fq 'INSTRUMENTATION_RESULT: panelOffWidgetObservations=5' "$report"
grep -Fq 'INSTRUMENTATION_RESULT: primaryPanelStateAfterSleep=1' "$report"
grep -Fq 'INSTRUMENTATION_RESULT: secondaryStateAfterSleep=2' "$report"
grep -Fxq 'INSTRUMENTATION_RESULT: completedSleepWakeCycles=3' "$report"
for cycle in 1 2 3; do
  grep -Fxq "INSTRUMENTATION_RESULT: cycle_${cycle}_wakeRetained=true" "$report"
  grep -Eq "^INSTRUMENTATION_RESULT: cycle_${cycle}_changedSamples=([1-9][0-9]+)$" "$report"
done
# Click routing is a separate observation, never inferred from rendering success.
grep -Eq '^INSTRUMENTATION_RESULT: providerVisibleControlCount=[0-9]+[[:space:]]*
grep -Eq '^INSTRUMENTATION_RESULT: searchTouchOutcome=(UNAVAILABLE_UNAMBIGUOUS_SEARCH_TARGET|TOUCH_NOT_CONFIRMED|SECONDARY_ACTIVITY_OBSERVED|PRIMARY_ACTIVITY_OBSERVED|TOUCH_RECEIVED_DESTINATION_UNCONFIRMED|OBSERVATION_ERROR)[[:space:]]*$' "$report"
! grep -Eq '^INSTRUMENTATION_(RESULT: (error|shortMsg)=|FAILED|ABORTED)' "$report"
 "$report"
grep -Eq '^INSTRUMENTATION_RESULT: searchTouchOutcome=(UNAVAILABLE_UNAMBIGUOUS_SEARCH_TARGET|TOUCH_NOT_CONFIRMED|SECONDARY_ACTIVITY_OBSERVED|PRIMARY_ACTIVITY_OBSERVED|TOUCH_RECEIVED_DESTINATION_UNCONFIRMED|OBSERVATION_ERROR)[[:space:]]*$' "$report"
! grep -Eq '^INSTRUMENTATION_(RESULT: (error|shortMsg)=|FAILED|ABORTED)' "$report"
