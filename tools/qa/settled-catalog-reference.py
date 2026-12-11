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

# B14: eight continuous hours of a live catalog/app projection with actual touch checks.
source=p.read_text()
anchor='''            result.putBoolean("catalogRealParentTouch",true)'''
added='''            var touched=false
            var observations=0
            var verifiedTaps=0
            val trace=StringBuilder("observation,elapsed_ms,ratio,fraction,touched,verified_taps\\n")
            val traceFile=File(scene.context.filesDir,"qa-catalog-soak.csv")
            await(12000,"Soak starting settled green frame"){
                pixels.fixtureColorFraction(false) in 0.45..0.52 &&
                    pixels.fixtureColorFraction(true)<0.03 && sameTask()
            }
            val expectedRatio=confirmed(ui).last()
            val start=SystemClock.elapsedRealtime()
            val duration=28800000L
            var nextObservation=start
            var nextTouch=start+60000L
            while(SystemClock.elapsedRealtime()-start<duration){
                val now=SystemClock.elapsedRealtime()
                check(now-nextObservation<15000L){"Soak observation gap exceeded 15 seconds"}
                check(sameTask()){"Soak task or display changed"}
                check(listOf(initial.display,launcher.display).all { it in DelegatedInputGateway.ownedDisplayIds() })
                check(confirmed(ui).last()==expectedRatio){"Soak catalog ratio changed"}
                val fraction=pixels.fixtureColorFraction(touched)
                check(fraction in 0.45..0.52 && pixels.fixtureColorFraction(!touched)<0.03){"Soak fixture state or frame lost"}
                if(now>=nextTouch){
                    val point=checkNotNull(pixels.fixtureTouchPoint(touched))
                    gesture(point.first,point.second)
                    touched=!touched
                    await(12000,"Soak touch response ${verifiedTaps+1}"){
                        pixels.fixtureColorFraction(touched) in 0.45..0.52 &&
                            pixels.fixtureColorFraction(!touched)<0.03 && sameTask()
                    }
                    verifiedTaps++
                    nextTouch+=60000L
                }
                observations++
                trace.append("$observations,${SystemClock.elapsedRealtime()-start},$expectedRatio,$fraction,$touched,$verifiedTaps\\n")
                traceFile.writeText(trace.toString())
                if(observations%12==0){
                    check(!shell(ui,"logcat -d -s DriveBridgeWorkspace:I").contains("fallback;"))
                    android.util.Log.i("DriveBridgeCatalogQA","soak observations=$observations; touches=$verifiedTaps; elapsed_ms=${SystemClock.elapsedRealtime()-start}")
                }
                nextObservation+=5000L
                val remaining=nextObservation-SystemClock.elapsedRealtime()
                if(remaining>0)SystemClock.sleep(remaining)
            }
            val elapsed=SystemClock.elapsedRealtime()-start
            check(elapsed>=duration && observations>=5600 && verifiedTaps>=479)
            check(sameTask() && pixels.fixtureColorFraction(touched) in 0.45..0.52)
            result.putLong("catalogSoakElapsedMs",elapsed)
            result.putInt("catalogSoakObservations",observations)
            result.putInt("catalogSoakVerifiedTouches",verifiedTaps)
'''
assert source.count(anchor)==1
p.write_text(source.replace(anchor,added+anchor))
shell=Path("paired-host/tools/qa/catalog-integration.sh")
original=shell.read_text()
assert original.count("timeout 360s adb shell am instrument")==1
updated=original.replace("timeout 360s adb shell am instrument","timeout 30000s adb shell am instrument")
updated=updated.replace("  adb logcat -d -s DriveBridgeWorkspace:I DriveBridgeCatalogQA:I",'''  capture_evidence "qa-catalog-soak.csv" "catalog-soak.csv" text
  adb logcat -d -s DriveBridgeWorkspace:I DriveBridgeCatalogQA:I''')
updated=updated.replace("adb shell wm dismiss-keyguard","adb shell wm dismiss-keyguard\nadb shell svc power stayon true\nadb shell settings put system screen_off_timeout 2147483647")
updated+='''\ncapture_evidence "qa-catalog-soak.csv" "catalog-soak.csv" text
python3 - <<'PY'
import csv,re
from pathlib import Path
log=Path("runtime-evidence/instrumentation.txt").read_text()
def value(key):
    m=re.search(r"^INSTRUMENTATION_RESULT: "+key+r"=(\\d+)\\s*$",log,re.M)
    assert m,key
    return int(m[1])
elapsed=value("catalogSoakElapsedMs")
observations=value("catalogSoakObservations")
touches=value("catalogSoakVerifiedTouches")
assert elapsed>=28800000 and observations>=5600 and touches>=479
with open("runtime-evidence/catalog-soak.csv") as f:
    rows=list(csv.DictReader(f))
assert len(rows)==observations
assert int(rows[-1]["verified_taps"])==touches
assert elapsed-int(rows[-1]["elapsed_ms"])<=15000
last=-1
for i,r in enumerate(rows):
    t=int(r["elapsed_ms"])
    assert int(r["observation"])==i+1
    assert t>last and t-last<=20000
    assert 0.45<=float(r["fraction"])<=0.52
    assert r["ratio"]==rows[0]["ratio"]
    last=t
full=Path("runtime-evidence/logcat.txt").read_text(errors="replace")
assert not re.search(r"DriveBridgeWorkspace:.*fallback;",full)
print(f"VERIFIED eight-hour projection soak: {elapsed} ms, {observations} observations, {touches} verified touches")
PY
'''
shell.write_text(updated)
with (out/"qa-source-hashes.txt").open("a") as h:
    h.write("final instrumentation "+hashlib.sha256(p.read_bytes()).hexdigest()+"\n")
    h.write("patched shell "+hashlib.sha256(shell.read_bytes()).hexdigest()+"\n")
