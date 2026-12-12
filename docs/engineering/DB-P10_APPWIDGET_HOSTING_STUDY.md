# DB-P10 — Native Android AppWidget hosting study

Status: study (2026-12-12). Tracking: [issue #4](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/issues/4). Plan section 10: "Investigate native Android AppWidget hosting with permissions and provider support; no placeholder fake widgets."

This is a desk study of the public Android API (`android.appwidget`, minSdk 33, targetSdk 37) against the launcher's architecture. Nothing here has been run. Items marked **verify** need a runtime check before any claim.

## How a third-party launcher hosts widgets

| Concern | Public API | Consequence for DriveBridge |
| --- | --- | --- |
| Host lifecycle | `AppWidgetHost(context, hostId)`; `startListening()` in `onStart`, `stopListening()` in `onStop` | Fits the launcher's existing start/stop session boundaries |
| Widget identity | `AppWidgetHost.allocateAppWidgetId()`; `deleteAppWidgetId()` on removal | IDs must be stored with the layout and freed when a widget is removed or the bind fails |
| Bind permission | `BIND_APPWIDGET` is a signature/privileged permission, not available to this app. `AppWidgetManager.bindAppWidgetIdIfAllowed()` returns false until the user consents through `ACTION_APPWIDGET_BIND` (system dialog, with an "always allow" option per provider) | Each first bind needs a system consent dialog. **Decision:** show it only from the phone settings screen, never on the car screen |
| Configuration | Providers that declare a `configure` activity must be started with `AppWidgetHost.startAppWidgetConfigureActivityForResult()` | Also phone-only. A cancelled configuration deletes the ID |
| Provider list | `AppWidgetManager.getInstalledProvidersForProfile()` returns `AppWidgetProviderInfo` with label, preview image or layout, minimum and target sizes, and resize modes | The picker uses real provider metadata only; no sample or placeholder widgets |
| Rendering | `AppWidgetHost.createView()` returns an `AppWidgetHostView` that inflates the provider's `RemoteViews` | Inflated with the car-display activity context, so resources match the car display's density. **Verify** on the owned display |
| Sizing | `AppWidgetHostView.updateAppWidgetSize(Bundle, List<SizeF>)` (API 31+) gives the provider the candidate sizes; responsive providers choose a layout | Needs mapping from the launcher's grid cell sizes (dp) to `SizeF` lists. Fits the one/two-column grid now; finer spans later (step 6) |
| Updates and cost | Providers update on their own schedule (`updatePeriodMillis` at least 30 min, or pushed updates). The host receives `RemoteViews` over Binder while listening | No polling by the launcher. Cost is the provider's. Stop listening when not started |
| Clicks | Widget clicks send the provider's `PendingIntent`s. The framework's default interaction handler is expected to use the view's display as the launch display (**verify**; this comes from reading the platform sources, not from a run) | Activities started from a widget should open on the car display. **Verify**, because the host owns placement on that display (panes, split, catalog), and an unmanaged launch may conflict with the host's task ownership |
| Removal and upgrades | `AppWidgetHost.onProviderChanged`, package removal broadcasts, and `AppWidgetHostView` error views for a missing provider | Show the system error view or remove the entry. Never substitute a fake view |

## Risks

1. **Placement conflict on the owned display (high).** The host places tasks through `launchInPane` and observes them. A widget click that starts an activity directly may bypass that. Mitigation to evaluate:
   - wrap clicks with a custom `RemoteViews.InteractionHandler`, if one is available to apps at the target SDK (**verify**), and route the resulting intent through the launcher's own `launch()`;
   - otherwise allow only widgets whose clicks open their own app, and observe the result.
2. **Driver distraction (medium).** Third-party content can update often. Native widgets would show on the home page only, and are added or configured from the phone only. Animated or video-like content is not possible in `RemoteViews` beyond simple flips (`AdapterViewFlipper`); still to be reviewed per provider.
3. **Consent friction (low).** A first bind needs the system dialog on the phone; afterwards "always allow" applies per provider.
4. **Persistence (low).** Widget IDs survive app updates but not data clears. A cleared host must drop stale IDs on load.

## Feasibility

Feasible as a bounded prototype, with no private API, no new dangerous permission and no fake widgets, provided risk 1 is verified at runtime. Proposed design, if approved:
1. **Model.** A versioned list of native widget entries (`appWidgetId`, provider component, span), separate from the built-in `WidgetLayout` kinds and bounded to a small number (for example 4).
2. **Phone flow.** Pick a provider from real metadata, allocate an ID, bind (or request consent), configure if declared, then store. On any failure, delete the ID.
3. **Car flow.** Host views in the home grid with size options from the cell size; start and stop listening with the session. Clicks are observed or routed per risk 1.
4. **Evidence.** Unit tests for the model, ID lifecycle and size mapping. Runtime in the release-candidate batch: binding consent, rendering on the owned display, click display and task ownership, provider removal.

Not in scope: widgets on the lock screen, widget stacks, or any widget that requires `BIND_APPWIDGET` without consent.

## Prototype (EV-226)

Built to the proposed design, steps 1–3. Step 4's runtime checks are open; see the preflight, step 5.
