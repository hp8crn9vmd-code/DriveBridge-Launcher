# DB-P11 Premium UX — preflight

Status: IN_PROGRESS (2026-12-12). Tracking: [DriveBridge-Launcher #5](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/issues/5). Plan: [MASTER_PLAN](https://github.com/hp8crn9vmd-code/DriveBridge/blob/main/docs/engineering/MASTER_PLAN.md) section 09 ("Launcher premium UX").

## Scope (issue #5, plan section 09)

Visual system:
- A minimal glass-inspired design with calm neutral colors, restrained animation, original app icons and legible type.
- Small visual icons with adequate touch targets.

Home and dock:
- A thin dock on any of four edges with six user-selected favorites.
- A compact 12-hour clock by default and a numeric date.
- A configurable layout with no duplicate controls or fake settings.

Behavior:
- Reduce movement while driving and in low-power or thermal conditions.
- A short guided setup on first connection; auto-start where supported afterwards.
- Clear loading, permission, unsupported and failure states.
- No intrusive overlays replacing standard app workflows.
- Safe, accessible settings; intuitive gestures; optional themes; a reduced-motion mode; automatic updates.

Acceptance (issue #5):
- Implementation reviewed against the canonical plan.
- Visual tests in portrait and landscape.
- UX tasks and accessibility.
- No duplicate controls or fake settings.
- Motion constrained when driving.
- Exact commits, runs, measured results and limitations recorded.

The owner deferred emulator runs to the release-candidate batch (2026-12-11). Visual tests in portrait and landscape and UX tasks are therefore runtime items for that batch. Steps here are unit and build evidence until then.

## Inventory on main ff8120e (not completion)

| Plan item | Present | Gap |
| --- | --- | --- |
| Glass-inspired, calm neutral palette | Static gradients with an edge highlight (`Ui.glass`, `Ui.dockGlass`); no live blur or frame loop. Dark neutral palette (`colors.xml`) | Contrast is not tested. Measured now: body text 11.0–15.6:1, muted text 6.3–8.9:1, accent 7.3–10.3:1 against the three surfaces (WCAG AA needs 4.5:1). A test is needed to keep this true |
| Restrained animation | Only finite press feedback (scale 0.94, 90/140 ms) on icons; framework animators honor the system animation scale | No in-app reduced-motion setting |
| Original icons, legible type | Icons come from the installed apps (`IconCache`) | Type sizes are not reviewed against projection density |
| Small icons, adequate targets | Dock cells are 48 dp; icon buttons pad a smaller glyph | Not audited across all controls |
| Four-edge thin dock | Present (DB-P09) | — |
| Six favorites | `Favorites.MAX = 6`, user-selected on the phone | — |
| 12-hour clock default, numeric date | `clock24h` defaults to false; date `dd.MM.uuuu` (`ClockText`) | — |
| Configurable layout | Widget editor, presets, spans (DB-P10); dock edge; music panel side | — |
| No duplicate controls or fake settings | Not audited | An audit is needed (step 1) |
| Reduce movement while driving or low power | No driving-state source; no low-power or thermal input | Needs a rule that does not treat unknown as parked (step 2) |
| First-connection guided setup | None. Settings are found by the user on the phone | Missing (step 3) |
| Auto-start afterwards | Opening the chosen navigation app on connect (`AutoLaunchGate`, setting "Open navigation app on connect"). Starting the launcher itself is the host's job | — |
| Loading, permission, unsupported and failure states | Present for host link, weather permission, music, catalog, native widgets and updates (strings exist for each) | Not reviewed as a set (step 1) |
| No intrusive overlays | The launcher draws no overlays over other apps | — |
| Accessible settings and controls | Icon buttons carry content descriptions and tooltips; the catalog divider review was done in DB-P09 (EV-217) | No full accessibility pass |
| Optional themes | One dark theme | Missing (step 4) |
| Reduced-motion mode | System animation scale only | Missing (step 2) |
| Automatic updates | Manual check of the official stable release, download with checksum and signing-identity checks, staging, then the Android installer with user confirmation | No periodic check (step 5) |

## Steps

1. **Audit: accessibility, states and duplicates.** Code-level pass over every car-screen and phone control:
   - each icon-only control has a label;
   - each touch target is at least 48 dp;
   - a palette contrast test keeps every text and surface pair at 4.5:1 or more;
   - each of the loading, permission, unsupported and failure states is listed, and any missing one is added;
   - controls that do the same thing in two places on one screen, and settings with no effect, are listed and removed.

   **Done (EV-230), code-level audit of main `f74fb8b`.** Every `setOnClickListener` in the launcher (35 controls in 9 files) was reviewed.

   Fixed:
   - Text pills ("Edit", "Layout", settings and update actions) were about 44 dp tall. `Ui.pill` now has a 48 dp minimum height and width and is announced as a button.
   - Icon buttons from `Ui.iconButton` now have a 48 dp minimum.
   - The catalog search clear button was 44 dp and was announced as "Remove". It is now 48 dp and "Clear search".
   - The decorative search glyph is hidden from screen readers.
   - The car-screen status message was not announced when it changed and gave no hint that a tap dismisses it. It is now a polite live region, at least 48 dp tall, announced as a button with the action "Dismiss".
   - `Ui.MIN_TOUCH_DP = 48` names the rule.

   Checked, no change:
   - Labels: dock favorites, app tiles, music controls, settings row buttons and widget preview tiles already carry labels. The catalog divider stays hidden, with its accessible slider (EV-217).
   - Touch targets: dock cells, music controls (48 and 52 dp) and settings row buttons (48 dp) already meet the minimum.
   - Settings with an effect: each of the ten phone settings is read by the car screen: music panel, its side, 24-hour clock, navigation on connect, weather, navigation, voice and phone apps, favorites and dock edge.
   - Duplicates: the dock menu "Map" and the home navigation card open the same app. Kept, because the dock stays reachable over other apps while the home card does not. No other control repeats on one screen.
   - States present: host not responding, host layout unsupported or waiting, weather permission or unavailable, music waiting, catalog unavailable in two-app mode, favorites full, native widget missing or limit reached, and each update state. No missing state was found at code level.

   Contrast: `core/Contrast` computes WCAG 2 ratios. `ContrastTest` reads `colors.xml` and requires 4.5:1 for text, muted text and accent on the three surfaces. The lowest pair today is muted text on `surface_high` at 6.3:1. Glass fill gradients are no lighter than `surface_high`.

   Evidence: `ContrastTest` (2 tests); local unit tests 220/0 and `assembleDebug`.

   Limitations: no accessibility service run (TalkBack, Switch Access) and no visual check. Both are in the release-candidate batch. Type size at projection density is not reviewed.
2. **Reduced motion.** A "Reduce motion" setting, on by default while the driving state is unknown, that removes the press-scale feedback and any future transitions. The system "Remove animations" setting also turns it on. Unknown driving state is not treated as parked.

   **Done (EV-231).**
   - `core/MotionPolicy` decides from three inputs:
     - Android's "Remove animations" (`ValueAnimator.areAnimatorsEnabled()`) always reduces;
     - a verified "moving" state always reduces (nothing produces it today);
     - otherwise the user's "Reduce motion" setting decides, default on.
   - Unknown driving state is never treated as parked.
   - The launcher's only own motion is the finite press-scale feedback on app icons and the navigation icon. Reduced motion removes it, from new views and from views already shown.
   - The decision is re-applied on resume (Android's setting can change meanwhile) and when the phone setting changes.
   - Phone settings → Display gains "Reduce motion (recommended while driving)".
   - Kept: ripple press highlights and system dialog and scroll animations. They are standard Android feedback and follow Android's animation scale.
   - Evidence: `MotionPolicyTest` (3 tests); local unit tests 223/0 and `assembleDebug`.
   - Limitations:
     - not run on a device;
     - low-power and thermal inputs are not used, because the launcher receives no low-power or thermal signal from the host today.
3. **First-run setup on the phone.** A short, skippable checklist shown once: navigation app, favorites, voice and phone shortcuts, dock edge, and optional weather permission. It uses the existing settings only and adds none.

   **Done (EV-232).** A "Get started" card at the top of the phone settings:
   - Items:
     - navigation app and favorites (required);
     - voice app, phone app and weather (optional);
     - dock position as guidance, since it is chosen on the car screen where the host supports it.
   - `core/SetupChecklist` derives each status only from stored values, so it never claims a step the user has not done. It counts the required steps left.
   - A tap on an item jumps to that existing setting, without scroll animation. The items are links to settings, not second copies of them.
   - "Skip setup" or, when ready, "Finish" hides the card for good (`setup_hidden`). Existing installs see it once as well.
   - The card updates when a setting changes, including weather. Section titles are marked as accessibility headings.
   - Nothing is shown on the car screen.
   - Evidence: `SetupChecklistTest` (3 tests); local unit tests 226/0 and `assembleDebug`.
   - Limitations:
     - not run on a device;
     - the card is phone-only;
     - there is no way to show it again after hiding. Every item stays reachable in the settings below.
4. **Themes.** A small fixed set of palettes (for example the current dark theme and a dimmer night palette), each covered by the contrast test from step 1. No free color picker on the car screen.

   **Done (EV-235).**
   - `core/Palette` has two fixed palettes:
     - "Dark", the default and unchanged;
     - "Night (dimmer)", with darker surfaces and dimmer text and accent.
   - No free color choice is offered.
   - Every color the app draws comes from the active palette: the eight named colors, the backdrop, glass and dock gradients, and the window and system bars. Translucent highlights and ripple masks stay as they were.
   - Phone settings → Display gains "Theme: <name>", a one-tap choice.
   - The car screen redraws when the theme changes, through the existing preference listener. Activity recreation is the same path a rotation already takes. The phone screen redraws itself.
   - `PaletteTest`:
     - "Dark" matches `colors.xml`;
     - every palette keeps text, muted text and accent at 4.5:1 or more on every surface and gradient stop (the lowest Night pair is 5.3:1);
     - Night is dimmer than Dark;
     - unknown ids fall back to Dark.
   - Evidence: local unit tests 230/0 and `assembleDebug`.
   - Limitations:
     - not run on a device;
     - no automatic switch by time of day;
     - system dialogs use the Android Material dark theme, not the palette.
5. **Update checks.** An optional periodic check of the official stable release metadata, with a notice on the phone. Download, verification and installation stay user-started and confirmed in the Android installer, as today. No silent installation.

   **Done (EV-236), approved by the owner with DB-P11 (2026-12-12).**
   - `core/UpdateSchedule`: when the car screen starts, the official stable release metadata is checked at most once every 24 h. A clock moved backwards makes a check due, so a wrong clock cannot block checks.
   - The existing `ReleaseCheck` is used: GitHub release metadata only, bounded to 256 KiB, with no personal data in the request.
   - A newer version shows a status message on the car screen for 8 s, once per version: "available, review and install it from the phone: Settings, About".
   - Download, checksum and signing-identity verification and installation stay user-started on the phone and confirmed in the Android installer. Nothing installs silently.
   - Phone settings → About gains "Check for stable updates once a day (no automatic install)". It is on by default; turning it off stops the daily check. Opening phone settings still checks, as before.
   - Evidence: `UpdateScheduleTest` (3 tests); local unit tests 233/0 and `assembleDebug`.
   - Limitations:
     - not run on a device (EV-234 exception);
     - no check while the car screen is not started;
     - the request reaches the GitHub API, as the existing phone check already does.
6. **Runtime** (portrait and landscape visual tests, UX tasks, accessibility services, motion with the host) in the release-candidate batch.
7. **Acceptance review.**

Order: 1 → 2 → 3 → 4 → 5, then 6 and 7. Step 5 changes network behavior; the owner approved it with DB-P11 (2026-12-12).
