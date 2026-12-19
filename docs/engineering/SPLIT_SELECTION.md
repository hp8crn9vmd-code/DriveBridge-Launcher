# Split selection and confirmation

2026-12-19 · S09.1 · DB-P09 with DB-P05 and DB-P07 integration checks. Launcher source parent 1da4aaedb66a91617865675ec4525f6b1ca64e1e. Host reference 165a2140edde19e3798fe51e23896f39483c2fca. The shared SDK, permissions, signatures, package and Host are unchanged.

## Changes

- A20 · High. Selecting an initial pair, reconnect or resize wrote the new ratio before the Host confirmed it. The requested ratio now lives in a transient selection. Only an enabled, visible, targeted pair with the requested ratio and ordered components can commit it. Both apps must still be available and the layout ready. Rejection clears the resize request. Reset and interrupted lifecycle transitions discard the pending choice. Earlier reads cannot consume a later read ticket.
- A21 · High. A matching but hidden pair could become a saved pair. Hidden observations cannot save a new pair or extend its reconnect window. User pair choices and pane replacements are recorded after confirmation. Restoring a workspace or reconnecting does not reorder saved pairs. Existing saved keys and the five-minute reconnect policy remain intact.
- A22 · Medium. The size picker omitted 30/70 and 70/30. It now offers these endpoints, thirds, 40/60, 50/50 and 60/40. A current custom or older 25/75 through 75/25 share remains selectable. Existing records are preserved. Show fractional percentages where needed to distinguish 33% from 33.3%. The SDK can enforce minimum pane sizes, so the requested percentage does not measure actual pixels.

## Evidence and limits

Local JDK 21 with Java 17 source and target and a lightweight runner for the JUnit assertion subset. 151 selected Java methods passed, including seven new split tests. The selection tests cover every supported integer share from 250 through 750, reversed components, missing apps, disabled and hidden observations, restore intent and label uniqueness. The geometry test uses the unchanged SDK WorkspaceBounds model at 710×319, 1280×720, 900×1400 and 1920×720 with four edges and seven ratios. It checked 112 modeled layouts and rejected their 112 one-pixel second-pane offsets. A label collision was found and corrected. Syntax parsing covered 93 selected app Java files. Three synthetic dock checks passed.

The Android callback and preference paths were reviewed in source only. The tests do not measure actual Host rejection, physical visibility, task or display identity, resize latency, OEM interruption or touch routing. No Android SDK type check, APK or release. Revert this change on a review branch for rollback. No migration is required.

## S09.2 pane controls

2026-12-19 · DB-P09 with DB-P05, DB-P07 and DB-P11 · Launcher parent [344a103](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/commit/344a1034eb8c64f3eac1286e8e420035774af2e8) · Host reference [165a214](https://github.com/hp8crn9vmd-code/DriveBridge/commit/165a2140edde19e3798fe51e23896f39483c2fca). The Host and shared SDK are unchanged.

### Driver interaction

Hold the existing Split control on a confirmed pair. The Launcher exposes its surface before showing a dialog. Choose a new size, swap the two apps, or expand either named app. The review describes which windows will close or reopen. Cancel returns to the previous view while the selection still belongs to the same session and layout. A short tap on a visible split still exits it. A tap on a covered split reveals it.

| Choice | Requests and expected result |
| --- | --- |
| Resize | Request the new share without launching either app. Save only after visible confirmation. |
| Swap and reopen | Release the second window. Reopen the pair in reverse order with the divider at the original share. |
| Expand first | Exit split and retain the first window without a new launch request. |
| Expand second | Release the second window. Reopen its app in the first position, wait for the component there and then exit split. |
| Return | Tap Split once after expansion to request the original order and share. Reuse an already matching first component. Hold to choose another pair. |

Expansion uses the Host workspace available to Launcher. It keeps the dock and does not change the OEM allocation. The optional music column can be restored without clearing the return action. The return selection is held in memory for this connection and is discarded on a new connection, a different single app, an uninstall or a confirmed pair. It does not guarantee recovery after process death.

### Findings and controls

- A23 · High. [Host launch and split handling](https://github.com/hp8crn9vmd-code/DriveBridge/blob/165a2140edde19e3798fe51e23896f39483c2fca/android/app/src/main/java/com/headswap/desk/desktop/AndroidDesktopActivity.kt#L742-L836) rejects a package in the opposite pane and closes the second app on exit. API v1 exposes no atomic task swap. Require the current ordered components and divider before release. Await a disabled split with empty component fields, then observe the enabled layout and first component before opening the second app. The Host omits component identities in single mode. A disabled split proves neither single-task identity nor continuity of a route or player.
- A24 · High. Late callbacks and queued launches can outlive a choice. Each step owns a distinct ticket. A queued launch checks ownership and its deadline on the worker before the Binder call. A call already sent cannot be withdrawn. Pause, stop and session replacement invalidate pending work. [Shared status throttling](https://github.com/hp8crn9vmd-code/DriveBridge/blob/165a2140edde19e3798fe51e23896f39483c2fca/android/app/src/main/java/com/headswap/desk/component/PanelLaunchSession.kt#L118-L152) requires pacing. Poll at 650 ms with a five-second source check and a 20-second limit per later stage. Retries are limited to enabling the layout. The visible pair check from S09.1 remains the sole path to saving a new pair.
- A25 · Medium. App windows can cover the controls. Expose the Launcher before opening the picker, retain one dock, and change the Split accessibility label when return is available. An unverified source stays covered without an exit request. A declined release triggers a fresh check of the prior pair. After a later failure, return Home and offer the previous pair again once the reset is confirmed and both apps are available. Never silently relaunch the old pair on rejection.

### Checks and limits

- Local JDK 21, Java 17 source and target, lightweight JUnit assertion runner. 214 selected test methods passed, including 14 new methods in [PaneTransitionTest](../../app/src/test/java/com/drivebridge/launcher/core/PaneTransitionTest.java). These cover all 501 integer shares, source mismatch, placement order, same-package conflicts, dropped or repeated replies, cancellation, expiry and launch suppression. The expanded selection had 200 methods before these additions.
- A temporary JVM harness exercised the actual PaneRunner, HostLink, worker queue and ProfileContract with stand-ins for the Android clock, callbacks, framework objects and ProfileSession. Eleven scenarios passed. These were swap, both expansions, return from each pane, wrong ratio, missing visibility, release rejection, missing layout reply, cancellation before release and a cancelled launch queued behind another call. This simulated the request sequence only.
- Parsed 120 selected app Java files. The 269 string keys were unique and all 10 additions were referenced. Three synthetic single-dock checks passed. No Android SDK compilation, paired runtime, APK or release. Rollback by reverting the S09.2 commit on a review branch. No storage migration.

### Integration gate

At the combined build, confirm the Host and Launcher revisions, actual task and display IDs, first frames, input routing and recovery. Test 100 resizes, all edges and orientations, 1,000 coordinate-checked input events, swapped and expanded apps, cancellation, changed packages, slow or rejected requests, pause, USB loss and reconnect. Measure application state and display latency separately. Keep the Honda viewport, OEM camera priority and DriveDeck comparison open. Continue at S10.1 with the media capability audit.
