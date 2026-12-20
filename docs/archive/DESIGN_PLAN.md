# Crater Command - 16-Bit Scorched Earth Spiritual Successor Design & Implementation Plan

## 1. Research Summary & Mobile Adaptation (*Scorched Earth*, 1991-1995)

### 1.1 Historical Overview & Core Design Pillars
*Scorched Earth* ("The Mother of All Games"), created by **Wendell Hicken** and released for MS-DOS shareware in 1991 (`v1.0`) through `v1.50` (1995), evolved classic 1970s/80s single-screen *Artillery* into a deep turn-based physics, terrain-engineering, and economic warfare sandbox for up to 10 players:
- **Version Progression (`v1.0` -> `v1.50`):** `v1.0` introduced procedural mountain terrain, pixel-level destruction, falling dirt, wind/gravity, core wall modes, and the between-round weapon shop. Later `v1.2x-v1.50` updates expanded wall behaviors (Padded, Spring, Random/Erratic), added Simultaneous and Synchronous firing modes alongside Sequential turns, introduced Lasers and Super Mag shields, fixed 32-bit score overflow, and added the Free Market dynamic economy.
- **Core Gameplay Pillars:**
  1. **Ballistic Artillery Loop:** Players dial Elevation Angle (`0-180` deg) and Launch Power (`0-1000`, capped by remaining hull integrity unless boosted by Batteries). Play supports **Sequential** (one tank fires at a time), **Simultaneous** (all tanks plot secretly, then fire together), and **Synchronous** hybrid turn resolution.
  2. **Procedural Destructible Terrain & Falling Dirt:** Each round generates a fresh mountain/valley/canyon heightfield. Warheads carve craters directly out of the terrain bitmap. With **Falling Dirt** enabled, unsupported overhanging earth collapses downward under gravity, burying tanks or dropping perched tanks into pits (inflicting fall damage unless caught by a **Parachute**).
  3. **Wind, Gravity & Air Viscosity:** Configurable gravity, maximum wind speed (with optional per-turn wind shifts), and atmospheric drag bend trajectories and turn high-angle lobs into calculated gambles.
  4. **Seven Boundary / Wall Modes (Color-Coded Arena Borders):**
     - **None (Open Sky):** Shells fly off-screen through extended airspace and can arc back in.
     - **Concrete (White):** Shells detonate immediately on contact with left, right, or ceiling walls.
     - **Padded (Green):** Shells bounce back with damped velocity.
     - **Rubber (Red):** Shells ricochet with near-elastic velocity retention for trick bank-shots.
     - **Spring (Cyan):** Shells bounce back with an added speed boost.
     - **Wraparound:** Left and right screen edges wrap seamlessly across the arena.
     - **Random / Erratic:** Randomly assigns wall behavior per round or dynamically per turn.

### 1.2 Classic Weapon & Defense Taxonomy (`v1.50`)
*Scorched Earth*'s strategic depth comes from how every round reshapes both geometry and economy:
- **Standard & Nuclear Shells:** Baby Missile (free unlimited baseline), Missile, Baby Nuke, Nuke.
- **Cluster & Chaotic Payloads:** MIRV (5 sub-warheads splitting at apogee), Death's Head (9-warhead heavy cluster), Funky Bomb (erratic multi-directional scatter).
- **Terrain-Tracking & Hopping:** Baby Roller / Roller / Heavy Roller (roll downhill along terrain contours until hitting a tank or settling), Leapfrog (multi-bounce hopping warhead).
- **Earth-Destroying / Tunneling:** Baby Digger / Digger / Heavy Digger (tunnel through dirt without direct tank damage), Baby Sandhog / Sandhog / Heavy Sandhog (tunnel + heavy tank blast), Riot Charge / Riot Blast (instant self-centered dirt clearing), Riot Bomb / Heavy Riot Bomb (fired dirt-vaporizers).
- **Earth-Producing:** Dirt Clod / Dirt Ball / Ton of Dirt (build mounds/bunkers or bury foes), Liquid Dirt (flows downhill into craters/valleys), Dirt Charge (instant self-elevation mound).
- **Incendiary, Directed-Energy & Recon:** Napalm / Hot Napalm (burning liquid flowing downhill), Laser (instant line-of-sight beam slicing dirt and standard shields), Plasma Blast (battery-powered energy burst), Tracer / Smoke Tracer (zero-damage arc-spotting trails).
- **Defensive Systems & Accessories:**
  - *Shields:* Mag Deflector (curves overhead shells), Shield (damage dome), Force Shield (absorbs + ricochets incoming shells), Heavy Shield (high-HP dome), Super Mag (heavy dome + laser immunity + deflection).
  - *Gear:* Parachute (prevents fall damage), Fuel (drive tank across slopes), Battery (restores max-power cap / hull + powers energy weapons), Guidance (heat-seeking terminal steer), Contact Trigger (detonates tunneling/bouncing shells on terrain touch), Auto-Defense (pre-round shield/chute activation).

### 1.3 Classic 8 AI Tank Personalities
1. **Moron:** Random angle and power; erratic self-destructive shots.
2. **Shooter:** Simple direct-arc targeting; struggles when tall peaks block line of sight.
3. **Poolshark:** Direct solver plus deliberate bank-shot geometry when Padded/Rubber/Spring walls are active.
4. **Tosser:** Iterative bracketing ("walk-in"); fires an estimate and adjusts angle/power step-by-step from observed impact delta.
5. **Chooser:** Tactical hybrid switching dynamically between direct, bank-shot, and bracketing modes when mountains obstruct direct arcs.
6. **Spoiler:** Exact mathematical ballistic solver factoring wind, gravity, and drag.
7. **Cyborg:** Apex AI combining exact ballistic solutions with threat prioritization (wounded enemies, round leaders, attackers) and strategic armory shopping (shields, parachutes, heavy ordnance).
8. **Unknown:** Randomly assigns one of the hidden AI personalities without exposing its tier to the player.

### 1.4 Economy & Mobile Pacing Analysis (3-7 Minute Sessions)
- **Classic Scoring & Economy:** Supports **Basic** (kills/survival), **Standard** (damage + kills), and **Greedy / Net Worth** (banked cash + inventory value). Unspent cash compounds at a configurable **Interest Rate** (default `5%`), optional **Free Market** shifts prices via supply/demand, and unused inventory carries across rounds.
- **Why Classic 10-Tank / 10-Round Marathons Stall on Mobile:**
  1. *Sequential Dead-Time:* Watching 8-9 AI tanks compute, fire slowly, and wait for dirt avalanches stretches rounds past 10 minutes where the human only plays 10% of the time.
  2. *30-Row Text Shop Fatigue:* Scrolling tiny +/- rows between 10 rounds turns a mobile pick-up game into a 40-minute spreadsheet.
