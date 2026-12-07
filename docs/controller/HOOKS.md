# Hooks into upstream files

Every change to a file that also exists upstream is listed here, so merges of upstream release tags
stay predictable. Keep each hook to a few lines; if one grows, move the logic into
`core/src/com/unciv/ui/components/input/controller/`.

Files added by the fork (whole files, no merge risk) are not listed: `CLAUDE.md`, `docs/controller/*`,
the `controller` package, `ControllerSettings.kt`, `android/res-couch/`, `android/assets/ControllerPrompts/`,
`tools/controller/`, and controller tests.

| File | Where | Change | Why | Phase |
| --- | --- | --- | --- | --- |
| `gradle/libs.versions.toml` | `[versions]` after `gdx`; `[libraries]` after `gdx-backend-headless` | `gdxControllers = "2.2.4"` and three `gdx-controllers-*` library entries | Dependency versions | 0 |
| `build.gradle.kts` | `project(":desktop")`, `project(":android")`, `project(":core")` dependency blocks | One `implementation(...gdx.controllers.*)` line each | Desktop gets SDL/Jamepad, Android its backend, core the API. Web gets nothing | 0 |
| `android/build.gradle.kts` | `sourceSets` block; `buildTypes` block | `maybeCreate("couch").res.directories += "res-couch"`; `create("couch") { ... }` build type | Side-by-side install as "Unciv Couch" (`com.unciv.app.couch`) | 0 |
| `desktop/src/com/unciv/app/desktop/DesktopLauncher.kt` | After `Fonts.fontImplementation = DesktopFont()` (+2 imports) | `ControllerSupport.starter = { GamepadBackend().start() }` | Wire the backend on desktop only | 0 |
| `android/src/com/unciv/app/AndroidLauncher.kt` | After `Fonts.fontImplementation = AndroidFont()` (+1 import) | `ControllerSupport.starter = ::startAndroidControllers` (function in the fork's own `AndroidControllerStarter.kt`) | Wire the backend on Android; the starter also turns off `ignoreNoGamepadButtons` | 0 |
| `core/src/com/unciv/UncivGame.kt` | `create()`, right after `settings = files.getGeneralSettings()` (+1 import) | `ControllerSupport.startIfEnabled()` | Start after settings are known; safe to call again on re-create | 0 |
| `core/src/com/unciv/ui/screens/basescreen/UncivStage.kt` | `act()`, after `val delta = ...`; `draw()`, after `mouseOverDebugImpl?.draw(this)` (+2 imports) | `ControllerInput.tick()`; `ControllerOverlay.draw(this)` | Per-frame processing on the GL thread; overlay drawn on top of the stage | 0 |
| `core/src/com/unciv/ui/popups/options/DebugTab.kt` | After the "Show FPS" checkbox (+1 import) | `addCheckbox("Show controller debug overlay", ControllerInput::showDebugOverlay)` | Phase 0 spike overlay toggle | 0 |
| `core/src/com/unciv/models/metadata/GameSettings.kt` | After `var keyBindings = KeyboardBindings()` | `var controller = ControllerSettings()` | Persisted controller settings | 0 |
| `core/src/com/unciv/ui/components/input/KeyShortcutListener.kt` | New method after `keyDown()` | `internal fun dispatch(binding)`: `activate(KeyboardBindings[binding], <the listener's vetoer>)` | Lets a pad button fire any key binding (Ctrl combos too) exactly like pressing its current key | 1 |
| `core/src/com/unciv/ui/screens/basescreen/UncivStage.kt` | `touchDown()`, after the `mouseOverDebugImpl?.touchDown(...)` line; `mouseMoved()`, inside the wrapped lambda | `ControllerInput.onStagePointerInput()` | Real touch or mouse input hides the virtual pointer (synthesized input is ignored via `isSynthesizing`) | 1 |
| `core/src/com/unciv/ui/screens/worldscreen/status/NextTurnButton.kt` | After `isNextUnitAction()` | `@Readonly internal fun isNextTurnAction()` | Start must be held to end the turn, so the controller needs to know whether the button would end it | 1 |
| `core/src/com/unciv/ui/screens/worldscreen/worldmap/WorldMapHolder.kt` | After `fun addActorToTileGroupMap(...)` (+2 imports: `Vector2`, `controller.MapCursorMath`) | `internal fun tileGroupAt(stageX, stageY): WorldTileGroup?`, one expression delegating to `MapCursorMath.nearestTileGroup` over `tileGroups.values` | The map cursor needs the hex under a stage point; `tileGroupMap` and `tileGroups` lookups by position are private | 2 |
