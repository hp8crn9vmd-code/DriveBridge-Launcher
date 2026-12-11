# DB-P13 — Competitive verification evidence ledger

Date: 2026-12-11. Authority: Master Engineering Plan revision 1.0, sections 12–16. This is an evidence record, not a replacement plan or phase closure.

## Pinned inputs

- Current Launcher production candidate: `856cb1496e144744f6b67b5eb30f421fd4dd6ae0`.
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
| B02 | Cold/warm launch | No controlled timing |
| B03 | Switch five apps | Not measured |
| B04 | Two live apps | Current pinned pair passed; limited scenario |
| B05 | 100 resize operations | Current single catalog scenario and 20 stability samples; not 100 resize cycles |
| B06 | Motion/frame pacing | Not measured |
| B07 | 1000 input events and latency | Real parent touch on current pair; not 1000 events or latency |
| B08 | Non-silent media + navigation | Not measured |
| B09 | Calls/notifications | Not measured |
| B10 | PSS/RSS, CPU/GPU, power | Raw standalone memory snapshot only; no comparable baseline or trend |
| B11 | Lock/unlock continuity | Not measured |
| B12 | 50 disconnect/reconnect cycles | Current observed reconnect pass; not 50 cycles |
| B13 | Two-hour soak | Not run |
| B14 | Eight-hour soak | Not run |
| B15 | Orientation/aspect and all dock edges | Standalone three aspect ratios; current left-edge paired evidence; all-edge current test incomplete |
| B16 | Thermal/memory pressure | Unit policy checks only; no pressure runtime |
| B17 | Widget edit/save/cancel/undo/restore | Actual standalone pass on pre-installer candidate |
| B18 | OEM/reverse priority and recovery | Physical vehicle gate outstanding |

## Competitive interpretation

DriveDeck companion reference has a signature-gated embedded-display gateway, child handle lifecycle, task-state and render-config requests. Standalone DriveDeck has evidence of AppWidgetHost, additional platform integration and update/diagnostic paths. Static references do not prove effective permissions or live performance. Launcher retains its public SDK boundary, independent signing, open source, eight configurable first-party widget types, and verified local update mechanisms. Host-specific capabilities and Android widget hosting are not interchangeable. No claim of feature parity or superiority. Compare identical tasks, versions, device, receiver, resolution and workload; publish repeated raw measurements, p50/p95/max and tradeoffs. Do not infer RAM or FPS from APK size.

## Release decision

No stable approval. Current pinned paired and installer-helper regressions passed. Full phone Activity orchestration, live update download, benchmark completeness, controlled DriveDeck comparison and vehicle/OEM acceptance remain open. Do not change host production code, duplicate host responsibilities, or copy proprietary implementation. Keep exact candidate identities and link evidence before any phase closure. 