- **Crater Command Pacing Fixes:**
  - Default **`TACTICAL BLITZ`** preset targets **3-7 minute matches**: `2-4` tanks, `3-5` rounds, instant AI trajectory math, optional `2x/3x` projectile & dirt-settle fast-forward, curated 5-tab Armory Cards with a 1-tap **`AUTO-EQUIP`** loadout button, and optional **Simultaneous Volley** rounds.
  - **`CLASSIC 1991`** preset remains unlocked for sandbox enthusiasts wanting up to `6` tanks, `10` rounds, full physics sliders, and Free Market pricing.

### 1.5 Mobile Touch UX Friction Points & Concrete Solutions

| Friction Point on Mobile | Classic Artillery Failure Mode | Crater Command Mobile Solution |
|---|---|---|
| **1-Degree Aiming on Glass** | Fat-finger occlusion hides the tank turret; dragging near the tank jumps 5-15 degrees at once. | **Two-Stage Aiming:** (1) Drag anywhere in open sky for coarse vector aiming without touching the tank, PLUS (2) dedicated `-5/-1/+1/+5` Angle & `-25/-5/+5/+25` Power stepper buttons (`>= 48 u`) and a faint **Ghost Previous Shot** arc marker. |
| **Angle vs. Power Coupling** | Single radial drag accidentally alters angle while adjusting power. | Separate decoupled **Angle** and **Power** scrub bars/steppers alongside optional vector drag, plus a **Repeat / Lock Angle** toggle. |
| **Accidental Misfires While Panning** | Trying to pan or zoom a wide destructible mountain map fires a shot prematurely. | **Explicit `FIRE` Button (`96 x 56 u`):** Releasing an aim drag NEVER fires. 2-finger pinch/drag zooms (`0.75x-2.2x`) and pans safely; 1-finger `CAM` mode inspects anywhere; auto-follow tracks shells and re-centers on the active tank. |
| **Cramped Landscape Shop** | 30-row DOS text lists are unreadable on phones. | **Tabbed Card Grid + Quick-Buy Strip:** Left side holds 5 clean category tabs and 2-column icon/stat cards (`>= 48 u` rows); right side shows tank loadout, cash/interest preview, **`AUTO-EQUIP`**, and **`READY`**. |
| **Pass-and-Play Turn Privacy** | Passing one phone exposes the previous player's exact aim or triggers accidental taps. | **Pass-Device Privacy Curtain:** Full-screen scrim (`"PASS TO PLAYER 2 - [TANK]"`, `TAP READY`) hiding private angle/power/ammo selections until handed over. |
| **Wind & Telemetry Clutter** | Tiny wind text gets lost against explosions and terrain gradients. | **Option A Top HUD Bar (`#11182C` 95% alpha):** Tabular monospace angle/power/cash, high-contrast directional wind gauge with jetstream indicator, hull + shield bar, and active ordnance chip. |

---

## 2. Project Identity, Original Twists & Toolchain

### 2.1 Finalized Identity
- **Title:** **Crater Command**
- **Repository Directory:** `/Users/guy/dev/android/games/crater-command/`
- **Package ID / Bundle ID:** `com.happypuppy.cratercommand` (`cicd/apps.json` alias: `cratercommand`)
- **Engine & Language:** libGDX `1.14.2` (Kotlin)
- **Cross-Platform Target:** Android (`:app`) + iOS Universal (`:ios`, MobiVM `3.0.2`) sharing `:core` (`libGDX` + pure-Kotlin `sim/`).

### 2.2 Original Spiritual-Successor Twists (Beyond a Clone)
1. **Stratified Wind & Weather Fronts:** Optional altitude **Jetstream Band** (upper-sky wind arrows flowing faster/differently from valley wind) and round **Weather Events** (Calm Clear, Crosswind Gust, Ion Static that scrambles Guidance above peak height, Ash Fall).
2. **Field Engineering & Destructible Map Props:**
   - **Destructible Steel/Timber Bridges:** Span deep canyons; tanks can drive across them, or shells can shatter supports to drop an enemy tank into the gorge.
   - **Air-Dropped Supply Crates:** Periodic parachuted crates land mid-match granting bonus cash, shield cells, or rare single-use ordnance when hit or collected via Fuel movement.
   - **Girder Span Shell (`SPAN BRIDGE`):** Original tactical utility round that deploys a solid horizontal girder platform across craters or gaps to rescue trapped tanks or seize high-ground firing ledges.
   - **Buried Ammo Caches:** Rare subterranean hazard blocks embedded in rock strata that trigger secondary chain explosions when unearthed.
3. **15-Stage Solo Campaign ("Iron Ridge Campaign") + 5 Quick Presets:**
   - **Quick Presets:** `1v1 Blitz Duel` (3 min), `4-Tank Skirmish` (5 min), `Pinball Valley` (Rubber/Spring walls), `Earthshaker` (Diggers & Dirt Movers), `Pass & Play Party` (2-6 humans, Simultaneous or Sequential).
   - **15-Stage Campaign:** Spans 5 biomes (**Alpine Peaks**, **Red Canyon**, **Volcanic Caldera**, **Arctic Glacier**, **Neon Wasteland**) with escalating AI commanders, environmental twists, and 3-star mastery ratings.

### 2.3 Toolchain & Workspace Contracts (`:core`, `:app`, `:ios`)
- **Module Layout (`settings.gradle.kts`: `include(":core", ":app", ":ios")`):**
  - `:core` (`java-library` + `org.jetbrains.kotlin.jvm`, JVM **11** bytecode target for RoboVM AOT safety): contains pure-Kotlin `sim/` (zero `android.*`, zero `androidx.*`, zero `com.badlogic.gdx.*` imports) plus libGDX rendering/UI/audio/input classes (zero `android.*` / `BuildConfig` references).
  - `:app` (`com.android.application`, JVM **17**, Gradle `9.9.2`, AGP `9.5.2`, `minSdk = 26`, `compileSdk = 36`, `targetSdk = 36`): thin Android launcher (`AndroidLauncher.kt`), `androidx.core:core-splashscreen:1.2.0`, `abiFilters += listOf("arm64-v8a", "x86_64")`, `:app:copyAndroidNatives` + `useLegacyPackaging = false` for 16 KB ELF alignment, minimal JNI-only `proguard-rules.pro` (`isMinifyEnabled = true`, `isShrinkResources = true`, `ndk.debugSymbolLevel = "SYMBOL_TABLE"`), `values-v35/styles.xml` edge-to-edge, **zero `INTERNET` permission**, and `:app:testDebugUnitTest` wired to depend on `:core:test`.
  - `:ios` (`org.jetbrains.kotlin.jvm` + `robovm` `3.0.2`, JVM **11**): mapped via `pluginManagement.resolutionStrategy` in `settings.gradle.kts`; `IOSSceneDelegate` + `ObjCClass.getByType(...)` for iOS 27 `UIScene`, `safeInsetsPxProvider` reading `UIWindow.safeAreaInsets`, `IosHapticDriver`, `robovm.xml` referencing `../app/src/main/assets` and trimmed `forceLinkClasses`, Universal iPhone + iPad (`UIDeviceFamily [1, 2]`).
