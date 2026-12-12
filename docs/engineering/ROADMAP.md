# Engineering roadmap — DriveBridge-Launcher

Active joint program DB-P01–DB-P14. The [canonical master plan](https://github.com/hp8crn9vmd-code/DriveBridge/blob/main/docs/engineering/MASTER_PLAN.md) and phase issues govern all development. [Host master tracker](https://github.com/hp8crn9vmd-code/DriveBridge/issues/2) · [Launcher master tracker](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/issues/2).

| ID | Phase | Tracking issue | Status snapshot (2026-12-11) |
|---|---|---|---|
| DB-P01 | Verified Baseline | [DriveBridge #3](https://github.com/hp8crn9vmd-code/DriveBridge/issues/3) | DONE (2026-12-11): emulator-verified joint baseline on main, host 12663f0 and Launcher 5207f3f (EV-168, EV-169). Distribution source and notice obligations moved to DB-P14 by owner decision |
| DB-P02 | Diagnostics & Benchmark | [DriveBridge #4](https://github.com/hp8crn9vmd-code/DriveBridge/issues/4) | IN_PROGRESS — off-by-default telemetry, opt-in local export and measurement tooling on the host (EV-170 to EV-175); comparative performance acceptance open |
| DB-P03 | Application Manager | [DriveBridge #5](https://github.com/hp8crn9vmd-code/DriveBridge/issues/5) | IN_PROGRESS — host-only work, EV-176 to EV-185; shared SDK unchanged; device runs open |
| DB-P04 | Memory & Resources | [DriveBridge #6](https://github.com/hp8crn9vmd-code/DriveBridge/issues/6) | Planned |
| DB-P05 | Display & Compatibility | [DriveBridge #7](https://github.com/hp8crn9vmd-code/DriveBridge/issues/7) | Partial historical evidence; new scope planned |
| DB-P06 | Video Performance | [DriveBridge #8](https://github.com/hp8crn9vmd-code/DriveBridge/issues/8) | Baseline only |
| DB-P07 | Input Performance | [DriveBridge #9](https://github.com/hp8crn9vmd-code/DriveBridge/issues/9) | Partial emulator evidence |
| DB-P08 | Audio & Calls | [DriveBridge #10](https://github.com/hp8crn9vmd-code/DriveBridge/issues/10) | Planned; non-silent validation pending |
| DB-P09 | Smart Workspace | [DriveBridge-Launcher #3](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/issues/3) | IN_PROGRESS — [preflight](DB-P09_SMART_WORKSPACE_PREFLIGHT.md); geometry matrix of edges, orientations, scales and 101 ratios (PR #20, `1e16e32`, unit evidence); saved app pairs (PR #21, `5cbfa00`); named mode model with Custom Workspace not implemented (PR #22, `45c93b7`); interim acceptance review (EV-216); catalog accessibility review with the non-touch slider defect fixed (EV-217); delegated decisions, 48 dp divider band and in-place split resize (EV-218); Custom Workspace save and observed restore (EV-219); unit and build evidence only; open: paired runtime deferred to the release-candidate batch |
| DB-P10 | Advanced Widgets | [DriveBridge-Launcher #4](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/issues/4) | IN_PROGRESS — [preflight](DB-P10_ADVANCED_WIDGETS_PREFLIGHT.md); inventory: versioned layout, drag/drop, undo/reset/cancel/save present (standalone runtime, DB-P01); car-screen editing behind a stated-parked confirmation and a phone editor (unit and build evidence; driving state unknown); editor preview shows live widget content; named layout presets; phone network class and validation in the connectivity widget (unit and build evidence); AppWidget hosting study and prototype with phone-only consent (click placement to verify at runtime); finer resize with 1–3 column spans and `v6` migration (unit and build evidence); interim acceptance review (all criteria at code level only); gaps: optional performance widget (needs measurements), runtime validation |
| DB-P11 | Premium UX | [DriveBridge-Launcher #5](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/issues/5) | IN_PROGRESS — [preflight](DB-P11_PREMIUM_UX_PREFLIGHT.md); inventory: glass-inspired dark palette, four-edge dock, six favorites, 12-hour default and numeric date present; accessibility, state and duplicate audit with 48 dp targets and a palette contrast test (unit and build evidence); reduced motion on by default while driving state is unknown (unit and build evidence); first-run checklist on the phone (unit and build evidence); Dark and Night themes with a contrast test for every palette (unit and build evidence); daily update metadata check announced once per version, with no automatic install (unit and build evidence); gaps: runtime visual tests |
| DB-P12 | Power & Recovery | [DriveBridge #11](https://github.com/hp8crn9vmd-code/DriveBridge/issues/11) | IN_PROGRESS — host [preflight](https://github.com/hp8crn9vmd-code/DriveBridge/blob/main/docs/engineering/DB-P12_POWER_RECOVERY_PREFLIGHT.md) (EV-237); launcher continuity records reviewed: short-reconnect resume stays fresh for 5 min, saved pairs and workspaces are user-owned, and restores now say that windows were reopened and app content comes from each app (unit and build evidence); runtime deferred (EV-234) |
| DB-P13 | Competitive Testing | [DriveBridge #12](https://github.com/hp8crn9vmd-code/DriveBridge/issues/12) | Planned |
| DB-P14 | Stable Release | [DriveBridge #13](https://github.com/hp8crn9vmd-code/DriveBridge/issues/13) | Planned |

Read [Governance](GOVERNANCE.md), [canonical evidence ledger](https://github.com/hp8crn9vmd-code/DriveBridge/blob/main/docs/engineering/EVIDENCE.md), and the issue for the next task. This table is a dated snapshot; issues hold live status. DB-P01 is DONE (EV-169); no other phase is accepted. DB-P03 is in progress on the host, and the Launcher has no DB-P03 code change.

Launcher owns the user experience, dock, workspace, widgets, profiles and editor. Host and Launcher share exact versioned SDK and paired verification. Do not duplicate host resource/transport logic.

## Launcher competitive improvement workstream

[Owner-approved Launcher v0.3.0 competitive plan](LAUNCHER_COMPETITIVE_PLAN.md) — ordered implementation under DB-P01–DB-P14. OBD deferred. No competitive superiority claim or phase closure.

## Honda e:NS1 display investigation

[Honda e:NS1 CarLife full-screen investigation and implementation plan](HONDA_ENS1_FULLSCREEN_PLAN.md) — critical DB-P05 sub-workstream, phone-side negotiation and native portrait first; physical receiver allocation and OEM priority must be verified. HF01–HF10; status PLANNED. Host owns protocol and encoding; Launcher owns layout. No OBD or firmware changes.
