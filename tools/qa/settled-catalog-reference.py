#!/usr/bin/env python3
"""QA-only: require fully settled parent frames before using a size as reference."""
from pathlib import Path
import hashlib
p=Path("paired-host/android/app/src/androidTest/java/com/headswap/desk/qa/CatalogWorkspaceIntegrationProbe.kt")
source=p.read_text()
before=hashlib.sha256(p.read_bytes()).hexdigest()
old='''            val before=pixels.fixtureColorFraction()
            pixels.save(File(scene.context.filesDir,"qa-catalog-initial.png"))'''
new='''            // A confirmed rectangle can precede the first fully scaled frame.
            // At 1280x720 with the 45px dock, ratio 650 produces ~802px of app width.
            // Require five consecutive full-height-equivalent observations; retain every
            // original downstream touch/state/task gate unchanged.
            var settled=0
            await(25000,"Catalog fully settled reference frame"){
                val fraction=pixels.fixtureColorFraction()
                val valid=confirmed(ui).contains(650) && sameTask() && fraction in .60.. .65
                settled=if(valid) settled+1 else 0
                android.util.Log.i("DriveBridgeCatalogQA","reference fraction="+fraction+"; consecutive="+settled)
                settled>=5
            }
            val before=pixels.fixtureColorFraction()
            check(before in .60.. .65)
            pixels.save(File(scene.context.filesDir,"qa-catalog-initial.png"))'''
# Kotlin range uses explicit decimals to avoid token ambiguity.
new=new.replace(".60.. .65","0.60..0.65")
assert source.count(old)==1,"Pinned QA source anchor mismatch"
p.write_text(source.replace(old,new))
out=Path("paired-host/baseline-evidence")
out.mkdir(parents=True,exist_ok=True)
(out/"qa-source-hashes.txt").write_text("original "+before+"\npatched "+hashlib.sha256(p.read_bytes()).hexdigest()+"\n")

# B07: 500 actual taps, each comprised of DOWN and UP; verify visible response per tap.
source=p.read_text()
anchor='''            result.putBoolean("catalogRealParentTouch",true)'''
added='''            var touched=false
            var verifiedTaps=0
            var submittedEvents=0
            val trace=StringBuilder("tap,submitted_events,touched,visible_response_observed_ms\\n")
            val traceFile=File(scene.context.filesDir,"qa-catalog-input.csv")
            // The original scenario has already exercised both colors at the reduced size.
            // Require the settled green frame before starting the independent stress sequence.
            await(12000,"B07 starting green frame"){
                pixels.fixtureColorFraction(false) in 0.45..0.52 &&
                    pixels.fixtureColorFraction(true)<0.03 && sameTask()
            }
            repeat(500){ index ->
                val point=checkNotNull(pixels.fixtureTouchPoint(touched))
                val begin=SystemClock.elapsedRealtime()
                gesture(point.first,point.second)
                submittedEvents+=2
                touched=!touched
                // This is a visible-response observation, not a touch-to-wire latency.
                await(12000,"B07 tap ${index+1}: visible fixture toggle"){
                    pixels.fixtureColorFraction(touched) in 0.45..0.52 &&
                        pixels.fixtureColorFraction(!touched)<0.03 && sameTask()
                }
                verifiedTaps++
                trace.append("${index+1},$submittedEvents,$touched,${SystemClock.elapsedRealtime()-begin}\\n")
                traceFile.writeText(trace.toString())
                if(verifiedTaps%25==0){
                    check(!shell(ui,"logcat -d -s DriveBridgeWorkspace:I").contains("fallback;"))
                    android.util.Log.i("DriveBridgeCatalogQA","B07 verified taps=$verifiedTaps; submitted events=$submittedEvents")
                }
            }
            check(verifiedTaps==500 && submittedEvents==1000)
            result.putInt("catalogVerifiedTapResponses",verifiedTaps)
            result.putInt("catalogSubmittedInputEvents",submittedEvents)
'''
assert source.count(anchor)==1
p.write_text(source.replace(anchor,added+anchor))
shell=Path("paired-host/tools/qa/catalog-integration.sh")
original=shell.read_text()
assert original.count("timeout 360s adb shell am instrument")==1
updated=original.replace("timeout 360s adb shell am instrument","timeout 5400s adb shell am instrument")
updated=updated.replace("  adb logcat -d -s DriveBridgeWorkspace:I DriveBridgeCatalogQA:I",'''  capture_evidence "qa-catalog-input.csv" "catalog-input.csv" text
  adb logcat -d -s DriveBridgeWorkspace:I DriveBridgeCatalogQA:I''')
updated+="\n"+'''grep -Eq '^INSTRUMENTATION_RESULT: catalogVerifiedTapResponses=500[[:space:]]*$' runtime-evidence/instrumentation.txt
grep -Eq '^INSTRUMENTATION_RESULT: catalogSubmittedInputEvents=1000[[:space:]]*$' runtime-evidence/instrumentation.txt
'''
shell.write_text(updated)
with (out/"qa-source-hashes.txt").open("a") as h:
    h.write("final instrumentation "+hashlib.sha256(p.read_bytes()).hexdigest()+"\n")
    h.write("patched shell "+hashlib.sha256(shell.read_bytes()).hexdigest()+"\n")
