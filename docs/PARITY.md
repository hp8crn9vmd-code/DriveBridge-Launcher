# DB-P09 and DB-P11 comparison target

Reference [DriveDeck-HSD 0.7.8 code 413 with HSD 0.8.6](https://github.com/SadykovIV/HSD/releases/tag/v0.8.6). Its English README documents a favorites dock, dual apps, split return, widget selection and slider changes. The older table below is historical. No direct measurement or feature absence is inferred for 413.

Launcher candidate based on d97e624, companion reference DriveBridge 165a2140. The drawer and split picker rank exact names, prefixes, label tokens and package matches in that order. Select a new pair with no navigation default or open app, or use Change first app to override the suggested first pane without changing settings. Choose 40 / 60 or 60 / 40 in addition to existing sizes. Only a confirmed pair may enter saved pairs.

Local evidence: eight AppSearchTest methods passed in a Java 21 source harness. Android CI results belong to the PR. Paired runtime, vehicle tests and competitive measurements remain open.

For comparison use the same compatible host if supported, otherwise report each host separately. Pin phone, OS, receiver, resolution, DPI and app set. Repeat cold and warm runs separately. Count taps and record elapsed time to both visible apps, wrong selections, failures and p50/p95/max. Test reverse app order, duplicate labels, Arabic digits, package-only matches, app removal during selection, reconnect and cancellation. Check 100 resizes with touch alignment across all dock edges and both orientations. Test TalkBack and large text. Do not infer vehicle priority from emulator results.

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

## Development authority

This table is historical comparison evidence, not an active development plan. All remaining development is governed exclusively by [Master Engineering Plan revision 1.0](engineering/MASTER_PLAN.md), DB-P01–DB-P14.
