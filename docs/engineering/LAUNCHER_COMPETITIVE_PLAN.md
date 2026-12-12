# DriveBridge Launcher — Competitive Improvement Plan (v0.3.0)

Owner-approved: 2026-12-11. Status: IN_PROGRESS. This Launcher-specific implementation sequence refines the existing [Master Engineering Plan DB-P01–DB-P14](https://github.com/hp8crn9vmd-code/DriveBridge/blob/main/docs/engineering/MASTER_PLAN.md); it does not replace it or close any phase. Follow [governance](GOVERNANCE.md), [roadmap](ROADMAP.md), and [master tracker](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/issues/2).

## Baseline and objective
- Official [v0.2.2](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/releases/tag/v0.2.2), build 5, source 84f4bd19bae5ae956d191a6d93f73a6e870a9ebd, APK 2,390,273 bytes. [Signed upgrade evidence](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48825787247).
- Reference: HSD 0.8.5 / DriveDeck-HSD 0.7.5 (392). Distinguish standalone DriveDeck from the HSD companion; do not assume feature equivalence.
- DriveDeck leads in product completeness; Launcher offers inspectable GPL-3.0 source, independent signing, public SDK architecture and documented tests. Comparative speed, resource efficiency and vehicle reliability are not established.
- Preserve established functionality, signatures, exact shared SDK and all safety/OEM boundaries. Do not copy proprietary implementation. OBD explicitly DEFERRED by owner, not a v0.3.0 requirement.

## Ordered work packages

| ID | Work | Priority | Canonical phase(s) | Acceptance |
| --- | --- | --- | --- | --- |
| L01 | Harden and separate existing engines | Critical | DB-P03/P09/P12 | Reviewed session/lifecycle and resource ownership, bounded work, stale callback rejection, regression and paired runtime evidence |
| L02 | Improve application manager | Critical | DB-P03 | Actual launch/placement/first-frame and five-app switching, preserved task identity, no unsupported process control |
| L03 | Improve widget engine and investigate native AppWidget support | Critical | DB-P10 | Real provider binding only where supported, permissions, lifecycle, drag/resize/save/cancel/undo, no fake widgets |
| L04 | Improve split-screen and app transitions | High | DB-P09/P05/P07 | B04/B05/B07/B15: confirmed geometry, identity and input; supported host capabilities only |
| L05 | Gemini and Gemini Live integration | High | DB-P03/P08/P11 | Treat Gemini as normal app; supported intents, consent, verified microphone/audio and screen-off behavior where permitted; no private APIs or security bypass |
| L06 | Phone and notifications | High | DB-P08/P11 | Authorized platform/host capabilities, interruption priority, preserved workspace, no fabricated call state |
| L07 | Settings and workspace import/export | High | DB-P10/P11 | Versioned bounded schema, validation, explicit import consent, round-trip and corrupted input tests; no sensitive data export |
| L08 | Responsiveness and resource efficiency | Critical | DB-P02/P04/P06/P07/P12 | Establish paired baseline first; PSS/RSS, CPU/GPU/energy where available, cold/warm, p50/p95/max, thermal/resource limits and equivalent UI quality |
| L09 | Controlled comparison with DriveDeck | Critical | DB-P13 | Same device/OS/receiver/resolution/tasks, repeat B01–B18 as applicable; publish sanitized evidence and tradeoffs, no unmeasured superiority claim |
| L10 | v0.3.0 release | Gate | DB-P14 | Review exact commits, paired regression, signed upgrade/identity/hash/source, applicable acceptance; physical road acceptance separate |

The order above is the owner-approved Launcher work sequence; DB-P02 measurement remains a prerequisite for optimization claims. Host-dependent changes require separate coordination and paired evidence; no DriveBridge production modifications are authorized in this Launcher work session. Maintain English-only repository content. Previously deferred endurance tests remain open; no new waiver is implied.

## L01 first implementation
Start with the existing HostLink session boundary. Session reference and generation currently reside in separate volatile fields; consolidate them into one immutable published snapshot, preserving single-worker ordering and explicit invalidation. Test detached, reattached, invalidated, closed and concurrent session snapshots; keep SDK unchanged. Do not claim Binder timeout/cancellation or whole-phase closure from this change. Follow with queue/backpressure and measured lifecycle audit, then split LauncherActivity responsibilities in focused steps. Compare existing test evidence and run paired regression before merging operational changes.

## Progress log
- L01 IN_PROGRESS: atomic SessionEpoch merged via [PR #13](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/13), merge 4f9ac7b36fa6dc8371a236aba03ff2c5853f365d; bounded FIFO merged via [PR #14](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/14), merge d9b4d0df18d5d603f332760e01023ac45f9124b4. Paired API36 emulator runs [48831729624](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48831729624) and [48834589285](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48834589285) passed required split/reconnect/catalog gates with exact SDK. Optional screenshot headers failed (seven each); diagnostic ownership reflection unavailable. Neither run is physical vehicle evidence.
- L01 timing merged via [PR #15](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/15), merge 5333ec884ecff95d8ff2cfbf6bc37c6869a8e393: monotonic queue delay and execution duration, fixed-size in-memory counters, separate rejection/exception counts, in-flight age and rate-limited local warnings. Thresholds 500 ms queue / 1000 ms execution are provisional diagnostic thresholds, not deadlines or measured performance guarantees. No automatic retry, hard timeout, cancellation, cross-session bypass or new Binder worker. Five deterministic unit tests added. CI passed; [paired API36 regression 48837585509](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48837585509) passed required split/reconnect/catalog gates (35+35 and 20 observations); six optional PNG header checks failed, diagnostic ownership reflection unavailable. No physical CarLife or actual timing baseline yet.
- L01 timing evidence merged via [PR #17](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/17), merge e353d7af96dd2d05c775ba1f88dd63103e352551: sparse debug-only numeric snapshots after first and every 16 completed calls and on invalidate/close; no command identity, payload, user data, release logging, automatic retry, timeout, or new worker. Snapshot is cumulative per HostLink instance, not an end-to-end latency distribution. [Paired API36 run 48847046342](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48847046342) passed required gates and captured 61 completed calls across three final instance snapshots, zero recorded rejection/exception, one slow wait and three slow executions. Max wait/execution (ms): initial split 1533/1748, reconnect 31/1468, catalog 12/689. Seven optional PNG header failures, diagnostic reflection ownership unavailable. No physical latency or hard Binder timeout claim.
- L01 bounded catalog scans merged via [PR #18](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/18), merge 77dfaf8b309fe645b37526c4e411b9d6850da937:
  - one active and one latest queued read-only catalog scan; queued scans are discarded on stop and the session result guard is preserved; the executor closes on destroy;
  - no mutation coalescing and no running scan cancellation guarantee;
  - three deterministic tests; build CI passed, local unit tests 158/0;
  - the paired runtime regression is deferred by the owner to the release-candidate emulator batch;
  - pre-existing and still open: package broadcasts do not trigger a catalog rescan.
- L01 icon loading ([PR #19](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/19)):
  - identity tickets for pending icon requests;
  - package broadcasts invalidate cached and pending entries;
  - worker admission is bounded to two workers and 64 waiting tasks, with rejected work never run on the caller.
  - Review fixes:
    - views orphaned by invalidation request the updated icon;
    - views rejected by the full queue keep an uncached generic icon and retry after 250 ms while still bound.
  - Local unit tests 160/0; the retry scheduling is UI code and is not unit-tested.
  - The paired runtime regression is deferred to the release-candidate batch.
  - No measured performance gain.
  - Merged as `3e682de`.
- L02–L10 PLANNED; OBD DEFERRED.

## Owner-requested OBD-II diagnostics prototype

This separate DB-P02 prototype covers manual, read-only SAE J1979 live data over a local ELM327 Wi-Fi socket. Open OBD-II diagnostics from Launcher settings on the phone while parked. Enter the adapter's private IPv4 address and TCP port, then connect. A single foreground session displays speed, engine speed, coolant temperature, and throttle position when the ECU advertises and returns them. The socket is bound to the matching Wi-Fi network and closes when the diagnostics screen stops. Missing, stale, and conflicting replies clear the affected values.

The implementation uses public Android APIs, published ELM327 serial commands, and standard OBD-II current-data identifiers. DriveDeck inspection established the separation between adapter communication and projection. The prototype contains no DriveDeck code, vehicle catalog, private bus commands, or service/reset operations on the ECU. Android 17 local network permission, hardware adapters, vehicle-specific metrics including Honda e:NS1, and car-screen integration require their own validation. OBD remains outside the v0.3.0 release gates.

Verify with `./gradlew testDebugUnitTest` and the **OBD-II Android smoke** workflow. The smoke fixture runs over the emulator Wi-Fi link and checks the settings entry, displayed values, missing data, background teardown, manual reconnect, and disconnect. The fixture evidence is scoped to the emulator.
