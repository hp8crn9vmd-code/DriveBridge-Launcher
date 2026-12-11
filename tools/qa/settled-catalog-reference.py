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

# Run the existing regression first, then add 100 verified alternating divider gestures.
source=p.read_text()
anchor='''            result.putBoolean("catalogRealParentTouch",true)'''
added='''            var touched=false
            var resizeCount=0
            var touchCount=0
            val trace=StringBuilder("cycle,ratio,fraction,touched,elapsed_ms\\n")
            val traceFile=File(scene.context.filesDir,"qa-catalog-cycles.csv")
            repeat(100){ index ->
                val previous=confirmed(ui).last()
                val wider=index%2==0
                val handle=checkNotNull(controls(ui,"divider"))
                val begin=SystemClock.elapsedRealtime()
                gesture(handle.first,handle.second,handle.first+(if(wider) 180f else -180f),handle.second)
                var consecutive=0
                await(25000,"Resize cycle ${index+1}: new confirmation and stable retained state"){
                    val ratio=confirmed(ui).lastOrNull() ?: -1
                    val fraction=pixels.fixtureColorFraction(touched)
                    val valid=ratio!=previous && (if(wider) ratio in 625..675 else ratio in 475..535) &&
                        (if(wider) fraction in 0.59..0.66 else fraction in 0.45..0.52) &&
                        pixels.fixtureColorFraction(!touched)<0.03 && sameTask()
                    consecutive=if(valid) consecutive+1 else 0
                    consecutive>=3
                }
                resizeCount++
                val ratio=confirmed(ui).last()
                val fraction=pixels.fixtureColorFraction(touched)
                val point=checkNotNull(pixels.fixtureTouchPoint(touched))
                gesture(point.first,point.second)
                touched=!touched
                await(12000,"Touch cycle ${index+1}: actual fixture toggled after resize"){
                    (if(wider) pixels.fixtureColorFraction(touched) in 0.59..0.66
                        else pixels.fixtureColorFraction(touched) in 0.45..0.52) &&
                        pixels.fixtureColorFraction(!touched)<0.03 && sameTask()
                }
                touchCount++
                check(!shell(ui,"logcat -d -s DriveBridgeWorkspace:I").contains("fallback;"))
                trace.append("${index+1},$ratio,$fraction,$touched,${SystemClock.elapsedRealtime()-begin}\\n")
                traceFile.writeText(trace.toString())
                android.util.Log.i("DriveBridgeCatalogQA","verified resize and touch cycle=${index+1}; ratio=$ratio")
            }
            check(resizeCount==100 && touchCount==100)
            result.putInt("catalogVerifiedResizeCycles",resizeCount)
            result.putInt("catalogVerifiedPostResizeTouches",touchCount)
'''
assert source.count(anchor)==1
p.write_text(source.replace(anchor,added+anchor))
shell=Path("paired-host/tools/qa/catalog-integration.sh")
original=shell.read_text()
assert original.count("timeout 360s adb shell am instrument")==1
updated=original.replace("timeout 360s adb shell am instrument","timeout 2700s adb shell am instrument")
updated=updated.replace("  adb logcat -d -s DriveBridgeWorkspace:I DriveBridgeCatalogQA:I",'''  capture_evidence "qa-catalog-cycles.csv" "catalog-cycles.csv" text
  adb logcat -d -s DriveBridgeWorkspace:I DriveBridgeCatalogQA:I''')
updated+="\n"+'''grep -Eq '^INSTRUMENTATION_RESULT: catalogVerifiedResizeCycles=100[[:space:]]*$' runtime-evidence/instrumentation.txt
grep -Eq '^INSTRUMENTATION_RESULT: catalogVerifiedPostResizeTouches=100[[:space:]]*$' runtime-evidence/instrumentation.txt
'''
shell.write_text(updated)
with (out/"qa-source-hashes.txt").open("a") as h:
    h.write("final instrumentation "+hashlib.sha256(p.read_bytes()).hexdigest()+"\\n")
    h.write("patched shell "+hashlib.sha256(shell.read_bytes()).hexdigest()+"\\n")
