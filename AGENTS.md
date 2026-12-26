# Crater Command - AGENTS.md

Repo-specific contract for **Crater Command** (`com.happypuppy.cratercommand`). Workspace rules in [../AGENTS.md](../AGENTS.md) also apply.

## Identity
- **Package ID:** `com.happypuppy.cratercommand` (`cicd/apps.json` alias: `cratercommand`)
- **Stack:** libGDX `1.14.2` (Kotlin), multi-module `:core` (JVM 11) + `:app` (JVM 17, `minSdk = 26`, `compileSdk = 36`, `targetSdk = 36`) + `:ios` (MobiVM/RoboVM `3.0.2`, JVM 11)
- **Viewport & Orientation:** `sensorLandscape`, `ExtendViewport(960f, 540f)` Y-up, zero `INTERNET` permission

## Architecture & Invariants
- `:core` MUST have zero `android.*`, `androidx.*`, and `BuildConfig` imports.
- `core/src/main/kotlin/com/happypuppy/cratercommand/sim/` MUST have zero `com.badlogic.gdx.*` imports so `:core:test` runs deterministically on the JVM.
- `:app:testDebugUnitTest` depends on `:core:test` so `cicd/scripts/local-ci.sh` executes all simulation and contrast tests.
- Keep `render()` allocation-free, restore `GL_BLEND` before blended `ShapeRenderer` passes, and dispose all GPU/audio assets in `dispose()`.
- Preserve two-stage sky drag aiming (1:1 Aim Reticle Handle distance mapping; bare sky taps ignored until drag passes deadzone) + center bottom-rail Power slider with persistent `ANG | PWR` telemetry (no +/- stepper clutter) + explicit icon-only fire button (drag release never fires), pinch-zoom/pan camera, pass-and-play privacy curtain, and auto-pause on background. Keep Android resource strings in `app/src/main/res/values/strings.xml` (currently `app_name`, `rate_app_subtitle`, `privacy_policy_url`; in-game canvas UI text lives in Kotlin).

## Build & Verify
```bash
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
  ./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
```
Target `Pixel_10` exclusively via `-s emulator-5564` (never touch physical devices).

## Workflow & Agent Execution
Follow [../AGENTS.md](../AGENTS.md) for feature/bug workflows, icons-over-text controls, agent execution, and prompting; local CI/CD: `/Users/guy/dev/android/cicd/scripts/local-ci.sh`.
