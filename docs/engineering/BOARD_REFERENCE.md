# Dashboard reference and interaction checks

2026-12-19 · S03–S05 · DB-P05, P07, P11. Baseline ab64e1b. Only measurements and code are tracked here. Keep the supplied originals outside the public repository.

## Crops

Coordinates are left/top inclusive and right/bottom exclusive. The two input hashes are pinned by tools/visual/compare_board.py. The system viewer controls are excluded.

| Input | Crop | Rail | Voice | Map | Media | Clock |
| --- | --- | --- | --- | --- | --- | --- |
| IMG_2913.webp | (0,609)–(710,928) | 77 | (91,35) 323×260 | (425,35) 267×165 | (425,211) 267×84 | Above five rail keys |
| IMG_2912.webp | (2,570)–(705,965) | 84 | (101,40) 325×325 | (439,40) 246×217 | (439,270) 246×95 | Between connection and battery |

These rectangles are design anchors at density 1 with approximately one pixel of edge ambiguity. The second variant retains the generated blue voice artwork rather than embedding a photographed road. A real map requires a provider. The fallback is a shortcut. The regular dock remains separate. The speech chip uses a darker tint for readability.

## Reproduce on the desktop

Use a JDK 17+, Python 3, Pillow and NumPy. From the repository root, point REF at the directory containing the two supplied images. No Gradle task or APK is required.

```sh
out=$(mktemp -d)
core=app/src/main/java/com/drivebridge/launcher/core
javac -d "$out" "$core/BoardColors.java" "$core/BoardGeometry.java" tools/visual/BoardProbe.java
java -cp "$out" BoardProbe > "$out/layers.bin"
python3 tools/visual/compare_board.py "$REF/IMG_2913.webp" "$out/layers.bin" --alternate "$REF/IMG_2912.webp"
```

Add `--capture path/to/710x319.png` for a raw Android screenshot in the wide layout. Compare the same day theme, first page and prompt. The mask excludes dynamic content. Mean absolute channel errors in 8-bit RGB against the wide reference are shown below. Java grids use bilinear resampling. They do not include Android text rendering, shadows or compositing.

| Input | Shell (30,457 pixels) | Voice (39,359 pixels) |
| --- | ---: | ---: |
| Earlier Build 199 Android screenshot | 3.677 | 2.710 |
| Pre-change Java layers | 3.681 | 2.699 |
| Revised Java layers | 1.142 | 2.227 |

## Interaction and acceptance

The five rail glyphs fold around their center while the touch cells stay fixed. Proposed durations are 115 ms down, 165 ms up and up to 210 ms for page settling. Default reduced motion skips the effects. The original video timing was unavailable. The local preview illustrates the vectors and equations only.

52 local test methods passed using the lightweight JDK runner, including layout anchors, density samples, static contrast, canceled swipes and fold bounds. 40 Java files were syntax parsed. Android compilation, actual render overlays, hardware touch and motion remain open. At integration verify scrolling, canceled gestures, native widget panning, rotation while dragging, focus, large text, motion settings and edge insets on the receiver. Compare both layouts and real video timing before claiming parity.

## S05.2 and S06.1 verification

2026-12-19 · DB-P05, P07, P08, P11 · Launcher baseline d1e3710, Host reference 165a214 (no Host, SDK or permission changes). [Voice behavior and device cases](NANO_VOICE.md).

| Finding | Change | Evidence and remaining gate |
| --- | --- | --- |
| A10 · High · Home could keep the rail while split, catalog or a pending Host window restored the regular dock. | Choose one dock mode for both controls in the same UI update. Remove the rail margin when hidden. | DockModeTest checks all 64 flag combinations and a return sequence. Check actual frames during app and split transitions. |
| A11 · High · Full-window sizing could count occupied pixels, and a scrollable parent could intercept an embedded map. | Intersect the pane with visible system bars and cutout bounds in window pixels. Pin the rail during vertical scroll. A touch beginning in a visible provider reserves the gesture for it. | BoardViewportTest checks 480 layout combinations and 1,000 synthetic single-pointer gestures. Check actual scroll, pinch, rotation, provider replacement and touch timing on Android. |
| A12 · Medium · Large text competed with the refresh and playback buttons. | Reserve the refresh area, shorten the introduction before the example, increase media height and omit redundant artwork or map key in narrow cards. | Verify real glyphs, large fonts, TalkBack, min-size windows and keyboard. The matrix covers usable widths down to 176 dp. Smaller windows are unverified. |
| A13 · High · Repeating Go could accept a destination. Failed TTS could open another mic window. | Show the full review, require explicit confirmation and limit recognition. Keep manual review on failed readback. | VoicePanelPolicyTest covers stale recognition, retained manual review, measured row budgets and setup retries. Actual IME, focus, recognition and playback need Android. |

Local checks used JDK 21 with Java 17 source and target, a lightweight runner for the JUnit assertion subset, and Python 3. 68/68 Java test methods passed in the selected subset. 49 Java files were syntax parsed, including the Android integration files. Three synthetic hierarchy tests passed. Rerunning the two reference crops produced identical Java color grids to d1e3710. This does not measure Android pixels, timing, screen allocation or device compatibility. No Gradle run, Android type check or APK assembly. Revert this batch on a review branch for source rollback.

### Check the visible dock at integration

Use a clean emulator or test display with enough room to show all five cells. Use the actual display density in dpi divided by 160. With the launcher focused and no overlays, pass a UI Automator XML hierarchy through stdin. Keep the hierarchy private and discard it after the check. For example, on a 160 dpi test display:

```sh
python3 -B -m unittest discover -s tools/visual
python3 tools/visual/check_dock.py receiver --density 1 < home.xml
python3 tools/visual/check_dock.py regular --density 1 < drawer.xml
```

Test Home, Apps, Home, Widgets, dashboard, connecting split, confirmed split, return and reconnect. Receiver mode requires each of the five named buttons in top-to-bottom order, with 48 dp cells and no regular dock markers. Regular mode requires Home and Apps without receiver markers. Test both reference sizes, portrait and nonzero insets. A clipped control or a hierarchy missing resource IDs fails the check. For shorter viewports separately scroll through the cells. Inspect a recording for transient duplicates and verify that touches open the correct targets. This check does not identify other apps' controls or prove that an external window is visible.
