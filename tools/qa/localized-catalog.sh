#!/usr/bin/env bash
set -euo pipefail
adb install app/build/outputs/apk/debug/app-debug.apk
adb install -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -r com.drivebridge.launcher.test/com.drivebridge.launcher.qa.LocalizedCatalogProbe | tee benchmark-evidence/localized-catalog.txt
test "$(grep -c '^VERIFIED ' benchmark-evidence/localized-catalog.txt)" -eq 15
grep -Fx 'ALL LOCALIZED CATALOG CHECKS PASSED' benchmark-evidence/localized-catalog.txt
grep -Fx 'INSTRUMENTATION_CODE: -1' benchmark-evidence/localized-catalog.txt