- **Workspace Compliance:** MIT `LICENSE` (`Copyright (c) 2026 guyguy2`), `AGENTS.md` + `CLAUDE.md -> AGENTS.md` symlink, synced skills (`sync-skills.sh`), `gradle/gradle-daemon-jvm.properties` pinned to JDK 21, and canonical `Pixel_10` verification (`-s emulator-5564`).

---

## 3. Pure-Kotlin Simulation Architecture (`core/src/main/kotlin/.../sim/`)

All simulation files in `sim/` MUST contain **zero `android.*` and zero `com.badlogic.gdx.*` imports**, executing deterministically under `:core:test` in under a second.

### 3.1 Fixed-Timestep Loop & Deterministic PRNG (`CraterEngine.kt`)
- **Fixed Step:** `STEP = 1f / 60f` (`60 Hz`), `dt` clamped at `<= 0.05f`, max `4` substeps per frame; fast-forward multiplier (`1x`, `2x`, `3x`) steps multiple fixed ticks during AI turns, projectile flight, and dirt settling.
- **Deterministic PRNG:** Pure-Kotlin `SplitMix64` seeded per match/round for terrain generation, wind shifts, crate drops, cluster scatter, and AI variance.

### 3.2 Destructible Terrain Grid & Falling Dirt (`TerrainField.kt`)
- **Grid Resolution:** `640 x 360` cells at `CELL_SIZE = 2.0 u` = **`1280 x 720` virtual battlefield** (viewed through a `960 x 540` landscape `ExtendViewport` with smooth pan/zoom camera `0.75x..2.2x`).
- **Cell Material Enum (`Byte`):** `EMPTY`, `TOPSOIL`, `SUBSOIL`, `ROCK_BEDROCK` (immune to light explosions, cracked by Heavy/Nuke/Sandhog), `BRIDGE_SPAN`, `AMMO_CACHE` (chain-explodes when breached), `EMBER_NAPALM`.
- **Crater Carving & Scorch Band:** Circular/elliptical blasts mark destroyed cells `EMPTY`, flag adjacent remaining pixels as scorched for visual char, and record a dirty bounding box so the renderer only updates modified `Pixmap` pixels.
- **Falling Dirt Cellular Slumping (Zero-Allocation):** When `fallingDirtEnabled = true`, columns within active dirty X-ranges settle unsupported `TOPSOIL`/`SUBSOIL` cells downward onto solid support (`1-3` cells per tick for crisp cascading landslide feel). Tanks resting on excavated columns enter `FALLING` state (`gravity = 380 u/s^2`): if falling `> 28 u` without an active **Parachute**, impact deals proportional fall damage; deployed Parachutes cap descent speed at `55 u/s` for `0` fall damage.

### 3.3 Sub-Stepped Ballistic Physics & Edge Modes (`BallisticsSystem.kt`)
- **Sub-Stepping:** Each `1/60 s` tick subdivides active projectiles into `4` micro-steps (`dt / 4 = 1/240 s`) so high-power shells (`power = 1000` -> `v0 ~ 760 u/s`) travel `<= 3.1 u` per micro-step, never tunneling through `2 u` terrain walls or tank hulls.
- **Forces:**
  - `ax = (windValley + jetstreamBonus(y) - viscosity * vx)`
  - `ay = (-gravity - viscosity * vy)`
- **Seven Boundary Modes (`WallMode`):**
  1. `OPEN_SKY` (extended off-screen flight up to `x in [-640..1920]`, detonates only if falling below floor `y < -60`)
  2. `CONCRETE` (instant detonation on `x <= 0`, `x >= 1280`, or `y >= 720`)
  3. `PADDED` (reflects `vx`/`vy` at `0.62x` speed; detonates after 4 bounces)
  4. `RUBBER` (reflects at `0.94x` speed; max 6 bounces)
  5. `SPRING` (reflects at `1.18x` speed clamped to `900 u/s`; max 6 bounces)
  6. `WRAP` (wraps `x` modulo `1280` seamlessly across left/right edges; ceiling behaves as `OPEN_SKY`)
  7. `RANDOM` (selects a mode from 1-6 per round or per turn, displayed clearly in the Top HUD Wall Badge)

### 3.4 Complete Ordnance & Defense Catalog (`OrdnanceCatalog.kt`)
22 distinct weapons organized into 5 mobile-friendly categories plus 8 defensive/utility gear items:

