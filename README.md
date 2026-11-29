# Scouter DBZ

Native Android build of the Scouter and Dragon Radar plan, styled as a Dragon Ball fan project: a camera lens that turns your voice and expression into a power number, a hand-held radar that finds seven hidden orbs, and one persistent warrior that grows from every scan. Everything runs on the phone. No account, no server, no upload.

## Run it

Requirements: Android Studio with SDK 37, JDK 25 (the Gradle toolchain downloads one if missing), a device or emulator on Android 8.0+ with a camera and microphone.

```
./gradlew installDebug
```

Then open **Scouter DBZ** on the device. First launch walks through the age gate, warrior creation and microphone calibration.

Run the JVM rule tests:

```
./gradlew testDebugUnitTest
```

## Testing on the emulator

- **Scouter:** the virtual-scene camera has no face, so after three seconds the lens offers "tap to lock manually". Hold the big number to charge if the host microphone is not routed in.
- **Mirror mode with a real face:** start the emulator with a portrait as the virtual scene poster, `emulator -avd <name> -virtualscene-poster wall=<photo.png>`, open Mirror mode, flip to the rear camera, then run the bundled camera macro `adb emu automation play <sdk>/emulator/resources/macros/Walk_to_image_room`. Holding the number charges up to Super Saiyan 2.
- **Fights:** an opponent above 1.5x your power is "overmatched", but there is still an upset chance (`fight.upsetChance` in config, higher with a louder scream) that pays 8 to 15 percent BP.
- **Radar:** set a location in Extended Controls > Location. The bundled orb packs cover Bangkok and Mountain View. Anywhere else, the radar runs in training mode and places seven practice orbs around you, the first one inside the 500 m starting range. Move the emulator location within 30 m of a blip to collect it.

## Layout

| Path | What it holds |
| --- | --- |
| `app/src/main/assets/config.json` | Tier thresholds, radar ranges, spread rules, fight rules. Tune here, ship as an app update. |
| `app/src/main/assets/orbs/*.json` | Safe public-spot candidate packs per launch city. |
| `core/` | Config loader, game state model, JSON save file, all game rules (`Game.kt`). |
| `power/` | Power engine (P = B x 10^(D x S), charge integrator), microphone DSP, ML Kit face contours and selfie segmentation analyzer. |
| `radar/` | Deterministic orb placement from a seeded generator, geo math. |
| `sensors/` | Compass and gyroscope, platform location source. |
| `audio/` | Synthesized beeps, glitch, roar; haptics. |
| `ui/screens/` | Onboarding, Home, Scouter and Mirror mode, Fight, Radar, Wish, Warrior, Settings. |
| `ui/components/` | Original glyph numerals, warrior vector avatar, shared panels. |
| `notify/`, `widget/` | Local daily reminder (max one a day) and the home-screen BP widget. |

## Deliberate simplifications

- Regions are lat/lon grid cells instead of H3 cells. Same effect, no native library.
- No pose model. Motion and stance come from the face landmarks. Mirror mode uses ML Kit selfie segmentation for the body silhouette (aura, rim light, sparks, lightning) and face contours for the hairline and eyes; when either is missing it falls back to effects around the face box.
- Shareable moments save a still snapshot, not a six-second clip.
- Friend duels use a short signed code shown as text and QR. Scanning a QR is replaced by pasting the code.

## Theme assets and credits

| Asset | Source | License |
| --- | --- | --- |
| Saiyan Sans (title lettering) | Ben Palmer, tboyonline.com | Freeware, link back requested |
| DBSScouter (scouter script numerals) | Hackesta, github.com/haideralipunjabi/DBSScouterFont | SIL Open Font License 1.1 |
| Bangers, Orbitron | Google Fonts | SIL Open Font License |
| Dragon and ki icons (`res/drawable/gi_*`) | game-icons.net, by Lorc and Delapouite | CC BY 3.0 |
| Goku artwork on the Home screen (`res/drawable-nodpi/goku_hero.png`) | pngkey.com, "Maky Z Goku" fan render | Personal use only, © Bird Studio / Shueisha |
| Dragon balls, Shenron, warrior, radar and scouter art | Drawn in code for this app | Project |

Dragon Ball is © Bird Studio / Shueisha / Toei Animation. This is an unofficial fan project. Using the franchise names and look is fine for a personal build; do not publish it on an app store without a license.
