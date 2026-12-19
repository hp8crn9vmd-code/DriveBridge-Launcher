# Navigation and saved places

2026-12-19 · S07.1 · DB-P05, DB-P10 and DB-P11 · Launcher development baseline 8262f1e734de4e6564ae57d1499c23a0fa4419c5. Reference Host 165a2140edde19e3798fe51e23896f39483c2fca. No changes to the Host, shared SDK, app ID, signing, permissions or dependency set.

## Driver controls

- In phone settings choose the navigation app, then use **Places and charging** to set, edit or remove Home and Work. The list only shows whether each address is set. The address field allows up to 160 UTF-16 units on one line. The two entries use the launcher's private preferences with application backup disabled. There is no extra address encryption or address history.
- On the car dashboard tap the house or briefcase on the map shortcut card to review the selected address. The star still opens the app favorites. Workspaces remains in Options.
- Hold the navigation arrow or open **Options → Places and charging** for Home, Work and EV charging. This also works when the map area contains a real widget or the card is too narrow for three keys. Hold the navigation card in Widgets for the same menu.
- Voice or text examples include “Navigate home”, “Take me to work”, “Navigate to Garden Street” and “Find a charger”. “Go home” still returns to the launcher. The parser also recognizes Jordanian Arabic. Tests contain bilingual input fixtures. A model suggestion cannot substitute a saved value for a literal address.
- Review the address and app before confirming. Spoken review can read an address aloud to passengers. Tap Cancel or edit the command to discard it. Place edits are phone-only. Changing the configured app or a saved place closes the pending review.

## Provider behavior

| Request | Behavior |
| --- | --- |
| Tap navigation | Opens the selected launchable component. An unset or removed selection opens Settings. Auto-open skips missing components. |
| Navigate or select a saved place | Google Maps receives a driving directions request after confirmation. Another configured map app receives a geographic address lookup after **Show**. Start guidance in that app. |
| Nearby or EV search | Searches the configured provider with a geographic query. Results, distance, charger compatibility and availability depend on the provider. No station is automatically selected. |
| No configured app | Address and place queries use Google Maps when installed. A removed configured component never silently falls back. Explicitly naming Google Maps for a search targets that package. |
| App-specific search | Requires an exact unique app label and a public search handler in that package. |
| Missing widget | The dashboard offers shortcuts. Only Android-bound widgets with matching ID, component and user profile are eligible. The selected package's first eligible widget supplies its own content. It may be a shortcut widget. No synthetic route or location is drawn. |

The plan holds the provider component, action type and exact reviewed text. The launcher rechecks the current plan and the package-specific exported intent handler before handoff. A Host launch request contains the catalog component. Acceptance only queues a launch. Android may reject the target display or the provider may show a search screen. No route-start, location or ETA acknowledgement exists. Split routing remains unavailable.

References include the Android [map intent format](https://developer.android.com/guide/components/intents-common#Maps) and [Google Maps navigation intents](https://developer.android.com/guide/components/google-maps-intents).

## Evidence and remaining checks

| Finding | Correction | Evidence |
| --- | --- | --- |
| A14 · High · Choosing another provider still sent all voice routes to Google Maps. | S07.1 uses a provider-specific review and rejects missing or changed targets. | NavigationPlanTest covers app selection, fallback, aliases, changed addresses, encoding and query separation. |
| A15 · High · A missing or rebound provider could displace the dashboard shortcut. | Verify the consented component and ID, current profile and listening state. Skip revoked bindings. | The exact widget identity predicate was tested locally. Provider disappearance and rebind still need Android. |
| A16 · Medium · The map shortcut buttons opened a map and Workspaces despite the reference Home and Work controls. | Use Home and Work with phone-only setup and explicit review. Preserve map access on the card, Workspaces in Options and app favorites on the star. | Resource and source inspection only. Verify real taps and labels. |

Local checks used JDK 21 with Java 17 source and target and a lightweight runner for the JUnit assertion subset. 90/90 Java methods passed including 11 new navigation tests and the existing catalog, widget and auto-launch suites. 66 selected Java files passed syntax parsing. All 14 new strings were referenced and the three menu vectors parsed as XML. Three synthetic dock hierarchy tests passed. No Android SDK type check, resource linking, APK, connected display or vehicle test. Revert the S07.1 commit on a review branch for source rollback. No release was created.

At integration, use disposable test addresses. Keep personal coordinates, voice transcripts, UI dumps and screenshots containing addresses out of public evidence.

1. Save, edit, remove and restart. Verify Home and Work stay independent. Test cancel, denied speech permission, lost audio focus, long mixed-direction text and changing the selection during review.
2. Verify both reference sizes and portrait with and without a widget. Revoke or remove the provider. Check the shortcut, rebind, rotate and confirm normal widget panning.
3. Test Google Maps, another geographic handler, no handler, an uninstalled selection and a second activity with the same label. Compare the actual recipient and destination against the review.
4. Search for charging. Confirm no automatic route. Measure the real provider response separately from Host acceptance. Interrupt between approval and Host acknowledgement, reconnect and verify no stale address is handed off.
5. Record only anonymized outcomes for 50 navigation tasks, including correct display, visible destination, active guidance, cancellation and failures. Preserve OEM priority and test while stationary.
