# DriveBridge Launcher | Two-release delivery plan

[Resume here](#resume-here) · [0.5.0](#050) · [1.0.0](#100) · [Build policy](#build-policy) · [Handoff log](#handoff-log) · [Live tracker](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/issues/2)

This is the Launcher delivery schedule for the [joint engineering program](https://github.com/hp8crn9vmd-code/DriveBridge/blob/main/docs/engineering/MASTER_PLAN.md). It groups all 17 work items into two releases. It supersedes earlier intermediate Launcher release targets, including the v0.3.0 schedule. Retain the [competitive work packages](LAUNCHER_COMPETITIVE_PLAN.md), [roadmap](ROADMAP.md), [governance](GOVERNANCE.md) and existing DB-P01–DB-P14 acceptance gates. S numbers below identify delivery tasks, not new DB phases.

## Resume here

| Field | Current position |
| --- | --- |
| Updated | 2026-12-18 |
| Target | 0.5.0 · S01 · baseline audit · **NEXT** |
| Last engineering work | DB-P11 · automatic AICore download request on opening the voice panel |
| Source to inspect | [Draft PR #46](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/46) · `feature/workspace-pair-picker` · [87b1de7](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/87b1de73b9af40e7cfe643855a1c977d67091bc8). Check the live head before editing. Do not assume main contains this code. |
| Last verified build | [Build 204](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/50361977344) passed unit tests and debug assembly. This is a CI run number, not a released version. |
| Earlier UI evidence | [Android 15 emulator, Build 203](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/50360384643) covered typed Arabic, cancellation and Maps handoff. Active guidance and spoken commands were not demonstrated. |
| Open checks | Physical Nano download and inference, microphone and readback, screen off vs locked, paired Host, USB recovery, OEM camera priority, real display area and comparison with DriveDeck 413. |
| Planned APK builds used | 0 of 2 under this plan. Existing Build 204 predates the plan. Neither target has shipped. |

- [ ] **Next action — S01.1** Compare the current PR head with the baseline above. Record Launcher and matching Host SHAs, SDK compatibility, Android version, display size, available APK checksum and latest CI outcome in the handoff log. Reuse Build 204 for baseline checks. Do not trigger a full build for this inventory.
- [ ] **S01.2** Audit lifecycle, permissions, dependencies, licenses, resource ownership, duplicate code and unsupported controls. Record defect, severity, reproduction, owner and regression test for each finding.
- [ ] **S01.3** Verify three known gaps first. Check dashboard suggestions against executable actions, distinguish map artwork from live provider data, and reconcile the old voice guide with the new download request. A request is not proof of a completed download.
- [ ] **S01.4** Establish cold/warm timing and recovery baselines or record why unavailable. Identify a tested rollback artifact. Link results and move the cursor to S02 when audit criteria are met.

## 0.5.0

**Build 1 of 2** covers S01–S11. Batch source changes and focused tests first. Use the resulting candidate for device checks. Keep unresolved acceptance items visible.

| ID | Status | Joint phase | Work and evidence required |
| --- | --- | --- | --- |
| S01 | NEXT | P01, P02, P11 | Complete the baseline checklist above, attach the defect register and preserve rollback instructions. |
| S02 | PLANNED | P03, P04, P12 | Extract session, voice and workspace responsibilities incrementally. Test cancellation, stale callbacks, restart and bounded resource use. |
| S03 | PLANNED | P11 | Pin CarLife reference images and video. Compare card geometry, typography, backgrounds, day/night contrast and status indicators using overlays at 710×319. Mask dynamic content and report deviations. |
| S04 | PLANNED | P07, P11 | Reproduce the five-icon rail, bottom to top: apps, phone, music, navigation, voice. Check folds, press feedback, active state, swipe tracking, reduced motion and touch targets against video. Preserve the configurable regular dock. |
| S05 | PLANNED | P05, P07 | Test landscape, portrait, partial and ultrawide surfaces, DPI changes, insets and touch alignment. Measure the actual Honda viewport separately from video dimensions. |
| S06 | PLANNED | P08, P11 | Compact voice UI, Arabic/Jordanian and English speech, direct commands, optional Nano readiness, download/retry and fallback. Test confirmations, cancellation, ambiguous names, supported multi-step actions, audio focus and interruptions. Verify screen-off and locked behavior separately. |
| S07 | PLANNED | P05, P10 | Show live location and route data only from authorized providers. Offer an explicit shortcut when unavailable. Test saved places, EV charging search, destination confirmation, provider selection and actual guidance. |
| S08 | PLANNED | P03 | Test ranked multilingual search, favorites, recents, install/removal, duplicate names, five-app switching, visible first frame and correct task identity. |
| S09 | PLANNED | P05, P07, P09 | Save confirmed pairs, swap panes, resize from 30/70 to 70/30 where supported, maximize and return. Check touch mapping and unsupported apps. |
| S10 | PLANNED | P08, P10 | Validate real media metadata, art, seek support, play/pause, next/previous, player selection, ducking and resume after calls. Hide unsupported actions. |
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

## Handoff log

**At the end of every work session** update the top cursor, the affected row and this log together. Link evidence in [Launcher #2](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/issues/2) and the applicable phase issue. Follow the joint evidence rules for material implementation changes. Keep a single NEXT or ACTIVE task. If blocked, record the dependency and next independent action. Check the live PR and tracker before continuing.

Use PLANNED, NEXT, ACTIVE, BLOCKED, VERIFY or ACCEPTED. Existing code may satisfy part of a planned row. Audit and reuse it before rewriting. ACCEPTED requires linked results against the stated criteria. Delivery status does not close a joint DB phase.

| Date | Item | Revision and evidence | Remaining work | Resume at |
| --- | --- | --- | --- | --- |
| 2026-12-18 | Planning | [Build 204](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/50361977344) on 87b1de7 · prior evidence only | Baseline inventory and device tests open | S01.1 |
| YYYY-MM-DD | Sxx.y | Launcher SHA, Host SHA, test links and result | Blocker or missing evidence | Exact next action |
