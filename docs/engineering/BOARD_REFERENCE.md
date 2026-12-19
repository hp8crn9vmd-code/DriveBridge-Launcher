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
