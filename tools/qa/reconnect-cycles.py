#!/usr/bin/env python3
"""QA-only: exercise 50 complete projection reconnects using observed resume records."""
from pathlib import Path
import hashlib
p=Path("paired-host/android/app/src/androidTest/java/com/headswap/desk/qa/LauncherSplitIntegrationProbe.kt")
source=p.read_text()
before=hashlib.sha256(p.read_bytes()).hexdigest()
old='''            runScene(test, automation, settings, fixture, firstSaved, "reconnect", result)
            result.putBoolean("reconnectUsesObservedRecord", true)'''
new='''            val traceFile=File(context.filesDir,"qa-reconnect-cycles.csv")
            val trace=StringBuilder("cycle,previous_timestamp,observed_timestamp,parent_display,stability_samples,elapsed_ms\\n")
            traceFile.writeText(trace.toString())
            var previous=firstSaved
            repeat(50){ index ->
                val label=if(index==0) "reconnect" else "reconnect_${index+1}"
                // No reseed: each new scene must restore the record saved by the preceding scene.
                if(index>0){
                    shell(automation, "am force-stop ${OfficialLauncher.PACKAGE}")
                    shell(automation, "am force-stop ${fixture.packageName}")
                    shell(automation, "am force-stop com.android.settings")
                }
                val cycle=if(index==0) result else Bundle()
                val begin=SystemClock.elapsedRealtime()
                val observed=runScene(test,automation,settings,fixture,previous,label,cycle)
                check(observed>previous)
                check(cycle.getBoolean("${label}_parentOwnershipVerified") &&
                    cycle.getBoolean("${label}_childOwnershipVerified") &&
                    cycle.getBoolean("${label}_fixtureRendered") &&
                    cycle.getBoolean("${label}_parentTouchReachedFixture") &&
                    cycle.getBoolean("${label}_firstPaneRetainedAfterTouch") &&
                    cycle.getBoolean("${label}_continuousSplitVerified"))
                val samples=cycle.getInt("${label}_stabilitySamples")
                check(samples>0)
                trace.append("${index+1},$previous,$observed,${cycle.getInt("${label}_parentDisplay")},$samples,${SystemClock.elapsedRealtime()-begin}\\n")
                traceFile.writeText(trace.toString())
                previous=observed
                result.putInt("verifiedReconnectCycles",index+1)
                android.util.Log.i("DriveBridgeSplit","verified reconnect cycle=${index+1}; samples=$samples")
            }
            check(result.getInt("verifiedReconnectCycles")==50)
            result.putBoolean("reconnectUsesObservedRecord", true)'''
assert source.count(old)==1,"Pinned QA anchor mismatch"
p.write_text(source.replace(old,new))
sh=Path("paired-host/tools/qa/launcher-integration.sh")
original=sh.read_text()
assert original.count("timeout 360s adb shell am instrument")==1
updated=original.replace("timeout 360s adb shell am instrument","timeout 9000s adb shell am instrument")
anchor='  # CI masking only covers console output; sanitize diagnostic files separately.'
assert updated.count(anchor)==1
updated=updated.replace(anchor,'''  capture_evidence "qa-reconnect-cycles.csv" "reconnect-cycles.csv" text
  for n in $(seq 2 50); do
    capture_evidence "qa-launcher-reconnect_$n-display-failure.txt" "reconnect_$n-display-failure.txt" text
    capture_evidence "qa-launcher-reconnect_$n-activity-failure.txt" "reconnect_$n-activity-failure.txt" text
    capture_evidence "qa-launcher-reconnect_$n-failure.png" "reconnect_$n-failure.png" png
  done
'''+anchor)
updated+='''\ngrep -Eq '^INSTRUMENTATION_RESULT: verifiedReconnectCycles=50[[:space:]]*$' runtime-evidence/instrumentation.txt
capture_evidence "qa-reconnect-cycles.csv" "reconnect-cycles.csv" text
python3 - <<'PY'
import csv
with open("runtime-evidence/reconnect-cycles.csv") as f:
    rows=list(csv.DictReader(f))
assert len(rows)==50
for i,r in enumerate(rows):
    assert int(r["cycle"])==i+1
    assert int(r["observed_timestamp"])>int(r["previous_timestamp"])
    assert int(r["parent_display"])>0 and int(r["stability_samples"])>0
    if i: assert r["previous_timestamp"]==rows[i-1]["observed_timestamp"]
print("VERIFIED 50 reconnect cycles with chained observed records")
PY
'''
sh.write_text(updated)
out=Path("paired-host/baseline-evidence")
out.mkdir(parents=True,exist_ok=True)
(out/"qa-source-hashes.txt").write_text("original "+before+"\npatched "+hashlib.sha256(p.read_bytes()).hexdigest()+"\npatched shell "+hashlib.sha256(sh.read_bytes()).hexdigest()+"\n")
