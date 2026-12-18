# DriveBridge Launcher

**[Resume development here](docs/engineering/TWO_RELEASE_PLAN.md#resume-here)** · [Two-release plan](docs/engineering/TWO_RELEASE_PLAN.md) · [Handoff log](docs/engineering/TWO_RELEASE_PLAN.md#handoff-log)

**Engineering:** [Master plan](https://github.com/hp8crn9vmd-code/DriveBridge/blob/main/docs/engineering/MASTER_PLAN.md) | [Roadmap](docs/engineering/ROADMAP.md) | [Live tracker](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/issues/2) | [Governance](docs/engineering/GOVERNANCE.md)

A car desktop for [HeadSwap Desktop](https://github.com/SadykovIV/headswap_desk) and its forks, including [DriveBridge](https://github.com/hp8crn9vmd-code/DriveBridge). It shows a live navigation app next to a music panel, a dock of favorite apps and a searchable app drawer on the head unit screen.

DriveBridge Launcher is an independent profile built on the public **HeadSwap Desktop Profile API v1**. It is installed as a separate APK under its own package name and its own signing key. It does not modify, embed or depend on any other launcher.

## Features

- **Map beside music.** HeadSwap Desktop places the chosen navigation app in a live window. The launcher draws a side column with the clock, the date, optional weather and a music card.
- **Music card.** It shows the title, artist, artwork and previous, play/pause and next controls for the phone's active player. Data comes from HeadSwap Desktop after the user allows music access. The launcher itself needs no notification access.
- **Dock.** Home, Back, Apps, Map, up to six favorite apps, a music panel toggle, a notifications button with a counter (when the host offers it), Settings and a clock.
- **App drawer.** A grid of every app that can be opened on the head unit, with search that ignores case and accents. Long-press an app to add it to or remove it from favorites.
- **Instant return.** Home reveals the launcher without closing the open app. Opening the same app again brings its window back instead of restarting it.
- **Open navigation on connect.** This runs once per connection and never overrides the user's own choice.
- **Settings on both screens.** Change the music panel, its side, the 24-hour clock, the navigation app, favorites and weather on the car screen or in the phone app.
- **Adaptive layout.** The UI uses the head unit's real size and density. The dock height and music column follow the host's exact geometry rules, so the live window and the launcher never overlap.

## Install

1. Install HeadSwap Desktop 0.5.1 or later, or a DriveBridge build.
2. Install `DriveBridge-Launcher-<version>.apk` from [Releases](../../releases). CI builds are available as workflow artifacts.
3. Open **DriveBridge Launcher** on the phone. Choose a navigation app and your favorites. Optionally turn on weather, which asks for approximate location.
4. In HeadSwap Desktop open **Profile → DriveBridge Launcher**. Compare the package name and certificate fingerprint, tick music access if you want the music card, and tap **Use**.
5. Connect to the car as usual.

## Build

Requirements: JDK 17 and an Android SDK with platform 37. The Android Gradle Plugin downloads missing SDK packages after the licences are accepted.

```sh
./gradlew testDebugUnitTest assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/`. For a signed release, create `signing.properties` in the project root with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`, then run `./gradlew assembleRelease`. Do not commit that file. In CI, set the `DBL_KEYSTORE_BASE64`, `DBL_STORE_PASSWORD`, `DBL_KEY_ALIAS` and `DBL_KEY_PASSWORD` secrets and push a `vX.Y.Z` tag.

Keep the same key for every release. HeadSwap Desktop pins the profile's certificate and Android refuses updates signed with a different key.

## Project layout

| Path | Contents |
| --- | --- |
| `app/src/main/java/com/drivebridge/launcher/core` | Pure Java logic with JVM unit tests: favorites, host geometry, search, auto-launch, weather codes |
| `app/src/main/java/com/drivebridge/launcher/host` | `HostLink`, the only class that talks to HeadSwap Desktop |
| `app/src/main/java/com/drivebridge/launcher/ui` | Views built in code: side panel, dock, home page, app drawer, settings |
| `app/src/main/java/com/drivebridge/launcher/apps` | App catalog and icon cache |
| `profile-sdk` | HeadSwap Desktop Profile SDK v1, vendored unchanged |
| `docs` | [Architecture](docs/ARCHITECTURE.md) · [Comparison with the HeadSwap DriveDeck build](docs/PARITY.md) |

## Licence

GNU General Public License v3.0. See [LICENSE](LICENSE) and [NOTICE.md](NOTICE.md).
