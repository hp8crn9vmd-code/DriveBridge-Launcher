# Active priority: working Launcher beta first

Owner direction — 2026-12-10. This supersedes the execution order of the joint roadmap until the Launcher beta is accepted. Historical plans and evidence remain intact; safety, privacy, licensing and evidence requirements remain in force.

## Architecture
- DriveBridge Launcher owns the actual independent Android 17 ARM64 operating environment, its UI, applications, services, accounts and private persistent storage. The phone's original Android remains unchanged.
- DriveBridge is the separate car-connection engine (protocols, authentication, USB/Wi-Fi, video/audio/input transport, reconnect and OEM priority). Do not duplicate it inside the guest.
- Do not develop the car-connection engine or integrate the vehicle until Launcher passes its standalone working-beta gate. Work in another repository only when strictly necessary to unblock the Launcher runtime, not to expand DriveBridge.

## Sole active goal: Launcher working beta
- [ ] Import the verified Android 17 image and start the actual ARM64 guest.
- [ ] Complete normal Android setup and reach the interactive home screen from the Launcher icon.
- [ ] Install and launch real guest apps, with working touch and text input.
- [ ] Verify independent app/account/storage boundaries from the phone; use disposable test data.
- [ ] Verify app installation and private app data survive a clean shutdown and restart.
- [ ] Demonstrate repeatable usable operation without unexplained framework crashes; retain Android security protections.
- [ ] Produce a downloadable, installable ARM64 LAB APK with required image and clear setup instructions, satisfying distribution/license requirements.
- [ ] Verify the exact beta on the intended physical ARM64 Android phone and record evidence.

## Execution discipline
Finish the current necessary task before launching another long test. Avoid duplicate boot runs, cosmetic changes, new widgets, competitive benchmarking and unrelated optimization. Preserve prior evidence and use exact commits and real runtime results. Never count QMP acknowledgements, successful compilation, serial boot actions or frame changes alone as proof of a working home screen. Do not disable SELinux, watchdog or other guest security mechanisms. A lab APK that boots only to setup is not the accepted working beta.

## Starting evidence (not acceptance)
- Launcher direct-icon startup and ARM64 build: https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/actions/runs/48477992170
- Native ARM64 run 15 reached Restore apps and data but neither Skip attempt completed setup: https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48486206347
- No verified complete guest home, persisted app data or physical-phone runtime yet.

## Next phase (deferred)
Only after the Launcher standalone beta gate is met, resume DriveBridge as the external transport bridge and validate the real guest UI on the vehicle with OEM safety precedence. Do not treat this deferred phase as active work.
