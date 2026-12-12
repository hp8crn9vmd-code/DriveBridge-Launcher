# DriveBridge Launcher v0.2.3 — release candidate

DB-P14 preparation based on main `6dd309f8c7c22954371416170f3ff9d7257daf00` (PR #43; baseline Build run 48944978222).

## Changes since v0.2.2
- DB-P09: workspace modes, saved pairs, custom workspace records and improved split resizing.
- DB-P10: widget editing, live previews, presets, finer grid sizing, connectivity and phone-consented native widget prototype.
- DB-P11: accessibility and reduced motion, first-run setup, Dark/Night themes and daily update notice.
- DB-P12: short reconnect and workspace restore messages distinguish reopening tasks from restoring app content.
- Bounded host/catalog/icon work and session lifecycle improvements.

## Release gates
Version code 6, version name 0.2.3; package and existing signing identity unchanged. Candidate CI builds and tests, checks prior APK SHA-256 and certificate continuity, rejects debug signing and debuggable APKs, and produces matching source ZIP, license, notices and hashes. No automatic publication. Security review and candidate evidence remain required before release.

Under owner exception EV-234, emulator/paired integration, device, physical vehicle and competitive testing are deferred. This build is not runtime-verified. No claims of performance, compatibility, Honda full-screen or competitive superiority. Native widget runtime and app-internal state restoration are not verified. v0.2.2 remains the rollback reference (Android may require uninstall before downgrade; settings may be lost).

No OBD or host/SDK changes in this release preparation. No phase closed.
