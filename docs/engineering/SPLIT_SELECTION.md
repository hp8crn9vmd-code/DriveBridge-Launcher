# Split selection and confirmation

2026-12-19 · S09.1 · DB-P09 with DB-P05 and DB-P07 integration checks. Launcher source parent 1da4aaedb66a91617865675ec4525f6b1ca64e1e. Host reference 165a2140edde19e3798fe51e23896f39483c2fca. The shared SDK, permissions, signatures, package and Host are unchanged.

## Changes

- A20 · High. Selecting an initial pair, reconnect or resize wrote the new ratio before the Host confirmed it. The requested ratio now lives in a transient selection. Only an enabled, visible, targeted pair with the requested ratio and ordered components can commit it. Both apps must still be available and the layout ready. Rejection clears the resize request. Reset and interrupted lifecycle transitions discard the pending choice. Earlier reads cannot consume a later read ticket.
- A21 · High. A matching but hidden pair could become a saved pair. Hidden observations cannot save a new pair or extend its reconnect window. User pair choices and pane replacements are recorded after confirmation. Restoring a workspace or reconnecting does not reorder saved pairs. Existing saved keys and the five-minute reconnect policy remain intact.
- A22 · Medium. The size picker omitted 30/70 and 70/30. It now offers these endpoints, thirds, 40/60, 50/50 and 60/40. A current custom or older 25/75 through 75/25 share remains selectable. Existing records are preserved. Show fractional percentages where needed to distinguish 33% from 33.3%. The SDK can enforce minimum pane sizes, so the requested percentage does not measure actual pixels.

## Evidence and limits

Local JDK 21 with Java 17 source and target and a lightweight runner for the JUnit assertion subset. 151 selected Java methods passed, including seven new split tests. The selection tests cover every supported integer share from 250 through 750, reversed components, missing apps, disabled and hidden observations, restore intent and label uniqueness. The geometry test uses the unchanged SDK WorkspaceBounds model at 710×319, 1280×720, 900×1400 and 1920×720 with four edges and seven ratios. It checked 112 modeled layouts and rejected their 112 one-pixel second-pane offsets. A label collision was found and corrected. Syntax parsing covered 93 selected app Java files. Three synthetic dock checks passed.

The Android callback and preference paths were reviewed in source only. The tests do not measure actual Host rejection, physical visibility, task or display identity, resize latency, OEM interruption or touch routing. No Android SDK type check, APK or release. Revert this change on a review branch for rollback. No migration is required.

## Continue at S09.2

Audit the Host capabilities for pane swap, maximize and return. Keep unsupported actions unavailable. Confirm both task identities and preserve the last usable workspace on failure. At integration exercise 100 actual resizes, all edges, orientation changes, hidden panes, stop during resize, delayed callbacks, disabled activities, USB recovery and deliberate rejection. Route 1,000 input events to the expected panes with coordinates and separate display latency. Keep physical receiver and OEM camera checks open.
