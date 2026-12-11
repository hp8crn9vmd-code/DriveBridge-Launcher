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
- L01 IN_PROGRESS: baseline reviewed; initial session boundary refactor planned.
- L02–L10 PLANNED; OBD DEFERRED.