| Category | Item (Original Name) | Classic Homage | Behavior & Mobile Balance | Cost / Pack |
|---|---|---|---|---|
| **Artillery** | **Light Shell** | Baby Missile | Free unlimited fallback shell; `22 u` blast, `35` max dmg | Free / Inf |
| **Artillery** | **Heavy Shell** | Missile | `34 u` blast, `58` max dmg, crisp crater | `$1,200` / 5 |
| **Artillery** | **Tactical Warhead** | Baby Nuke | `58 u` blast, `95` max dmg, deep crater | `$5,500` / 2 |
| **Artillery** | **Megaton Core** | Nuke | `88 u` blast, `145` max dmg, shakes whole ridge | `$11,000` / 1 |
| **Cluster** | **Split-5 MIRV** | MIRV | Splits at apogee into 5 warheads (`24 u` blast each) | `$5,000` / 2 |
| **Cluster** | **Hydra-9 Salvo** | Death's Head | Splits at apogee into 9 heavy warheads carpeting valleys | `$10,500` / 1 |
| **Cluster** | **Chaos Burst** | Funky Bomb | Splits mid-descent into 6 erratic bouncy sub-charges | `$3,800` / 2 |
| **Roll & Hop** | **Hill Roller** | Roller | Rolls downhill along terrain pixels; detonates on tank or pit stop | `$2,200` / 3 |
| **Roll & Hop** | **Siege Roller** | Heavy Roller | Heavier, faster roller (`52 u` blast) crushing downhill bunkers | `$4,500` / 2 |
| **Roll & Hop** | **Skipper Charge** | Leapfrog | Detonates (`24 u`), hops forward 3 times across ridges | `$4,800` / 2 |
| **Earth & Eng** | **Tunnel Auger** | Digger | Burrows `45 u` through dirt/rock without direct hull dmg; drops foes | `$1,800` / 3 |
| **Earth & Eng** | **Drill Torpedo** | Sandhog | Burrows deep into mountains and explodes (`48 u`, `75` dmg) | `$4,200` / 2 |
| **Earth & Eng** | **Excavator Blast** | Riot Bomb | Vaporizes `62 u` of terrain with zero hull dmg (strips bunkers) | `$2,000` / 3 |
| **Earth & Eng** | **Mound Mortar** | Dirt Ball / Ton | Dumps a `42 u` solid soil mound to bury foes or block shots | `$1,600` / 3 |
| **Earth & Eng** | **Mud Surge** | Liquid Dirt | Pours fluid soil flowing downhill to fill pits and entomb tanks | `$3,200` / 2 |
| **Earth & Eng** | **Span Bridge** | *(Original)* | Deploys a horizontal `64 u` steel girder bridge across gaps | `$2,400` / 2 |
| **Earth & Eng** | **Self Unbury** | Riot Charge | Instant self-centered blast clearing buried dirt around your turret | `$900` / 3 |
| **Energy & Fire** | **Firestorm Canister** | Napalm | Splashes burning liquid flowing downhill; deals burn dmg over 2 turns | `$3,400` / 2 |
| **Energy & Fire** | **Inferno Gel** | Hot Napalm | Wide-area high-heat liquid fire cutting deep through armor | `$5,800` / 1 |
| **Energy & Fire** | **Beam Cannon** | Laser | Instant straight beam slicing terrain and normal shields | `$5,200` / 2 |
| **Energy & Fire** | **Arc Plasma** | Plasma Blast | High-damage energy orb (`110` dmg) using Battery reserve | `$4,600` / 2 |
| **Recon** | **Spotter Flare** | Smoke Tracer | Free/cheap smoke trail (`0` dmg) calibrating wind; auto-marks arc | `$300` / 5 |

- **Defense & Gear Catalog:**
  - **Magnetic Arc (`Mag Deflector`, `$3,500 / 2`):** Curves grazing shells upward away from turret.
  - **Barrier Dome (`Shield`, `$4,000 / 2`):** `65 HP` energy shield absorbing direct & splash hits.
  - **Mirror Dome (`Force Shield`, `$6,000 / 2`):** `90 HP` shield that ricochets direct shells away.
  - **Bastion Dome (`Heavy Shield`, `$8,000 / 1`):** `150 HP` heavy armor dome.
  - **Aegis Core (`Super Mag`, `$11,500 / 1`):** `140 HP` + Laser immunity + overhead deflection.
  - **Chute Pack (`Parachute`, `$1,000 / 3`):** Auto-deploys on falls `> 28 u`.
  - **Drive Fuel (`Fuel`, `$1,500 / 10 units`):** Climb slopes and reposition between shots.
  - **Power Cell (`Battery`, `$1,400 / 2`):** Restores `+20` max power cap / hull charge & fuels Arc Plasma.
  - **Homing Fin (`Heat Guidance`, `$3,000 / 2`) & Impact Fuse (`Contact Trigger`, `$1,200 / 3`):** Per-shot modifiers toggled cleanly via one tap on the HUD rail.

### 3.5 Eight AI Personalities (`TankAiSystem.kt`) & Economy (`EconomySystem.kt`)
All 8 classic AI personalities implemented cleanly in pure Kotlin:
1. **`ROOKIE`** (*Moron*): Uniformly random angle (`20..160`) and power (`250..900`).
2. **`DIRECT`** (*Shooter*): Computes wind-free direct parabolic velocity to target; struggles over tall central ridges.
3. **`RICOCHET`** (*Poolshark*): Tests reflected virtual target coordinates against active `PADDED`/`RUBBER`/`SPRING` walls when direct path is blocked.
4. **`BRACKET`** (*Tosser*): Stores last impact `dx` per target; walks angle/power incrementally (`+/- 2..12 deg` / `+/- 35..120 power`) until zeroed in.
5. **`TACTICIAN`** (*Chooser*): Selects `DIRECT` if sky clearance check passes, `RICOCHET` if bounce walls are active and clear, else `BRACKET` or `TUNNEL/EXCAVATOR` if buried.
6. **`CALCULATOR`** (*Spoiler*): Runs exact forward-simulated trajectory search across wind/jetstream/viscosity to find high-probability hit solutions (`+/- 6 u` jitter).
7. **`OVERLORD`** (*Cyborg*): Runs exact ballistic solver + multi-factor target scoring (low HP, round leader, recent attacker, clustered foes for MIRV) + smart between-round shopping (keeps Parachute stocked, buys Barrier/Mirror Dome when rich, upgrades to MIRV/Warhead/Drill against dug-in enemies).
8. **`MYSTERY`** (*Unknown*): Picks one of `ROOKIE..OVERLORD` secretly at match start without revealing its badge until match end.

- **Economy Math (`EconomySystem.kt`):**
  - Damage reward: `$45` per HP dealt (`$65` per Shield HP stripped).
  - Kill bounty: `$2,500` + surviving round bonus `$3,000`.
  - Interest: `5%` default (`0%-25%` configurable) compounded on unspent bank balance after each round.
  - Optional **Free Market**: Adjusts item multipliers (`0.65x..1.60x`) between rounds based on global purchase volume.
  - Scoring modes: `STANDARD` (Kills + Damage), `SURVIVOR` (Kills + Round Wins), and `NET_WORTH` (Banked Cash + Inventory Value).

### 3.6 Canonical `GamePhase` State Machine & Persistence (`CraterSaveCodec.kt`)
```text
INTRO ---> READY ---> MATCH_SETUP ---> PASS_CURTAIN ---> PLAYING <---> PAUSED
                         ^                 |                |
                         |                 v                v
                    ARMORY_SHOP <--- ROUND_SUMMARY    MATCH_OVER
```
- `onPause()` and Android `BACK` cleanly transition `PLAYING -> PAUSED`, silence looping wind/engine SFX, and persist atomic state.
- `CraterSaveCodec` stores campaign stars (`1..15`), unlocked presets, high scores per mode (`Blitz`, `Campaign`, `Classic`), audio/aim/accessibility preferences, and safe defaults on missing or corrupt save data.

