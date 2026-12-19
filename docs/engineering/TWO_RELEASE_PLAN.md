# DriveBridge Launcher | Two-release delivery plan

[Resume here](#resume-here) · [0.5.0](#050) · [1.0.0](#100) · [Build policy](#build-policy) · [Handoff log](#handoff-log) · [Live tracker](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/issues/2)

This is the Launcher delivery schedule for the [joint engineering program](https://github.com/hp8crn9vmd-code/DriveBridge/blob/main/docs/engineering/MASTER_PLAN.md). It groups all 17 work items into two releases. It supersedes earlier intermediate Launcher release targets, including the v0.3.0 schedule. Retain the [competitive work packages](LAUNCHER_COMPETITIVE_PLAN.md), [roadmap](ROADMAP.md), [governance](GOVERNANCE.md) and existing DB-P01–DB-P14 acceptance gates. S numbers below identify delivery tasks, not new DB phases.

## Resume here

| Field | Current position |
| --- | --- |
| Updated | 2026-12-19 |
| Target | 0.5.0 · S10.1 · media session capabilities and playback controls · **NEXT** |
| Last engineering work | [S09.2 pane controls](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/blob/ceea5a1f66e6e69d064f6345d7cf8a8a145599b4/docs/engineering/SPLIT_SELECTION.md#s092-pane-controls) · 214 Java tests, 11 simulated Host scenarios and 3 synthetic dock checks passed. Paired task continuity, input and recovery remain open. |
| Source to inspect | [development/launcher-050](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/tree/development/launcher-050) · [ceea5a1](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/ceea5a1f66e6e69d064f6345d7cf8a8a145599b4). Continue on this branch. Keep this tracker on main. |
| Last verified build | [Build 204](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/50361977344) passed unit tests and debug assembly. This is a CI run number, not a released version. |
| Earlier UI evidence | [Android 15 emulator, Build 203](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/50360384643) covered typed Arabic, cancellation and Maps handoff. Active guidance and spoken commands were not demonstrated. |
| Open checks | Physical Nano download and inference, microphone and readback, screen off vs locked, paired Host, USB recovery, OEM camera priority, real display area and comparison with DriveDeck 413. |
| Planned APK builds used | 0 of 2 under this plan. Existing Build 204 predates the plan. Neither target has shipped. |

**Next action — S10.1** Audit media capabilities across Launcher and the pinned Host. Check actual metadata, artwork, player selection, play/pause, previous, next and seeking. Hide unsupported actions and clear stale state when sessions change. Carry paired playback, call interruption, audio focus, ducking, resume and S09 device checks to the combined build. Preserve the two-build policy.

- [x] **S01.1** Compare the current PR head with the baseline above. Record Launcher and matching Host SHAs, SDK compatibility, Android version, display size, available APK checksum and latest CI outcome in the handoff log. Reuse Build 204 for baseline checks. Do not trigger a full build for this inventory.
- [ ] **S01.2** Audit lifecycle, permissions, dependencies, licenses, resource ownership, duplicate code and unsupported controls. Record defect, severity, reproduction, owner and regression test for each finding.
- [x] **S01.3** Verify three known gaps first. Check dashboard suggestions against executable actions, distinguish map artwork from live provider data, and reconcile the old voice guide with the new download request. A request is not proof of a completed download.
- [ ] **S01.4** Establish cold/warm timing and recovery baselines or record why unavailable. Identify a tested rollback artifact. Link results and move the cursor to S02 when audit criteria are met.

## 0.5.0

**Build 1 of 2** covers S01–S11. Batch source changes and focused tests first. Use the resulting candidate for device checks. Keep unresolved acceptance items visible.

| ID | Status | Joint phase | Work and evidence required |
| --- | --- | --- | --- |
| S01 | VERIFY | P01, P02, P11 | Complete the baseline checklist above, attach the defect register and preserve rollback instructions. |
| S02 | VERIFY | P03, P04, P12 | Extract session, voice and workspace responsibilities incrementally. Test cancellation, stale callbacks, restart and bounded resource use. |
| S03 | VERIFY | P11 | Pin CarLife reference images and video. Compare card geometry, typography, backgrounds, day/night contrast and status indicators using overlays at 710×319. Mask dynamic content and report deviations. |
| S04 | VERIFY | P07, P11 | Reproduce the five-icon rail, bottom to top: apps, phone, music, navigation, voice. Check folds, press feedback, active state, swipe tracking, reduced motion and touch targets against video. Preserve the configurable regular dock. |
| S05 | VERIFY | P05, P07 | Test landscape, portrait, partial and ultrawide surfaces, DPI changes, insets and touch alignment. Measure the actual Honda viewport separately from video dimensions. |
| S06 | VERIFY | P08, P11 | Compact voice UI, Arabic/Jordanian and English speech, direct commands, optional Nano readiness, download/retry and fallback. Test confirmations, cancellation, ambiguous names, supported multi-step actions, audio focus and interruptions. Verify screen-off and locked behavior separately. |
| S07 | VERIFY | P05, P10 | Show live location and route data only from authorized providers. Offer an explicit shortcut when unavailable. Test saved places, EV charging search, destination confirmation, provider selection and actual guidance. |
| S08 | VERIFY | P03, P11 | Test ranked multilingual search, favorites, recents, install/removal, duplicate names, five-app switching, visible first frame and correct task identity. |
| S09 | VERIFY | P05, P07, P09 | Save confirmed pairs, swap panes, resize from 30/70 to 70/30 where supported, maximize and return. Check touch mapping and unsupported apps. |
| S10 | NEXT | P08, P10 | Validate real media metadata, art, seek support, play/pause, next/previous, player selection, ducking and resume after calls. Hide unsupported actions. |
| S11 | PLANNED | P08, P11 | Verify authorized call, contact and notification actions, explicit confirmation and privacy. Test Arabic and English UX, RTL text, large fonts, TalkBack and consistent dock placement. Document language policy alignment before editing localized resources. |

**0.5.0 exit** Record evidence for every row, candidate SHA, paired Host version, signing identity, checksum, known limitations and recovery procedure. Keep incomplete features open. Carry device results into S12–S17. Do not label candidate assembly as release acceptance.

## 1.0.0

**Build 2 of 2** covers S12–S17 and fixes from the first candidate. Run the comparative baseline on 0.5.0 early, then repeat acceptance on the final artifact.

| ID | Status | Joint phase | Work and evidence required |
| --- | --- | --- | --- |
| S12 | PLANNED | P12 | Test USB loss for 1 s, 30 s and 5 min, process death, reboot, low memory, calls and reversing. Restore eligible apps, pane ratio, route and playback without replaying sensitive commands. |
| S13 | PLANNED | P02, P04, P06, P07 | Profile latency, frame pacing, memory, CPU, heat and battery at equal quality. Separate Launcher timing from Host encoding, transport and display delays. |
| S14 | PLANNED | P09, P10, P11 | Validate vehicle profiles, language, themes, dock edges, startup, recovery, auto/manual/safe modes and versioned import/export with rollback. Distinguish requested, supported, applied and measured values. |
| S15 | PLANNED | P02 | Provide opt-in diagnostics, redacted export and failure reasons. Test that logs omit private messages, destinations, voice recordings, credentials and contact data. |
| S16 | PLANNED | P14 | Verify signed updates, package identity, checksums, dependency integrity, compatibility, migration and recovery. Test rejection of invalid updates. |
| S17 | PLANNED | P13, P14 | Compare against DriveDeck HSD 0.7.8 (413), resolve regressions, rerun affected tests and link the final evidence and release decision. |

## Build policy

1. Plan exactly two releases and two primary APK builds. No per-task APKs, intermediate release tags or routine duplicate builds. Reuse artifacts and Gradle caches. Prefer targeted unit tests, static analysis, design comparisons and document checks during development.
2. Before pushing code, inspect the current workflow triggers. Batch changes outside automatic APK triggers where feasible. Coordinate automatic PR, push and tag runs so one candidate is not built twice. Preserve mandatory checks. This schedule does not change repository automation.
3. Validate the same signed artifact intended for distribution where supported. Record run URL, SHA, artifact digest and test scope. Reuse that artifact for repeat tests.
4. A failed build or required correction may need another build. Record the failure, fix, reason and additional run separately. Never publish an unverified replacement to stay within budget.

## Acceptance and ownership

- Launcher owns UI, input handling within its viewport, command review, app selection, widgets and workspace state. Host owns USB, CarLife negotiation, encoding, transport and authorized projection. Pin both revisions for paired checks.
- Follow the [Honda e:NS1 investigation](HONDA_ENS1_FULLSCREEN_PLAN.md). Preserve OEM camera priority and phone security. A taller render alone does not prove full-screen allocation. Test on the 2023 Honda e:NS1 and Samsung SM-S948B when available.
- Suggested display matrix: 710×319, 800×480, 1024×600, 1280×720, 1920×720, 900×1400, 1080×1920 and measured vehicle viewport. Initial visual goals are within 1% for card dimensions, 1–2 px for reference positions and 10% for measured motion duration.
- Proposed performance targets: cold start under 2 s, home return under 300 ms, visible touch response under 100 ms, direct dispatch under 500 ms after recognition, eligible recovery under 5 s, under 1% dropped frames and 60 FPS where supported. These are targets, not observations.
- Repeat 30 cold and 30 warm starts, 100 each of launches, switches, splits, resizes and USB reconnects, 200 Arabic and 100 English commands, 50 navigation tasks, 30 interruptions, 50 screen-off/lock trials, 30 reverse/return cycles and an 8-hour soak. Run physical tests safely while stationary or with a dedicated tester.
- Use the [comparison protocol](../PARITY.md). Match phone, OS, receiver, cable, apps, DPI and resolution. Report different hosts separately. Publish sample counts, success rate, taps, mean, median, p95, worst case, failures and unavailable data. Claim superiority only for measured outcomes.

## Baseline audit and defect register

**2026-12-18 · S01 and S02 · source and local checks only.** [Baseline PR #46](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/46) at [87b1de7](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/87b1de73b9af40e7cfe643855a1c977d67091bc8) was still open. Compared the seven Profile SDK main files (manifest, AIDL, contract, session, bounds, catalog, now-playing) against [Host 165a214](https://github.com/hp8crn9vmd-code/DriveBridge/commit/165a2140edde19e3798fe51e23896f39483c2fca). All seven returned identical source text. This does not verify paired launch or receiver audio.

- Downloaded existing [Build 204](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/50361977344) artifact 17257010007, checked ZIP integrity and APK SHA-256 `18c51dfaf6bffb4cabdf51a8c9d22e3d609194c18070e73d4c679429acdec8b0`. Preserve the 87b1de7 source baseline. For comparison only, [Build 203](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/50359346095) had typed UI evidence on Android 15 at 710×319. Neither is a verified vehicle rollback. Revert the development commits in reverse order on a review branch for source rollback. Do not replace a signed installation with a debug APK.
- Target fixture: Samsung SM-S948B, previously reported API 37, Honda e:NS1 2023. No paired device available here. Current OS, actual viewport, lock behavior, microphone, timing and recovery measurements remain unverified. First paired run should capture 30 cold and 30 warm starts and the USB recovery matrix.
- Reviewed activity pause, stop and destroy paths, voice worker cleanup, workspace callback ownership, manifest permissions and direct build dependencies. The manifest requests network access/state, approximate location, package installation and microphone. Check denial and revocation on device. No new permissions or dependencies. Existing Agent alpha2, Prompt 1.0.0, Gradle verification metadata and GPL SDK attribution retained. Full duplicate-code, transitive license and runtime memory reviews remain open.
- Local verification at [cb983a4](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/cb983a422777f1fb7ff752f2d3fa42fceeb2a911) used JDK 21, Java 17 source/target and a small local runner implementing the assertion subset used by the tests. **19/19** methods passed across VoiceCommandTest (8), DashboardExamplesTest (1), VoiceTurnTest (3), VoiceWorkerTest (2), BoardGeometryTest (3), RestoreTimerTest (2). Repeated the two worker tests ten times. Parsed 16 Java sources including Android integration files. No Android type check, Gradle test run, APK assembly or hardware verification for these edits. Re-run these classes with the normal Gradle unit tests at integration.

| ID / priority | Reproduction or risk | Owner and change | Remaining verification |
| --- | --- | --- | --- |
| A01 / High | Tap through suggestions without Nano. Old nearby text parsed as UNKNOWN; travel-time and playlist actions were unsupported. | P11 · [14d0552](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/14d0552652016a2c38ad9b3e35775a6903c8541e) replaced all three with direct commands. | Real resource test failed on baseline and passed after edit. Verify Maps and active media on device. |
| A02 / High | Remove the map widget. Drawn streets could look like real navigation. | P10/P11 · same commit replaced synthetic roads with a neutral shortcut card. | Capture narrow and portrait cards, restore a real provider, verify touch bounds. Live maps remain S07. |
| A03 / Medium | Compare the old voice guide with the panel on a downloadable device. | P11 · corrected AICore request, retry and readiness documentation. | Test missing, downloading, offline and ready model paths. |
| A04 / High | Cancel or edit a route during readback, then deliver an old confirmation. | P11 · isolated one-use voice turns. | Local cancellation, replacement and duplicate confirmation passed. Check TTS and microphone on hardware. |
| A05 / Medium | Stall inference and submit repeated commands. A single-thread executor previously allowed an unbounded queue. | P04/P11 · [90643a2](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/90643a20c244b7e31f5c5ae283a3ac20a6f1f36c) separated model setup and bounded queued work to the latest request. | 1,000 obsolete submissions suppressed in the local fixture. Verify lifecycle and memory under rotation. |
| A06 / High | Cancel a restore and start another within the same Host session. Shared polling risked stale rescheduling. | P09/P12 · [cb983a4](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/cb983a422777f1fb7ff752f2d3fa42fceeb2a911) bound each callback to its own attempt. | Local expiry, session mismatch and replacement passed. Test stop/restart and real split recovery. |
| A07 / Medium | A late update notice could replace status after a restart. | P11 · [ab64e1b](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/ab64e1b68385e12d00c30f73285e5702aa52ed86) checks session, visibility and user preference. | Test rotation and disabling the check during lookup. |
| A08 / Medium | Old media reads could arrive after a command. | P08 · consume the latest read once and invalidate on command acknowledgement. | Verify actual player state after skip, pause and reconnect. |
| A09 / Medium | New Host intent could retain prior weather demand and pending restoration. | P04/P12 · cancel shared session work, skip canceled queued lookups and reject stale results. | Test permission revocation, restart and in-flight fetches. A request already on the network may finish. |

**S02.3 local verification** · [ab64e1b](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/ab64e1b68385e12d00c30f73285e5702aa52ed86) · JDK 21 with Java 17 source/target and the same lightweight runner. 35/35 methods passed including the prior 19, 5 session cases, 4 launch gate, 4 weather and 3 update schedule checks. Syntax parsed 25 Java files. Reviewed Activity wiring in source only. No Android compilation, process restart, actual Host callback or vehicle test. Roll back this batch by reverting this commit on a review branch.

**S05.2 and S06.1 · A10–A13** · [Regression cases and limitations](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/blob/8262f1e734de4e6564ae57d1499c23a0fa4419c5/docs/engineering/BOARD_REFERENCE.md#s052-and-s061-verification) · [Voice panel device cases](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/blob/8262f1e734de4e6564ae57d1499c23a0fa4419c5/docs/engineering/NANO_VOICE.md#s061-verification). Launcher 8262f1e734de4e6564ae57d1499c23a0fa4419c5 and unchanged Host reference 165a2140edde19e3798fe51e23896f39483c2fca. No CI run for this development push. The actual app and split transitions, large text, touch latency, microphone, TTS, Nano setup, lock behavior and paired operation remain open.

**S07.1 · A14–A16** · [Navigation provider review and evidence](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/blob/71ea0ccc1e67064a610493d7d046d7a19f02ca9f/docs/engineering/NAVIGATION.md) · Launcher 71ea0ccc1e67064a610493d7d046d7a19f02ca9f, unchanged Host reference 165a2140edde19e3798fe51e23896f39483c2fca. Home and Work are edited on the phone. Address lookup and driving directions are distinct. EV charging requests are searches. Review the actual provider, visible display and guidance at integration. Android type checking, resource linking, provider response and device behavior remain unverified.

**S08.1 · A17–A19** · [S08.1 catalog evidence](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/blob/1da4aaedb66a91617865675ec4525f6b1ca64e1e/docs/engineering/CATALOG.md) · Launcher 1da4aaedb66a91617865675ec4525f6b1ca64e1e, unchanged Host reference 165a2140edde19e3798fe51e23896f39483c2fca. Refreshes preserve favorite keys and remap selection by component. One grid filters the last five requests. Typed and spoken app search share an index. Duplicate names show package or component details. Local tests cover aliases, selection and delayed callbacks. Simulated package events do not establish Android delivery. Actual task identity, first frame and five-app switching remain open. No APK or development CI run.

**S09.1 · A20–A22** · [S09.1 split confirmation checks](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/blob/344a1034eb8c64f3eac1286e8e420035774af2e8/docs/engineering/SPLIT_SELECTION.md) · Launcher 344a1034eb8c64f3eac1286e8e420035774af2e8, unchanged Host reference 165a2140edde19e3798fe51e23896f39483c2fca. A requested ratio stays in memory until a visible matching pair is reported. The model suite covered 112 valid layouts and rejected a shifted second pane in each. No actual device resizes, input latency, Android type check or APK. S09 remains open.

**S09.2 · A23–A25** · [S09.2 pane controls](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/blob/ceea5a1f66e6e69d064f6345d7cf8a8a145599b4/docs/engineering/SPLIT_SELECTION.md#s092-pane-controls) · Launcher ceea5a1f66e6e69d064f6345d7cf8a8a145599b4, unchanged Host reference 165a2140edde19e3798fe51e23896f39483c2fca. Hold Split on a confirmed pair to resize, swap and reopen, or expand either app. Tap Split after expansion to request the original order and share. The current Host closes the second window on exit. App state and visible task identity require paired evidence. The 14 new Java tests and 11 simulated Host scenarios cover sequencing, refusal, missed replies and cancellation. No Android SDK compilation, APK or release. S09 remains in verification.

## Handoff log

**At the end of every work session** update the top cursor, the affected row and this log together. Link evidence in [Launcher #2](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/issues/2) and the applicable phase issue. Follow the joint evidence rules for material implementation changes. Keep a single NEXT or ACTIVE task. If blocked, record the dependency and next independent action. Check the live PR and tracker before continuing.

Use PLANNED, NEXT, ACTIVE, BLOCKED, VERIFY or ACCEPTED. Existing code may satisfy part of a planned row. Audit and reuse it before rewriting. ACCEPTED requires linked results against the stated criteria. Delivery status does not close a joint DB phase.

| Date | Item | Revision and evidence | Remaining work | Resume at |
| --- | --- | --- | --- | --- |
| 2026-12-18 | Planning | [Build 204](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/50361977344) on 87b1de7 · prior evidence only | Baseline inventory and device tests open | S01.1 |
| 2026-12-18 | S01.1–4, S02.1–2 | [Audit and defect register](#baseline-audit-and-defect-register) · [development head](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/cb983a422777f1fb7ff752f2d3fa42fceeb2a911) · 19 local checks passed | Android build deferred, physical tests and full dependency audit pending | S02.3 · stop/restart and late Host callbacks |
| 2026-12-18 | S02.3 | [ab64e1b](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/ab64e1b68385e12d00c30f73285e5702aa52ed86) · 35 local checks passed | Android lifecycle and device verification pending | S03.1 · reference crops and geometry |
| 2026-12-19 | S03, S04, S05.1 | [Dashboard measurements](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/blob/d1e3710c20056759012a4d930a173d438f0a5ea8/docs/engineering/BOARD_REFERENCE.md) · d1e3710 · 52 local methods passed | No new APK. Device rendering, video timing and insets unverified | S05.2 · viewport and touch verification |
| 2026-12-19 | S05.2, S06.1 | [8262f1e](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/8262f1e734de4e6564ae57d1499c23a0fa4419c5) · [68 Java checks and 3 synthetic hierarchy checks](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/blob/8262f1e734de4e6564ae57d1499c23a0fa4419c5/docs/engineering/BOARD_REFERENCE.md#s052-and-s061-verification) · 64 dock states, 480 layout cases and 1,000 simulated gestures | No APK or Android type check. Verify the visible dock and spoken routes at integration | S07.1 · provider selection, saved places and fallback |
| 2026-12-19 | S07.1 | [71ea0cc](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/71ea0ccc1e67064a610493d7d046d7a19f02ca9f) · [90 Java methods and 3 synthetic dock checks](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/blob/71ea0ccc1e67064a610493d7d046d7a19f02ca9f/docs/engineering/NAVIGATION.md) · 11 new navigation tests | No APK. Check selected app, widget loss, saved destinations, EV results and route start on device | S08.1 · app search and catalog refresh |
| 2026-12-19 | S08.1 | [1da4aae](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/1da4aaedb66a91617865675ec4525f6b1ca64e1e) · [129 Java methods and 3 synthetic dock checks](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/blob/1da4aaedb66a91617865675ec4525f6b1ca64e1e/docs/engineering/CATALOG.md) · 16 new catalog and voice tests | No APK. Test live package events, focus, spoken choices, first frame and correct task on the paired display | S09.1 · confirmed pairs and resize controls |
| 2026-12-19 | S09.1 | [344a103](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/344a1034eb8c64f3eac1286e8e420035774af2e8) · [S09.1 split confirmation checks](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/blob/344a1034eb8c64f3eac1286e8e420035774af2e8/docs/engineering/SPLIT_SELECTION.md) · 151 Java methods and 3 synthetic dock checks | No APK. Confirm real resize, touch, rejection and reconnect on the paired display | S09.2 · pane swap, maximize and return |
| 2026-12-19 | S09.2 | [ceea5a1](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/ceea5a1f66e6e69d064f6345d7cf8a8a145599b4) · [S09.2 pane controls](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/blob/ceea5a1f66e6e69d064f6345d7cf8a8a145599b4/docs/engineering/SPLIT_SELECTION.md#s092-pane-controls) · 214 Java tests, 11 simulated Host scenarios and 3 synthetic dock checks | No APK. Confirm task identity, 100 real resizes, 1,000 routed touches, recovery and OEM priority | S10.1 · media session capabilities and playback controls |
| YYYY-MM-DD | Sxx.y | Launcher SHA, Host SHA, test links and result | Blocker or missing evidence | Exact next action |
