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
