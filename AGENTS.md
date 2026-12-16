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
- Preserve two-stage sky drag + precision `>= 48 u` steppers + explicit `FIRE` button (drag release never fires), pinch-zoom/pan camera, pass-and-play privacy curtain, auto-pause on background, and clean `strings.xml` externalization.

## Build & Verify
```bash
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
  ./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
```
Target `Pixel_10` exclusively via `-s emulator-5564` (never touch physical devices).

## Agent Execution

- Use subagents (`invoke_subagent`, `run_workflow`, `/swarm`) and/or Rex panes running separate `agy` instances (`rex split` / `rex window new ... -- agy -i "..."` or `agy -p "..."`) as needed when parallelism, context isolation, or a live monitorable session makes sense. Skip delegation for trivial edits; isolate concurrent writers via `workspace: "share"` or `git worktree add`, and follow `/Users/guy/dev/android/AGENTS.md` (Section 4) and `android-orchestration`.
- Prompt the user **one decision or action at a time** (multiple choice via `ask_question` when available, with `(Recommended)` first and a brief reason; see `/Users/guy/dev/android/AGENTS.md` Section 5).
- **UI Controls:** Prefer clear, recognizable icons over text labels in buttons, toolbars, and compact controls whenever the meaning is obvious (pair icon-only controls with localized `contentDescription`, tooltips where helpful, and `>= 48.dp` touch targets; keep concise text only when an icon alone would be ambiguous).
