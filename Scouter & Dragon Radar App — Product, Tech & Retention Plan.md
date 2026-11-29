# Scouter & Dragon Radar App — Product, Tech & Retention Plan

Nov 29, 2026 · @cuongphamduc

A camera-first fan-fantasy app: your voice and anger set a power level on a worn-looking scouter lens, a hand-held radar finds seven hidden orbs in your city, and one persistent warrior grows from every scan you make.

## Vision

The app sells a single feeling: *I am wearing the device.* Everything is built to protect that feeling and to give people a reason to open the app tomorrow.

| Pillar | What the user feels | Feature |
| --- | --- | --- |
| Wear it | A green lens sits in front of the world, with a bezel, a lock-on reticle and a glitching number | Scouter (Feature 1) |
| Power up | My scream and anger visibly push the number up, and my hair and aura change when I pass a threshold | Scouter + Mirror mode |
| Hunt | A palm-sized radar pings, blips drift toward me as I walk, I find a real-world orb | Radar (Feature 2) |
| Grow | Every scan and fight changes my own warrior, and losing to someone stronger costs me | Retention system |

### Decisions already made in this plan

- **The number is entertainment, not measurement.** It must feel right and reward screaming, never claim to be accurate. Body shape only nudges a small base value.
- **The radar draws no map.** It is a custom green grid with blips, exactly like your reference. Safe orb locations come from a data pack bundled in the app.
- **One warrior per player,** and every scan feeds it. This is the retention engine, not an add-on.
- **Original names and art.** The two reference images are Dragon Ball screenshots. They are mood references only; section 7 explains why shipping that IP gets an app rejected.

* **Local only, no cloud.** No account, no server, no upload. Game rules, orbs and progress all run and are saved on the phone. Section 5 lists what this costs.

### Working assumptions

- Platforms: iOS and Android, phones from the last four years.
- Audience: anime fans aged 16 to 35.
- Working title: **Aura Scanner** (placeholder, replace after a trademark check).

## Feature 1: Scouter

The scouter is a lens that tints the live camera, locks onto a person, and shows a power number that climbs while the user screams or glares.

### The worn-device look

The lens covers roughly 85% of the screen and leaves a visible ring of untinted camera feed around it. That ring is what makes it feel worn rather than full-screen.

- **Lens:** rounded rectangle inset about 6% left and right and 8% top and bottom, translucent green tint, dark bezel, faint scan lines and glare.
- **Parallax:** the lens shifts 6 to 10 px against phone motion (gyroscope), so it seems to float in front of the eye.
- **Side module:** a plastic earpiece shape on one edge, like the white block in your reference. Tapping it toggles the scouter.
- **Readouts:** top-left label block, top-right recording-style data lines, center reticle (ring plus four red triangles), large power number at the bottom.
- **Glyphs:** an original alien-style numeral font drawn for this app, with a Latin-digit fallback setting. Do not reuse the franchise script.

### Lock-on sequence (about 1.5 seconds)

1. Reticle hunts for a person (face or body detected).
2. Four triangles contract onto the target and the device beeps three times with a haptic tick.
3. The number ticks up quickly, then settles.
4. A status word appears: Civilian, Fighter, Elite, Legend.
5. If the live power passes the lens limit, the lens cracks, the number glitches, and the screen flashes. This is the shareable moment.

### Power engine (entertainment-grade)

The power level is a base value from posture and build, multiplied by a live "ki" score that grows with voice, expression and motion.

```latex
P = B \times 10^{\,D \cdot S}
```

`B` is the base (5 to 2,000), `S` is live ki from 0 to 1, and `D` is the dynamic range (start at 6, tune in testing). Because the exponent is linear in `S`, a long hard scream moves the number by orders of magnitude, which is what makes the climb feel dramatic.

| Signal | How it is measured | Weight in S |
| --- | --- | --- |
| Voice (V) | Loudness against the user's calibrated quiet baseline, pitch rise, brightness of the sound, how long it is sustained. Voice-activity detection filters out music. | 45% |
| Face (F) | Brow-down, eye-squint, nose-sneer, jaw-open and mouth-funnel scores from an on-device face landmarker | 30% |
| Motion (M) | Frame-to-frame landmark speed, so shaking and lunging count | 15% |
| Pose (K) | Fists, flexed elbows, wide stance from pose and hand landmarks | 10% |

Two behaviours make it feel like the manga:

