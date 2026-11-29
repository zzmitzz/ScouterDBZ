# Scouter DBZ

A small Dragon Ball fan app with two things in it: a **scouter** that reads power levels through the camera, and a **Dragon Radar** that finds seven hidden balls around you. Everything runs on the phone. No account, no server, no upload.

## Run it

Requirements: Android Studio with SDK 37, JDK 25, a device on Android 8.0+ with a camera and microphone (3D hair needs Android 10+, older phones get a flat fallback).

```
./gradlew installDebug
./gradlew testDebugUnitTest
```

## The scouter

- **SCAN** (rear camera): big tilted lens, the reticle hunts, locks onto a face and counts up to that person's power level.
- **POWER UP** (selfie): small lens in the corner, the 3D Saiyan hair, aura and eyes on you, charged by screaming.
- Works in portrait and landscape (the rest of the app stays portrait). In landscape the lens sits on the left with the housing at your ear, controls on the right.
- The lens is a physical object: glass thickness, bevel, tilt-driven glare, hex grid, tick ring, and it sways with the gyroscope.

### Power model (no randomness)

`P = base x 10^(6 x ki)`

- **base** comes from face proportions (face aspect, eye span, eye to mouth), averaged over frontal frames, so the same person reads about the same number every time.
- **ki** rises only while a **scream** is on, and only after it has lasted 300 ms. A louder scream charges faster and reaches a higher ceiling (`0.15 + 0.85 x strength^1.3`), so the top forms need a real full-lung effort. It holds 1.2 s after the scream, then fades slowly.
- **Scream detection** follows the room: an adaptive noise floor, a scream is 16 dB above it with 5 dB hysteresis, and anything "screaming" for more than 6 s is treated as the room getting louder. Talking, music, coughs and door slams do not charge it.
- Holding the power number charges steadily (no mic, emulator, accessibility).
- Super Saiyan Blue is locked until you wish for it with all seven Dragon Balls; until then power is capped just under it.

Tune everything in the `power` block of `app/src/main/assets/config.json`.

### 3D hair

`ui/screens/Hair3D.kt` builds a procedural mesh (skull cap plus about 40 leaf-shaped spikes on curved spines), rotates it with the head pose from ML Kit (roll, yaw, pitch), projects it with mild perspective and draws it with `Canvas.drawVertices`: per-vertex lighting (wrapped diffuse, strand highlight, rim, root occlusion), a strand texture, back-face culling and depth sorting, and the face oval cut out so the hair sits behind the forehead. Black at base, glowing gold for Super Saiyan, blue for Blue.

## Testing on the emulator

- Start the emulator with a portrait photo as the virtual-scene poster: `emulator -avd <name> -virtualscene-poster wall=<photo.jpg>` (in Git Bash set `MSYS_NO_PATHCONV=1`).
- Open POWER UP or SCAN, flip to the rear camera, then run `adb emu automation play <sdk>/emulator/resources/macros/Walk_to_image_room` so the camera faces the poster.
- `adb shell input swipe <x> <y> <x> <y> 9000` on the power number holds it to charge.
- Landscape: `adb shell settings put system accelerometer_rotation 1` then `adb emu rotate`. The virtual camera turns away from the poster when rotated, so check face tracking in landscape on a real phone.
- Radar: set a location in Extended Controls > Location. Outside the bundled city packs the radar runs in training mode with seven practice balls nearby.

## Layout

| Path | What it holds |
| --- | --- |
| `app/src/main/assets/config.json` | Power model, form thresholds, status words, radar ranges. |
| `app/src/main/assets/orbs/*.json` | Safe public-spot candidate packs per launch city. |
| `core/` | Config, save file, rules (`Game.kt`). |
| `power/` | Power engine, face signature, microphone DSP, ML Kit face contours and selfie segmentation. |
| `radar/` | Deterministic ball placement, geo math. |
| `sensors/` | Compass, gyroscope tilt (remapped for landscape), location. |
| `ui/screens/` | Welcome, Home, Scouter (`ScouterScreen`, `LensOverlay`, `Hair3D`, `MirrorFx`), Radar, Wish, Settings. |

## Theme assets and credits

| Asset | Source | License |
| --- | --- | --- |
| Saiyan Sans (title lettering) | Ben Palmer, tboyonline.com | Freeware, link back requested |
| DBSScouter (scouter script numerals) | Hackesta, github.com/haideralipunjabi/DBSScouterFont | SIL Open Font License 1.1 |
| Bangers, Orbitron | Google Fonts | SIL Open Font License |
| Dragon and ki icons (`res/drawable/gi_*`) | game-icons.net, by Lorc and Delapouite | CC BY 3.0 |
| Dragon balls, Shenron, warrior, radar and scouter art | Drawn in code for this app | Project |

Dragon Ball is © Bird Studio / Shueisha / Toei Animation. This is an unofficial fan project. Using the franchise names and look is fine for a personal build; do not publish it on an app store without a license.