---

## 4. 16-Bit Art Direction, Asset Manifest & Synthesized Audio Pipeline

Follow `/Users/guy/dev/android/games/common_ui/ASSET_PIPELINE.md` strictly so every visual and audio asset is 100% original, cohesive, license-safe, and contact-sheet verified.

### 4.1 Visual Asset Direction & Processing (`scripts/process_sprites.py`)
- **Unified Style Prefix (`image-generator` subagents):**
  > `1990s 16-bit SNES/Amiga military artillery arcade pixel art, crisp dark outlines, bold readable silhouettes, weathered steel and painted armor tones, strictly NO text, NO letters, NO numbers, NO watermarks, NO UI chrome.`
- **Chroma-Key Rules:** Generate all `1:1` isolated sprites on flat solid `#FF00FF` magenta with generous margins, zero floor shadow, canonical `facing RIGHT` orientation, and **strictly NO pink or magenta on tanks, flames, warheads, or badges**.
- **Post-Processing & QA:** `scripts/process_sprites.py` runs via `uv run --no-project --with pillow --with numpy` for corner-seeded 4-neighbor BFS alpha-cut, enclosed interior cutout pass (critical for tank treads, parachute cords, bridge trusses, and launcher icons), 2px despill, tight-crop/resize, and dark checkerboard (`#1C1412` / `#2C201C`) contact-sheet QA.

### 4.2 Complete Original Visual Asset Manifest (`app/src/main/assets/`)
- **5 Widescreen 16-Bit Biome Sky Backdrops (`sprites/bg_*.png`, `1024 x 576`, `0.72x` brightness + vignette, cover-aspect scaled):**
  1. `bg_biome_alpine.png` (crisp sky gradient, distant snow-capped mountain silhouettes, drifting clouds; clear lower/middle sky for terrain overlay)
  2. `bg_biome_canyon.png` (amber desert sunset haze, distant red mesas)
  3. `bg_biome_volcano.png` (smoky twilight sky, distant glowing caldera haze, floating ash)
  4. `bg_biome_glacier.png` (aurora-lit sub-arctic sky, pale ice peaks)
  5. `bg_biome_neon.png` (deep synthwave-industrial night horizon, subtle grid stars, zero magenta)
- **34 Alpha-Cut 16-Bit Sprites (`sprites/`):**
  - **Tanks & Attachments (8):** `tank_hull_base.png` (`44px` h, grayscale/desaturated armor tinted cleanly per player color + distinct team emblem pattern), `tank_turret_barrel.png` (`24px` h), `tank_hull_heavy.png` (`44px` h), `tank_wreck_charred.png` (`40px` h), `prop_parachute.png` (`46px` h), `prop_supply_crate.png` (`34px` h), `prop_bridge_truss.png` (`28px` h), `prop_ammo_cache.png` (`28px` h)
  - **In-Flight Projectiles & FX (10):** `proj_shell.png` (`18px`), `proj_nuke.png` (`24px`), `proj_mirv.png` (`22px`), `proj_roller.png` (`22px`), `proj_drill.png` (`22px`), `proj_dirt_clod.png` (`20px`), `proj_napalm.png` (`20px`), `fx_explosion_1.png`, `fx_explosion_2.png` (`64px`), `fx_smoke_puff.png` (`32px`)
  - **Ordnance & Defense Armory Icons (16, `44px` h):** `icon_shell_light.png`, `icon_shell_heavy.png`, `icon_nuke.png`, `icon_mirv.png`, `icon_chaos.png`, `icon_roller.png`, `icon_skipper.png`, `icon_drill.png`, `icon_excavator.png`, `icon_dirt.png`, `icon_bridge.png`, `icon_napalm.png`, `icon_laser.png`, `icon_shield.png`, `icon_parachute.png`, `icon_fuel.png`
- **Procedural `Pixmap` Terrain & Particle FX (`TerrainPixmapRenderer.kt`):**
  - Renders the `640 x 360` `TerrainField` into a `Pixmap` with biome-specific stratified pixel palettes (grass/moss cap, layered loam, bedrock veins, scorched crater charring, girder rivets, and glowing magma/ice accents), uploading only dirty rectangles to the GPU `Texture` on crater/slump frames.
  - Pooled zero-allocation `ShapeRenderer` particles for dirt clods, sparks, napalm flames, wind streaks, and shockwave rings (`GL_BLEND` restored cleanly after `SpriteBatch.end()`).
- **Branding, Fonts & System Splash:**
  - `fonts/arcade_ui.fnt` + `fonts/arcade_ui.png` (tabular monospace digits + crisp HUD/modal glyph set)
  - `images/happy_puppy_logo.png` (copied from `/Users/guy/dev/android/common/puppy_logo_w_word.png`)
  - `res/drawable-xxxhdpi/splash_branding_happy_puppy.webp` (`800x320`) + `values/styles.xml` `#0B1020` Android 12+ system splash + adaptive vector pixel-tank-and-crosshair launcher icon (`res/mipmap-anydpi-v26/`).

### 4.3 Original Synthesized 16-Bit Music & Sound Effects (`scripts/generate_audio.py`)
Synthesize all audio as original `22050 Hz` 16-bit mono PCM `.wav` files, verified via `ffmpeg -af volumedetect`:
- **5 Original 16-Bit Music Tracks (`-6.0 dB` peak, FM brass, punchy snare/kick, square/saw synth leads):**
  1. `music/title_command.wav` - Heroic 16-bit tactical artillery brass & snare march
  2. `music/armory_shop.wav` - Groovy rhythmic synth-bass between-round tactical briefing loop
  3. `music/battle_skirmish.wav` - Tense, driving mid-tempo battlefield underscore
  4. `music/battle_sudden_death.wav` - High-urgency final-two-tanks battle pulse
  5. `music/victory_fanfare.wav` - Crisp celebratory trumpet & chime match victory cue