- **Charge integrator.** `S` is not the raw reading. It is a charge value that rises while signals are high (attack about 150 ms) and falls slowly (decay about 2 s). Screaming longer keeps pushing it higher.
- **Calibration.** First launch asks for a quiet breath and one full yell, then sets the user's own range. A whisper-quiet user and a loud user both reach the same tiers.

**Base value `B`** comes from shoulder-to-torso ratio, silhouette area relative to face size, and stance. It is clamped so body type changes `B` by at most about 2x. The UI never shows words about weight or build.

### Scanning other people

- Rear camera, person detection, same lens and lock-on.
- Others do not scream, so their value is `B` from stance and size, plus their motion and expression, plus a bounded random factor seeded by scan time. It is labelled "estimated".
- Nothing leaves the phone. No face images are stored or uploaded, and the app has no server.
- Add a first-scan notice and a one-tap hide for faces in shared clips. Consent and data rules (Thailand's PDPA, GDPR) need a lawyer's review before launch.

### Turning the scouter off: Mirror mode and transformations

With the scouter off the front camera shows the user clean, and the same engine keeps running in the background. Crossing a threshold changes their hair and aura live.

| Tier | Live power | Hair | Aura and effects |
| --- | --- | --- | --- |
| 0 Base | under 10,000 | None | None |
| 1 Charged | 10,000 to 99,999 | Hair lifts and sways | Thin white rim glow around the body outline |
| 2 Surge | 100,000 to 999,999 | Hair stands up | Red-orange aura, ground dust, light screen shake |
| 3 Golden | 1,000,000 and up | Spiky gold hair mesh anchored to the head | Yellow flame aura, lightning sparks, teal eye tint |
| 4 Golden II | 50,000,000 and up | Longer, sharper spikes | Larger aura, constant lightning, shockwave pulses |
| 5 Ascended | 1,000,000,000 and up | Blue-white hair | Blue-white aura, ground cracks, audio rumble |

Thresholds live in a config file bundled with the app, so they are re-tuned through app updates. Tier names are placeholders (section 7).

- **Debounce:** the level must hold above a threshold for 0.8 s to trigger, and must fall 15% below to drop. No flicker.
- **Transition:** a white flash, a shockwave ring and a short roar sound, about 1 s.
- **Retention hook:** a tier only shows permanently once the user's warrior has earned it. Before that it flickers as a preview, so the user wants to grow the warrior (section 4).

### How the effects are drawn

- **Aura:** a person-segmentation mask, dilated and fed into an animated noise shader that scrolls upward like flames.
- **Hair:** a hair-segmentation mask recolours the real hair, and a spiky 3D hair mesh is attached to the head using the face landmarker's head-pose matrix.
- **Lightning and dust:** GPU particles on top.
- **Build or buy decision for the spike:** custom pipeline (on-device landmarker and segmentation models plus a Unity or native renderer) versus a face-effects SDK such as Snap Camera Kit with Lens Studio or Banuba. Section 6 compares them.

## Feature 2: Orb Radar

The radar is a round green grid held in a hand, with a red triangle at the center and yellow blips for orbs. It needs GPS and a compass, and it works fully offline. It does not need a map on screen.

### What the screen shows

- A hand-and-device illustration in the lower half of the screen, a sky-colored backdrop above it. The round green screen is the only interactive area.
- Grid lines, a red triangle for the user, and yellow blips marked with a star count, matching your reference.
- The grid rotates with the phone's compass heading, so a blip straight ahead is always "up".
- A sweep ping every 2 s. Blips pulse brighter on the sweep.
- Closer orb means faster haptic ticks and a higher beep pitch (a hot and cold feel).
- A range button cycles the radar zoom.

Blip position on the round screen:

```latex
\theta = \text{bearing}(user \to orb) - \text{heading}, \quad r = \min\!\left(\tfrac{d}{R}, 1\right) \cdot r_{screen}
```

Here `d` is the distance to the orb, `R` the radar range and `r_screen` the radius of the round screen in pixels. Orbs outside `R` are hidden.

### Radar upgrades (also a retention lever)

| Radar level | Range `R` | How it is earned |
| --- | --- | --- |
| 1 | 500 m | Start |
| 2 | 2 km | Warrior rank Fighter |
| 3 | 10 km | Collect 7 orbs once |
| 4 | 30 km | Season reward |

The ranges are starting values to tune in the pilot.

### Placing seven orbs at persistent coordinates

The same orb must be at the same spot every day, for every user in that area, until the weekly cycle ends.

1. **Candidate points, built once.** Before release, prepare safe, public, walkable points from OpenStreetMap data: parks, plazas, public squares, riverside paths, transit-station forecourts, temple grounds. Exclude roads, water, private land, schools, hospitals, military sites and cemeteries. Index them by H3 cell and ship them inside the app as a compact file per launch city (a few MB).
2. **Regions and cycles.** Split the area into H3 resolution-5 regions (about 250 km² each). Each region has a 7-day cycle that starts Monday 00:00 local time, read from the phone's clock.
3. **Deterministic seed.** `seed = hash(app_secret + region_id + cycle_id)`. A seeded generator picks seven candidates for orbs 1 to 7. Every phone running the same app version computes the same seven spots, so friends find the same orbs with no server. The phone saves the result so the spots never move mid-cycle.
4. **Spread rules.** Minimum 400 m between orbs. Three within about 3 km of the region's busiest area, three within about 10 km, one within about 30 km. Sparse regions fall back to a larger area.
5. **Reveal by range.** The phone computes the distance to each orb in the current and neighbouring regions and shows only those inside the radar range.
6. **Shared coordinates, personal copies.** Everyone sees the same spots. Each user's catches are saved on their own phone, so nobody can steal an orb.
7. **Coverage.** The radar works only in cities that have a pack in the app. Outside them, show a friendly "no signal here yet" screen and offer a training mode.

### Collecting an orb

- Must be within 30 m, then hold the button for 3 s with a charging animation.
- The phone samples its location five times over those seconds.
- Checks on the phone: horizontal accuracy 25 m or better, travel speed since the last catch under about 12 m/s, Android mock-location flag off, and no backwards jump in the clock.
- One catch per orb per user per cycle, saved in the local database.

This is the part that gets attacked. Pokémon GO has been fighting GPS spoofing since launch ([Schneier](https://www.schneier.com/?p=11354), [Verisoul](https://www.verisoul.ai/articles/outsmarting-the-spoofers-advanced-geolocation-security-for-gaming)). With no server, a determined cheater on a modified phone can still bypass these checks. That is acceptable in a single-player game, which is why the plan has no global leaderboards or prizes.

### The wish

Collect all seven orbs in one cycle to summon an original dragon cinematic and pick one reward:

- Permanent warrior power boost of 2%
- A cosmetic aura or lens skin
- A pack of Senzu-style healing items
- A streak shield
- One radar-range charge

After a wish, the user waits for the next cycle. That naturally creates a weekly return.

### Safety rules

Early location games saw players threatened, mugged or arrested for trespassing ([Tripwire](https://www.tripwire.com/state-of-security/emerging-threats-posed-reality-gaming)). Build the protections in from the start:

- Orbs only on public, daytime-appropriate spots; hide unsafe or restricted areas with a block list.
- Radar interaction locks above walking pace, so nobody uses it while driving.
- A first-run safety notice and a visible "I am in a safe place" prompt before the first collect.
- No orbs inside private buildings, and a one-tap report for a bad location.
- Battery: GPS at 1 Hz only while the radar is open. Background alerts use the phone's region monitoring only.

## Retention: one warrior that grows from every scan

Each user owns one original warrior whose Battle Power (BP) rises when they scan and win, and falls a little when they pick a fight they cannot win. Both features feed it, so neither is a one-time novelty.

### The warrior

- **Creation:** an original anime-style fighter. The user picks face, hair, outfit color and aura color. It is never a franchise character.
- **Stats:** BP (starts at 100), Rank (Rookie, Fighter, Elite, Legend), Stamina (5 fights, one regenerates every 4 hours), Healing items, Radar level, Orb collection.
- **Tiers unlock permanently** as BP grows, so the Mirror mode transformations become something the user earns, not a filter they get on day one.

### The core loop

&#91;embedded content: core retention loop · 5 steps around one warrior\]

A scan leads to a fight, the fight changes the warrior's power, new power unlocks visible rewards, and those rewards plus the daily and weekly hooks bring the user back to scan again.

### A fight, step by step (about 45 seconds)

1. The user scans a person. The lens shows the target's estimated power next to the warrior's BP.
2. **Power up:** a 5-second scream charge. The live power from Feature 1 becomes a temporary multiplier on the warrior, from 1x up to 3x.
3. An auto-duel plays: the user's avatar against a glowing silhouette of the target. The target's face is never shown.
4. The result applies. BP changes, a shareable 6-second clip is saved, and the next target or the home screen follows.

### Result rules

Let `r` be the target's power divided by the warrior's effective power (BP times the scream multiplier).

| Ratio `r` | Outcome | BP change |
| --- | --- | --- |
| under 0.5 | Win, labelled "too weak" | +0.1% (diminishing returns stop farming) |
| 0.5 to 1.0 | Win | +0.5% to +1.5% |
| 1.0 to 1.5 | Contested, win chance below | Win +3% to +6%, loss -1% to -2% |
| over 1.5 | Overmatched. A warning appears first | Loss -2%, plus a small "brave" consolation reward |

```latex
p_{win} = \frac{1}{1 + e^{\,4\,(r - 1)}}
```

That gives 50% at `r = 1`, about 27% at `r = 1.25` and about 12% at `r = 1.5`. Your rule, that attacking someone stronger costs you power, is the last two rows.

**Loss guardrails.** Pure loss aversion makes people quit, so:

- Daily loss cap of 5% of BP.
- BP never falls below the floor of the current rank, so ranks are never lost.
- A healing item cancels one loss.
- Novice protection: no losses for the first three days.
- Every fight gives at least +0.1% BP, so the number always moves up on average.

### Hooks by cadence

| Cadence | Hook | Why the user returns |
| --- | --- | --- |
| Every session | Scan, scream, fight, number goes up, clip saved | Instant reward in under 2 minutes |
| Daily | Stamina refills. A daily training challenge such as a 10-second sustained scream. A 7-day streak gives a healing item. | Streak and a full stamina bar |
| Weekly | Orb cycle resets on Monday. Personal weekly records to beat. Wish cooldown ends. | Fresh orbs and a ranking to defend |
| Seasonal (4 to 6 weeks) | New aura skins, a themed event and a radar-range reward, shipped as app updates | Collection and status |
| Social | Friend duel by QR code or Bluetooth (both sides consent, no server). Rival tracking on each phone. Share an orb spot as a code or a screenshot. | Someone to beat and someone to hunt with |
| Outside the app | Local notification when an orb is within 1 km. Stamina full. Streak at risk. Maximum one notification a day. A home-screen widget showing BP, streak and the nearest radar ping. | A reason to open it without being asked |
| Comeback | After 3 idle days, a "retreat training" bonus doubles the next three gains | Lapsed users have a soft landing |

### Growth and virality

- Every transformation and every lens-crack saves a 6-second clip with a small watermark and a share button. This is the cheapest acquisition channel for a visual app like this.
- A friend duel by QR code is the safest and most consensual way to get a second person into the app, and it works with no server.

### Monetization that does not break the loop

- Sell cosmetics: aura skins, lens colors, radar skins, hair meshes.
- Sell a season pass and capped stamina refills.
- **Never sell BP directly.** If power can be bought, scanning and fighting stop meaning anything and retention collapses.

### Retention targets (assumptions to test, not sourced benchmarks)

| Metric | Closed beta target | Soft launch target |
| --- | --- | --- |
| Day 1 | 35% | 40% |
| Day 7 | 15% | 20% |
| Day 30 | 6% | 10% |
| Fights per active day | 3 | 4 |
| Users who collect an orb in week 1 | 40% | 50% |

## Technical architecture

The whole app runs on the phone. There is no account, no server and no upload: camera frames, audio, location and progress stay on the device.

&#91;embedded content: local-only architecture · one device\]

The power engine drives the lens, the transformation effects and the fight multiplier. The radar combines GPS and compass with the on-device orb engine. Integrity checks run before any claim or fight is saved to the local database.

### Recommended stack

| Layer | Recommendation | Alternative |
| --- | --- | --- |
| Client, 3D and effects | Unity 6 (C#): one codebase, strong shader and particle tools for aura and lightning | Native Swift and Kotlin with a shared renderer |
| On-device vision | MediaPipe Tasks: [Face Landmarker](https://developers.google.com/edge/mediapipe/solutions/vision/face_landmarker/ios), [Pose Landmarker](https://developers.google.com/edge/mediapipe/solutions/vision/pose_landmarker), hand and segmentation tasks. Google lists Android, iOS, web and Flutter support ([overview](https://developers.google.com/edge/mediapipe/solutions/agents)). | Apple Vision, ML Kit |
| Face effects | Custom shaders and a head-attached hair mesh | Snap Camera Kit with Lens Studio, or Banuba (section 6) |
| Audio | Platform mic input plus your own DSP: loudness, spectral brightness, pitch, duration | None needed |
| Game logic and storage | C# game rules with SQLite on the device | Room (Android), Core Data (iOS) |
| Orb data | Safe-spot packs built before release from OpenStreetMap, indexed by the H3 grid, bundled inside the app | Optional static pack download from a plain file host, with no backend logic |
| Integrity | Android mock-location flag, accuracy and speed checks, clock-jump check. On iOS, the location-source information flag (*from memory*, iOS 15 and later). | Accept that a determined cheater wins |
| Alerts and widgets | Local notifications, region monitoring, a home-screen widget | None |
| Config | A JSON file bundled with the app: tier thresholds, radar ranges, spread rules | None |
| Analytics | Nothing sent. Use the aggregate numbers in App Store Connect and Google Play Console, plus a tester-only debug screen with on-device counters | Opt-in analytics later, if you decide to |

The Unity choice needs a spike. Check that a maintained MediaPipe-to-Unity bridge runs at target frame rate on mid-range phones. If it does not, move the camera pipeline to native code and keep Unity only for rendering.

### What changes without a cloud

| Capability | Local-only answer | Cost |
| --- | --- | --- |
| Same orbs for everyone | Shared seed and a bundled pack give every phone identical spots | New cities and rule changes need an app update |
| Leaderboards | Personal records and streaks instead of global rankings | No city or world competition |
| Friends | Duels by QR code or Bluetooth, both sides consent | Both people must be together in person |
| Cheating | Local checks only | A modified phone can fake location or time. Fine for a single-player game, so offer no prizes. |
| Notifications | Local notifications and region monitoring | No server-triggered pushes, such as live events |
| Moving to a new phone | Export and import file, plus OS backup | Progress is lost if the user does neither |
| Measuring retention | Store console aggregates, tester interviews, a debug counters screen | Much less visibility than product analytics. Plan beta sessions with real users. |

### Data model

- `warrior` (BP, rank, stamina, unlocked tiers, radar level)
- `scans` (target power, ratio, outcome, BP change). No image is stored.
- `ball_claims` (region, cycle, orb number, time, check result) and `wishes`
- `friends` (names and last duel results received by QR or Bluetooth)
- `settings` and `records` (personal bests, streaks)
- Orb positions are not stored. They are recomputed from the seed and the bundled pack.

### Performance and battery

- Run vision models at 15 to 30 fps and render at 60 fps. Drop ML to 15 fps when the phone heats up.
- Test on three device tiers. The effect must hold 30 fps on a mid-range phone, or it is cut back.
- GPS only runs while the radar is open.

### Privacy

- Frames, audio, location and progress stay on the phone. The app has no server to send them to, and the privacy policy says so.
- Ask for camera, microphone and location permissions at the moment each feature is first used, with a plain reason.
- Age gate and a store rating appropriate to a camera, microphone and location app. Minors need extra care under GDPR and similar rules.
- The phone's own backup (iCloud or Google backup) may copy the database. Say so in the policy.
- Deleting the data means a reset button plus uninstalling. Have a lawyer review PDPA and GDPR duties anyway, because scanning other people is still personal-data processing on the device.

## Where to get assets

Most of what you need is free and safe to ship, except the three things that make the app recognizable: the warrior, the lens art and the aura. Make those original. Prices and licenses below were checked on 2026-11-29 where a link is given; items marked *from memory* need a license check before you rely on them.

### HUD, lens and fonts

| Need | Source | License as stated | Notes |
| --- | --- | --- | --- |
| Panels, buttons, sliders | [Kenney UI Pack - Sci-Fi](https://www.kenney.nl/assets/ui-pack-sci-fi) | CC0, 130 files | Safest starting point, no attribution |
| Sci-fi HUD set, PSD and vector | [SunGraphica free Sci-Fi UI](https://sungraphica.itch.io/free-sci-fi-ui) | Creative Commons Attribution 4.0 | Attribution required in the app credits |
| Larger UI kit | [Ultimate Sci-Fi UI Kit (Hazestorm)](https://hazestormstudio.itch.io/ultimate-sci-fi-ui-kit) | Page lists CC0 | Free version plus paid Pro |
| Premium HUD kits | [Envato Elements](https://elements.envato.com/futuristic-game-ui-with-hud-DJ6DW6Y) | Commercial license, subscription from $16.50 a month | Check that the license covers apps you sell |
| HUD fonts | Kenney fonts (CC0 per Kenney's support page, see [listing](https://opengameart.org/node/189804)); Orbitron, Rajdhani, Share Tech Mono on Google Fonts (*from memory*: SIL Open Font License) | Mixed | Use for Latin text only |
| Lens, reticle, glyph numerals | Draw in Figma or Illustrator, or commission | You own it | The alien-style numerals must be original, not the franchise script |

### Sound

| Need | Source | License as stated | Notes |
| --- | --- | --- | --- |
| Beeps, lock-on, glitch | [Kenney Sci-fi Sounds](https://kenney.nl/assets/sci-fi-sounds) (70 files), [Kenney UI Audio](https://kenney.nl/assets/ui-audio) | CC0 | Clean and game-ready |
| Big impacts, rumbles, energy | [Sonniss GDC bundle](https://app.cinevva.com/guides/free-sound-effects-music), latest release [GDC 2026](https://rekkerd.org/sonniss-releases-gdc-2026-game-audio-bundle/) | Royalty-free, commercial, no attribution | One stated restriction: no AI or ML training with the files |
| One-off effects | Freesound | Per sound: CC0, CC-BY or CC-BY-NC | Filter to CC0 only |
| Quick UI sounds | Mixkit | Mixkit free license | Read the terms for in-app use |
| Scream, charge-up, roar, wish chant | Record your own voice actors | You own it | The sound users hear most, so make it yours |

### Warrior, hair and animation

| Need | Source | Notes |
| --- | --- | --- |
| Original warrior design | Commission on ArtStation, itch.io creators or Fiverr | Get a written assignment of all commercial rights and the layered source files |
| Anime-style 3D avatar base | VRoid Studio (*from memory*: free, check Pixiv's commercial terms) | Good for a customizable warrior |
| Low-poly bodies, props | Kenney 3D and Quaternius (*from memory*: CC0) | Fine for prototypes |
| Animations | Mixamo (*from memory*: free with an Adobe account, check terms) | Idle, charge, punch, hit reactions |
| Spiky hair meshes | Model in Blender, or commission | Needs several silhouettes per tier |

### Aura, lightning and screen effects

- **Build the aura shader yourself.** It is the product's signature, and a mask-edge noise shader is a small piece of work.
- Particle packs on the Unity Asset Store or Fab (paid, per-seat licenses) cover lightning, dust and sparks.
- Banuba's asset store lists 1,000+ AR effects ([Banuba](https://www.banuba.com/blog/best-augmented-reality-react-native-sdks-tested)). This is a vendor claim.

### Build or buy for the camera effects

| Option | What it gives | Caution |
| --- | --- | --- |
| MediaPipe Tasks | Free on-device face and pose landmarks, plus segmentation. Pose gives 33 3D landmarks ([Google](https://developers.google.com/edge/mediapipe/solutions/vision/pose_landmarker)). Holistic combines face, pose and hands ([Google](https://developers.google.com/edge/mediapipe/solutions/vision/holistic_landmarker/android)). | You write the renderer |
| Snap Camera Kit with Lens Studio | A Banuba comparison says it is free with mandatory branding removed as of 2025 ([Banuba](https://www.banuba.com/blog/best-face-filters-sdks-comparison)) | The source is a competitor. Confirm in Snap's own terms. Effects are built in Lens Studio, so the pipeline is Snap's. |
| Banuba Face AR SDK | Segments hair, skin, eyes, lips and eyebrows, plus hair coloring ([Banuba](https://www.banuba.com/blog/banuba-ar-sdk-vs-deepar-sdk)) | Commercial license, vendor-written comparison |
| DeepAR | Visual editor. Banuba's comparison says hair-only segmentation. | Same caution |

**Recommendation:** prototype on MediaPipe plus Unity first. If hair or aura quality or frame rate falls short on mid-range phones, test Snap Camera Kit next, then Banuba.

### Maps and location (build-time data, and radar art)

- **Radar visual:** draw it as vector art. It needs no map tiles.
- **Safe-spot data:** OpenStreetMap (*from memory*: ODbL, attribution required and share-alike on derived databases, confirm with a lawyer) and the H3 grid library (*from memory*: Apache 2.0).
- **If you add a visible map mode later:** Mapbox Standard can hide place, POI, road and transit labels through style options ([Mapbox](https://docs.mapbox.com/map-styles/standard/api/)). Its mobile SDKs are billed per monthly active user ([Mapbox](https://docs.mapbox.com/help/getting-started/maps.md)). MapLibre is an open-source fork of Mapbox GL JS ([Mapbox docs](https://docs.mapbox.com/help/dive-deeper/mapbox-in-maplibre/)).

### Rules for every asset

- Keep a manifest: file, source URL, license, date downloaded, attribution needed. One spreadsheet is enough.
- Put CC-BY attributions on an in-app credits screen.
- Do not ship anything extracted from the anime or manga, including the two reference images you attached. Use them to brief artists, not as files in the build.

## IP and store-policy risk

An app that copies Dragon Ball's names, designs and screens is likely to be rejected by the app stores or taken down later, and it exposes you to claims from the rights holders. Design it as *inspired by*, with everything recognizable replaced. This is a product risk note, not legal advice, so get an IP lawyer to review before you spend on art.

Both stores have rules that apply here: Apple's App Review Guidelines on intellectual property (section 5.2) and Google Play's intellectual-property and impersonation policy. Calling an app a fan project or a parody does not remove the risk.

### What to replace

| Franchise element | Risk | Use instead |
| --- | --- | --- |
| Names: Scouter, Dragon Radar, Dragon Ball, Super Saiyan, Kamehameha, character names | Trademarks and character rights | Original names, for example Aura Scanner, Orb Radar, Star Orbs, Golden Surge |
| The alien script in your reference screenshot | Part of the franchise's visual identity | An original glyph alphabet drawn for the app |
| Orange balls with red stars | A signature design | Original orbs with a different material, shape language and marking |
| The exact green round radar with a hand-held framing | Close copy of a specific prop | Keep the idea (green grid, blips, center marker) but own the bezel, proportions and animation |
| Spiky golden hair, specific aura shapes and colors as a set | Character-defining look | Original spike silhouettes, a different palette progression, no copy of canonical transformations |
| Goku and other characters as your warrior | Direct character copying | A customizable original warrior |
| Audio, music and catchphrases from the show | Copyright | Original sound, original lines |

### Options

1. **Original IP (recommended).** Same mechanics, new fiction. The loop in section 4 does not depend on the franchise.
2. **License the franchise.** The only route to ship the real names and art, but it takes a licensing deal with the rights holders, which is unlikely for a small team.
3. **Ship the franchise look and hope.** Expect a rejection at review or a takedown after launch. Not recommended.

### Other store and legal checks

- Location-based apps need a clear reason string for location access and a visible safety notice.
- Apps that record the camera and mic need clear permission prompts and a privacy policy that matches what the code does.
- Scanning strangers needs a privacy review. See the on-device and no-upload rules in sections 2 and 5.
- Check trademarks for Aura Scanner and the final feature names in every launch market before you commission branding.

## Roadmap

Ship the retention loop before the radar, and prove each gate with real testers before starting the next phase.

&#91;embedded content: roadmap · 4 phases, 4 gates\]

The week counts assume a team of about five: one Unity and graphics engineer, one gameplay and local-data engineer, one part-time artist, one product and design lead, and a part-time QA tester. Treat it as an estimate to revise after Phase 0. The gate numbers are targets, not sourced benchmarks.

### First tasks

- [ ] Lawyer review of the names, the IP plan and the privacy approach
- [ ] Spike: scream-to-power curve tested on 10 phones with different voices
- [ ] Spike: hair and aura effect at 30 fps on a mid-range phone
- [ ] Brief an artist: warrior, lens, reticle and glyph numerals
- [ ] Start the asset manifest spreadsheet
- [ ] Choose the pilot city for orbs and build its candidate-point list

### Open questions

- Which platform ships first, iOS or Android?
- Which city is the pilot, and is Bangkok your first market?
- Is there a budget for commissioned art, or will the first build use free packs only?
- Should fights against strangers be allowed at launch, or friend scans only, given the privacy risk?

* With no server, cheating cannot be stopped and there are no global leaderboards. Is that acceptable?
* Which launch cities get a bundled orb pack first?
