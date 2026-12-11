# Honda e:NS1 — CarLife full-screen investigation and implementation plan

Owner request: 2026-12-11. Status: PLANNED. Priority: critical display investigation.
Canonical phase: DB-P05, with DB-P02/P07/P09/P12/P13/P14 acceptance. This is a focused workstream under the [joint master plan](https://github.com/hp8crn9vmd-code/DriveBridge/blob/main/docs/engineering/MASTER_PLAN.md), not a replacement for it or an authorization to bypass its gates. [Host display issue](https://github.com/hp8crn9vmd-code/DriveBridge/issues/7) | [Launcher tracker](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/issues/2) | [Competitive workstream](LAUNCHER_COMPETITIVE_PLAN.md).

## 1. Objective, constraints and definition of success

Target: owner-reported 2023 Honda e:NS1, 15.1-inch portrait display, factory Baidu CarLife over USB, currently confined to the middle region. Exact panel pixel size, receiver build, allocated video rectangle and head-unit firmware remain UNKNOWN. The owner reports the reverse camera temporarily takes priority and CarLife returns to the limited area afterwards. This is an observation, not proof that the receiver accepts a full-screen projection.

Goal: maximize the actual visible projection using a phone-side, standards-compatible CarLife negotiation and native display path first. Investigate portrait support and inherited Android Auto geometry as the primary working hypothesis, without assuming the OEM receiver is innocent or responsible. Full screen means the largest OEM-authorized projection area, not merely a full app inside the old viewport. Keep climate, vehicle controls, reverse camera, essential safety information and OEM priority available; never cover or suppress a mandatory OEM surface. No head-unit rooting, firmware flashing, authentication bypass, CAN/vehicle control or OBD in this workstream. No new hardware is required for the initial phone-side trials. All vehicle tests while safely parked, with a safe setup for OEM reverse-camera validation. Preserve signed releases, licenses and rollback. OBD remains deferred.

## 2. Reproducible source audit (2026-12-11)

Pinned references:

- Original HeadSwap Desktop: [a421819dcbebd4992057820b1b8dc17f54d1ff8e](https://github.com/SadykovIV/headswap_desk/tree/a421819dcbebd4992057820b1b8dc17f54d1ff8e), v0.6.13. [DesktopVideoSelection.kt](https://github.com/SadykovIV/headswap_desk/blob/a421819dcbebd4992057820b1b8dc17f54d1ff8e/android/app/src/main/java/com/headswap/desk/aa/DesktopVideoSelection.kt): width >= height, width 640–1920 and height 480–1080. AUTO rejects portrait, falls back to 1280x720. Fixed modes override the receiver request. This is a proven software limitation, not proof of the Honda symptom's sole cause.
- Original [CarLifeSession.kt](https://github.com/SadykovIV/headswap_desk/blob/a421819dcbebd4992057820b1b8dc17f54d1ff8e/android/app/src/main/java/com/headswap/desk/CarLifeSession.kt#L700-L756): onVideoInit reads width/height/FPS; resolveDesktopGeometry selects geometry; INIT_DONE sends selected dimensions; FOREGROUND follows. Repeated INIT reuses prior dimensions. START before INIT locks a fallback; do not treat RESET as a resize command. A code comment about a Honda accepting 1280x720 is not model-specific proof of full physical panel use.
- Current DriveBridge [bc4b11098b8aa1f31d4b8d30fb5832f422378fbf](https://github.com/hp8crn9vmd-code/DriveBridge/tree/bc4b11098b8aa1f31d4b8d30fb5832f422378fbf): [PR 55](https://github.com/hp8crn9vmd-code/DriveBridge/pull/55), EV-195, removes orientation rejection in desktop policy; [PR 56](https://github.com/hp8crn9vmd-code/DriveBridge/pull/56), EV-196, adds AA P720/P1080 and orientation-preserving fallback. Both report local unit/build success, not device or Honda acceptance. Do not reimplement these changes.
- Current [DesktopVideoSelection.kt](https://github.com/hp8crn9vmd-code/DriveBridge/blob/bc4b11098b8aa1f31d4b8d30fb5832f422378fbf/android/app/src/main/java/com/headswap/desk/aa/DesktopVideoSelection.kt): even sizes, long side 640–1920, short side 480–1080; default R1280_720, AUTO accepts receiver dimensions only within bounds; P720 preset and custom portrait supported. A valid larger portrait request can still be rejected. Desktop native geometry has zero margins; shared VideoGeometry naming (aaW/aaH) alone does not prove AA is running.
- Current [BridgeService.kt](https://github.com/hp8crn9vmd-code/DriveBridge/blob/bc4b11098b8aa1f31d4b8d30fb5832f422378fbf/android/app/src/main/java/com/headswap/desk/BridgeService.kt#L1010-L1066): native desktop selection depends on useDesktopService; non-desktop fallback uses VideoMode.R720; receiver size is stored via AaPrefs.saveHuSize. Audit actual selected backend, persistence and startup order. Do not assume changing AA settings affects the native desktop.
- Current [CarLifeSession.kt](https://github.com/hp8crn9vmd-code/DriveBridge/blob/bc4b11098b8aa1f31d4b8d30fb5832f422378fbf/android/app/src/main/java/com/headswap/desk/CarLifeSession.kt#L710-L769) records DisplayFit, parses INIT and sends INIT_DONE and FOREGROUND; repeated INIT remains locked. [DisplayFit.kt](https://github.com/hp8crn9vmd-code/DriveBridge/blob/bc4b11098b8aa1f31d4b8d30fb5832f422378fbf/android/app/src/main/java/com/headswap/desk/aa/DisplayFit.kt) distinguishes requested/applied sizes, but does not prove the physical receiver area.
- Launcher main [d9b4d0df18d5d603f332760e01023ac45f9124b4](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/tree/d9b4d0df18d5d603f332760e01023ac45f9124b4), official v0.2.2 preserved. Launcher owns layout inside the authorized parent display; no independent USB negotiation or head-unit display ownership. The separate L01 timing PR is not part of this plan.

External evidence and limitations:

- [Baidu resolution guidance, 2021-08-16](https://developer.baidu.com/question/detail.html?id=512): historical standardized landscape/wide modes, receiver-provided default resolution, and cases where the head unit restricts the projection region. This does not establish that all CarLife implementations are landscape-only or that this Honda is restricted.
- [Baidu developer community portrait case](https://developer.baidu.com/question/detail.html?id=453): user reports a landscape projection centered on a portrait panel; not a verified remedy.
- [OpenCarDev AASDK public enum](https://github.com/opencardev/aasdk/blob/master/protobuf/aap_protobuf/service/media/sink/message/VideoCodecResolutionType.proto): 720x1280=6, 1080x1920=7, 1440x2560=8, 2160x3840=9. AA can express portrait modes; actual sender/receiver support remains device-specific. Do not confuse AA enum with CarLife width/height protobuf fields.
- [CarPToCarL](https://github.com/boysye/CarPToCarL): receiver-side research reports DISABLE_RESOLUTION_OPTION, useVehicleResolution and needAdapterScreen; vendor layers may still cap stream size. Treat as unverified Honda leads, not commands to inject from the mobile role. Record role, direction, version and exact schema before any implementation.
- [CarLife receiver laboratory](https://github.com/SadykovIV/Carlife_on_box) and HSD emulator are reference receivers for controlled testing; pin exact commits and verify their test coverage. Emulator behavior is not Honda firmware behavior.

## 3. Separate four geometries and four hypotheses

Record, independently: physical panel / authorized projection rectangle; receiver requested raster; Android parent surface and Launcher viewport; announced and decoded video raster including SPS crop. Also record display rotation, input coordinate space, FPS and DPI. DPI is UI scale, not receiver window size. A 9:16 stream can still occupy the same middle rectangle.

H1: application selects a landscape fallback or legacy AA geometry when HU requests portrait. Confirm by requested vs selected, then verify native stream and touch.
H2: encoder, SPS cropping, transform, DeX/legacy backend or renderer changes the selected raster. Confirm by selected vs actual decoded frame and calibrated content.
H3: HU advertises a standard landscape size but supports a larger/native region when it receives a valid different raster or an evidenced negotiation option. Confirm by controlled trials with receiver-visible area measurements.
H4: HU allocates a fixed middle region regardless of accepted stream. Confirm for tested firmware/modes by native portrait acceptance plus unchanged rectangle, and OEM observations. This is not a proof of impossibility for every future firmware; use authorized OEM support if the phone-only route is exhausted.

## 4. Protocol ownership and inventory

| Message (hex) | Direction | Required evidence |
| --- | --- | --- |
| VIDEO_ENCODER_INIT 0x00018007 | HU -> MD | Fields 1 width, 2 height, 3 FPS; capture all occurrences and safe parsed metadata |
| VIDEO_ENCODER_INIT_DONE 0x00010008 | MD -> HU | Echo chosen raster and negotiated FPS; verify against actual output |
| VIDEO_ENCODER_START 0x00018009 | HU -> MD | Session start; distinguish existing local fallback |
| VIDEO_ENCODER_PAUSE 0x0001800A | HU -> MD | Pause/overlay behavior; preserve priority |
| VIDEO_ENCODER_RESET 0x0001800B | HU -> MD | Key-frame request in current code, not proven resize |
| MD_FEATURE_CONFIG_REQUEST 0x00010051 / HU_FEATURE_CONFIG_RESPONSE 0x00018052 | MD -> HU / HU -> MD | Directional capability negotiation; allowlist observed display-related fields |
| FOREGROUND 0x0001001B | MD -> HU | Already sent; foreground state is not allocation |
| REQUEST_GO_TO_FOREGROUND 0x00010038 / GO_TO_FOREGROUND 0x00018025 / GO_TO_FOREGROUND_RESPONSE 0x0001004C | Existing names indicate directions; verify exact schema/handling | Only documented or observed authorized lifecycle use; not a fullscreen command |

Source: pinned original and current Protocol.kt / CarLifeSession.kt. No verified mobile-side fullscreen opcode found. Do not fuzz unknown opcodes on a vehicle, forge receiver capabilities, alter authentication, change USB AOA as a geometry workaround, or spam foreground after OEM overlays. Research new messages on an isolated receiver lab first.

## 5. Ordered execution packages and acceptance

| ID | Owner | Task | Exit evidence |
| --- | --- | --- | --- |
| HF01 | Host + Launcher QA | Freeze baseline; inventory real session path, AaPrefs/DexPrefs, DesktopVideoSelection/DisplayFit, CarLifeSession, encoder/SPS, virtual display, input and receiver capabilities. Compare original/current source. | Exact commits, known vs unknown matrix, source path and data flow; no duplicate work on EV-195/196. |
| HF02 | Host | Add opt-in local display-negotiation trace with session generation; requested, selected, announced, encoder configured/decoded, parent size, rotation, fit reason, source path; safe feature keys and lifecycle events. | Deterministic parser tests, no credentials/BT MAC/serial/VIN/location or private raw packet dumps; report unavailable values honestly. |
| HF03 | Host | Separate protocol-specific geometry policy and preferences where coupling is demonstrated. Native CarLife Auto follows receiver size; support portrait custom and capability-tested bounds including sizes over current 1920 long side only if evidence warrants. Keep AA mode codes separate. | Regression of old presets, legacy paths and migrations; invalid sizes rejected; no silent orientation-changing fallback. Preserve stable defaults initially; Honda profile is explicit opt-in. |
| HF04 | Host | Validate MediaCodec size/rate/alignment and actual configured Surface; ensure INIT_DONE, encoded SPS visible raster and touch space agree. If unsupported, bounded fallback preserving orientation where safe. | Encode/decode actual frames in lab; exact raster and marker mapping at corners/center; no stretching, double rotation or cropped controls. |
| HF05 | Host | Audit session negotiation lifecycle: early/late/duplicate INIT, START fallback, PAUSE/START, RESET, reconnect, changed request. Preserve current one-generation lock; add reconfiguration only for verified receiver semantics and safe teardown/restart, never blind hot-resize. | Scripted receiver replay, stale generations rejected, bounded time/retries, no duplicate session/encoder; rollback on failed handshake. |
| HF06 | Launcher | Adapt to observed host parent viewport (portrait, landscape, square, allocated split), not full physical panel assumptions. Test dock edges, insets, widgets, split ratio, IME and touch; only additive exact shared SDK changes if required. | Actual layout bounds, touch, readable controls, no fake fullscreen toggle; compatible older host fallback. |
| HF07 | Host + QA | Pin lab receiver/HSD Emulator; emulate portrait and restrictive viewport independently. Compare actual encoded raster and receiver-visible bounds. Test original landscape baseline vs candidate, native Auto and manual portrait. | Unit/build, matching SDK, paired runtime and H.264 decode evidence; all mandatory gates; negative tests for fixed-window receiver and failed portrait negotiation. |
| HF08 | Host + Launcher release | Signed opt-in experimental candidate, same signing identity, checksums, exact source, reversible per-receiver settings, explicit diagnostics and safe recovery instructions. | Signed upgrade and rollback, no stable release or claim of vehicle success; separate approval before on-car trial. |
| HF09 | Owner + QA | Parked real Honda A/B/A matrix, with photos and sanitized negotiation records; compare stock CarLife if available. Test OEM overlay/return only safely and with authorized setup. | Evidence table for each mode, actual projection rectangle, no lost OEM functions; classify H1–H4. |
| HF10 | Joint review | Accept phone-side solution only if repeatable visible expansion and all applicable gates pass. If fixed HU allocation remains, document limits and seek authorized OEM receiver update/support, not firmware bypass. | Reproducible finding, exact APK and settings, signed release gate DB-P14; unresolved blockers remain open. |

HF01 is the immediate next step; no production code change is made by saving this plan. Host work is coordinated via DB-P05 in DriveBridge, not by importing host engines into Launcher. Launcher competitive L01–L10 remains intact; HF work is a critical display sub-workstream. No new emulator/vehicle gate is waived; preserve the owner's existing schedule deferrals and obtain explicit approval if execution order changes.

## 6. Test matrix: phone-side first

All dimensions are width x height. No inference of the Honda native raster from panel inches. Pin phone OS, host/launcher/receiver versions, USB cable and power conditions; record selected source backend. Use baseline known-working settings and change one variable per run. Start each geometry change with a fresh connection; manual modes only while parked; stop on black screen, distorted safety UI, repeated disconnect or touch mismatch and return to baseline.

| Case | Mode | Expected lab behavior / actual Honda question |
| --- | --- | --- |
| A0 | Existing 1280x720 landscape | Reproduce symptom and record receiver request, raster and rectangle |
| A1 | AUTO native | Use supported exact receiver size or explicit fallback |
| A2 | 720x1280 portrait | Correct encoded raster and 1:1 calibrated touch |
| A3 | 1080x1920 custom portrait | Only if supported by phone encoder and lab receiver; does Honda accept and expand? |
| A4 | Exact HU-requested nonstandard size | Only after dimension/alignment validation; compare native vs fixed viewport |
| A5 | Larger / unusual portrait, square, ultrawide | Lab only until a genuine receiver request and codec capability justify it |
| N1 | Receiver requests portrait; sender restricted | Detect mismatch; never mark FULLSCREEN |
| N2 | Receiver accepts portrait but has fixed rectangle | Correct stream, unchanged area; classify receiver constraint |
| N3 | Unsupported/odd/oversize dimensions, missing INIT, repeated INIT, malformed payload | Explicit fallback or safe refusal; preserve last working session policy |
| N4 | PAUSE/RESET/START, short disconnect, changed receiver/session | Preserve OEM priority and valid state, no stale frames/commands |
| A6 | Restore A0 | Confirm original behavior returns and preferences remain safe |

Run at least three comparable connection cycles for viable A0–A4 configurations, with baseline A0 again after each experimental block. Include portrait/landscape rotated markers, numbered corners and center, a square/circle calibration pattern; never change OEM control behavior. Lab measures first usable frame, aspect ratio, touch errors and disconnects; physical evidence uses a stationary photo with reference edges and normalized visible rectangle (x,y,w,h), recording measurement uncertainty. A photo alone cannot establish exact framebuffer pixels. No unsafe handling of the phone while driving.

## 7. Field evidence record (blank template)

Run ID | UTC date | firmware/receiver version if accessible | host SHA/APK hash | Launcher SHA/APK hash | backend/transport | selected mode | HU INIT sizes/FPS | INIT_DONE size/FPS | configured Surface | decoded SPS visible raster | parent viewport/rotation | safe feature keys | displayed rectangle normalized against panel | calibrated touch results | OEM controls/camera status | disconnects/first usable frame | fallback/reason | verdict.

Record UNKNOWN / UNAVAILABLE when inaccessible. Export locally with user consent, redact personal data. Never publish authentication payloads, credentials, private logs or identifying vehicle/phone data.

## 8. Acceptance and decision rules

- Protocol/encoder acceptance: valid message direction, identical intended and decoded visible raster where native mode is selected, correct input mapping, no regression of original landscape behavior.
- Launcher acceptance: responsive layout within the real parent bounds; correct dock, widgets and dual-app behavior; no unsupported controls.
- Physical expansion acceptance: the visible projection rectangle demonstrably expands beyond the previous middle region on the same Honda firmware, fills all OEM-authorized space without distortion, and repeats across at least three fresh connections. Required vehicle controls and OEM overlays remain available and regain priority; recovery after overlay is verified. Distinguish expanded-but-partial from full authorized area.
- If HU requests portrait but sender is landscape, fix sender; if selected portrait but decoded stream differs, fix encoder/source/transform; if correct portrait remains bounded, investigate receiver allocation and documented OEM options. If the receiver rejects portrait, record unsupported for that combination and restore baseline. If HU reports only landscape, this alone does not establish fixed allocation.
- Maintain separate verdicts: PROTOCOL_NATIVE, ENCODER_VERIFIED, LAUNCHER_LAYOUT_VERIFIED, VEHICLE_AREA_EXPANDED, FULL_AUTHORIZED_AREA_VERIFIED, OEM_PRIORITY_VERIFIED, or BLOCKED/UNKNOWN. None implies the others. Never call it a confirmed Honda fix based only on compilation, unit tests, a portrait preset, an emulator screenshot or a larger image within the same rectangle.
- No release or phase closure without review, applicable evidence and recorded limitations. Long endurance tests remain deferred per prior owner direction; do not relabel them passed.

## 9. Rollback and next action

Keep v0.2.2 Launcher and the last working signed DriveBridge APK/settings. New behavior behind an explicit experimental profile, default unchanged until validated. Revert focused commits if needed; no tag/artifact rewriting. Avoid automatic retries of uncertain mutations. Restore prior working resolution on failed trials; no repeated unsolicited full-screen requests or overriding OEM surfaces.

Next: HF01 audit and HF02 trace design in the host's existing DB-P05 issue, then collect one baseline Honda USB session trace before choosing a target size. This is a saved plan, not an implemented or proven remedy.
