# Comparison with the HeadSwap DriveDeck build (0.6.9 code334)

This compares user-visible behaviour with the DriveDeck adaptation shipped with HeadSwap Desktop 0.6.13, as described in that project's public documentation.

| Capability | DriveDeck code334 | DriveBridge Launcher |
| --- | --- | --- |
| Map window next to a music widget, clock and weather | Yes | Yes |
| Music title, artist and artwork | Through DriveDeck's own notification listener (extra permission) | Through HeadSwap's media session access, no extra permission |
| Music controls | Yes | Previous, play/pause, next |
| Dock with favorites | Yes | Up to 6, reorder from either screen |
| App drawer | Yes | Yes, with accent-insensitive search |
| Back and Home over a full-screen app | Floating buttons (off by default) | Always in the dock |
| Notification entry | Present, but the host turns it off (`HuNotificationFeature.AVAILABLE = false` through 0.6.13) | Same host switch; the bell appears as soon as the host offers the capability |
| Settings on the phone | No | Yes |
| Signing | Must use HeadSwap Desktop's own key | Own key; works with official and forked hosts |
| Source code | Patches only; the launcher itself is closed | Fully open (GPL-3.0) |
| **Two live apps side by side** | **Yes (private host interface)** | **No: Profile API v1 allows one live window** |
| Per-app DPI correction | Host feature | Host feature (unchanged) |

## Closing the remaining gap

The split page in DriveDeck uses `IEmbeddedDisplayGateway`, which accepts only an APK signed with the host's key. To match it without sharing keys, the host needs a public split capability, for example:

- a new capability bit, `CAP_SPLIT = 1 << 7`;
- `setSplitLayout(boolean enabled, int dividerPermille)` on the session;
- `requestLaunchInPane(int pane, String packageName, String activityName)` with pane 0 or 1.

The host still owns both windows, their input and their lifetime, exactly as it does for the single window today. The work belongs in the DriveBridge host repository, and this launcher will turn on its split page when the host advertises the capability.