- **22 Original 16-Bit Foley SFX (`-0.7 dB` peak, cooldown-throttled `>= 45 ms`) + 2 Managed Loops (`-4.0 dB` peak):**
  - *Ballistics & Detonations (10):* `cannon_fire_light.wav`, `cannon_fire_heavy.wav`, `shell_whistle_down.wav`, `mirv_split_pop.wav`, `explosion_small.wav`, `explosion_large.wav`, `explosion_nuke.wav`, `roller_bounce.wav`, `drill_burrow.wav`, `laser_beam_zap.wav`
  - *Terrain, Shields & Utility (8):* `dirt_slump_rumble.wav`, `dirt_mound_thump.wav`, `bridge_deploy_clang.wav`, `napalm_sizzle.wav`, `shield_absorb.wav`, `shield_ricochet.wav`, `parachute_pop.wav`, `crate_collect.wav`
  - *UI & Turn Flow (4):* `aim_tick_detent.wav`, `shop_buy_clink.wav`, `turn_chime.wav`, `ui_tap.wav`
  - *Managed Loops (`-4.0 dB` peak, stopped in `PAUSED`/`MATCH_OVER`/`onPause()`):* `sfx/tank_tread_loop.wav`, `sfx/wind_ambience_loop.wav`

---

## 5. Landscape Touch Ergonomics, Option A Dark-First UI & Accessibility

### 5.1 Landscape Touch Controls (`CraterInputController.kt`)
Follow `/Users/guy/dev/android/games/common_ui/STANDARDS.md` (`sensorLandscape`, `ExtendViewport(960f, 540f)` Y-up, all interactive buttons `>= 48 u`, `>= 8 u` spacing, `16-24 u` safe edge margin):
- **Arena Gesture Zones (`y = 84..488`):**
  - **1-Finger Drag in Sky:** Coarse vector aiming (drag delta adjusts turret angle & power smoothly with faint short-range arc stub and previous-shot Ghost marker; never blocks view of the tank, never fires on release).
  - **2-Finger Pinch & Pan:** Smoothly zooms (`0.75x..2.2x`) and pans across the `1280 x 720` battlefield; auto-cancels active drag-aim when a second finger touches down (pointer-ID isolation).
  - **1-Finger `CAM` Toggle:** Optional HUD pill lets one-handed players pan/inspect craters with a single finger and tap `AUTO-FIT` to re-frame both active tanks.
- **Bottom Command Rail (`y = 0..84`):**
  - **Ammo Selector Pill (`136 x 56 u`):** Displays current weapon icon, name, and remaining count; tap opens a compact quick-swap drawer above the rail (plus 1-tap `GUIDANCE` / `FUSE` toggle badges if owned).
  - **Angle Stepper Deck:** `-5 deg` (`48 x 52 u`), `-1 deg` (`48 x 52 u`), live Angle readout (`000 deg`), `+1 deg` (`48 x 52 u`), `+5 deg` (`48 x 52 u`).
  - **Power Stepper Deck:** `-25` (`48 x 52 u`), `-5` (`48 x 52 u`), live Power readout (`000 / MAX`), `+5` (`48 x 52 u`), `+25` (`48 x 52 u`).
  - **Fuel Drive Buttons (`<-` / `->`, `48 x 52 u`):** Shown/enabled when Fuel > 0.
  - **Primary `FIRE` CTA (`104 x 58 u`):** High-contrast cyan/amber fire button on the bottom-right corner; fires only on explicit tap release inside the button bounds.
- **Hardware Keyboard / Gamepad Support:** Left/Right arrows adjust Angle, Up/Down adjust Power, `A`/`D` drive on Fuel, `Tab`/`Q`/`E` cycle weapons, `Space`/`Enter` fire, `P`/`Esc`/Android `BACK` pause.

### 5.2 Option A Dark-First HUD, Screens & Modals (`CraterHudAndModals.kt`)
- **Shared Palette Tokens:** `bg_canvas = #0B1020`, `surface_hud = #11182C` (95% alpha), `surface_card_elevated = #18223D`, `border_subtle = #2B3A5C`, `scrim_modal = #070B16` (72% alpha), `text_primary = #F8FAFC`, `text_secondary = #94A3B8`, `accent_primary = #22D3EE`, `accent_warn = #F59E0B`, `accent_danger = #FB7185`, `accent_success = #34D399`.
- **Distinct Tank Color + Shape Symbols (Colorblind Safety):** Player slots `1..6` pair high-contrast colors with distinct turret/HUD symbols (Chevron, Diamond, Star, Cross, Triangle, Hexagon) so tank ownership never relies on hue alone.
- **Top HUD Bar (`52 u` tall, `y = 488..540`, inset clear of cutouts / Dynamic Island):**
  - Left: Active Tank badge (symbol + name + HP/Shield bar) + Round indicator (`R2/5`).
  - Center: Wind Banner (`<- 18` + animated wind vane + Jetstream badge if active) + Wall Mode chip (`RUBBER` / `CONCRETE` / `WRAP`).
  - Right: `2x` Fast-Forward toggle (active during flight/AI), `CAM/FIT` button, and `>= 48 u` `PAUSE` button.
