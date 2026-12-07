# Architecture

## How the screen is shared

HeadSwap Desktop owns the head-unit display, video, touch and the USB or CarLife link. When the user selects this profile, HeadSwap starts `LauncherActivity` on a child display that covers its whole workspace. It then draws one live app window on top, in a rectangle the launcher reports:

```
┌──────────────┬──────────────────────────────────────┐
│ Side panel   │                                      │
│ clock, date  │   Live app window (host)             │
│ weather      │   = launcher's main area underneath  │
│ music card   │                                      │
│  3/10 width  │   7/10 width                         │
├──────────────┴──────────────────────────────────────┤
│ Dock (≤ 96 dp and ≤ 1/5 of the height)              │
└─────────────────────────────────────────────────────┘
```

`DashboardGeometry` repeats the host's own rules (`DashboardViewport` in HeadSwap Desktop): the music column is `width * 3 / 10`, and the dock is limited to 96 dp and a fifth of the height. When the launcher reports `targetVisible = false`, the host moves the app window behind the launcher without ending its task. Home and the app drawer use this, and the same app returns instantly.

## Session handling

`HostLink` is the only class that uses `ProfileSession`.

- All Binder calls run on one worker thread, in order.
- Each answer is delivered on the main thread only if the *generation* still matches. A generation ends on `onStop`, on a new session (`onNewIntent`) and on destroy, so an answer from an old USB session can never change the screen.
- The first layout report may be rejected while the host is still attaching the display. It is retried eight times, 650 ms apart. After that the user can retry with Home. The launcher never loops.
- Music is polled every 1.5 s and the notification counter every 1 s, only while the screen is visible and the host accepted the layout. On stop the launcher tells the host that its notification entry is hidden.

## Auto-open navigation

`AutoLaunchGate` opens the navigation app at most once per connection. It waits for an accepted layout while the Activity is resumed. Any user action (Home, Apps, Settings or opening an app) cancels it, and a recreated Activity does not re-arm it.

## Settings

`Prefs` wraps one `SharedPreferences` file. The phone screen (`PhoneSettingsActivity`) and the car screen write to it. `LauncherActivity` listens for changes and re-lays itself out, so the car screen updates immediately.

## Testing

Logic that decides pixels, ordering or timing lives in `core/` without Android dependencies and is covered by JVM unit tests (`./gradlew testDebugUnitTest`). On-device checks to run before a release:

1. Cold connection, reconnection and switching between profiles.
2. Music access allowed and denied, and no active player.
3. Notifications capability present and absent (older hosts).
4. 16:9 and 4:3 head units at several DPI values.
5. Home, Back and reopening the same app keep the app's task.
6. Standalone launch shows guidance and does not crash.
