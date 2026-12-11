# DB-P13 — Competitive verification evidence ledger

Date: 2026-12-11. Authority: Master Engineering Plan revision 1.0, sections 12–16. This is an evidence record, not a replacement plan or phase closure.

## Pinned inputs

- Paired-tested Launcher revision: `856cb1496e144744f6b67b5eb30f421fd4dd6ae0`; newer production fbeb1fd passed paired run 48808098305 using the recorded QA-only settled-frame patch; its isolated memory benchmark 48808501113 passed as recorded below.
- Paired host: `014c5f01a7e1b565e5703685c82b0364508a1325` (previously verified, not latest host main).
- Historical paired Launcher: `d86cc5e1e9b48afbb25cd9288fc3c16ef39f9401`.
- Historical paired run: [47896934261](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47896934261), success.
- Current paired run: [48794758249](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48794758249), SUCCESS; exact SDK match, split/reconnect and catalog resize instrumentation result -1. [Evidence artifact](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48794758249/artifacts/16528406450).
- Competitor reference: [hsd-ref at 3b6d585](https://github.com/hp8crn9vmd-code/hsd-ref/blob/3b6d585da5db1401c1ddc862d3d76a3fcc1f6cbf/README.md), static and publisher evidence for HSD 0.8.2 (104), companion DriveDeck 0.7.0 (357), standalone DriveDeck 0.7.8 (399), historical HeadSwap Desktop 0.6.13 and companion 334.
- [Original DriveDeck update mirror](https://github.com/RotkivKiv/DriveDeck-Updates): README blob `eaa8581b1af96be9cfcab176d482c7e449a80074` states source is private and channel manifests are signed. APK inspection is not source access or independent runtime verification.

## Reproducible comparison baseline

Historical Android API 36 joint run recorded the following. Counts are observed stability samples, not separate reconnect or resize cycles.

| Measurement | Historical result | Current candidate |
| --- | --- | --- |
| Initial split stability samples | 36 | 35 |
| Reconnected split stability samples | 35 | 34 |
| Parent/child ownership via authenticated helper | Both scenes true | Both scenes true |
| Real parent touch reached fixture; first pane retained | Both scenes true | Both scenes true |
| Restore used observed record | True | True |
| Confirmed left-edge split layout | Four log confirmations | Four visible split confirmations |
| Catalog stability samples | 20 | 20 |
| Catalog same task/display, real touch, retained state | All true | All true |
| Fixture visible fraction full / before / after resize | 0.961736 / 0.624236 / 0.486806 | 0.961736 / 0.624375 / 0.486806 |

The direct framework display-owner getter was unavailable on API 36; authenticated helper ownership and negative controls passed. Dedicated display-group isolation is not certified. Optional diagnostic PNG header checks rejected seven candidate captures; the script discarded them, and the successful instrumentation verdict is independent of those captures. Screenshot coverage is not certified. Sampling counts 35/34 versus 36/35 are not latency or throughput measurements.

## Existing Launcher runtime evidence

| Run | Source scope | Verified evidence |
| --- | --- | --- |
| [48789820153](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48789820153) | Pre-installer candidate 205682a, QA fc052b5 | 21 standalone UI assertions: actual gestures, three viewports, v1–v4 migration to v5, app shortcuts, disconnected status. Raw meminfo archived, not yet compared. |
| [48789489820](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48789489820) | APK archive verifier; QA 0284cfb | Ten real signed/negative archive assertions; Android result -1. |
| [48793898580](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48793898580) | Installer candidate 51c7500; QA df8f5f0 | Denied permission, mandatory consent, real cancellation, actual approved upgrade and preserved clock/layout preferences. Temporary QA keys, local fixtures. |
| [48794413151](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48794413151) | 856cb14 | Build and unit tests succeeded; later helper runtime passed as recorded below. |

| [48795560029](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48795560029) | 856cb14 production code, QA 6be3c2e | Installer regression SUCCESS: eight real-session handoff assertions, one-shot confirmation, cancellation, actual approved update, preserved preferences. [Evidence](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48795560029/artifacts/16527652065). Full phone Activity destruction path not independently exercised. |

## Master Plan benchmark coverage

| ID | Scenario | Evidence status |
| --- | --- | --- |
| B01 | USB handshake/first usable video | Not measured for current pair |
| B02 | Cold/warm launch | Partial standalone cold/hot timing below; no projected first usable frame |
| B03 | Switch five apps | Not measured |
| B04 | Two live apps | Current pinned pair passed; limited scenario |
| B05 | 100 resize operations | Current single catalog scenario and 20 stability samples; not 100 resize cycles |
| B06 | Motion/frame pacing | Not measured |
| B07 | 1000 input events and latency | Real parent touch on current pair; not 1000 events or latency |
| B08 | Non-silent media + navigation | Not measured |
| B09 | Calls/notifications | Not measured |
| B10 | PSS/RSS, CPU/GPU, power | 40 original and 60 foreground-verified standalone observations below; no projected workload or power/CPU/GPU baseline |
| B11 | Lock/unlock continuity | Not measured |
| B12 | 50 disconnect/reconnect cycles | Current observed reconnect pass; not 50 cycles |
| B13 | Two-hour soak | Not run |
| B14 | Eight-hour soak | Not run |
| B15 | Orientation/aspect and all dock edges | Standalone three aspect ratios; current left-edge paired evidence; all-edge current test incomplete |
| B16 | Thermal/memory pressure | Sticky cache cap 214319e passed unit/build and nine actual Android cache checks; no OS-wide pressure test |
| B17 | Widget edit/save/cancel/undo/restore | Actual standalone pass on pre-installer candidate |
| B18 | OEM/reverse priority and recovery | Physical vehicle gate outstanding |

## B02/B10 — Standalone startup and memory comparison

[Run 48797028982](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48797028982) SUCCESS. Baseline d86cc5e and candidate 856cb14, debug builds, same API 36 emulator, 1280×900 at 160 dpi, ABBA blocks, ten observations per variant and launch state; five-second settled memory sample. Candidate predates sticky cache cap fix 214319e.

| Metric | Baseline | Candidate |
| --- | ---: | ---: |
| Cold TotalTime p50 / p95 (ms) | 935 / 2021 | 945.5 / 980 |
| Hot TotalTime p50 / p95 (ms) | 45.5 / 345 | 67.5 / 85 |
| Cold PSS p50 (KiB) | 100023.5 | 119495.5 |
| Hot PSS p50 (KiB) | 49919 | 123039.5 |
| Cold RSS p50 (KiB) | 259700 | 262716 |
| Hot RSS p50 (KiB) | 156572 | 269250 |

The candidate exhibits higher median memory and launch time; slower tail samples improved in this run. With n=10 nearest-rank p95 is the maximum. Baseline cold timing differs substantially between first and last blocks; runner warmup/order confounding remains. Before attributing hot memory divergence to cache retention, verify equivalent visible foreground activity, view state and process importance and compare memory categories. PID continuity alone does not prove equivalent rendering workload. No causal attribution to specific code or superiority claim. Do not mix these results with physical CarLife first-video target.

Priority: diagnose retained-process memory regression. [Sticky cache capacity fix](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/214319e11268ce69ea23cd1628ca04e3571f7e56) is separately built and tested at unit level. QA-only `0e9cc047d52efa982db856e817f3f17f0a583084` checks actual Android LruCache and fallback icon worker pipeline with controlled trim calls, not system-wide pressure or measured memory savings.

## B02/B10 — Foreground-verified memory attribution

[Run 48801544555](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48801544555) SUCCESS: 60 observations, ten per revision and state, on the same API 36 emulator. Exact revisions d86cc5e and 214319e. Verified top-resumed activity and focused window before and after settling. This run predates lazy settings and localized-resource fixes.

| Median metric | Historical cold | 214319e cold | Historical background | 214319e background | Historical retained | 214319e retained |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| PSS (KiB) | 103921 | 99529 | 53495 | 57141 | 52044.5 | 104785.5 |
| RSS (KiB) | 258184 | 261366 | 155930 | 158806 | 153386 | 269022 |
| Java Heap PSS (KiB) | 11564 | 12188 | 12444 | 12966 | 12846 | 13728 |
| Native Heap PSS (KiB) | 13814 | 14966 | 12492 | 13618 | 10892 | 13844 |
| Code PSS (KiB) | 31498 | 22498 | 8264 | 9346 | 8168 | 21604 |
| System PSS (KiB) | 44631 | 47063.5 | 13417 | 13893 | 13907 | 47824 |
| TotalTime (ms) | 772 | 788 | N/A | N/A | 64 | 79.5 |

The retained-foreground memory regression persisted after controlling activity and focus. Cold memory improved in this run, but the comparison does not isolate the effect of the cache cap. Independent category medians are not additive.

### Raw APK mappings and resource contexts

Reparsed all 40 original meminfo files in [artifact 16529355815](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48797028982/artifacts/16529355815), from the earlier d86cc5e versus 856cb14 run:

| Median | Historical cold | 856cb14 cold | Historical retained | 856cb14 retained |
| --- | ---: | ---: | ---: | ---: |
| .apk mmap PSS (KiB) | 56184 | 72919 | 2778 | 71902.5 |
| AppContexts | 6 | 41 | 5 | 74 |
| Java Heap PSS (KiB) | 10532 | 11148 | 11316 | 12206 |
| Native Heap PSS (KiB) | 13762 | 14964 | 12498 | 13930 |

The larger APK mappings and context counts implicate repeated foreign resource/context creation as a testable hypothesis. These older samples lack verified foreground focus; mmap PSS and App Summary categories overlap and must not be added together. This is not proof of a leak or causation.

[Production fix f768f94](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/f768f949920fc9b273a431f887cb2c67ccce51e3) switches to the public PackageManager localized-resource overload, preserving label precedence, literal labels, and unsupported-operation fallback. [Build 48803599170](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48803599170) SUCCESS. [Isolated before/after run 48804096153](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48804096153) compares bfe3e42 and f768f94 (only AppCatalog production code changes); SUCCESS: eight localized catalog assertions and 60 foreground-verified memory observations.

| Median metric | Before cold | After cold | Before background | After background | Before retained | After retained |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| AppContexts | 41 | 7 | 6 | 6 | 74 | 6 |
| PSS (KiB) | 88386 | 93996 | 55683 | 54738.5 | 101847.5 | 99626.5 |
| RSS (KiB) | 259682 | 259738 | 156494 | 156378 | 267342 | 267238 |
| APK mmap PSS (KiB) | 42137 | 47319.5 | 2832 | 2836 | 48712 | 47310.5 |
| Code PSS (KiB) | 15022 | 17026 | 8626 | 8928 | 19250 | 16682 |
| TotalTime (ms) | 1177 | 1136.5 | N/A | N/A | 84 | 79 |

The isolated fix reduces retained AppContexts by 91.9%, but retained PSS improves only 2.18% and cold PSS rises 6.35%. Retained RSS is essentially unchanged. Context allocation overhead is verified; foreign resource mapping remains a plausible source of footprint, not a complete causal explanation. Preserve English labels and do not declare the memory regression resolved. Ten observations per variant/state, same emulator; no physical phone, projection, or competitor claim.

Refreshed [paired regression 48805450325](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48805450325) and [21-assertion standalone UI regression 48806241147](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48806241147) pin 53a3de8 (production code f768f94). Standalone UI run 48806241147 SUCCESS, all 21 unique markers passed; [raw evidence](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48806241147/artifacts/16534783983). Paired run 48805450325 FAILED the catalog resize gate, although split/reconnect passed with 33/34 stability samples. [Raw evidence](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48805450325/artifacts/16533898805) shows confirmed ratios 650 then 504, display resize 802x720 to 622x720, fixture Activity recreation with same task and visible touched state. The initial screenshot has transitional letterboxing (40.58% green), while the failure screenshot has 48.48% touched-purple pixels; a prematurely sampled reference is a supported hypothesis, not proof of the exact failure predicate. QA-only [48808098305](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48808098305) adds five consecutive settled reference observations in 0.60–0.65, preserving original downstream gates and recording the temporary host androidTest patch. SUCCESS on production fbeb1fd, QA be3f5ff. [Evidence artifact 16535800979](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48808098305/artifacts/16535800979). Split 35 initial and 35 reconnect stability samples, authenticated helper ownership and negative controls, real parent touch, retained first pane, observed restore. Catalog full/before/after fractions 0.9617361111 / 0.6242361111 / 0.4868055556; actual parent touch, same task and display, state retained after resize, 20 stability samples, instrumentation result -1. The settled-reference hypothesis is consistent with the successful repeat, but does not establish the exact failed predicate in the earlier run. Seven optional PNG signature assertions rejected captures; not certified screenshot coverage. Direct framework owner getter unavailable; group isolation not certified. No host repository change or physical vehicle acceptance.

### Bounded label cache

Production [fbeb1fd](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/fbeb1fd25eb4eb1c95762bbc5e6aa6411276476d) adds per-Launcher bounded plain-string cache: 256 entries, 120s TTL, package identity/version/update/path/configuration keys, package broadcast generation invalidation, no cached launch eligibility or foreign Resources. [Build 48807363168](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48807363168) SUCCESS. [Isolated run 48808501113](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48808501113) SUCCESS: 15 actual localization/cache assertions and 60 foreground-verified samples. Exact before 02c0cfe and after fbeb1fd, same API 36 emulator, balanced ABBA order, ten observations per state and variant.

| Median metric | Before cold | After cold | Before background | After background | Before retained | After retained |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| PSS (KiB) | 99538 | 103440.5 | 53978 | 55002 | 104793.5 | 53209.5 |
| RSS (KiB) | 259088 | 259688 | 155894 | 156962 | 266142 | 155382 |
| APK mmap PSS (KiB) | 53333 | 56493.5 | 2899 | 2908 | 54296 | 2907.5 |
| AppContexts | 7 | 7 | 6 | 6 | 6 | 6 |
| TotalTime (ms) | 898 | 863 | N/A | N/A | 77 | 68.5 |

Retained PSS decreased 49.2%, retained RSS 41.6%, and APK mmap PSS 94.6% in the isolated comparison. Median cold PSS increased 3.9%, background PSS increased 1.9%. Cold and retained TotalTime improved 3.9% and 11.0%. This supports repeated resource loading as a major contributor to the retained-foreground regression; it does not prove all cold memory, leak, thermal or real-device issues resolved. Cache lifetime is 120 seconds; the benchmark exercises short returns, not expiry or a long soak. No physical phone or car comparison. This test exercises explicit clear/reload, not package replacement delivery or runtime overlay changes. The previous UI evidence predates this cache change. No release approval.

## B16 — Cache pressure and hidden settings work

- [48799087621](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48799087621) SUCCESS, [evidence artifact](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48799087621/artifacts/16530235173). QA 0e9cc04 tested production 214319e on API 36: nine assertions passed, including actual LruCache 160/40/0 admission, new requests under pressure, hidden-state rejection, recovery and shutdown. Synthetic missing-component fallback icons and controlled callbacks, not an OS-wide memory pressure test or RAM savings measurement.
- [14eef8b](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/14eef8b9e639fe7c7a9e83bc0bef75b08e69659a) eliminates eager projected SettingsPanel creation and hidden catalog-triggered settings rebuilds; [build 48800173481](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48800173481) SUCCESS. [Targeted lifecycle/control QA 48801665136](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48801665136) SUCCESS: eight actual lifecycle and clock control assertions, including persisted preference and reopened refresh. [Evidence artifact](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48801665136/artifacts/16529293988). No measured savings attributed to this change.
- Memory attribution attempt [48799630883](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48799630883) failed before sampling on invalid UI XML. Rerun [48800423564](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48800423564) failed before sampling because ImmersiveModeConfirmation owned window focus despite Launcher being top resumed. Neither run supplies new measurements. [48801544555](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48801544555) retries exact education dismissal and verifies foreground/focus before and after settling. SUCCESS with 60 observations as recorded above. It measures 214319e, not the later lazy settings or localized-resource fixes.
- Keep performance investigation gated on equivalent visible UI and process state. Do not reduce features or bypass runtime gates to improve measured memory. No additional optimization is justified by the failed attribution runs.

## Competitive interpretation

DriveDeck companion reference has a signature-gated embedded-display gateway, child handle lifecycle, task-state and render-config requests. Standalone DriveDeck has evidence of AppWidgetHost, additional platform integration and update/diagnostic paths. Static references do not prove effective permissions or live performance. Launcher retains its public SDK boundary, independent signing, open source, eight configurable first-party widget types, and verified local update mechanisms. Host-specific capabilities and Android widget hosting are not interchangeable. No claim of feature parity or superiority. Compare identical tasks, versions, device, receiver, resolution and workload; publish repeated raw measurements, p50/p95/max and tradeoffs. Do not infer RAM or FPS from APK size.

## Repeated reliability gates

- B05 [48811192715](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48811192715) SUCCESS on Launcher fbeb1fd and host 014c5f01, QA 40f0cfc. Actual 100 alternating divider resizes and 100 visible post-resize touch responses, matching task/display and state, stable expected frame fractions and new ratio confirmation per cycle. [Evidence artifact 16537603827](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48811192715/artifacts/16537603827). Original single-resize after-fraction was 0.3733333 (transitional), while added repeat gates require settled frames. Five optional PNG signature assertions rejected captures. Emulator only.
- B07 [48812218567](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48812218567), QA ab74ec9, 500 visible tap-response checks with 1000 submitted DOWN/UP events. SUCCESS: 1000 submitted DOWN/UP events, 500/500 verified visible tap responses, same task/display and retained state; instrumentation code -1. [Artifact 16539045282](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48812218567/artifacts/16539045282). Five optional PNG signature assertions rejected captures. Not proof of individual-event delivery or touch-to-wire latency.
- B12 QA 087e51d adds 50 full projection scene restarts, without reseeding after the initial fixture. Requires chained observed resume timestamps, three distinct owned displays, actual composed fixture, parent touch, first-pane continuity and 18-second stability observation per scene. CSV count and chain independently checked. https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48813744541; SUCCESS: instrumentation verifiedReconnectCycles=50, code -1, and independent CSV count/timestamp-chain verification passed. [Artifact 16540442429](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48813744541/artifacts/16540442429). The initial and first reconnect scenes each passed 35 stability samples; all 50 reconnect scenes passed the full scene assertions without reseeding. Optional PNG capture assertions reported 51 failures, so screenshot coverage is not certified. Direct framework owner getter unavailable, group isolation not certified. This is emulator projection recovery, not physical USB reconnection. Temporary host QA patch only; production unchanged.

- B13 [48814202455](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48814202455), QA f81d135, running at recording: continuous two-hour static-fixture projection with 5-second observations and minute-spaced real touch; >=1400 samples, >=119 verified taps, elapsed >=7200000 ms, no fallback and independent CSV checks. No thermal/video/audio acceptance.
- B14 [QA e3a9227](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/tree/qa/db-p13-eight-hour-soak) prepared, not executed. GitHub-hosted jobs limited to six hours (https://docs.github.com/en/actions/reference/limits); a dedicated isolated self-hosted runner is required for the manual eight-hour workflow, runner inventory could not be verified with available API. No persistent personal runner, no signing credentials, no split-session substitution. B13 harness must be validated first.

## Owner-authorized release sequencing — 2026-12-11

The repository owner explicitly requested postponing B13 (continuous two-hour soak) and B14 (continuous eight-hour soak) until after the first stable release. Record both as DEFERRED / POST-RELEASE, not PASSED, and remove them from the pre-release blocking set for this release only. Their original test requirements, evidence and QA branches remain intact; do not count an incomplete soak or substitute shorter sessions as acceptance. The already-started B13 run 48814202455 was still in progress when this decision was recorded; its completion is no longer a release prerequisite. Subsequently cancelled on owner request, verified status completed/cancelled; QA branch 323d443 disables automatic soak execution. B14 has not started. No additional soak jobs are required before release.

Continue the original Master Engineering Plan, retaining all other applicable release, safety, security, integration and quality gates. In particular, B12 remains a pre-release requirement, and the signed release must identify the tested production revisions and disclose the two deferred endurance tests and remaining physical-vehicle validation limitations. This is an explicit sequencing exception, not evidence of long-duration reliability or blanket stable approval. Do not alter DriveBridge production code or the canonical master plan.

## Release decision

Stable approval pending the remaining non-deferred gates. B13/B14 are expressly deferred until after the first stable release. Latest production fbeb1fd passed the refreshed paired regression with a documented QA-only reference-frame patch; installer-helper regression passed on its earlier pinned revision. Full phone Activity orchestration, live update download, benchmark completeness, controlled DriveDeck comparison and vehicle/OEM acceptance remain open. Do not change host production code, duplicate host responsibilities, or copy proprietary implementation. Keep exact candidate identities and link evidence before any phase closure. 

## DB-P14 signed candidate verification

[48816731494](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48816731494) SUCCESS; release-only b7951f973ae1ec86d84a83d96141b643e71bc57f, versionName 0.2.1/code 4, production fbeb1fd. Official signer matches both published releases and pinned certificate. Downloaded [artifact 16540336857](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48816731494/artifacts/16540336857); independently checked all six listed SHA-256 digests against archive bytes. APK 2,390,161 bytes, SHA-256 b20858a0eaaf67ed192c95514caee897a689ff26cbd0a6c9a29e5b1fa6bcd436. Not published. Actual beta-to-candidate installation and launch QA https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48817786911 started; not proof of all preferences retained. B12 and other non-deferred gates still apply.

### Actual official upgrade results

[48817786911](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48817786911) FAILED before candidate install: old-beta UI selector Reset not found. No upgrade failure established. [Corrected run 48819294996](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48819294996), QA 8d422ce, uses proven case-insensitive selectors and exact SystemUI education handling; nondefault widget order saved, reopened, upgraded and checked again. Pending.

[48818488572](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48818488572) SUCCESS on exact official signed artifact 16540336857: independent upgrades from v0.2.0/code 2 and v0.2.1-beta.1/code 3 to v0.2.1/code 4. Both retained application UID and explicit user-selected 24-hour clock preference; new preference persisted after restart. [Artifact 16539088055](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48818488572/artifacts/16539088055). No run-as or direct preference injection. Not certification of every preference, installer orchestration, live download or physical vehicle.