- **Core Screens & Modals:**
  1. **Splash & Studio Intro (`StartupSplashController.kt`):** Android 12+ system splash (`#0B1020`, emblem, `splash_branding_happy_puppy.webp`) handing off to `~1.1 s` tap-to-skip Happy Puppy Presents + Crater Command emblem intro.
  2. **Title (`READY`):** Quick Blitz (`PLAY BLITZ`), `CAMPAIGN (15 STAGES)`, `CUSTOM / PASS & PLAY`, `SETTINGS`, and `ABOUT`.
  3. **Match Setup (`MATCH_SETUP`):** Preset chips, 2-6 Tank slot configurator (Human vs 8 AI Personalities + Color/Symbol), Turn Mode (`Sequential` / `Simultaneous`), Biome, Wall Mode, and Physics toggles (`Falling Dirt`, `Weather Fronts`, `Gravity`).
  4. **Pass-Device Privacy Curtain (`PASS_CURTAIN`):** Full-screen opaque modal between human turns (`"HAND DEVICE TO PLAYER 2"`, `"TAP READY TO REVEAL AIM"`).
  5. **Armory Shop (`ARMORY_SHOP`):** Between-round landscape split modal: 5-tab Ordnance/Defense card grid on left, Tank Inventory + Cash/Interest summary + **`AUTO-EQUIP`** + **`READY`** CTA on right.
  6. **Round Summary & Match Over:** Damage/Kill/Net Worth scoreboard, Campaign 1-3 star awards, **`NEXT ROUND (SHOP)`** / **`PLAY AGAIN`** / **`MAIN MENU`**.
  7. **Settings (Option A Grouped Cards - Every Toggle Wired):**
     - *Audio & Feedback:* Music (`On/Off`), Sound Effects (`On/Off`), Haptics (`On/Off`).
     - *Gameplay & Controls:* Trajectory Preview (`Short Stub` / `Off`), Ghost Last Shot (`On/Off`), Auto Fast-Forward AI (`On/Off`).
     - *Accessibility:* Reduced Motion (`Off/On`, OR'd with system scale), High-Contrast Tank Symbols (`On/Off`).
     - *Data & About:* Reset Progress (safe `Cancel` default) and **About Crater Command** (`versionName (versionCode)`, Happy Puppy badge, `"Offline-first - No data collected"`, Privacy Policy link, Rate link via `PlatformBridge`, MIT License).

---

## 6. Cross-Platform Module Architecture & Exact File Layout

```text
/Users/guy/dev/android/games/crater-command/
├── AGENTS.md
├── CLAUDE.md -> AGENTS.md
├── LICENSE                                  # MIT License (Copyright (c) 2026 guyguy2)
├── README.md
├── build.gradle.kts
├── settings.gradle.kts                      # include(":core", ":app", ":ios") + robovm resolutionStrategy
├── gradle.properties
├── gradle/
│   ├── libs.versions.toml
│   └── gradle-daemon-jvm.properties         # Toolchain pinned to JDK 21
├── screenshots/                             # Verified Pixel_10 & iOS Simulator captures
├── docs/store-assets/                       # Gameplay & menu screenshots for Play/App Store
├── scripts/
│   ├── process_sprites.py                   # Alpha-cut, interior cutout, 2px despill, contact sheet
│   └── generate_audio.py                    # 5 music tracks + 22 SFX + 2 loop WAVs (volumedetect verified)
├── core/                                    # JVM 11 library (zero android.* / androidx.* imports)
│   ├── build.gradle.kts                     # java-library + kotlin.jvm (JVM 11) + gdx + junit
│   └── src/
│       ├── main/kotlin/com/happypuppy/cratercommand/
│       │   ├── PlatformBridge.kt            # Haptics, safeInsetsPxProvider, reducedMotion, storeReview, prefs
│       │   ├── CraterCommandGdxGame.kt      # Thin ApplicationAdapter, ExtendViewport(960, 540), lifecycle
│       │   ├── sim/                         # 100% PURE KOTLIN (zero android.* / com.badlogic.gdx.* imports)
│       │   │   ├── CraterModels.kt          # WallMode, TankState, Projectile, ParticleEvent, GamePhase
│       │   │   ├── TerrainField.kt          # 640x360 grid, procedural biomes, cratering, falling dirt, bridges
│       │   │   ├── BallisticsSystem.kt      # 240 Hz sub-stepped flight, wind/jetstream, viscosity, 7 wall modes
│       │   │   ├── OrdnanceCatalog.kt       # 22 weapons + 8 defense/gear items, shields, MIRV, rollers, napalm
│       │   │   ├── EconomySystem.kt         # Damage/kill cash, interest, Free Market, Net Worth, Auto-Equip
│       │   │   ├── TankAiSystem.kt          # All 8 AI personalities + trajectory & bank-shot solvers
│       │   │   ├── CampaignCatalog.kt       # 15-stage Iron Ridge Campaign + 5 Quick Presets
│       │   │   ├── CraterEngine.kt          # 60 Hz accumulator, sequential/simultaneous turns, crates, victory
│       │   │   └── CraterSaveCodec.kt       # Corruption-safe campaign stars, high scores & settings codec
│       │   ├── render/
│       │   │   ├── CraterSprites.kt         # Texture loader & centralized dispose()
│       │   │   ├── TerrainPixmapRenderer.kt # Dirty-rect Pixmap terrain cache & scorched strata
│       │   │   └── BattlefieldRenderer.kt   # Cover-aspect sky, tanks/turrets/shields, trails, particles, GL_BLEND
│       │   ├── input/
│       │   │   └── CraterInputController.kt # Sky vector drag, pinch-zoom/pan, stepper rail, FIRE gate, keys
│       │   ├── audio/
│       │   │   └── CraterAudioController.kt # Cooldown SFX pool, music state, managed loops, haptics
│       │   └── ui/
│       │       ├── GameUiPrimitives.kt      # Option A dark-first HUD bar, modal cards, buttons, hit-testing
│       │       ├── StartupSplashController.kt # Tap-to-skip Happy Puppy intro controller
│       │       └── CraterHudAndModals.kt    # HUD, Title, Setup, Pass Curtain, Armory Shop, Settings, About
│       └── test/kotlin/com/happypuppy/cratercommand/sim/
│           ├── BallisticsAndWindTest.kt
│           ├── TerrainAndSlumpingTest.kt
│           ├── OrdnanceAndShieldsTest.kt
│           ├── EconomyAndShopTest.kt
│           ├── AiPersonalitiesTest.kt
│           ├── PassAndPlayAndCampaignTest.kt
│           └── SaveCodecAndContrastTest.kt
├── app/                                     # Thin Android launcher (JVM 17, targetSdk = 36)
│   ├── build.gradle.kts                     # depends on :core, copyAndroidNatives, R8, testDebugUnitTest -> :core:test
│   ├── proguard-rules.pro                   # Minimal JNI-only R8 rules (no blanket gdx keeps)
│   └── src/main/
│       ├── AndroidManifest.xml              # sensorLandscape, zero INTERNET permission
│       ├── assets/                          # Single shared asset root (fonts, images, music, sfx, sprites)
│       ├── res/                             # Adaptive tank icon, #0B1020 splash, values-v35 edge-to-edge, strings.xml
│       └── java/com/happypuppy/cratercommand/
│           ├── AndroidLauncher.kt           # Splash hold, edge-to-edge, safeInsets, SharedPreferences bridge
│           └── AndroidPlatformBridge.kt     # VibrationEffect haptics, system ANIMATOR_DURATION_SCALE, Play link
└── ios/                                     # MobiVM / RoboVM 3.0.2 Universal iPhone + iPad launcher (JVM 11)
    ├── build.gradle.kts                     # robovm plugin, depends on :core + gdx-backend-robovm
    ├── Info.plist.xml                       # UIApplicationSceneManifest, UIDeviceFamily [1,2], sensorLandscape
    ├── robovm.properties
    ├── robovm.xml                           # ../app/src/main/assets, trimmed forceLinkClasses (IOSSceneDelegate)
    ├── data/Assets.xcassets                 # AppIcon + launch color
    └── src/main/kotlin/com/happypuppy/cratercommand/
        ├── IOSLauncher.kt                   # ObjCClass.getByType(IOSSceneDelegate) before UIApplication.main
        ├── IOSSceneDelegate.kt              # UIScene lifecycle for iOS 27+
        └── IosPlatformBridge.kt             # UIWindow.safeAreaInsets, UIImpactFeedbackGenerator, SKStoreReview
```

---

## 7. Phased Implementation & Deterministic Verification Plan

### Phase 1: Multi-Module Scaffold, Pure-Kotlin `sim/` & JVM Verification (`:core:test`)
1. Scaffold `/Users/guy/dev/android/games/crater-command/` with `:core` (JVM 11), `:app` (JVM 17, `compileSdk = 36`, `targetSdk = 36`, `minSdk = 26`, `copyAndroidNatives`, `useLegacyPackaging = false`, minimal R8 rules, zero `INTERNET` permission), `:ios` stub/module contract per `IOS_STRATEGY.md`, `MIT LICENSE`, `AGENTS.md`, `CLAUDE.md -> AGENTS.md`, and synced shared skills.
2. Implement all `sim/` modules with zero `android.*` or `com.badlogic.gdx.*` imports.
3. Implement `>= 60` deterministic JVM unit tests across the 7 test suites in `core/src/test/`:
   - **Ballistics & Wind (`BallisticsAndWindTest`):** Gravity/wind/viscosity integration, all 7 wall modes (`OPEN_SKY`, `CONCRETE`, `PADDED`, `RUBBER`, `SPRING`, `WRAP`, `RANDOM`), and high-speed `240 Hz` micro-stepping anti-tunneling.
   - **Terrain & Falling Dirt (`TerrainAndSlumpingTest`):** All 5 biome terrain generators stay within playable elevation bounds and separate tank spawns cleanly; crater carving reduces terrain mass; falling dirt conserves cell counts while settling overhangs; fall damage triggers `> 28 u` and is mitigated by Parachutes; `Span Bridge` creates passable solid girder spans.
   - **Ordnance & Shields (`OrdnanceAndShieldsTest`):** MIRV (5) & Hydra-9 (9) apogee splits, Hill/Siege Rollers track slopes downhill, Skipper hops 3 times, Tunnel Auger clears dirt with 0 hull dmg, Mound Mortar / Mud Surge add terrain, Napalm flows downhill and ticks burn damage, Beam Cannon slices terrain + standard shields while stopped by Aegis Core (`Super Mag`), Mirror Dome ricochets incoming shells.
   - **Economy & Shop (`EconomyAndShopTest`):** Kill/damage/win rewards, `5%` interest compounding, Free Market price shifts, Net Worth calculation, `AUTO-EQUIP` budget safety.
   - **AI Personalities (`AiPersonalitiesTest`):** Distinct behaviors across all 8 personalities (`BRACKET` reduces miss delta over turns, `RICOCHET` exploits bounce walls when blocked, `OVERLORD` outscores `ROOKIE` reliably and buys defenses).
   - **Pass-and-Play & Campaign (`PassAndPlayAndCampaignTest`):** Sequential vs Simultaneous turn resolution, privacy curtain transition invariants, all 15 Campaign stages & 5 Quick Presets instantiate cleanly with fair spawn sightlines.
   - **Save Codec & WCAG Contrast (`SaveCodecAndContrastTest`):** Round-trip save/load, corrupt payload recovery, and `>= 4.5:1` text / `>= 3.0:1` UI accent WCAG contrast verification.

### Phase 2: Custom 16-Bit Art, Contact-Sheet QA & Synthesized Audio
1. Launch parallel `image-generator` subagents using the shared 16-bit military artillery pixel-art prefix to generate the `5` biome sky backdrops and `34` sprites on flat `#FF00FF` magenta (zero pink/magenta on subjects).
2. Run `scripts/process_sprites.py` via `uv` for BFS alpha-cut, enclosed interior cutout pass, 2px magenta despill, tight-crop/resize, and dark checkerboard contact-sheet QA; visually inspect and fix any cutouts or halos.
3. Copy `/Users/guy/dev/android/common/puppy_logo_w_word.png` to `app/src/main/assets/images/happy_puppy_logo.png` and wire `arcade_ui.fnt/.png`, `#0B1020` system splash (`splash_branding_happy_puppy.webp`), and adaptive vector launcher icon.
4. Run `scripts/generate_audio.py` to synthesize all `5` music tracks (`-6.0 dB` peak), `22` SFX (`-0.7 dB` peak), and `2` managed loops (`-4.0 dB` peak), verifying every `.wav` with `ffmpeg -af volumedetect`.

### Phase 3: Rendering, Touch Ergonomics, Audio & Option A UI
1. Implement `CraterSprites.kt`, `TerrainPixmapRenderer.kt` (dirty-rect `Pixmap` upload), and `BattlefieldRenderer.kt` (cover-aspect sky, parallax clouds, wind streaks, tank hulls/turrets/shields, Ghost Previous Shot arc, trajectory stub, pooled particles, `GL_BLEND` hygiene, zero per-frame allocations).
2. Implement `CraterInputController.kt` (sky drag-aim without firing on release, 2-finger pinch-zoom/pan, `CAM` mode, `>= 48 u` steppers, weapon drawer, explicit `FIRE` gate, keyboard bindings) and `CraterAudioController.kt`.
3. Implement `GameUiPrimitives.kt`, `StartupSplashController.kt`, `CraterHudAndModals.kt`, `CraterCommandGdxGame.kt`, and Android `:app` launcher + bridge.

### Phase 4: Android Verification Gate & iOS Readiness Handoff
1. Run full Gradle verification:
   ```bash
   JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
     ./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
   ```
2. Verify `16 KB` ELF alignment (`align 2**14` or `2**16`) on all `arm64-v8a` and `x86_64` `.so` libraries inside `app-release.apk` and check R8 metadata (`noOptimizationPercentage < 15%`, `noShrinkingPercentage < 15%`).
3. Smoke-test `app-release.apk` on `Pixel_10` (`-s emulator-5564`) across Title, Blitz Skirmish, Campaign, Pass-and-Play Privacy Curtain, Two-Stage Aiming + Pinch-Zoom, Armory Shop + Auto-Equip, Dirt Slumping + Bridges + Crates, Pause/Resume + `HOME` auto-pause, Settings, and About, saving gameplay + menu screenshots to `docs/store-assets/` and `screenshots/`.
4. Write `README.md` with `[MIT](LICENSE)` link, run `local-ci.sh`, and commit locally on `main` (never push or publish without approval) before unlocking downstream iOS Port ticket `#149`.
