# Crater Command

A 16-bit destructible-terrain artillery warfare game for Android (and RoboVM iOS ready) built with **libGDX 1.14.2** and **Kotlin**.

## Screenshots

| Title | Battlefield | Armory Shop | Campaign | Settings |
|---|---|---|---|---|
| ![Title](docs/store-assets/title.png) | ![Gameplay](docs/store-assets/gameplay.png) | ![Shop](docs/store-assets/armory.png) | ![Campaign](docs/store-assets/campaign.png) | ![Settings](docs/store-assets/settings.png) |

## Features

- **Destructible 640x360 Pixel Terrain & Falling Dirt:** Procedural terrains across 5 biomes (**Alpine Peaks**, **Red Canyon**, **Volcanic Caldera**, **Arctic Glacier**, **Neon Wasteland**) with cratering, scorch charring, bedrock strata, destructible bridges, subterranean ammo caches, and cellular falling-dirt slumping with parachute-mitigated tank drops.
- **22 Ordnance Weapons & 10 Defense/Gear Systems:** Standard & nuclear warheads, Split-5 MIRV & Hydra-9 Salvo, Chaos Burst, Hill/Siege Rollers, Skipper Charge, Tunnel Auger, Drill Torpedo, Excavator Blast, Mound Mortar, Mud Surge, Span Bridge, Self Unbury, Napalm/Inferno Gel, Beam Cannon laser, Arc Plasma, Spotter Flare, plus 5 Shield tiers, Chute Pack, Drive Fuel, Power Cell, Homing Fin, and Impact Fuse.
- **7 Boundary Wall Modes & Weather Fronts:** Open Sky, Concrete, Padded, Rubber, Spring, Wraparound, and Random walls, paired with stratified Jetstream wind and Clear / Crosswind Gust / Ion Static / Ash Fall weather events.
- **15-Stage Iron Ridge Campaign + 5 Quick Presets + Pass & Play:** Solo campaign with 1-3 star mastery, 8 distinct AI personalities (Rookie, Direct, Ricochet, Bracket, Tactician, Calculator, Overlord, Mystery), Sequential & Simultaneous turns, and a Pass-Device Privacy Curtain for 2-6 local humans.
- **Touch-First Landscape Ergonomics:** Two-stage sky vector drag + precision steppers (`>= 48 u`) + explicit `FIRE` button (never misfires on release), 2-finger pinch-zoom & pan, 1-finger `CAM` mode, `1x/2x/3x` fast-forward, and 5-tab Armory Shop with one-tap `AUTO-EQUIP`.
- **100% Offline-First:** Zero `INTERNET` permission, zero telemetry, zero ads.

## Architecture

```text
crater-command/
├── core/        # JVM 11 libGDX core + pure-Kotlin sim/ (zero android.* or gdx.* in sim/)
├── app/         # Android launcher (JVM 17, minSdk 26, compileSdk/targetSdk 36, 16 KB ELF, R8)
└── ios/         # MobiVM / RoboVM 3.0.2 Universal iPhone + iPad launcher (JVM 11)
```

## Build & Verify

Requires JDK 17+ (e.g., Android Studio's bundled JBR) and Android SDK 36.

```bash
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
  ./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
```

## License

MIT License - see [MIT](LICENSE) for details.
