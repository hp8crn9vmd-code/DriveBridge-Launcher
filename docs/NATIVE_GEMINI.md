# Native Gemini integration candidate

Base: independently tested catalog Launcher commit 52fe124da5460a3efe5faa5cd9d788d88685f27b. No SDK contract change. Initial scope: official Android AppWidget hosting and phone-side binding/configuration. Provider discovery is limited to installed Google app/Gemini packages, and the user selects the actual provider; no inferred provider class or mock widget. The host shows the actual RemoteViews only in a connected non-primary display Activity. Widget actions are provider-owned PendingIntents: destination display, microphone and Live behavior are not guaranteed by hosting. No interception, screen unlocking, accessibility automation, microphone recording or Google credentials. No claim of full Gemini support. 

## Manual acceptance (parked; real Google app/account)
1. Bind the actual Gemini widget with Android consent, cancel/retry and configure where offered.
2. Verify native rendered widget in DriveBridge Home on secondary display; remove/re-add and reconnect.
3. Test each widget button: exact destination display, no unintended phone wake. If Google routes to phone, record unsupported; ordinary catalog launch remains separate.
4. Test native Gemini app launch, text entry, send and response, app switching and split; phone screen OFF vs securely locked are separate states.
5. Start Live while authorized, test ongoing speech using phone microphone and audible CarLife response, switch apps, phone screen off, reconnect. No background microphone workaround or bypass of Google lock restrictions.
6. Test native audio capture eligibility and whether actual assistant playback usage matches the existing route; synthetic PCM is not proof.
7. Test on actual Android 13–17 where available, especially the owner's Samsung API37. Report exact versions and PASS/FAIL/UNAVAILABLE, never record private chat content.
Sources: https://developer.android.com/develop/ui/views/appwidgets/host and https://support.google.com/gemini/answer/16179553 and https://support.google.com/gemini/answer/15274899 .

## Local field readback (read-only ADB)
With one authorized Android device connected and the vehicle parked, run `python3 tools/qa/gemini-field-readback.py --self-test` first. For each manual acceptance action collect a snapshot with `python3 tools/qa/gemini-field-readback.py --scenario before` (also widget, text, live-start, live-panel-off, live-locked, return, reconnect). Capture before and after as separate local JSON files if needed. The tool emits only explicitly parsed display state, allowlisted resumed package/display pairs, Android API and wakefulness; package path existence is evidence only, not a full installation/availability check. No screenshots, mic capture, account data, raw dumps, automatic uploads, screen control, permission grants or unlock. No parsed value is UNKNOWN/empty; not a pass. Independently observe the actual native widget, input, audible response and ongoing Live; record PASS/FAIL/UNAVAILABLE manually. Phone display OFF is distinct from secure lock; wakefulness is not panel state. Do not use during driving.
