# DB-P10 Advanced Widgets — preflight

Status: IN_PROGRESS (2026-12-12). Tracking: [DriveBridge-Launcher #4](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/issues/4). Plan: [MASTER_PLAN](https://github.com/hp8crn9vmd-code/DriveBridge/blob/main/docs/engineering/MASTER_PLAN.md) section 10 ("Workspace Editor").

## Scope (issue #4, plan section 10)

Widgets:
- Real clock/date, navigation, music, weather, phone, favorites, voice entry, connectivity, and optional performance widgets.
- Investigate native Android AppWidget hosting, with permissions and provider support.
- No placeholder or fake widgets.

Editor:
- Versioned saved layouts, real preview, grid alignment and collision avoidance.
- Add/remove, drag/drop, resize, undo, reset, cancel/save, and multiple presets or profiles.

Editing and entertainment video only in safe stationary contexts. Unknown driving state must not be treated as verified parked.

Acceptance (issue #4):
- Real provider data and permissions; no fake widgets.
- Gesture, persistence and responsive layout tests.
- Editing only in a safe context.
- Exact commits, runs, results and limitations recorded.

The owner deferred emulator runs to the release-candidate batch (2026-12-11). Steps here are unit and build evidence until then.

## Inventory on main f5cc22b (not completion)

| Plan item | Present | Gap |
| --- | --- | --- |
| Versioned saved layouts | `WidgetLayout` v5 with v1–v4 migration, bounded decode, defaults | One layout only |
| Real preview | The editor preview arranges tiles with the live grid plan | Tiles show names, not widget content (addressed in step 2) |
| Grid alignment and collision avoidance | A one- or two-column flow from `cells()`; overlap is impossible by construction | Not free-form placement (the plan says free-form is not proven) |
| Add/remove | Visibility toggles for the eight kinds; the last visible widget cannot be hidden | No instances beyond the fixed set |
| Drag/drop | Identity-based drop with a revision token (`WidgetEditHistory.drop`). Runtime verified on standalone API 36 (DB-P01 harness, run 47898745929) | Projected touch not verified |
| Resize | Compact/wide toggle | No size other than one or two columns |
| Undo, reset, cancel/save | Present. The draft never mutates the saved layout; verified in the DB-P01 harness | — |
| Presets/profiles | None | Missing (addressed in step 3) |
| Clock/date | Real system time (`ClockText`) | — |
| Navigation | Shortcut to the chosen navigation app | No route data. None is available without a navigation-provider API, so not claimed |
| Music | Host now-playing with media commands (`MusicWidget`) | — |
| Weather | Open-Meteo with coarse, rounded location, after permission | Network failure shows "unavailable" |
| Phone, voice | Shortcuts to the chosen apps | No call state in the widget |
| Favorites | Six user-selected apps | — |
| Connectivity | Host connection state (`HostObservation`) | No phone network state (addressed in step 4) |
| Performance | None | Optional in the plan |
| Native AppWidget hosting | None | Investigation required (study and prototype in step 5) |
| Safe editing context | The editor opens from the home page at any time | **No driving-state source exists in the launcher or the shared SDK.** Editing is therefore not gated (addressed in step 1) |

## Steps

1. **Safe editing context.** Driving state is unknown, so it cannot be treated as parked. Proposed:
   - the car-screen editor opens only after an explicit "Vehicle is parked" confirmation each time, labelled as the driver's statement, not a verified state;
   - the phone settings screen offers the same editor without the car-screen gate.

   Any future verified source would replace the confirmation.

   **Done (EV-221).**
   - `core/EditingContext` decides from the surface and driving state:
     - the state is UNKNOWN today;
     - UNKNOWN on the car screen requires the driver's statement;
     - VERIFIED_PARKED and MOVING are reserved for a verified source and produce ALLOW and BLOCK;
     - the phone is always ALLOW.
   - The car-screen "Edit" asks every time, stating that DriveBridge cannot detect movement. Confirming opens the editor on the latest saved layout.
   - The phone settings screen gains "Home widgets → Edit".
     - It previews the last measured car-screen home width (`home_width_dp`; a width only, default 720 dp).
     - A save reaches the car screen through the existing preference listener.
   - Evidence: `EditingContextTest` (3 tests); local unit tests 199/0 and `assembleDebug`. The dialogs are UI code and are not unit-tested.
   - Limitation: the statement is the driver's, not a verified state. Entertainment video gating is outside the launcher's scope here.
2. **Real preview.** Preview tiles render a scaled snapshot of each widget's current content (clock, weather, music, favorites), not names.

   **Done (EV-222).** Each preview tile shows its widget's name and the content that widget shows now, read from the same view or source. No sample data is used.
   - Car-screen editor: clock and date; navigation, voice and phone app labels; the first two favorites and a count; weather line; track and artist, or music status; connection state.
   - Phone editor: time, chosen app labels and favorites. Weather, music and connection exist only while the car screen runs, so they show the name only.
   - `core/WidgetPreviewText` bounds the text to 48 characters and skips empty parts. Screen readers hear the name and the content.
   - Evidence: `WidgetPreviewTextTest` (4 tests); local unit tests 203/0 and `assembleDebug`.
   - Limitation: the preview is a text snapshot taken when the editor renders, not a scaled image.
3. **Presets.** A bounded, versioned set of named widget layouts with switching. Names come from a fixed list (for example Day, Night, Trip), so no free text is typed on the car screen.

   **Done (EV-223).** `core/WidgetPresets` holds four fixed names (Day, Night, Trip, Commute), the active name and each saved layout, in a versioned form (`v1`).
   - Corrupt lines, unknown names and layouts that do not round-trip are dropped.
   - The active layout stays in the existing `home_widget_layout`, so older code and the preference listener are unchanged.
   - An editor save writes the layout and the active preset together.
   - Switching keeps the current layout for the preset being left. A preset never saved starts as a copy of the current layout, never an empty or invented one.
   - A "Layout: <name>" pill sits beside "Edit" on the car-screen home and in the phone settings. Switching is a one-tap choice, not editing, so it has no parked gate.
   - Evidence: `WidgetPresetsTest` (4 tests); local unit tests 207/0 and `assembleDebug`.
   - Limitation: no automatic switching (for example by time of day). The dialogs are not unit-tested.
4. **Connectivity.** Add the phone's network class (none, Wi-Fi, cellular) and validation state through `ConnectivityManager`. No SSID, operator or address, per the telemetry rules.

   **Done (EV-224).** The connectivity widget adds a "Phone network" line: none; or Wi-Fi, mobile data, Ethernet or other, each with "internet verified" or "not verified".
   - `core/PhoneNetwork` classifies the default network's transport flags and Android's validation capability. It holds no SSID, operator, address or identifier.
   - The launcher registers a default-network callback on the main thread while started, and unregisters on stop. Stale callbacks are ignored by identity.
   - New normal permission: `ACCESS_NETWORK_STATE`, granted at install, with no runtime prompt.
   - The editor preview includes the line.
   - Evidence: `PhoneNetworkTest` (4 tests); local unit tests 211/0 and `assembleDebug`.
   - Limitations:
     - "Verified" is Android's validation of internet access, not a speed measurement.
     - The callback and the view are not unit-tested.
5. **AppWidget investigation.** Document `AppWidgetHost` binding (`BIND_APPWIDGET` consent through `ACTION_APPWIDGET_BIND`), provider sizing, update cost and projection constraints. Prototype only if feasible without fake widgets.

   **Study done (EV-225):** [DB-P10_APPWIDGET_HOSTING_STUDY.md](DB-P10_APPWIDGET_HOSTING_STUDY.md). It is feasible as a bounded prototype, with no private API, no new dangerous permission and no fake widgets.
   - Consent and configuration happen on the phone only.
   - The main risk is a widget click starting an activity on the owned display outside the host's pane placement. It must be verified at runtime.
   - Nothing was run.

   **Prototype built (EV-226).**
   - `core/NativeWidgets` is a versioned list of at most 4 bound widget IDs with their provider, plus a bounded height (72–240 dp from the provider minimum). Corrupt entries are dropped.
   - Phone (`settings/NativeWidgetFlow`, settings section "Android widgets"):
     - the picker lists real installed providers;
     - an ID is allocated, then bound, or the system `ACTION_APPWIDGET_BIND` consent is shown on the phone;
     - the provider's configuration activity runs if declared;
     - the ID is stored only after success and freed on cancel or failure;
     - removing a widget frees its ID.
   - Car screen:
     - an `AppWidgetHost` with the same host ID listens only while the launcher is started;
     - views come from `createView` (the system error view for a missing provider) and appear below the built-in grid, one full-width row each;
     - the provider is told its drawn size through `updateAppWidgetSize`;
     - phone changes arrive through the preference listener.
   - Evidence: `NativeWidgetsTest` (4 tests); local unit tests 215/0 and `assembleDebug`.
   - Limitations:
     - nothing has run on an emulator, so consent, rendering on the owned display and click placement (risk 1) are unverified;
     - a pending bind is lost if the phone activity is recreated mid-flow, leaving an unused allocated ID until the next removal;
     - native widgets are not part of presets or the editor.
6. **Resize beyond two columns.** Span sizes on a finer grid, with collision-free flow. After steps 1–3.
   - Status: implemented ([PR #35](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/35), merged as `b22da8f`, EV-227; unit and build evidence). Layout format `v6` stores a span per widget (1–3 columns or full row; `v5` wide maps to full row, compact to 1).
   - The grid has 1 column below 640 dp, 2 from 640 dp and 3 from 960 dp. Spans are clamped to the grid, so no cell overlaps or leaves the grid (tested across widths and span pairs).
   - The editor size button and the tile action cycle 1 → 2 → full row, skipping sizes the current width cannot show. Runtime on a receiver is part of the release-candidate batch.
7. **Optional performance widget.** Only measured values from the existing telemetry. Deferred until DB-P02/P12 measurements exist.
8. **Runtime** (gestures, persistence, responsive layouts and projected touch) in the release-candidate batch.
9. **Acceptance review.** Interim review below; the final review follows step 8.

## Interim acceptance review (2026-12-12, EV-228)

This is not a completion claim. DB-P10 stays IN_PROGRESS. Steps 1–6 have unit and build evidence only (launcher main `b22da8f`: 218 unit tests, 0 failures; `assembleDebug`). Per the owner decision, no emulator, device or vehicle run was made for them.

| Issue #4 criterion | Status | Evidence | Open |
| --- | --- | --- | --- |
| Real provider data and permissions; no fake widgets | Met at code level | Clock, music, weather, favorites, connection and phone network read real sources (steps 2 and 4). Native widgets come from installed providers with system consent (step 5). Navigation, phone and voice are shortcuts and claim no data | Native widget consent and rendering at runtime |
| Gesture, persistence and responsive layout tests | Partial | Persistence and responsive layout: `WidgetLayoutTest` (391,680 visibility, compact/wide and screen-width combinations; span clamping across widths), `WidgetPresetsTest`, `NativeWidgetsTest`. Drag/drop gestures: standalone API 36 run on an earlier main (DB-P01 harness) | Gestures and projected touch on the release candidate |
| Editing only in a safe context | Met with a stated limitation | `EditingContext`: car-screen editing needs the driver's "Vehicle is parked" statement each time; the phone editor is ungated (step 1) | No verified driving-state source exists. Unknown is never treated as verified parked |
| Commits, runs, results and limitations recorded | Met so far | Steps 1–6 above; host ledger EV-220 to EV-227 | — |

Plan items (section 10, "Workspace Editor"):

| Plan item | State |
| --- | --- |
| Versioned saved layouts | Present (`v6`, migration from `v1`–`v5`) |
| Real preview | Text snapshot of live content, not a scaled image (step 2) |
| Grid alignment and collision avoidance | Flow grid of 1–3 columns; overlap is impossible by construction and tested (step 6) |
| Add/remove | Visibility of the eight built-in kinds; up to 4 native widgets on the phone |
| Drag/drop | Present; runtime verified only on a standalone earlier main |
| Resize | 1, 2 or 3 columns or full row (step 6). Native widget height follows the provider minimum and is not user-resizable |
| Undo, reset, cancel/save | Present |
| Presets or profiles | Four fixed named presets (step 3) |
| Optional performance widget | Not built; waits for measurements (step 7) |
| Native AppWidget hosting | Prototype (step 5); click placement on the owned display is unverified |

Open items, in order:
1. The release-candidate runtime batch (step 8): editor gestures, projected touch, persistence across reconnect, layouts at 1–3 columns, and native widget consent, rendering and click placement.
2. Native widgets are outside presets and the editor; a pending phone bind can leak one allocated ID if the activity is recreated. Both are acceptable for the prototype and are listed for the final review.
3. The performance widget stays deferred until DB-P02 or DB-P12 telemetry provides measured values.
