# Unciv Controller Support — Design Doc

Dec 4, 2026 · Ben Ratkey · revised Dec 4, 2026 after verifying against the source (see [Revision log](#revision-log))

## Summary

This project adds native gamepad support to a personal fork of Unciv, so a full game can be played from the couch on the Odin 2 Mini with only its built-in controls. Getting the code merged upstream is a bonus, not a requirement.

The approach is a hybrid. A virtual mouse pointer makes every screen usable from the first milestone. A Civ-style map cursor and d-pad focus navigation for menus then replace the pointer one screen at a time.

Starting point: Unciv 5.0.5 (tag `5.0.5`, published Dec 4, 2026), libGDX 1.14.2, Kotlin 2.4.20, Gradle 9.4.1. The fork's `controller/main` branch starts at the `5.0.5` tag.

### Goals

- Every action in a normal single-player game can be done with a controller alone.
- Map play feels like Civ VI on console: a map cursor separate from the camera, A to act on the hex under it, shoulder buttons to cycle units.
- Menus, pickers and popups are navigable with the d-pad, with a visible focus highlight.
- Touch, mouse and keyboard behave exactly as before. The controller layer is additive and can be turned off in Options.
- Controller code lives in its own package with a small number of hooks into existing files, so pulling upstream releases stays cheap.

### Non-goals for now

- Full focus navigation in the map editor, mod manager and multiplayer screens. The virtual pointer covers them.
- Controller support in the web build. It must still compile and run; the feature is simply off there.
- Rumble, gyro, analog triggers as anything but buttons, and per-controller button remapping UI.
- Steam Deck-specific work. Steam Input presents an Xbox-style pad, which the desktop path already handles.

### Definition of done

1. A new game can be started, played for 100+ turns and saved/loaded on the Odin 2 Mini without touching the screen.
2. Touch play on the same build shows no regressions.
3. The same build runs on desktop (Windows/Linux) with an Xbox-style controller.
4. An upstream release can be merged into the fork with small, predictable conflicts.

## Background

Unciv 5.0.5 has no gamepad support and nobody upstream is building it, so a fork is the only route. The good news is that the existing input code is well abstracted and the game is touch-first, which suits a controller.

### State of Unciv input (checked at commit 26e3243, Dec 4, 2026)

- **No gamepad code or dependency** anywhere in the repo. Words like "controller" in class names (MusicController, TutorialController) are unrelated.
- **Touch and mouse** go through Scene2D gesture listeners and Unciv's own activation system (`onActivation`, `onClick`, `onRightClick`, `onLongPress`).
- **Keyboard** goes through a strong abstraction: the `KeyboardBinding` enum (about 160 rebindable actions in 11 categories), `KeyShortcutDispatcher`, and `KeyShortcutListener`. Users can rebind keys in Options, but that tab only appears when Android reports a hardware keyboard.
- **Mods are data only** (JSON rulesets, images, audio, skins). There is no scripting engine, so input code cannot ship as a mod.
- **Touch-first design.** Very little information hides behind hover. Tooltips only appear when a physical keyboard is detected, so everything is reachable by tapping, which maps cleanly to "focus + A".
- **Web build.** Version 5.0.0 added a browser build using TeaVM. Controller code must not break it.
- **Fast-moving codebase.** Releases 5.0.3 (Nov 24), 5.0.4 (Nov 30) and 5.0.5 (Dec 2) landed within ten days. A recent refactor added a `com.unciv.view` layer (`TileView`, `MapUnitView`, `GameView`) that the map code now uses.

### Upstream history

- [Issue #11019](https://github.com/yairm210/Unciv/issues/11019) asked for controller support from a Steam Deck user. The maintainer replied that he has no controller to develop with, and the issue was auto-closed as stale / not planned in May 2024.
- [Issue #1236](https://github.com/yairm210/Unciv/issues/1236) asked for Android TV support and was closed as not planned in March 2024 after 32 comments. The APK still declares an Android TV launcher (`AndroidTvLauncher`, leanback not required), so the plumbing for TV installs already exists.
- Recent changelogs credit contributions described as LLM changes, so AI-assisted code does get merged.

### How Civ's console versions handle it

- In Civ VII the map cursor and the camera are separate controls; the cursor sits on a map position, so moving the camera can leave it off-screen, and players complain there is no quick way to bring it back ([CivFanatics thread](https://forums.civfanatics.com/threads/controller-question-is-there-a-way-to-put-the-cursor-on-screen.695271)).
- When a city and a unit share a hex, the d-pad's up/down cycles which one the cursor is focused on ([Civ VI Console FAQ](https://support.civilization.com/hc/en-us/articles/37661409606547-Civilization-VI-Console-FAQ)).
- Tooltips have three modes: show after a short delay, toggle with a button, or always show (same FAQ). This is worth copying.
- Menus use focus navigation, and Firaxis was still shipping cursor and menu focus fixes in Civ VII's Switch updates as late as v1.5.1 in November 2026 ([update notes](https://www.perfectly-nintendo.com/sid-meiers-civilization-vii-switch-all-the-updates)). Expect a long tail of small focus bugs here too.

## Target experience: the control scheme

The controller works in three modes: **Map** (a hex cursor on the world map), **Focus** (a highlight that the d-pad moves between buttons and list items), and **Pointer** (a virtual mouse that works on any screen). The game switches modes on its own; the player rarely thinks about them.

Button names follow Xbox positions: A = bottom face button, B = right, X = left, Y = top. The Odin 2 Mini can swap its face-button labels, but the code reads positions, not printed letters.

### Map mode (world map, no popup open)

| Input | Action | Reuses |
| --- | --- | --- |
| Left stick | Move the map cursor; the hex under it is highlighted | `TileLayerOverlay.showHighlight` |
| Right stick | Pan the camera; the cursor keeps its place on screen | `ZoomableScrollPane.doKeyOrMousePanning` |
| A | Act on the cursor's hex exactly as a tap would: select unit or city, open a city banner, confirm a "move here" overlay. Pressing again cycles stacked selections | Synthesized tap at the cursor |
| X | Move or attack with the selected unit immediately (the right-click / long-press move) | Synthesized right-click at the cursor |
| Y | Jump focus to the unit action bar (Fortify, Sleep, Found City, Build...) | `UnitActionsTable` |
| B | Deselect, then open the quit / back flow | `KeyboardBinding.DeselectOrQuit` |
| LB / RB | Previous / next idle unit; the cursor follows | `PrevIdleButton` / `NextIdleButton` |
| LT / RT | Zoom out / zoom in | `ZoomIn` / `ZoomOut` |
| D-pad | Leave the map and focus the HUD widget in that direction (top bar, tech/policy buttons, notifications, unit panel) | Focus navigator |
| Start | Press the Next Turn button, which also routes to "Pick a tech", "Pick construction" and other pending choices | `NextTurnButton` |
| View / Select | Open the game menu (save, load, Civilopedia, options) | `KeyboardBinding.Menu` |
| R3 (click right stick) | Center the camera on the cursor; press again to jump to the selected unit | `WorldMapHolder.setCenterPosition` |
| L3 (click left stick) | Toggle Pointer mode |  |

### Focus mode (HUD, popups, menus and screens)

| Input | Action |
| --- | --- |
| D-pad or left stick | Move focus to the nearest focusable widget in that direction; hold to repeat |
| A | Activate the focused widget (button, list entry, checkbox, dropdown) |
| X | Secondary action: the widget's right-click / long-press handler, if it has one |
| Y | Show the focused widget's tooltip or description |
| B | Back: close the popup or screen, or return to the map from the HUD |
| LB / RB | Previous / next tab, category or city (TabbedPager, Civilopedia, Empire Overview, City screen) |
| LT / RT | Scroll the focused list a page up / down |
| Right stick | Scroll the scroll pane that holds the focus |
| Start | Press the screen's primary confirm button (for example "Pick" on picker screens) |
| L3 | Toggle Pointer mode |

### Pointer mode (fallback for any screen)

| Input | Action |
| --- | --- |
| Left stick | Move the on-screen pointer (speed scales with how far the stick is pushed) |
| A | Left click; hold A and move to drag |
| X | Right click (long press on Android) |
| B | Back (sends Escape / Android Back) |
| Right stick | Scroll wheel |
| LT / RT | Zoom out / in when over the map |
| L3 | Return to Map or Focus mode |

### Behavior rules

1. **The cursor never leaves the screen.** Panning with the right stick carries the cursor along, and moving the cursor near an edge scrolls the camera. This avoids the Civ VII complaint about losing the cursor.
2. **Popups grab focus.** When a popup opens, focus moves to its default button (the one bound to `Confirm`, else the first button). When it closes, focus returns to where it was.
3. **New screens grab focus** on a sensible first widget (the screen's primary button or the first list entry). Popping a screen restores the previous screen's focus.
4. **Screens without focus support fall back to Pointer mode automatically**, with the pointer starting in the screen's center.
5. **Touch, mouse and keyboard always work.** Touching the screen or moving the mouse hides the focus highlight and the pointer until the controller is used again.
6. **Turn end is never accidental.** Start performs the pending action shown on the Next Turn button (Next unit, Pick a tech...) with a plain press. When the button says "Next turn", Start must be held for half a second, with a progress bar on the button, before the turn ends (decided after Phase 1).
7. **Every timing and speed is a setting:** stick deadzone (default 0.25), cursor and pointer speed, repeat delay (default 350 ms) and repeat rate (default 90 ms).

## Architecture

Input flows one way, from the pad down to input paths Unciv already has; the controller code never calls game logic itself.

```text
 gdx-controllers ──> GamepadBackend ──> PadEvent queue ──> ControllerInput.tick()  (GL thread, from UncivStage.act)
 (Jamepad/SDL on        (only file that                          │
  desktop, Android      imports the lib)                         ▼
  input listeners)                                         ModeController ── picks ──┐
                                                                                     │
          ┌───────────────────────────┬──────────────────────────┬───────────────────┘
          ▼                           ▼                          ▼
      Map mode                   Focus mode                 Pointer mode
   (MapCursor)               (FocusNavigator)             (VirtualPointer)
          │                           │                          │
          ├── synthesized touches ────┼── Actor.activate() ──────┤
          └── KeyShortcutListener.dispatch(binding) ─────────────┘
                                      │
                                      ▼
          Gdx.input.inputProcessor (= the screen's UncivStage, or null while InputDisabling is active)

 ControllerOverlay.draw(stage) runs after UncivStage.draw(): debug panel, pointer, map reticle, focus ring.
```

Map mode taps the hovered hex with synthesized touches and fires bindings for zoom and unit cycling. Focus mode prefers `Actor.activate` and falls back to a synthesized tap. Pointer mode only sends synthesized touches. A separate `ControllerOverlay`, drawn right after the stage in `UncivStage.draw()`, shows the pointer, the map reticle and the focus ring.

## Codebase map

About a dozen existing files need small hooks; everything else is new code in a new package, `com.unciv.ui.components.input.controller`. Placing it inside the core module matters: Kotlin `internal` members (like `Actor.activate`) are visible to any code in the same module.

Paths are relative to the repo root and were checked at commit 26e3243.

### Build and platform

| Area | Path | What we use | Change needed |
| --- | --- | --- | --- |
| Version catalog | `gradle/libs.versions.toml` | libGDX 1.14.2, Kotlin 2.4.20 | Add `gdx-controllers` version and the core, desktop and android artifacts |
| Module dependencies | `build.gradle.kts` (root) | `project(":core")`, `project(":desktop")`, `project(":android")` blocks | Core gets `gdx-controllers-core`; desktop gets `-desktop`; android gets `-android`. Web gets nothing |
| Android app config | `android/build.gradle.kts`, `buildSrc/src/main/kotlin/BuildConfig.kt` | `applicationId = BuildConfig.identifier` (`com.unciv.app`), debug keystore checked in | Add a `couch` build type with `applicationIdSuffix` so the fork installs beside the store version |
| Desktop launcher | `desktop/src/com/unciv/app/desktop/DesktopLauncher.kt` | Sets platform singletons (`Display.platform`, `Fonts.fontImplementation`) before start | One line: mark controllers as supported on this platform |
| Android launcher | `android/src/com/unciv/app/AndroidLauncher.kt` | Same pattern | Same one line; the Android starter also sets `AndroidControllers.ignoreNoGamepadButtons = false` (see Plumbing) |
| Game root | `core/src/com/unciv/UncivGame.kt` | `create()` (can run again on GL context loss), screen stack, `setScreen` sets `Gdx.input.inputProcessor = newScreen.stage` | One line in `create()`, right after settings load, to start the controller layer when supported |
| Web build | `web/` (TeaVM via gdx-teavm) | Must keep compiling | No change; never reference controller classes from code the web launcher reaches |

### Input plumbing

| Area | Path | What we use | Change needed |
| --- | --- | --- | --- |
| Stage | `core/src/com/unciv/ui/screens/basescreen/UncivStage.kt` | `draw()` already calls a debug overlay after drawing; `touchDown`/`keyDown` overrides; `VirtualMouseButtonKeys` precedent | Draw the controller overlay (pointer, focus ring) after `super.draw()`, same pattern as `mouseOverDebugImpl` |
| Screen base | `core/src/com/unciv/ui/screens/basescreen/BaseScreen.kt` | `stage`, `globalShortcuts`, `render()` | None expected |
| Input disabling | `core/src/com/unciv/ui/components/InputDisabling.kt` | Nulls `Gdx.input.inputProcessor` during loads to avoid Android ANRs | None; controller events must go through `Gdx.input.inputProcessor` so they are dropped while it is null |
| Key bindings | `core/src/com/unciv/ui/components/input/KeyboardBinding.kt`, `KeyboardBindings.kt` | \~160 actions; `KeyboardBindings[binding]` gives the user's current key | None |
| Shortcut dispatch | `core/src/com/unciv/ui/components/input/KeyShortcutListener.kt` | Walks the stage and fires every action bound to a key; installed on every `BaseScreen` stage by `Stage.installShortcutDispatcher` | Add `internal fun dispatch(binding)` that calls the private `activate(KeyboardBindings[binding], vetoer)` with the listener's own vetoer, so a controller button can fire any binding (including Ctrl-combos) without faking modifier keys. The controller finds the listener with `stage.root.listeners`, so no other hook is needed. Note `KeyShortcutDispatcher.Resolver` matches on the binding's *current key*, so `dispatch` behaves exactly like pressing that key, including user rebinding (an unbound action can't be fired this way) |
| Activation | `core/src/com/unciv/ui/components/input/ActivationExtensions.kt`, `ActorAttachments.kt`, `ActivationTypes.kt` | `internal fun Actor.activate(type)`; `ActorAttachments.getOrNull(actor)?.activationActions` tells whether an actor is clickable | None; these are the focus navigator's main tools |
| Gesture listener | `core/src/com/unciv/ui/components/input/ActivationListener.kt` (`UncivActorGestureListener`) | Tap, long-press and right-click detection | None; synthesized touches flow through it |
| Popups | `core/src/com/unciv/ui/popups/Popup.kt` | `BaseScreen.activePopup`, `BaseScreen.popups`, `close()` shows the next queued popup | None |

### World screen

| Area | Path | What we use | Change needed |
| --- | --- | --- | --- |
| World screen | `core/src/com/unciv/ui/screens/worldscreen/WorldScreen.kt` | `internal` widgets: `mapHolder`, `topBar`, `techPolicyAndDiplomacy`, `unitActionsTable`, `bottomUnitTable`, `battleTable`, `minimapWrapper`, `bottomTileInfoTable`, `notificationsScroll`, `nextTurnButton`, `statusButtons` | None |
| Map holder | `core/src/com/unciv/ui/screens/worldscreen/worldmap/WorldMapHolder.kt` | `tileGroups: HashMap<TileView, WorldTileGroup>`, `selectedTile`, `onTileClicked(TileView)`, `setCenterPosition(HexCoord)`, `addActorToTileGroupMap(actor)`; tap listener already handles tiles and city banners | Add `internal fun tileGroupAt(stageX, stageY)` because `tileGroupMap` is private |
| Pan and zoom | `core/src/com/unciv/ui/components/widgets/ZoomableScrollPane.kt` | `zoomIn()`, `zoomOut()`, `doKeyOrMousePanning(dx, dy)`, `scrollTo(x, y)`, `getViewport(rect)`, `continuousScrollingX` (world wrap) | None |
| Tile overlay | `core/src/com/unciv/ui/components/tilegroups/layers/TileLayerOverlay.kt` | `showHighlight(color, alpha)`, `showCrosshair()` | None; the cursor draws its own hex outline so it never fights the selection highlight |
| Hex math | `core/src/com/unciv/logic/map/HexMath.kt`, `TileMap.kt` | `world2HexCoords`, `hex2WorldCoords`, `getClockPositionNeighborTile` | None |
| View layer | `core/src/com/unciv/view/TileView.kt`, `TileMapView.kt` | `position()`, `getNeighbors()`, `getTile(HexCoord)` | None |
| Unit actions | `core/src/com/unciv/ui/screens/worldscreen/unit/actions/UnitActionsTable.kt` | Buttons built with `onActivation` plus a binding; paging via `ShowAdditionalActions` / `HideAdditionalActions` | None |
| Unit panel | `core/src/com/unciv/ui/screens/worldscreen/unit/UnitTable.kt` | `selectedUnits`, previous/next idle unit buttons | None |
| Next turn | `core/src/com/unciv/ui/screens/worldscreen/status/NextTurnButton.kt`, `NextTurnAction.kt` | One button whose action becomes PickTech, PickConstruction, PickPolicy, NextUnit, NextTurn and so on | None |

### Other screens and settings

| Area | Path | What we use | Change needed |
| --- | --- | --- | --- |
| Picker screens | `core/src/com/unciv/ui/screens/pickerscreens/PickerScreen.kt`, `PickerPane.kt` | `rightSideButton` (confirm), `closeButton`, `scrollPane`; about 18 screens extend it (tech, policy, promotion, religion, great person...) | Optional: a default focus target per screen |
| Tabs | `core/src/com/unciv/ui/components/widgets/TabbedPager.kt` | Options, Empire Overview and others | LB/RB support through a small adapter |
| Existing arrow-key navigation | `CivilopediaScreen.kt`, `savescreens/VerticalFileListScrollPane.kt`, `CityScreen` bindings | Already navigable by arrow keys | Reuse by firing their bindings |
| Settings | `core/src/com/unciv/models/metadata/GameSettings.kt` | Plain serialized fields (`var keyBindings = KeyboardBindings()`) | Add `var controller = ControllerSettings()` |
| Options UI | `core/src/com/unciv/ui/popups/options/OptionsPopupPages.kt` | One enum entry per tab | Add a Controller tab (Phase 5) |
| Debug options | `core/src/com/unciv/ui/popups/options/DebugTab.kt` | `addCheckbox(label, property)`; debug labels are not in the translation template | One line: "Show controller debug overlay" checkbox (Phase 0) |
| UI test harness | `tests/src/com/unciv/dev/FasterUIDevelopment.kt` | Shows one widget in isolation | Add testers for the focus navigator |

## Component designs

Eight components make up the system. Only one of them, the gamepad backend, imports the gdx-controllers library; everything else uses the project's own small types, which keeps the web build safe and makes the logic unit-testable.

### New package layout

All new code goes in `core/src/com/unciv/ui/components/input/controller/` unless noted:

| File | Responsibility |
| --- | --- |
| `ControllerSupport.kt` | Platform switch: a nullable `starter` lambda the desktop and Android launchers set |
| `PadTypes.kt` | `PadButton`, `PadAxis`, `PadEvent`, `PadState` (our own types, no library imports) |
| `StickMath.kt` | Pure functions: radial deadzone, response curve, trigger hysteresis (unit-tested) |
| `GamepadBackend.kt` | The only file importing `com.badlogic.gdx.controllers.*`; turns library callbacks into `PadEvent`s |
| `ControllerInput.kt` | Singleton: event queue, per-frame `tick()`, active-device tracking, routing to the current mode |
| `NavAction.kt`, `ControllerLayout.kt` | Abstract actions and the button-to-action tables per mode |
| `ModeController.kt` | Works out the current context (screen + popup), picks the mode, remembers focus per context |
| `VirtualPointer.kt` | Pointer mode |
| `MapCursor.kt` | Map mode |
| `FocusNavigator.kt`, `FocusCandidates.kt`, `SpatialScoring.kt`, `FocusHints.kt` | Focus mode |
| `ControllerOverlay.kt` | Draws the debug panel (Phase 0), pointer, map reticle and focus ring after the stage draws |
| `models/metadata/ControllerSettings.kt` | Persisted settings |
| `ui/popups/options/ControllerTab.kt` | Options tab |

### 1. Plumbing and platform isolation

- **Dependencies.** `com.badlogicgames.gdx-controllers` **2.2.4** (June 2025, the newest release; verified on Maven Central). Its POMs only ask for gdx 1.9.11+ at runtime, so libGDX 1.14.2 wins resolution. Core gets `gdx-controllers-core`, desktop gets `gdx-controllers-desktop` (brings SDL natives through Jamepad 2.26.5.0), Android gets `gdx-controllers-android` (AAR minSdk 16, below Unciv's 21). The web module declares nothing; it only sees `gdx-controllers-core` transitively through `:core`, and TeaVM only compiles classes reachable from the web launcher.
- **Starting it.** `ControllerSupport.starter` defaults to `null`. `DesktopLauncher` and `AndroidLauncher` set it to `{ ControllerInput.start(GamepadBackend()) }`, the same way they already set `Display.platform`. `UncivGame.create()` calls `ControllerSupport.starter?.invoke()` once the settings are loaded. Nothing the web launcher reaches ever names `GamepadBackend`, so TeaVM never compiles the library.
- **Threading.** Both backends already deliver callbacks on the GL thread: the Android backend queues `onKey`/`onGenericMotion` input and replays it from a self-reposting `Gdx.app.postRunnable`, and Jamepad is polled from a posted runnable too. The backend still only pushes `PadEvent`s into a small synchronized queue, and `ControllerInput.tick()` drains it once per frame, which keeps event handling in a predictable place relative to the frame. The tick is called from `UncivStage.act()`, one line next to the existing code.
- **Analog input.** Both backends emit `axisMoved` on change, so `PadState` keeps the last value per axis and the modes read it every tick. A radial deadzone (default 0.25) is applied to each stick as a 2D vector, rescaled so output starts at 0 just outside the deadzone, then a squared response curve for fine control near the center (`StickMath.kt`, unit-tested).
- **Mapping.** Use `controller.mapping` (`buttonA`, `buttonB`, `buttonDpadUp`, `axisLeftX` ...). Verified backend quirks:
  - **Desktop (Jamepad/SDL):** `buttonL2`/`buttonR2` are `UNDEFINED`; the triggers are axes 4 and 5 (`TRIGGERLEFT`, `TRIGGERRIGHT`). The backend turns them into LT/RT presses at 0.5, releasing below 0.35 (hysteresis).
  - **Android:** button codes are Android key codes. A hat-switch d-pad (`AXIS_HAT_X/Y`) is converted to `KEYCODE_DPAD_*` button events, and analog triggers to `KEYCODE_BUTTON_L2/R2` presses, by the library. **Correction (Phase 2):** the library only reports a trigger press at *exactly* 1.0 and a release at exactly 0.0, drops `AXIS_LTRIGGER/RTRIGGER` from its axis events, and swallows the pad's own L2/R2 keys, so a real pull that stops short of full travel did nothing. The Android starter now feeds the raw trigger values in itself (see "As built in Phase 2"). Stick axes are reordered so 0-3 are LX, LY, RX (`AXIS_Z`), RY (`AXIS_RZ`). The mapping's `buttonBack` is `KEYCODE_BACK`, but most pads send `KEYCODE_BUTTON_SELECT` for View/Select, so the backend also maps that raw code. The Phase 0 debug overlay shows raw codes so the Odin's real values can be checked.
  - **Odin 2 Mini (checked Dec 4, 2026, Android 13 / SDK 33, controller style set to Xbox):** the built-in controls are one input device named "Xbox Wireless Controller" (`2020:0112`, `KEYBOARD | GAMEPAD | JOYSTICK`) with axes X/Y (left stick), Z/RZ (right stick), analog LTRIGGER/RTRIGGER (plus BRAKE/GAS), and a d-pad declared both as `ABS_HAT0X/Y` and as `BTN_DPAD_*`. The same device also carries `KEY_BACK`, `KEY_HOME`, `KEY_APPSELECT` and the volume keys, so the Odin's Back key is a "gamepad" key: the Android starter maps `KEYCODE_BACK` to B (it would otherwise be the library's `buttonBack`, i.e. View). There is a separate "ODIN Station Virtual Mouse" device. The screen is 1920x1080 at 369 dpi.
  - **Odin 2 Mini, raw capture during the Phase 0 test:** the d-pad sends only `ABS_HAT0X/Y` (never `BTN_DPAD_*`), so the library turns it into d-pad button events and Android never synthesizes arrow keys from it; no map panning was seen. Sticks reach the full ±32767 range. Triggers send both `BTN_TL2/TR2` and analog `ABS_BRAKE/GAS` (intermediate values seen); the library uses the analog axis. `ignoreNoGamepadButtons = false` turned out not to be needed for the Odin's d-pad, but stays on so pads that send d-pad *keys* behave the same; its cost (the pad's Back key only reaches Unciv through this layer) is handled by mapping it to B.
- **Hot-plug.** Handle connect and disconnect; the controller that sent the most recent input is the active one.
- **Respect `InputDisabling`.** Every synthesized event is sent to `Gdx.input.inputProcessor`, never straight to a stage. During loading that processor is `null`, so controller input is dropped exactly like touch input. `VirtualMouseButtonKeys` already follows this pattern.
- **Android double events.** gdx-controllers registers as a key listener on `AndroidInput`, which runs before libGDX's own key handling, and consumes the gamepad key events it handles. With its default `AndroidControllers.ignoreNoGamepadButtons = true` it **ignores d-pad key codes** (`KeyEvent.isGamepadButton` is false for them), so a d-pad that sends `KEYCODE_DPAD_*` keys would reach Unciv as arrow keys and pan the map. The Android starter therefore sets `ignoreNoGamepadButtons = false`, so every key from a registered gamepad device is consumed by the library. Side effect to check in Phase 0: a `KEYCODE_BACK` coming *from the gamepad device* is consumed too (Unciv catches Back), so until Phase 1 maps B and View, Back on the pad may do nothing. Keyboard and touch are unaffected. The `UncivStage.keyDown` filter remains the fallback if the Odin still shows doubles.
- **Off switch.** `ControllerSettings.enabled` is read once at startup: when off, the backend is never started, so the library never consumes a single event and behavior is exactly upstream. Changing it needs a restart.
- **Re-creation.** `UncivGame.create()` can run again after Android recreates the GL context. gdx-controllers keeps one manager per `Application`, so `ControllerInput.start` remembers which `Gdx.app` it registered with and only re-registers when that changes.

### 2. Nav actions and layouts

- `PadButton` lists physical inputs (A, B, X, Y, LB, RB, LT, RT, View, Start, L3, R3, D-pad directions). `NavAction` lists intents: Up, Down, Left, Right, Confirm, Cancel, Secondary, Info, PrevTab, NextTab, PageUp, PageDown, Primary, Menu, TogglePointer, Recenter, PrevUnit, NextUnit, ZoomIn, ZoomOut, UnitActions, MoveHere.
- `ControllerLayout` holds one `Map<PadButton, NavAction>` per mode, matching the tables in "Target experience". Keep it data, so rebinding can be added later without touching logic.
- **Binding bridge.** Many actions already exist as `KeyboardBinding`s: `NextIdleButton`, `PrevIdleButton`, `ZoomIn`, `ZoomOut`, `Menu`, `DeselectOrQuit`, `NextTurn`. Fire them through the new `KeyShortcutListener.dispatch(binding)` hook. This respects the player's key rebinding, popups' shortcut vetoes and every screen's own shortcuts, with no duplicated game logic.
- **Repeat.** A held direction repeats after 350 ms, then every 90 ms. In Focus mode the left stick acts as a d-pad, with a 0.5 threshold and a little hysteresis so it doesn't flicker.

### 3. Mode controller (the "mode stack")

The mode controller derives its state from the game every frame instead of keeping a stack that every popup and screen would have to update. That needs no hooks in screens and can't fall out of sync.

1. Each tick, read the context: `UncivGame.Current.screen` and that screen's `activePopup`.
2. If the context changed, save the outgoing context's focus (focused actor, map cursor position) in a memory keyed by the screen and popup instances, held weakly so disposed screens don't leak.
3. Enter the new context: restore its saved focus if it has one, otherwise choose a default (see Focus navigator).
4. Pick the mode:
   - World screen with no popup: Map mode, unless the player has moved into the HUD.
   - Any popup: Focus mode, with candidates limited to that popup. This mirrors how `KeyShortcutDispatcherVeto.createPopupBasedDispatcherVetoer` limits keyboard shortcuts to the popup.
   - Any other screen: Focus mode if the screen has focusable widgets and is not on the "pointer only" list (map editor at first), otherwise Pointer mode.
   - L3 forces Pointer mode until the context changes or L3 is pressed again.
5. **Device arbitration.** Real touch or mouse input hides the focus ring and pointer until the controller is used again. Synthesized events set `ControllerInput.isSynthesizing = true` while they run, so `UncivStage` can tell them apart from real ones.

### 4. Virtual pointer (Pointer mode)

- Position is kept in screen pixels with y pointing down, matching `InputProcessor`.
- Left stick sets velocity (speed setting x stick deflection squared x delta time), clamped to the screen. Speed scales with screen density so it feels the same on the Odin and a desktop monitor.
- A: `touchDown(x, y, 0, Buttons.LEFT)` on press and `touchUp` on release; moving while A is held sends `touchDragged`, so dragging a slider or panning the map works.
- X: the same with `Buttons.RIGHT`. Unciv's activation system treats right-click and long-press as equivalent, and the map's tap handler moves the selected unit on button 1.
- Pointer movement also sends `mouseMoved`, so hover effects and desktop tooltips behave normally.
- Right stick sends throttled `scrolled(0, amount)` events: zoom on the map, scroll in lists.
- Drawn by `ControllerOverlay` in stage coordinates. Start with an existing circle image from `ImageGetter`; a proper arrow PNG can be added under `android/Images` later (images are packed into the atlas at build time).

**As built in Phase 1 (Dec 4, 2026):**

- Speed scales with the screen's **short side**, not density: full deflection crosses it in about a second at speed 1 (`ControllerSettings.pointerSpeed`). libGDX's desktop density is ppi/160 (about 0.6 on a typical monitor), which would have made the pointer far slower on desktop than on the Odin. Measured on the Odin: about 1,200 px/s at full deflection.
- Synthesized buttons use **pointer 0** (libGDX's `GestureDetector` only tracks pointers 0 and 1, and 1 is the pinch finger). Only one of A/X can be held at a time.
- The pointer starts **hidden**, in the screen's center. Any stick movement shows it; while it's hidden, the first A or X press only shows it, so nothing is clicked where the player can't see. Real touch or mouse input (`UncivStage.touchDown` / `mouseMoved`, unless `isSynthesizing`) hides it and forgets a held button without releasing it, since the real touch has taken over pointer 0. L3 toggles it.
- The right stick sends whole wheel notches (8 per second at full deflection, the first one immediately), on its dominant axis only, because `ZoomableScrollPane` zooms one step per `scrolled` call whatever the amount and treats any positive amount on either axis as "zoom out".
- **Scroll focus.** `Stage.scrolled` goes to the stage's scroll focus (or the root), never to the actor under the mouse. Unciv's `AutoScrollPane` grabs focus on mouse *enter*, but libGDX only fires enter/exit for the mouse on desktop, so on Android the pointer's scrolling did nothing in lists. `PointerScrollFocus` therefore moves the focus, for the duration of each notch, to the nearest `ScrollPane` under the pointer that can scroll in that direction, then restores it. The event itself still goes through `Gdx.input.inputProcessor`.
- **B** sends a Back key down/up through the input processor; every popup and screen already handles Back (`KeyShortcutListener` treats ESC and Back alike). On the world map that is `DeselectOrQuit`.
- **Start, View, LB/RB, LT/RT** fire `NextTurn`, `Menu`, `PrevIdleButton` / `NextIdleButton`, `ZoomOut` / `ZoomIn` through `KeyShortcutListener.dispatch`, **only on the world screen with no popup open and input enabled**: dispatch fires whatever the binding's key is bound to on the current screen, and `NextTurn`'s default key N means "Start new game" on the main menu. Start does whatever the Next Turn button currently shows (Next unit, Pick a tech, Pick construction...) on a plain press; when the button would end the turn (`NextTurnButton.isNextTurnAction()`, a one-line hook) Start must be held for `ControllerSettings.endTurnHoldSeconds` (0.5 s, 0.35 s since Dec 7, 2026) instead. `HoldTimer` times it, `ControllerOverlay` draws a gold bar filling along the bottom of the button, and releasing early, a popup opening or input being disabled cancels it.
- Quirk: `WorldScreen` registers zoom on the hard-coded keys NUMPAD_ADD/SUBTRACT rather than through the `ZoomIn`/`ZoomOut` bindings, so LT/RT stop working if the player rebinds those two. Fine for now; Phase 2's map cursor can zoom through `mapHolder` directly if it matters.
- The d-pad, Y and R3 do nothing in Phase 1.

### 5. Map cursor (Map mode)

- **State.** The cursor is a point in stage coordinates over the map holder. The hex under it comes from `CursorMap.tileGroupAt(stageX, stageY)` (originally a `WorldMapHolder` hook, removed in Phase 5).
- **Movement.** The left stick moves the cursor at a speed that scales with zoom, so it crosses roughly the same number of hexes per second at any zoom. Inside the outer 20% of the map view, extra movement scrolls the camera with `doKeyOrMousePanning` instead, like edge scrolling in an RTS.
- **Camera.** The right stick pans with `doKeyOrMousePanning`; the cursor keeps its screen position, so its hex changes. Jumps (LB/RB, R3) center the camera with `setCenterPosition(hex, selectUnit = false)` and then put the cursor on that hex.
- **Highlight.** The cursor adds its own hex outline actor to the tile map with `addActorToTileGroupMap` and moves it to the hovered tile group every frame. It uses a distinct tint (gold) and never touches `TileLayerOverlay`, so it can't clash with the selection highlight or the blink animation.
- **A and X.** Hit-test at the cursor. If the hit is a plain tile (or nothing), send the synthesized tap to the center of the hovered hex so A always acts on the highlighted hex. If the hit is anything else (a city banner, a unit flag, a "move here" overlay button), tap the exact cursor point so that actor gets it. This one rule reuses every existing tap path with no game logic in the controller code.
- **Y.** Switch to Focus mode with candidates limited to `unitActionsTable`, focusing its first button. B returns to the map with the cursor where it was.
- **D-pad.** Leaves the map: focus jumps to the nearest HUD widget in that direction, measured from the cursor's screen position. An optional setting can instead make the d-pad step the cursor one hex. Unciv's hex neighbors sit at the 12, 2, 4, 6, 8 and 10 o'clock positions, so up and down are clean, while left and right alternate between the two side neighbors (`TileMap.getClockPositionNeighborTile`).
- **Later polish.** Hovering a hex for about 300 ms could refresh the tile info panel without changing the selection. With a unit selected, a hover could preview the path and turn count.

**As built in Phase 2 (Dec 4, 2026):**

- **Hex geometry.** Tile groups are 54x54 squares centered on their hex (`TileGroupMap` places them at `hex2WorldCoords` x 0.8 x `groupSize`), so neighbor centers are sqrt(3) x 40 = 69.3 map units apart and the hex circumradius is 40 (corners left and right). `tileGroupAt` returns the group with the nearest center within one radius, which is exactly the hex containing the point; it's a linear scan over `tileGroups` (well under a millisecond, and it copes with world wrap). The pure parts live in `MapCursorMath`.
- **Speed.** `cursorSpeed` = 6 hexes per second at full deflection (times the map's zoom), but never less than 0.3 short sides of the screen per second, times `ControllerSettings.mapCursorSpeed` (default 1). Right-stick panning moves 1.2 short sides per second.
- **Edge scrolling.** The inner box is the view minus 20% on each side. `MapCursorMath.edgeStep` gives movement beyond the inner edge to the camera (`doKeyOrMousePanning`, which respects the explored-region limits), measures how far the camera really moved, and moves the cursor on by whatever the camera couldn't take. The cursor is clamped 8 stage units inside the screen, so it never leaves it.
- **Jumps and zoom.** R3 centers the cursor's hex with an animated `scrollTo` (the same target as `setCenterPosition`, but without touching the selection); a second R3 when the cursor is already centered scrolls to the selected unit. After LB/RB fire the idle-unit bindings, the cursor follows the newly selected tile. Before LT/RT zoom, the cursor latches onto its hex at its current offset, so zooming keeps it on the same spot of the same hex. In all three cases the cursor "follows" a tile group each frame while `isScrolling()` or `isZooming()` (at least two frames, because the actions only start on the next `act`).
- **The tap rule, refined on the Odin.** A over a plain tile, a gap or nothing taps the hovered tile; A over anything else (a city banner, a unit circle, a "move here" button, a HUD widget) taps the exact cursor point. **X always taps the tile:** the map's tap listener treats any tap on a city banner as a left click on that city whatever the button, and `CityButton.onRightClick` opens the city screen, so X with the cursor on Seoul's banner used to open Seoul instead of moving the unit there. "Tapping the tile" can't always use the hex center either, for two reasons found on the device: only the tile group's 54x54 square is tappable (points between squares hit `TileGroupMap`, which the listener ignores), and at normal zoom a city's banner and strength badge cover the center and the middle band. `MapCursorMath.TILE_TAP_FRACTIONS` lists 17 points inside the square (center, then two square rings, upper points first), and `MapCursor` taps the first one whose hit is the tile group itself. Each point is tested after rounding to whole screen pixels, because at the Odin's 1.8 pixels per stage unit a point 1 px from the badge's edge rounded onto it.
- **Stacked units.** No special code: tapping a city tile shows upstream's unit circles above it (`addTileOverlays`), and A on a circle selects that unit (exact-point rule). On a plain tile with a civilian and a military unit, repeated A presses should cycle through `UnitTable.tileSelected` as for touch (read from the code; not tried on the device yet).
- **Highlight.** `MapCursorHighlight` draws a gold hex outline with a dark shadow; the line gets thicker when zoomed out (`max(3, 2.5 / zoom)` map units). It's drawn above the tiles but below the HUD, so the tutorial panel or the tile info can cover it. `ControllerOverlay` adds a small gold reticle at the exact cursor point, which matters for the exact-point rule.
- **Minimal mode controller.** `ModeController` is pure: world screen without a popup → Map (or Focus while the unit action bar has focus); anything else → Pointer; L3 forces Pointer (the pointer appears where the cursor or focus ring was) until L3 again or the screen or popup changes. No focus memory yet (Phase 3). The map cursor keeps its position across popups and Pointer mode.
- **Minimal focus navigator.** Y opens `FocusNavigator` on `unitActionsTable` (nothing happens if it has no buttons). D-pad or left stick moves by `SpatialScoring` (60 degree cone first, then 90; never wraps), with `DirectionRepeater` for held directions (`repeatDelay` 0.35 s, `repeatInterval` 0.09 s). A activates (`Actor.activate(Tap)`, else a synthesized tap at the center), X sends `RightClick`. Paging ("Show more" / "Back", recognized by their key bindings) stays in Focus mode, with focus re-picked after the bar rebuilds; any other action returns to the map. B or Y returns too, and any button without a Focus binding closes the bar and does its Map-mode job.
- **Triggers (fixed after Ben's Phase 2 playtest).** LT/RT zoom worked with injected input (which always sends full travel) but not with a real finger: gdx-controllers on Android reports L2/R2 only at exactly full travel, and the desktop path updated `PadState` from the trigger axes but never fired a button press, so neither platform had working analog triggers. Now `PadState.apply` reports when a trigger axis crosses `StickMath.triggerPressed`'s thresholds (press at 0.5, release below 0.35) and `ControllerInput` treats that as LT/RT down or up. On Android, `TriggerAxisListener` in `AndroidControllerStarter.kt` (the fork's own file) reads `AXIS_LTRIGGER`/`RTRIGGER` (or `BRAKE`/`GAS`, whichever is larger) from joystick motion events and posts them as trigger axes; it is registered before the library's listener, which consumes those events, and only observes. The library's own L2/R2 events still arrive at full travel, so `ControllerInput` ignores a button-down for a button that is already down (and a button-up for one that isn't). Checked on the Odin with injected ramps: 95% and 70% pulls zoom one step, a 40% pull does nothing, a full pull still zooms exactly one step.
- **Not yet.** The d-pad does nothing in Map mode (it moves into the HUD in Phase 4; see "As built in Phase 4"). Phase 1's Start hold-to-end-turn, View, LB/RB and LT/RT work the same in Map mode.

**As built in Phase 5, session 1 (Dec 7, 2026): the map cursor on the City screen's tiles** (Ben chose the map cursor over a hex grid of d-pad stops, for the same feel as the world map).
- **`CursorMap`** says which map a `MapCursor` works on: a `ZoomableScrollPane` (`holder`) whose actor is a `TileGroupMap` (`tileMap`), and its tile groups. For the world map these are `WorldMapHolder.tileGroups`; on the City screen the `CityMapHolder` is found among the stage's children and the tile groups are the children of the `TileGroupMap`'s click-detection layer (the City screen keeps its list private). So neither screen needs a hook, and the old `WorldMapHolder.tileGroupAt` hook is gone (HOOKS.md). The highlight is added straight to `tileMap`.
- **Entering and leaving.** The City screen stays in Focus mode on its panels. **Y** (`ControllerLayout.cityScreenFocus`, `NavAction.CityTiles`) remembers the focus and switches to Map mode with a second cursor (`ControllerInput.cityCursor`, so the world map's cursor keeps its place) on the selected tile, else the city center. `ModeController.pick` now takes `hasMap` (the world screen, or the City screen while `inCityTiles`). **B or Y** go back to the remembered focus; the **d-pad** goes into the panels that way, as from the world map (`openFromMap` with `FocusScope.Screen`). Popups (the buy prompt) come and go without leaving the tiles, and so does the City screen being rebuilt after buying a tile. Leaving the City screen resets it.
- **Buttons on the tiles** (`ControllerLayout.cityTiles`): **A** taps the hovered tile's citizen icon (`TileLayerMisc`'s worked icon: work or free the tile, or offer to buy a purchasable one), found as the first of `TILE_TAP_FRACTIONS` whose hit is a touchable actor in the map's layers that isn't a tile group, and falls back to tapping the tile; **X** taps the tile itself (select it: its info and Buy / Lock buttons appear beside the map). Left stick moves, right stick pans, **LT/RT** zoom (`zoomOut`/`zoomIn` on the holder; the cursor stays on its spot of the hex), **R3** centers the cursor's hex, then the city center, **L3** is the pointer. Start, View and LB/RB do nothing there.
- **Prompts**: Y on the city center's hex while the panels have focus; A on the hovered hex on the tiles.
- **Checked on the Odin** (Phase4Overview): Y puts the cursor on the city center; A on a purchasable tile opens the buy prompt, and B there comes back to the tiles; A on a worked tile hits its citizen icon (the result matched a real touch on the same icon); RT zooms with the cursor on its hex; Left goes to the Units row level with the cursor; Y then B returns focus to where it was; the world map's cursor and prompts work after leaving the city.

### 6. Focus navigator (Focus mode)

**Finding focusable widgets.** Walk the candidate root (the active popup, the screen's stage minus the map, or a restricted container such as the unit action bar). An actor qualifies when:

- it and all its ancestors are visible, it is touchable, not disabled (`Disableable.isDisabled`), has a size, and isn't completely clipped by a scroll pane or the screen; and
- it has Unciv activation actions (`ActorAttachments.getOrNull(actor)?.activationActions` is not empty), or is a Scene2D `Button` (including `TextButton`, `ImageButton`, `CheckBox`), `SelectBox`, `Slider` / `UncivSlider` or `TextField`, or has been explicitly marked focusable through `FocusHints`.

When a `Button` qualifies, its children are skipped so focus lands on the button, not on its label. Recompute the list on each navigation input and at most every 250 ms otherwise.

**Choosing the next widget** for direction D (in `SpatialScoring.kt`, pure functions with no GL so they can be unit-tested):

1. For every candidate, measure from the edge of the current widget's rectangle to the nearest edge of the candidate's rectangle, in stage coordinates.
2. Keep candidates that lie in direction D within a 60 degree cone. If none qualify, widen the cone to 90 degrees.
3. Score each one as distance along D plus twice the sideways offset, with a bonus when the two rectangles overlap across D (same row or column).
4. Take the lowest score. If there is none and the focus sits inside a scroll pane, scroll one page and try again. Never wrap around.

Android's `FocusFinder` and browsers' spatial navigation work this way. The `ControllerMenuStage` class in the gdx-controllerutils library is libGDX prior art worth reading before writing this ([wiki](https://github.com/MrStahlfelge/gdx-controllerutils/wiki/Button-operable-Scene2d)). Unciv uses its own `UncivStage`, so port ideas rather than swapping the stage class.

**Activating (A).**

- An actor with Unciv activation actions: call `actor.activate(ActivationTypes.Tap)`.
- Any other `Button`: synthesize a tap at its center, which fires its `ClickListener` or `ChangeListener` (checkboxes toggle, `onChange` handlers run).
- `SelectBox`: tap to open it; focus then moves into the dropdown list, where up/down change the choice, A confirms and B cancels.
- `Slider`: left/right change the value by one step; focus stays on the slider.
- `TextField`: give it keyboard focus and call `Gdx.input.setOnscreenKeyboardVisible(true)`; B ends editing.
- X calls `actor.activate(ActivationTypes.RightClick)`, which Unciv treats the same as a long press.

**Drawing and scrolling.** The overlay draws a 2-3 px gold rounded outline around the focused actor's stage bounds, with a gentle pulse; the actor itself is never modified. When focus moves, find the nearest `ScrollPane` ancestor and call `scrollTo` with the actor's bounds in the pane's content coordinates.

**Hints for awkward screens** (`FocusHints.kt`):

- a default focus target per screen or popup class (a picker screen's first list entry; a popup's `Confirm`-bound button);
- explicit neighbors for the few layouts where geometry guesses wrong;
- LB/RB handlers per container type: `TabbedPager` pages, Civilopedia categories, Empire Overview categories, and `PreviousCity` / `NextCity` on the city screen;
- Y shows the focused actor's `UncivTooltip` when it has one; picker screens already show a description when an entry is selected.

**As built in Phase 3 (Dec 4, 2026):**

- **Modes.** `ModeController.pick`: L3-forced → Pointer; any popup (on any screen) → Focus; another screen than the world map → Pointer (Phase 4 adds screens); the world screen → Focus while the unit action bar has focus, else Map. `FocusNavigator` has two scopes: `Hud` (the unit action bar, closed by B/Y or after an action) and `Popup` (stays open while the popup does, even with no candidates). Popups use `ControllerLayout.popupFocus`: A confirm, X secondary, B cancel, d-pad / left stick move, LT/RT page, L3 Pointer; other buttons do nothing in a popup.
- **Focus memory.** `FocusMemory` maps a context (the popup, else the screen) to its container and focused actor, all weakly held (`WeakHashMap` keys, `WeakReference` values), plus the actor's last center. On a context change `ControllerInput.switchFocusContext` stores the context being left (or forgets it once its popup is gone), then opens the new popup with its remembered actor, or restores the HUD container on the world screen. That is how B on the unit upgrade menu or a Disband confirm returns to the button that opened it, and closing a popup over the map returns to Map mode with the cursor where it was. Contexts nobody references any more drop out when the GC runs.
- **Candidates.** `FocusCandidates` as designed, with two changes found on the Odin: only `Touchable.disabled` rules an actor out (Tables are `childrenOnly` yet their own `onClick` works, e.g. the About tab's links), and a candidate scrolled out of view inside a scroll pane is kept with that pane as its "clip" (one off the stage outside any pane is dropped). Recollected on every navigation input, and every 0.25 s while focus is lost (e.g. an `AnimatedMenuPopup` builds its content a frame after it opens).
- **Scoring: the cone was replaced.** The 60/90 degree cone skipped close diagonal neighbors (Down from the Options Display tab never reached "UI Scale" below it). `SpatialScoring` now follows Android's `FocusFinder`: a candidate counts if its center lies beyond the current one's in direction D; score = 13 x along² + across² (along = gap between facing edges, across = offset between centers); a candidate overlapping the current one across D ("in the beam") beats any other, except Up/Down when the other lies entirely closer. Hidden candidates count only when the focus is inside the same pane.
- **Scroll panes.** While the focus is inside a pane that can still scroll in direction D, only that pane's candidates count (hidden ones included); if there's none, the pane pages (80% of its view). Focus leaves the pane only at its edge. Without this, Up from "Show minimap" in Options went to the tab bar instead of the dropdown just above it. With nothing found in any pane, D pages the largest scrollable pane. LT/RT page, the right stick scrolls (1.2 short sides per second). `FocusScrolling.scrollIntoView` works around two libGDX 1.14.2 `ScrollPane.scrollTo` quirks (see `FocusScrollingTest`): Y is clamped one rectangle height too far, so we pass the rectangle's top as y; X's clamp bounds are the wrong way round for items narrower than the view (an item half hidden on the right jumped to the left edge), so we set `scrollX` ourselves.
- **Default focus.** Ranks, lowest wins: the Confirm-bound button (`KeyboardBinding.Confirm`, 'y'), the RETURN (OK) button, any button, anything else, and last a button in the skin's red "negative" style (Disband, Delete save...), so pressing A twice can't confirm a destructive action. Ties go to reading order. Candidates scrolled out of view are never the default. On returning to a remembered context with the remembered actor gone, focus goes to the candidate nearest its last center.
- **Widgets.** `SelectBox`: A opens it (`showScrollPane`) and the open list becomes the focus context (up/down move the highlight, A chooses through `selection.choose` as a click would, B cancels and leaves the popup open); open means `scrollPane.hasParent() && list.isTouchable`. `Slider`: left/right step it; an `UncivSlider` is one candidate and steps through its own +/- buttons. `TextField`: A gives it keyboard focus and opens the on-screen keyboard; B, or any d-pad move, ends editing. B ends editing even when the focus is elsewhere, because `AskTextPopup` (city rename) gives its field keyboard focus and opens the keyboard itself while our default focus is its OK button. `CheckBox` / `Button`: `activate(Tap)` or a synthesized tap at the center.
- **Ring and touch.** The first d-pad press after a real touch only shows the ring. Real touch hides the ring in a popup (the popup stays in Focus mode) and closes HUD focus.
- **Start.** The Next Turn menu (`NextTurnMenu`, opened by right-clicking the Next Turn button) couldn't be reached with the map cursor because edge scrolling keeps panning, so: when Start would end the turn, hold to end it as before; otherwise a short press fires `NextTurn` on release (e.g. "Pick a tech") and a 0.5 s hold opens the Next Turn menu in Focus mode.
- **X over the HUD in Map mode.** X with the map cursor over a HUD widget right-clicks the exact point instead of the tile under it.
- **Known gaps.** Changing the UI scale in Options rebuilds the popup, so focus resets to its default. Up/Down between a text field and a button row picks by geometry (in the city rename popup, Down from the field lands on Close, not OK). No `FocusHints` yet (Phase 4).

**As built in Phase 4, session 1 (Dec 5, 2026): groundwork, the HUD and the Tech tree.**

- **Modes.** `ModeController.pick`: a screen other than the world map is in Focus mode while the navigator is open on it (scope `Screen`), else Pointer. `ControllerInput.switchFocusContext` opens it on every new screen unless `FocusHints.isPointerOnly` (the map editor). A screen waits `SCREEN_SETTLE_SECONDS` (0.15 s) before picking its default, because screens scroll to their starting point a frame or two after they show (the Tech tree moved 162 units in that time), and falls back to Pointer mode after `SCREEN_WAIT_SECONDS` (1 s) with no candidates. L3 still forces Pointer. Every screen now starts in Focus mode, not just the ones with hints (the main menu, Victory, Diplomacy... all worked by geometry alone in a quick check); a screen where that goes badly gets a hint or goes on the pointer-only list.
- **Screen layout** (`ControllerLayout.screenFocus`): the popup layout (A, X, B = Back, d-pad, LT/RT page) plus Start for the screen's primary button. LB/RB now step `TabbedPager` pages in popups and screens alike, and focus moves to the new page's tab button (the Options popup's tabs work).
- **HUD from the map.** The d-pad in Map mode opens Focus on the whole world stage (scope `Hud`, the map holder excluded) at the HUD widget in that direction from the map cursor (`HudRules.entryIndex`): only widgets lying entirely that way, within 45 degrees if any are, the one in line with the cursor first. In the HUD, `HudRules.decide` turns each move into one of three outcomes. **To the map** when the gap to the next widget is over 25% of the stage along the move (the map lies between). **Stay** when there's nothing that way, or the next widget is over 25% of the stage away sideways (Right from Overview must not reach the minimap in the opposite corner; such widgets are filtered out before choosing). Otherwise **to the widget**. B also returns to the map. The cursor keeps its place and stays drawn while in the HUD. A on a HUD widget keeps the HUD open (the unit action bar still closes after an action), and screens opened from it return to the same widget (focus memory). The HUD never pages or scrolls the map holder (`FocusScrolling` skips `WorldMapHolder`). This replaces reaching HUD widgets with the cursor, which edge scrolling prevented.
- **Scoring fixes found on the HUD** (they apply everywhere; Phase 3's tests still pass):
  1. **Edge rule.** A candidate must also have both edges beyond the current one's, by at least 1 stage unit (Android's `isCandidate`). In the tile info panel's left-aligned rows, the wider row's center counted as "right".
  2. **Beam exception.** An off-beam candidate beats the beam only when it lies wholly past the current widget's facing edge, as in Android's `isToDirectionOf`. Staggered top-bar items had stolen Down.
  3. **Duplicate stops.** Sibling candidates whose Tap actions are the same instances count once (the top bar's icon and label per stat).
- **FocusHints** (`FocusHints.kt`) are keyed by class and merged field by field up the class hierarchy (`FocusHintTable`, unit-tested). The fields are `pointerOnly`, `defaultFocus`, `primary` (Start), `neighbor` (which gets the candidates; returning `from` means stay) and `tabs` (LB/RB for non-`TabbedPager` contexts, e.g. the City screen next). Hints in use:
  - `MapEditorScreen`: pointer only.
  - `PickerScreen`: Start = Pick (`rightSideButton`). Left/Right on the bottom bar stay on it: with Pick disabled, Right from the description went up into the tree.
  - `TechPickerScreen`: default = the tech nearest the center of the view (the screen centers on the current tech; the plain default was Close). `GridNavigation` for tech buttons: Up/Down stay in the column (geometry drifted a column sideways at every step), and Left/Right go to the nearest column, at the nearest row (geometry skipped columns to stay in the row). Down past a column's last tech goes to the bottom bar.
- **Tech tree as tested on the Odin** (injected input): A selects, X queues (right-click), Start researches and returns to the map, B closes. Through the HUD's tech button, B comes back to that button. No change to the screen's own file.
- **`FocusDebug`**: while the debug overlay is on, the candidates (class, first label, stage bounds) and every focus move with its reason go to standard output (`adb logcat -s System.out | grep UncivFocus`). `Log.debug` is silent in the couch (release) build.
- **Known gaps.**
  - The unit panel is a single candidate, so its previous/next arrows aren't reachable (LB/RB on the map do the same job).
  - The minimap itself isn't a candidate.
  - Up from the unit panel goes back to the map, because the tech and policy buttons are across the map's left strip. Reach them from the top bar, or with Left from a cursor at their height.
  - Left inside the notifications list first pages it sideways (its items are wider than the pane).
  - A on the Next Turn button in the HUD ends the turn without the Start hold (deliberate: it's an explicit press of that button).

**As built in Phase 4, session 2 (Dec 5, 2026): Policies, the City screen and Promotions.**

- **Policies** (`PolicyPickerScreen`): geometry alone handles the branch boxes (header, opener, policy buttons). Only hint: the default is the first branch's header (top left of the scroll pane), not Close. A selects a policy and shows its description, Start adopts it (the `PickerScreen` hint), B closes. A hidden last row pages into view on the first Down.
- **City screen** (`CityScreen`): default = the candidate nearest the top left (the construction queue), not Stats. LB/RB call `CityScreen.page(-1 / 1)` (previous / next city), through the hint's `tabs` handler. In the construction list, A selects an entry and A again adds it to the queue, as a tap does; B exits the city. No change to the screen's own file.
- **Promotions** (`PromotionPickerScreen`): default = the first promotion the unit can take (`PromotionButton.isPickable`), not "Choose name". The promotion tree is a grid, so `PromotionButton`s use `GridNavigation` like the tech tree (Down from Formation II drifted to Medic II), with Down past a column's end going to the bottom bar. A selects, Start picks and returns to the map with focus back on the unit action bar.
- **Scoring fix found on the City screen.** The beam exception (an off-beam candidate wholly closer beats the beam) now also needs the lower score: Down from the queue (top left) went to Citizen Management, 12 units lower but across the screen, instead of the construction list right below.
- **`FocusScrolling` skips `CityMapHolder`** as it does `WorldMapHolder`: Right at the edge of the stats panel paged the city map sideways, and the right stick now scrolls the construction list instead of the map.
- **Known gaps.**
  - The city's tiles (citizen management on the map) aren't candidates: use L3 for the pointer.
  - The "+" (add to queue) and queue-entry "X" icons are inside their rows' candidates, so they aren't separate stops (A A on a row does the same as "+").
  - Up from the queue's top entry jumps to the stats panel's top row (nothing else is up there); Down from Exit city wraps over to the bottom of the construction list.
  - A remembered focus survives leaving and re-entering a city (focus memory restores the nearest widget to its last position), so the default applies only the first time.

**As built in Phase 4, session 3 (Dec 5, 2026): the great person and religion pickers, and the Civilopedia.**

- **Great person picker** (`GreatPersonPickerScreen`): geometry alone. It opens on the first great person (the list is a column of buttons), A selects one and shows its description, Start takes it (the `PickerScreen` hint). It has no Close button until a choice fails, so B does nothing, as for touch.
- **Pantheon picker** (`PantheonPickerScreen`): geometry alone; opens on the first belief, A selects, Start founds the pantheon, B closes.
- **Disabled focus stays.** The religion pickers mark the chosen button by disabling it (`Selection.switch`), so after A the ring jumped to the next belief. Now the focused widget keeps the focus while it's disabled or made untouchable, as long as it's shown (`FocusCandidates.isCandidate(actor, allowDisabled = true)` in `FocusNavigator.isValid`). Moving never enters a disabled widget, so this only affects the widget that already has focus. This applies everywhere.
- **Founding / enhancing a religion** (`ReligiousBeliefsPickerScreen`): opens on the first icon. A picks the icon (the pencil beside the name opens the rename popup), Down reaches the belief slots on the left, A on a slot lists its beliefs on the right, Right goes into that list, A chooses a belief. One hint: **Left from the belief list goes to the topmost empty slot** (a button holding only its "Choose a ... belief!" label) on the left, else to the best slot by geometry. Geometry had fallen through to the wrong slot or to the bottom bar's description, because the slot just filled is disabled while selected. Start founds the religion once every slot and the icon are chosen. Found from start to finish on the Odin (Buddhism: Church Property, Dance of the Aurora, Choral Music).
- **Civilopedia** (`CivilopediaScreen`, helpers in `CivilopediaFocus.kt`, which finds the entry list and the article as the two scroll panes of the horizontal `SplitPane`, and the current category and entry by their `Color.BLUE` tint):
  - Default focus: the selected entry (geometry picked the first category button).
  - LB/RB: the previous / next category, wrapping as the keyboard's Left/Right do; focus goes to the new category's selected entry.
  - Up/Down in the entry list: the selection follows the focus, as the keyboard's Up/Down do (new hint field `selectOnFocus`). A on an entry is then a no-op.
  - Right stick and LT/RT scroll the article wherever the focus is (new hint field `readingPane`; `FocusScrolling.scrollPaneBy` / `pagePane`).
  - Right from the entry list goes into the article's link lines (or stays when it has none), Left from the article goes back to the selected entry. Geometry sent Right from an entry up to a category button, which was closer than the links. A on a link follows it; focus stays in the new article.
  - B closes it.
- **FocusHints fields** are now `pointerOnly`, `defaultFocus`, `primary`, `neighbor`, `tabs` (now returns the actor to focus next, or null), `readingPane` and `selectOnFocus`.
- **Known gaps.**
  - In the religion picker, Right from a slot goes to the belief nearest in line, not the first or the selected one.
  - The Civilopedia's search popup, history menu (X on its back button) and the rename popup weren't tried with the controller (Phase 3 covered text fields in popups).
  - Each entry the focus passes adds a Civilopedia history entry, as keyboard Up/Down do, so the back button steps through them.

**As built in Phase 4, session 4 (Dec 5, 2026): Diplomacy, Empire Overview, Save/Load, Options, New Game and the Main Menu.** Hints only; no upstream file was touched. Three small pure-logic tables, each unit-tested, cover the shared layouts:

- **`SideNavigation`** (list on the left, details on the right; applied by `SplitSidesFocus`): from the left, Right goes to the right side's candidate nearest in height (`nearestRow`), Up/Down stay on the left (else anything not on the right, e.g. a bottom bar), Left stays. From the right, Left moves within the right side, else to the list's selected item, else the left side; Right stays on the right side; Up/Down go anywhere but the left. Inside a pane that can still scroll that way, Up/Down are the pane's.
- **`TabNavigation`** (a `TabbedPager`; applied by `PagerFocus`): Down from the tab bar enters the page at its top-left (`topLeftIndex`, the vertical gap counted double); Up from the page's top goes to the active tab; Left/Right inside the page move along the row only, and page a sideways-scrolling pane if the row is empty (Options -> Automation: Right from a checkbox reached a slider further down). Default focus is the active page's tab (`activeTabUnder`), since both screens reopen on the page last used.
- **`ColumnNavigation`** (columns side by side that scroll on their own; applied by `ColumnsFocus`): Up stays in the column, Down stays in it and past its end reaches what lies below (the bottom bar), Left/Right move along the row, else to the nearest row of the next column.

Per screen:
- **Diplomacy** (`DiplomacyFocus`): the civ list and the selected civ's table are the two widgets of a horizontal `SplitPane` -> `SideNavigation`; default = the selected civ (the list entry with a background). Tried: a major civ, city-states, the gift sub-table, a full trade, B back to the HUD.
- **Load / Save** (`SaveScreenFocus`): the save list's column and the button column beside it -> `SideNavigation`; the selected save is the button tinted `Color.GREEN`. Loading: the selection follows the focus (`selectOnFocus`), so Start loads the save under the ring. Saving: not (a selection would replace the typed name). Tried: load, save with the default name, the overwrite confirmation (defaults to Cancel), delete.
- **Empire Overview** and **Options**: `TabNavigation`. Tried: Overview Cities, Stats, Units (Down from the tab now enters at "Name", not "Closest city"), Politics, Wonders, Notifications; every Options page.
- **New Game** (`ColumnsFocus.newGameColumns`: the scroll panes and the player picker in the picker's parent; portrait has expanders instead, and geometry applies): `ColumnNavigation`; default = the first option (top left). Down from the bottom bar now stays (`alongBottomBar`), and Up from it is geometry.
- **Nation picker** (`NationPickerPopup`, `NationPickerFocus`: its two scroll panes, list then details): `SideNavigation` when they're side by side; default = the player's current nation; the details follow the focus (`selectOnFocus`); Start confirms (`primary` = the details table, which confirms when clicked). **Start now presses a popup's `primary` too** (`ControllerLayout.popupFocus`; nothing without a hint, and it still never reaches the screen behind).
- **Main Menu** (`MainMenuFocus`): Left/Right from a menu button stay on its row (geometry jumped from Resume to the "?" corner button). The rest was already right by geometry, and it opens on Resume.
- **Fixes found on the way (they apply everywhere):**
  - Focusing a scroll pane's whole content (the nation picker's details) crashed: `isDescendantOf` counts the actor itself, but `localToAscendantCoordinates` throws for it. `FocusScrolling.scrollIntoView` skips that case.
  - A screen whose remembered widget is gone now waits until it has settled (as for its default) before focusing the candidate nearest to where focus was; a focused widget already off the stage when the screen is left is remembered by its last position. Closing the nation picker had put focus on a Max Turns slider: the player rows were rebuilt, and all sat at one spot for a frame.
  - Left from the Civilopedia's entry list now stays (it jumped to a category button).
- **Known gaps.**
  - Overview Trades, Resources and Religion tabs untested (not available in the test save). Done in session 5.
  - The nation picker's Icons mode (its swap button) has no selected entry or selection-follows-focus: entries there are portraits, not `NationTable`s. Portrait layouts of New Game and the nation picker fall back to geometry.

**As built in Phase 4, session 5 (Dec 5, 2026): Victory, Multiplayer, Mods, the Overview tabs left over, HUD rough edges and the provisional defaults.** No upstream file was touched (HOOKS.md unchanged).

Screens:
- **Victory** (`VictoryScreen`): `TabNavigation` with the bottom bar (`alongBottomBar`); default = the active tab. Up from a page's top returns to it; LB/RB step tabs.
- **Multiplayer** (`MultiplayerScreen`, `ColumnsFocus.multiplayerColumns`: the game list and the button column): `ColumnNavigation`. Default = the first game, which is also selected (activated), since Right to the game buttons needs a selection; the selection follows the focus in the list (`selectOnFocus`). Column ends reach the bottom bar.
- **Mods** (`ModManagementScreen`, `ColumnsFocus.modColumns`: the scroll panes in its top table): `ColumnNavigation`; default = the first installed mod. A column header now sits above the column it overlaps most (`ColumnNavigation.columnUnder`, new `Target.AboveColumn`): Down from a header enters its own column, Up from a column's top reaches its header.
- **Empire Overview Trades, Resources, Religion**: already covered by `TabNavigation`, no change. Test save `Phase4Overview` (Phase4Diplo plus a Babylon-Rome trade and Buddhism founded).

HUD and other fixes (Monoco 5266):
- **Unit panel parts are stops.** New hint field `walkInto` (`FocusCandidates.walkInto`): the navigator walks into the unit panel instead of taking it as one stop, so the prev/next arrows, unit icon, name and promotions are reachable; its X stays a stop of its own.
- **Left/Right in the HUD move along the row** (`HudRules.isInRow`; the navigator tries the row first). Off-row targets: back to the map if there is room beside (`HudRules.EDGE_ROOM_FRACTION`, Left from a notification), else stay (Right from Next Turn no longer drops to the notifications).
- **HUD entry from the map** prefers a larger widget nearly as near (`HudRules.largestNearlyAsNear`, `ENTRY_TIE`): Left at the unit panel's height enters on it, not on a small icon beside.
- **Notifications never page sideways** (`FocusScrolling.canScroll` excludes `NotificationsScroll`).
- **Religion picker**: Right from a belief slot goes to the topmost visible belief on the right (`toFirstBelief`).
- **City screen default** is the queue's top again: `nearestToTopLeft(stage.root)` used the root's zero size and picked "Other" bottom-left.
- New hint field `activated` (called before A activates the focus); used by the Civilopedia.
- Checked, no change needed: Civilopedia search popup (opens on Search!, Up reaches the field), history menu (X on the back arrow), religion rename popup.

#### Controller decisions
Built as provisional defaults in session 5; **Ben confirmed all of them on Dec 7, 2026** after a couple of hours of play, and shortened the end-turn hold from 0.5 s to 0.35 s (`ControllerSettings.endTurnHoldSeconds`; it applies to Start and to A). Each is one constant in `ControllerDecisions.kt`, so revisiting one is a one-line change:
- **A on Next Turn needs the end-turn hold (0.35 s)** (`NEXT_TURN_A_NEEDS_HOLD`): `ControllerInput.holdNextTurnWithA`, reusing Start's hold (`endTurnHoldSeconds`); releasing A early cancels.
- **City screen: Up from the queue top and Down from Exit city stay put** (`CITY_EDGES_STAY`): `FocusHints.cityEdge`.
- **Re-entering a city starts on the queue** (`CITY_STARTS_ON_QUEUE`): no code when true (each city is a new `CityScreen`); false is handled in `ControllerInput.switchFocusContext` (`lastCityFocus`).
- **Civilopedia adds a history step only on A** (`CIVILOPEDIA_HISTORY_ON_A_ONLY`): `CivilopediaFocus.selectOnFocus` replaces the step a d-pad move added, `CivilopediaFocus.commit` (the hint's `activated`) keeps it.
- **Keep the 25% map gap** (`MAP_GAP_FRACTION`): read by `HudRules.MAP_GAP_FRACTION`.
- **Minimap A and the Main Menu version label stay as they are** (no code): A on the minimap does nothing (not a candidate); the version label remains a focus stop.

Known gaps and rough edges from Phase 4: all fixed in Phase 5, session 1 (below), except the City screen's tiles and the portrait layouts.

**As built in Phase 5, session 1 (Dec 7, 2026): the Phase 3/4 rough edges (Monoco 5264, 5266).** Commit `aed5bbb4c`. No upstream file was touched (HOOKS.md unchanged). New files: `HudFocus`, `MultiplayerFocus`, `OptionsFocus`; new hint field `refocus`.
- **Lost focus is re-found after the layout settles.** A focused widget that was removed (its page or row rebuilt) is re-found after `LOST_SETTLE_SECONDS` (0.1 s), not on the next frame, when rebuilt widgets can all sit at one spot. Order: the context's `refocus` hint, then the widget at the same spot even if disabled (`widgetAt`; the Overview's religion icons are rebuilt with the chosen one disabled), then the nearest candidate. A d-pad press while focus is lost re-finds it first. Logged as `UncivFocus refound`.
- **A popup's opening focus is scrolled into view again** after `LOST_SETTLE_SECONDS` (`rescrollIn`): Options reopened after a UI scale change wasn't laid out yet.
- **Options reopens on the same row** after a rebuild (`OptionsFocus`: page, candidate index and count, within 5 s, consumed once).
- **Sideways-only bars** (a tab bar whose pane only scrolls in x): Left/Right at the visible edge leave the bar for the widget beside it in the row (`outOfSidewaysBar`): Options' X, the Civilopedia's back/search/close. LB/RB still step through every tab.
- **Text-entry popups**: Up/Down from a `TextField` take the row's default button among the candidates in that row (`FocusMath.preferDefaultInRow`, unit-tested): city rename goes Down to OK.
- **HUD left edge is one column** (`HudFocus.leftColumn`, WorldScreen `neighbor`): Up from the unit panel with nothing above it inside the panel goes to the nearest widget above that overlaps the panel horizontally (policy, tech), across the map gap; Down from there returns to the panel.
- **Up/Down in the HUD skip widgets in the same row** (`HudRules.isSameRowVertically`, half the smaller height): Up from Overview no longer goes to the faith icon.
- **Load game** default = the first save, activated so Start works at once. **Civilopedia search popup** opens on its text field.
- **Civilopedia history**: Back (`PediaHistory` binding) drops the current preview step; moving onto the entry already current doesn't mark it a preview; forward steps past the position are dropped when a preview replaces one. After Back, the ring follows the restored entry (`refocus` = the selected entry when focus was in the list).
- **Victory**: Down stays in its victory column (`downVictoryColumn`: the ancestor under `VictoryScreenOurVictory`), then leaves the page for the bottom bar.
- **Multiplayer**: Left from the game buttons returns to the selected game (`MultiplayerFocus` remembers the game the controller selected; the screen keeps it private).
- **Nation picker, Icons mode**: entries are `Container`s around portraits; the selected one runs the endless highlight action (`hasActions()`; its background only appears on the next frame). Default focus on it, details follow focus (`selectOnFocus`), Left/Right move along a grid row and cross to the details only past the row's end.
- **FocusMemory prunes** contexts of popups that left the stage (`prune`). **Debug panel** moved to the bottom center, smaller (12 pt, 80% alpha).

Still open:
- **City screen tiles**: done the same session with the map cursor (Ben's choice); see "As built in Phase 5, session 1: the map cursor on the City screen's tiles" under section 5.
- **Portrait layouts** of New Game and the nation picker: won't do. Ben (Dec 7): a player using a gamepad can be assumed to be in landscape.
- **Destructive defaults**: Ben (Dec 7) confirmed the rule: focus never defaults to a red (destructive) button.

**As built in Phase 5, session 2 (Dec 18, 2026): fixes from Claude's Odin pass over the Monoco 5274 checklist.** No upstream file was touched (HOOKS.md unchanged).
- **Tech tree default**: the current research's `TechButton` (matched by its translated name), else the button nearest the view center. The view center alone picked The Wheel instead of Trapping: the tree centers itself on the next frame, after the default is chosen.
- **Civilopedia refocus** (`CivilopediaFocus.refocusAt`): when the focused widget vanishes inside the entry list, focus goes to the entry now selected; inside the article, to the nearest unclipped widget of the new article, else the selected entry. Following a link used to put the ring on a category tab (the nearest candidate anywhere).
- **No red button on refocus either**: the same-spot widget and the nearest-candidate fallback skip destructive buttons (`FocusCandidates.isDestructive`, `nearestIndex(avoidDestructive = true)`) unless nothing else is visible. Back from the Diplomacy screen's gift menu put the ring on "Declare war". This extends Ben's no-red-default rule (Dec 7) to refocus; Claude's call, flagged to Ben.

### 7. On-screen prompts

Small glyphs (A, Start, View) beside key buttons such as Next Turn and the menu, shown only while the controller is the active device.

**As built in Phase 5, session 1 (Dec 7, 2026; design approved by Ben the same day).** `ButtonPrompts`, drawn by `ControllerOverlay` after the focus ring; no widget is touched and no upstream file changed.
- **Which buttons, where** (`PromptLayout`, pure and unit-tested; sides `Left`, `Right`, `Above`, `BelowStart`, `BelowEnd`, `Over`, `Corner`, `CornerStart`; Left/Right swap sides at the stage edge, Above/Below flip, everything is kept on the stage):
  - World screen: Start on Next Turn's bottom-left corner, with "hold" on a dark backdrop when it would end the turn (a corner because the small Skip button can sit just left of it); View below the menu button. In Map mode only: Y above the unit action bar, LB / RB over the unit panel's idle-unit arrows when they're enabled.
  - Focus mode: A on the focus ring's bottom-right corner (ring bounds, so clipped to scroll panes; skipped when the focus is Start's button); Start beside the context's main button (`FocusNavigator.primaryButton`, shared with `pressPrimary`); B beside the candidate bound to Back or Escape (a popup's Close, a screen's close or Exit city), above it if it's icon-shaped (`PromptLayout.isIconShaped`, e.g. a close X); LB / RB under the ends of the tab bar: a `TabbedPager`'s `headerScroll`, the Civilopedia's category bar, or beside the City screen's city picker (2+ cities).
  - Glyph size: 4.5% of the stage's short side (20..56), A at 85%.
- **When**: only while `ControllerInput.isPadInUse` (set by any pad button or a stick/trigger pushed past 0.5, cleared by real touch or mouse input, like the ring and pointer), `ControllerSettings.showPrompts` is on (default on; its switch goes in the Controller options tab), and not in Pointer mode.
- **Art**: Kenney's "Input Prompts" 1.5, Xbox Series set (CC0, no attribution required; credited in the folder's README). kenney.nl refuses automated downloads (HTTP 403), so Ben downloaded the zip by hand (Dec 7, 2026) and `tools/controller/import-kenney-glyphs.mjs` turned it into `android/assets/ControllerPrompts/xbox/`: each glyph trimmed, its letter cut-outs filled dark (they showed the terrain through them), a thin dark outline added for light terrain, scaled to 64 px high. Start is Kenney's Menu glyph, L3/R3 are LS/RS. The fork's interim glyphs and their renderer are gone.
- Searches of the widget tree (Back button, tab bar, menu button, unit arrows) are cached for 0.2 s per context.

### 8. Settings

`ControllerSettings`, stored inside `GameSettings` as `var controller = ControllerSettings()`:

| Setting | Default |
| --- | --- |
| Enabled | true |
| Stick deadzone | 0.25 |
| Map cursor speed | medium |
| Pointer speed | medium |
| Hold Start (or A on Next Turn) to end the turn | 0.35 s (0 = plain press) |
| Repeat delay / rate | 350 ms / 90 ms |
| Invert vertical axes | off |
| Use Pointer mode on screens without focus support | on |
| Swap A/B (Nintendo-style confirm) | off |
| Show button prompts | on (`showPrompts`, built in Phase 5; no UI yet) |

A new **Controller** options tab shows these, plus the name of the detected controller and a small test area that lights up each button as it's pressed.

## Roadmap

Six phases, each ending in a build you can play. Phase 1 makes the game controller-playable (clumsily); Phases 2-4 make it feel like console Civ; Phase 5 is polish. Run each phase as its own Claude Code session, or several, on its own git branch.

Time guesses are for a relaxed side-project pace and are rough.

1. **Phase 0 - Foundation and spike** (about a weekend)
   - Deliverables: fork and `couch` Android build type; gdx-controllers dependencies; `ControllerSupport`, `PadTypes`, `StickMath`, `GamepadBackend`, `ControllerInput` with the tick hook in `UncivStage.act()`; a debug overlay (toggled from the Debug options page) that shows the controller name, the last button with its raw code, held buttons and live stick values; `ControllerSettings` with just `enabled`.
   - Done when: every button and both sticks show correctly on the Odin 2 Mini (and on desktop with an Xbox-style pad, if a desktop is available); disconnecting and reconnecting works; no d-pad press also pans the map (or the filter is in place); `ugradle tests:test` passes; `ugradle -Pweb :web:compileKotlin` still compiles (only needed if you aim for upstream).
2. **Phase 1 - Virtual pointer everywhere** (about a weekend)
   - Deliverables: `VirtualPointer` and its overlay drawing; A/X/B, scrolling and zoom; the `KeyShortcutListener.dispatch(binding)` hook; Start fires `NextTurn`, View fires `Menu`, LB/RB fire `PrevIdleButton` / `NextIdleButton`, LT/RT fire `ZoomOut` / `ZoomIn`; touch and mouse hide the pointer.
   - Done when: you can start a game and play 20 turns on the Odin using only the controller, however clumsily; touch play is unchanged.
3. **Phase 2 - Map cursor** (1-2 weekends)
   - Deliverables: `MapCursor` with highlight, edge scrolling, right-stick panning, the A/X tap rule, R3 recentering, LB/RB moving the cursor with the camera; `WorldMapHolder.tileGroupAt`; a first, simple `FocusNavigator` limited to the unit action bar for Y; a minimal `ModeController` (map when no popup, Pointer mode for everything else).
   - Done when: moving, attacking, founding a city, building improvements, swapping stacked units and opening a city through its banner all work without Pointer mode; the cursor never leaves the screen.
4. **Phase 3 - Focus core and popups** (2-3 weekends)
   - Deliverables: `FocusCandidates`, `SpatialScoring` with unit tests, the full `FocusNavigator` with focus ring and scroll-into-view; the full `ModeController` with focus memory; popup default focus; `SelectBox`, `Slider`, `CheckBox` and `TextField` handling.
   - Done when: every popup that shows up in ordinary play (alerts, diplomacy and trade offers, confirm dialogs, unit upgrade menu, Next Turn menu, the game menu) works by d-pad alone, and closing one returns focus to where it was.
5. **Phase 4 - HUD and main screens** (several weekends, one or two screens per session)
   - Deliverables: d-pad from the map into the HUD; default focus and hints for, in priority order: Tech tree, Policies, City screen, Promotions, Great Person and religion pickers, Diplomacy, Empire Overview, Civilopedia, Save/Load, Options, New Game, Main Menu.
   - Done when: the Definition of done in the Summary is met, with Pointer mode needed only for rare screens.
6. **Phase 5 - Polish** (ongoing)
   - Button prompts, the Controller options tab with its test area, Y tooltips, hover tile info, movement path preview, the A/B swap, and optional rebinding.
   - Status (Dec 16, 2026): button prompts done (Kenney glyphs), City screen tile cursor done, Phase 3/4 rough edges fixed; merged into `controller/main`. Paused for Ben's playtest; next are the fixes it turns up, then the Controller options tab.

If you want an early taste of the hard part, do one screen of Phase 4 (the Tech tree) straight after Phase 3. It's the most graph-like screen and will show quickly whether the spatial scoring needs hints.

## Dev environment and workflow

Claude Code works on **masamune** (the headless home server): it edits, compiles, runs unit tests and builds both the Android APK and a desktop JAR there. masamune has no display and no controller, so all hands-on testing happens on the Odin 2 Mini (primary) and optionally on a desktop PC with an Xbox-style pad.

### masamune toolchain (set up Dec 4, 2026; nothing needs root)

| Piece | Where |
| --- | --- |
| Fork / clone | `github.com/chronotrigger21/Unciv` → `~/projects/unciv`; remotes `origin` (fork) and `upstream` (yairm210, partial clone `--filter=blob:none`) |
| JDK 21 (Temurin) | `~/.local/share/jdk/current` |
| Android SDK (platform 37, build-tools 37, platform-tools/adb) | `~/.local/share/android-sdk`; `local.properties` (git-ignored) points there |
| Gradle wrapper | `~/.local/bin/ugradle <tasks>`: runs `./gradlew --no-daemon` in its own systemd scope capped at 6 GB, outside the Claude Code cgroup, and supplies a user-space `libfontconfig` so the font-dependent unit tests pass headless |
| Gradle limits | `~/.gradle/gradle.properties`: Gradle 3 GB heap, Kotlin daemon 2 GB, 4 workers |

Timings on masamune (i5-8400T): `core` + `desktop` compile about 3 min cold, the full test suite (1,038 tests) about 1 min after that.

### The test loop on the Odin 2 Mini (wireless adb from masamune)

The Odin runs Android 13, which has **Wireless debugging**, so masamune can install builds straight onto it with no USB cable and no Android Studio:

1. One-time, on the Odin: Settings → Developer options → turn on **Wireless debugging**, tap it, then **Pair device with pairing code**. Note the IP:port and six-digit code shown.
2. On masamune: `adb pair <ip>:<pair-port> <code>`, then `adb connect <ip>:<port>` (the port on the main Wireless debugging screen, which differs from the pairing port). After a reboot of the Odin only the `adb connect` step is needed; the port changes each time Wireless debugging is toggled.
3. Claude Code then runs `ugradle android:assembleCouch`, `adb install -r android/build/outputs/apk/couch/Unciv-couch.apk` and reads `adb logcat` while you play.
4. Claude Code can also **play the Odin itself**: adb's shell user is in the `input` group, so it can write events straight into the built-in controller's evdev node (`/dev/input/event7`) with `sendevent`, and gdx-controllers sees them as real pad input. `~/.local/bin/unciv-odin-pad` wraps this (`press A`, `stick R 0 1 0.5`, `move -260 0` for the virtual pointer); with `adb exec-out screencap` and the debug overlay's coordinates, most checks no longer need Ben. What it can't judge is feel: speeds, sizes and timing on the real sticks.

If the Odin's controller settings offer a style choice, pick Xbox, and turn off any on-screen key-mapping overlay for Unciv.

### Testing on a desktop PC (optional)

`ugradle desktop:dist` builds a runnable fat JAR (`desktop/build/libs/Unciv.jar`). Copy it to any Windows/Linux PC with Java 21 and an Xbox-style pad, and run `java -jar Unciv.jar` from an empty folder (it creates its saves and settings next to it).

- Any Xbox-style pad over USB or Bluetooth works through SDL.
- **Steam gotcha:** while Steam is running, its desktop controller configuration can turn the pad into mouse and keyboard input, which doubles every press. Close Steam or switch that configuration off while testing.
- Logs: `Log.debug` output appears in the console. On Android use `adb logcat` filtered to Unciv's tag. The `-DonlyLog=` and `-DnoLog=` VM options are documented in `core/src/com/unciv/utils/Log.kt`.
- Scene2D debug options on the Debug options page draw actor bounds, which helps when tuning focus.
- `FasterUIDevelopment` (main class `com.unciv.dev.FasterUIDevelopment` in the tests module) shows one widget in isolation; useful later for the focus navigator if you have a desktop with a display.

### A side-by-side Android build

Locally built APKs are debug-signed and cannot replace or update the store version, so the fork has its own `couch` build type (`android/build.gradle.kts`): based on release (debuggable Android apps run noticeably slower), `applicationIdSuffix = ".couch"`, debug-signed with the checked-in keystore, and its launcher name overridden to **"Unciv Couch"** through `android/res-couch/values/strings.xml`.

- Build with `ugradle android:assembleCouch`; the APK lands under `android/build/outputs/apk/couch/`. The existing `copyAndroidNatives` task hooks any task with "assemble" in its name, so natives are included.
- The fork keeps its own saves and settings. To continue a game, save it to a custom location in the store version and load it from there in the fork.
- No content provider or other package-bound IDs in `AndroidManifest.xml` would clash between the two installs (checked).

### Branches and staying current

- `master` on the fork mirrors upstream and is never committed to.
- `controller/main` is the long-lived branch, started at tag `5.0.5`; each phase gets a branch off it (`controller/phase-0`, ...), merged back when its "done when" list passes.
- When upstream ships a release you want, merge the tag: `git fetch upstream --tags && git merge <tag>`. Then `ugradle tests:test`, a few turns on the Odin, and a fresh couch APK.
- Conflicts should only touch the hook lines listed in `docs/controller/HOOKS.md`. If a merge touches more than that, a hook has grown too big; move the logic back into the controller package.
- Upstream releases often (three in the ten days to Dec 4, 2026), so merge at release tags rather than chasing `master`.

## Claude Code kickoff kit

Done on Dec 4, 2026: the fork exists, this doc lives at `docs/controller/DESIGN.md`, `CLAUDE.md` is at the repo root, hooks are tracked in `docs/controller/HOOKS.md`, and Phase 0 was implemented on `controller/phase-0`. Start each later session with the phase prompt below, after updating the "Current phase" line in `CLAUDE.md`.

### Prompts for later phases

- **Phase 1:** "Phase 1 - virtual pointer. Implement VirtualPointer, its overlay drawing and the KeyShortcutListener.dispatch(binding) hook, with the Pointer-mode layout from the design doc plus Start, View, LB/RB and LT/RT on the world screen. Real touch or mouse input must hide the pointer."
- **Phase 2:** "Phase 2 - map cursor. Implement MapCursor following design doc section 5, including the A/X tap rule, edge scrolling and the rule that the cursor never leaves the screen. Add WorldMapHolder.tileGroupAt as a hook. Y opens a minimal focus navigator limited to the unit action bar."
- **Phase 3:** "Phase 3 - focus core. Implement FocusCandidates, SpatialScoring (with unit tests covering grids, uneven rows and scroll panes), FocusNavigator, the focus ring and the full ModeController with focus memory. Then make every popup in ordinary play work by d-pad alone."
- **Phase 4, one screen at a time:** "Phase 4, screen: TechPickerScreen. Run the focus navigator on it, list the candidates it finds and where d-pad navigation goes wrong, then fix it with the minimum FocusHints. Only touch the screen's own file if a hint can't do it, and record any such change in HOOKS.md."

### Working habits that help

- One commit per working sub-step, once it passes the unit tests, the compile check and the Odin checks; push the phase branch, and merge it into `controller/main` (`--no-ff`) at the end of each session. Ben's playtest isn't a gate: what it finds becomes follow-up fixes (decided Dec 5, 2026). Ask for a summary of hook changes at the end.
- Update the "Current phase" line in `CLAUDE.md` before each session.
- Review the diffs of upstream files yourself; they are what make future merges easy or painful.
- When something feels wrong on the Odin, describe it concretely ("pressing down from the Pick button skips the Close button") and ask for a failing unit test first, then the fix.

## Risks, open questions and decisions

The two biggest risks are double input on Android and the long tail of awkward screens. Phase 0 settles the first within a weekend; the second is expected and handled one screen at a time.

### Risks

| Risk | What would happen | Mitigation | Known by |
| --- | --- | --- | --- |
| Android also delivers pad presses as key events | Every d-pad press also pans the map; A or B may fire twice | Test first; filter `BUTTON_*` and d-pad key codes in `UncivStage.keyDown` while the controller is active | Phase 0 |
| The Odin's built-in controls aren't seen as a standard gamepad | No events, or odd button numbering | Check the debug overlay; fall back to raw key codes on Android if needed | Phase 0 |
| Some listener ignores synthesized touches (for example one that reads `Gdx.input.getX()` or `isTouched()` directly) | A does nothing on that widget | For the map, call the tap handler through a small hook; elsewhere use `Actor.activate`. Checked so far: libGDX `GestureDetector` stamps touch-down with `Gdx.input.getCurrentEventTime()` (stale for synthesized events) but only uses it for fling and `isLongPressed()`, which Unciv never calls; long press is timer-based. `ZoomableScrollPane`'s edge auto-scroll reads the real mouse position, so the virtual pointer won't trigger it (the map cursor does its own edge scrolling anyway) | Phases 1-2 |
| Walking big actor trees is slow on Android | Stutter when moving focus on the city screen or Empire Overview | Always skip the map's `TileGroupMap` (Unciv's own `createTileGroupMapDispatcherVetoer` does the same for shortcuts), cache candidates, throttle recomputes | Phase 3 |
| Geometry picks odd neighbors on irregular layouts | Focus jumps somewhere unexpected on the tech tree or city screen | `FocusHints`, one screen per session, unit tests for each fixed case | Phase 4 |
| `SelectBox` dropdowns are separate actors on the stage, not children of the box | Focus can't reach the open list | Special-case the open dropdown as its own focus context | Phase 3 |
| Upstream refactors a file you hooked (the recent `com.unciv.view` refactor shows how fast things move) | Merge conflicts | Tiny hooks, `HOOKS.md`, merge at release tags | Every merge |
| Steam's desktop controller configuration | Double input while testing on desktop | Close Steam or disable that configuration | Phase 0 |
| Popups that appear while input is disabled (during the AI turn) | Focus doesn't land in the popup | The mode controller re-checks the context on every tick, including when input is re-enabled | Phase 3 |
| Text entry | Typing a save name or city name needs the on-screen keyboard | Accept default names; A on a text field opens Android's keyboard | Phase 3 |
| Web build (only matters for upstream) | TeaVM fails to compile the gdx-controllers library | Only launchers reference `GamepadBackend`; run the web compile check before any PR | Before a PR |

### Open questions to settle by playing

- **What the d-pad does on the map:** jump into the HUD (current design) or step the cursor one hex. Decide after Phase 2; keep the other as a setting.
- ~~**Start for Next Turn:** a plain press or press-and-hold to end the turn.~~ Decided Dec 4, 2026 after the Phase 1 playtest: a short hold (0.5 s) when it would end the turn, a plain press for every other Next Turn button action. Dec 7, 2026: shortened to 0.35 s, and A on the HUD's Next Turn button needs the same hold.
- **Hover info:** whether the tile info panel should follow the cursor or only change on A.
- **Desktop on ARM Linux:** if you ever run the desktop build on an ARM Linux device, confirm Jamepad ships natives for it first.

### Decisions already made

- Hybrid approach: pointer first, then map cursor, then focus navigation screen by screen.
- Controller code is additive and can be switched off in Options.
- No game logic in controller code; every action goes through an existing input path.
- No backend interface: `GamepadBackend` is the only producer of `PadEvent`s, and unit tests feed `PadEvent`s straight into `ControllerInput` (the coding standards forbid single-implementation interfaces).
- `ControllerSettings.enabled` takes effect at the next start; when off, the library is never initialized.
- Port ideas from gdx-controllerutils rather than adding it as a dependency. Its code is Apache-2.0 and Unciv is MPL-2.0; reusing ideas avoids licensing questions in any upstream PR.
- Button-prompt art: draw simple glyphs, or use a CC0 icon pack after checking its license.
- Focus feel (Dec 7, 2026, after Ben's Phase 4 playtest): every default in `ControllerDecisions.kt` is kept (A on Next Turn needs the hold, 25% map gap, City screen edges stay put and it opens on the queue, Civilopedia history only on A, no minimap stop, version label stays a stop); end-turn hold 0.35 s. See "Controller decisions" under the focus navigator section.
- Phase 5 order: button prompts first, then the Controller options tab (home for the A/B swap and for turning these decisions into player options), then the rest. Known rough edges (Monoco 5264, 5266) get fixed along the way; new ones surface through Ben's play.

## Upstreaming notes (optional)

The habits this doc already asks for (isolated package, tiny hooks, an off switch, no game logic in controller code) are most of what an upstream PR needs, so nothing extra is required while building for yourself.

If the fork turns out well:

1. **Start a conversation first.** Open a feature request on the Unciv GitHub (the template asks for one; blank issues are disabled), link [issue #11019](https://github.com/yairm210/Unciv/issues/11019), and describe the opt-in design. The maintainer's objection was that he can't test without a controller, so offer short screen recordings and to maintain the feature yourself. Unciv's Discord is linked from the issue chooser for informal questions.
2. **Ship it upstream disabled by default**, so nothing changes for anyone who doesn't turn it on.
3. **Split it into small PRs**, each green on `./gradlew tests:test` and the web compile check:
   1. gdx-controllers plumbing, `ControllerSupport`, the settings stub and the `KeyShortcutListener.dispatch` hook;
   2. the virtual pointer;
   3. the map cursor;
   4. the focus navigator framework and popup support;
   5. per-screen hints, a few screens per PR.
4. **Translations.** Every new user-facing string (options labels, prompts) needs an entry in `android/assets/jsons/translations/template.properties`; `TranslationFileWriter` generates the per-language files from it. Translators handle the rest.
5. **Be upfront that the code was written with Claude Code.** Recent changelogs credit contributions as LLM changes, so this is accepted, but reviewers will still expect you to understand and defend every line.
6. **Expect review on style:** exit early, `for` loops, no single-implementation interfaces (see `docs/Developers/Coding-standards.md`).

## References

### Unciv

- [Unciv repository](https://github.com/yairm210/Unciv) - source inspected at commit 26e3243 (Dec 4, 2026), release 5.0.5
- [Building Locally](https://yairm210.github.io/Unciv/Developers/Building-Locally/) - also in the repo as `docs/Developers/Building-Locally.md`
- [Mods documentation](https://yairm210.github.io/Unciv/Modders/Mods/) - confirms mods are data only
- In the repo: `docs/Developers/Testing-Android-Builds.md` (APK builds and `adb`), `docs/Developers/Coding-standards.md`, `docs/Developers/UI-development.md` (FasterUIDevelopment), `web/BUILDING.md` (web build)
- [Issue #11019: controller support](https://github.com/yairm210/Unciv/issues/11019) and [issue #1236: Android TV](https://github.com/yairm210/Unciv/issues/1236), both closed as not planned

### Libraries and prior art

- [gdx-controllers](https://github.com/libgdx/gdx-controllers) - the libGDX controller extension (desktop through Jamepad/SDL, Android, iOS, GWT)
- [gdx-controllerutils: Button operable Scene2d](https://github.com/MrStahlfelge/gdx-controllerutils/wiki/Button-operable-Scene2d) - `ControllerMenuStage`, focus navigation for Scene2D

### Console Civ

- [Civilization VI Console FAQ](https://support.civilization.com/hc/en-us/articles/37661409606547-Civilization-VI-Console-FAQ) - d-pad focus cycling on a shared hex, tooltip modes
- [CivFanatics: cursor and camera on controller (Civ VII)](https://forums.civfanatics.com/threads/controller-question-is-there-a-way-to-put-the-cursor-on-screen.695271) - separate cursor and camera, cursor lost off-screen
- [Civ VII Switch update notes](https://www.perfectly-nintendo.com/sid-meiers-civilization-vii-switch-all-the-updates) - focus fixes through v1.5.1 (Nov 2026)

## Revision log

**Dec 4, 2026 — verified against the source and turned into the repo copy.** Every path in the Codebase map exists at commit 26e3243 (the `5.0.5` tag is two commits earlier, with no input-related changes). Changes from the planning draft:

- gdx-controllers is at **2.2.4** (June 2025), not 2.2.2; compatibility with libGDX 1.14.2 and minSdk 21 checked from the published POM/AAR.
- Android double input: the cause is the library's `ignoreNoGamepadButtons` default, so the primary mitigation is setting it to `false` in the Android starter; the `UncivStage.keyDown` filter becomes the fallback.
- Backend facts recorded: desktop triggers are axes 4/5, Android hat d-pads and triggers already arrive as buttons, Android View/Select usually arrives as `KEYCODE_BUTTON_SELECT`, and both backends call back on the GL thread.
- `dispatch(binding)` details: it resolves through the binding's current key; the listener is found through `stage.root.listeners` (`Stage.addListener` adds to the root).
- Synthesized-touch risk narrowed: `GestureDetector` timing is safe for taps; map edge auto-scroll reads the real mouse.
- Dev workflow rewritten for the real setup: headless masamune builds everything (JDK and Android SDK in `~/.local/share`, memory-capped `ugradle` wrapper), the Odin installs over wireless adb, and the desktop is optional via a fat JAR. Android Studio is not required.
- The couch build's launcher name is "Unciv Couch".
- Added `StickMath.kt`; the debug overlay lives in `ControllerOverlay` from Phase 0 on.

**Dec 4, 2026 — Phase 1 (virtual pointer) built and tested on the Odin with injected input.** See "As built in Phase 1" under the virtual pointer section. Changes from the plan: pointer speed scales with the screen's short side instead of density; scroll-wheel notches need `PointerScrollFocus` on Android; Start, View, LB/RB and LT/RT only fire on the world map without a popup; `dispatch` finds the listener through `stage.root.listeners`.

**Dec 4, 2026 — Phase 1 playtested and merged.** Ben played 20 turns on the Odin with the controller only: no issues; pointer speed and size and the right stick's scroll and zoom rate feel right. One change from the playtest: Start needs a 0.5 s hold to end the turn (rule 6, Settings). Phase 1 merged into `controller/main`.

**Dec 4, 2026 — Phase 2 (map cursor) built and tested on the Odin with injected input.** See "As built in Phase 2" under the map cursor section. Changes from the plan: jumps use `scrollTo` with the cursor following the tile instead of `setCenterPosition`; X always targets the tile, and taps meant for a tile pick an uncovered point inside the tile group's square (city banners cover the hex center, and only the square is tappable); stacked units in a city are reached through upstream's unit circles; the mode controller and focus navigator are pure, minimal versions.

**Dec 4, 2026 — Phase 2 playtested; trigger fix.** Ben's playtest on the Odin found everything working except LT/RT zoom. Cause: gdx-controllers' Android backend only reports trigger presses at exactly full travel, and trigger axes never produced button presses on desktop either. Fixed with our own thresholds and an Android trigger listener; see "Triggers" in "As built in Phase 2", and the correction under "Plumbing". Ben confirmed the fix on the Odin; Phase 2 merged into `controller/main`.

**Dec 4, 2026 — Phase 3 (focus core and popups) built and tested on the Odin with injected input.** See "As built in Phase 3" under the focus navigator section. Changes from the plan: the cone scoring was replaced with Android `FocusFinder`'s beam rule; focus stays inside a scroll pane until it reaches its edge; `scrollIntoView` works around libGDX `scrollTo` quirks on both axes; destructive (red) buttons are never the default; Start held opens the Next Turn menu when Start wouldn't end the turn; X over a HUD widget in Map mode right-clicks it. No new upstream hooks.

**Dec 5, 2026 — Phase 3 playtested.** Ben's playtest on the Odin found everything working as expected; Phase 3 merged into `controller/main`. Small deferred items (focus after a UI scale change, Close vs OK below a text field, the Options close button behind the tab bar, the destructive-default review, the debug panel's position) are tracked outside the repo. Next: Phase 4 (HUD and main screens).

**Dec 5, 2026 — Phase 4, session 1 (groundwork, HUD, Tech tree) built and tested on the Odin with injected input.** See "As built in Phase 4" under the focus navigator section. Every non-world screen now uses Focus mode unless it's pointer-only; the d-pad moves between the map and the HUD; `FocusHints` and `GridNavigation` fix the Tech tree; LB/RB step `TabbedPager` tabs. Three scoring fixes found on the HUD apply everywhere: the edge rule, Android's `isToDirectionOf` condition on the beam exception, and duplicate icon/label stops. No new upstream hooks. Next session: Policies, then the City screen.

**Dec 5, 2026 — Phase 4, session 2 (Policies, City screen, Promotions) built and tested on the Odin with injected input.** See "As built in Phase 4, session 2". Hints only (default focus for both, LB/RB = previous/next city); one scoring fix (the beam exception also needs the lower score); the city map is never paged. No new upstream hooks.

**Dec 5, 2026 — Phase 4, session 3 (great person and religion pickers, Civilopedia) built and tested on the Odin with injected input.** See "As built in Phase 4, session 3". A focused widget now keeps focus when it becomes disabled (the religion pickers disable the chosen button). Hints: Left to the next empty belief slot; the Civilopedia's default, categories on LB/RB, selection following focus, the article as the right stick's pane, and Right/Left between list and article. Two new hint fields (`readingPane`, `selectOnFocus`); `tabs` returns the actor to focus. No new upstream hooks.

**Dec 5, 2026 — Phase 4 sessions 1-3 committed and merged without waiting for a playtest.** Ben dropped the "no commit before playtest" rule: work is committed once it passes the tests, the compile check and the Odin checks with injected input, and merged at the end of each session; playtest findings become follow-up fixes. Phase 4 continues on `controller/phase-4`.

**Dec 5, 2026 — Phase 4, session 4 (Diplomacy, Empire Overview, Save/Load, Options, New Game, Main Menu) built and tested on the Odin with injected input.** See "As built in Phase 4, session 4". Three pure tables (`SideNavigation`, `TabNavigation`, `ColumnNavigation`) cover the list/details, tabbed and column layouts; Start presses a popup's primary button; fixes for focusing a pane's whole content (crash) and for restoring focus on a screen that rebuilt its widgets. No new upstream hooks.

**Dec 5, 2026 — Phase 4, session 5 (Victory, Multiplayer, Mods, remaining Overview tabs, HUD rough edges, provisional defaults) built and tested on the Odin with injected input.** See "As built in Phase 4, session 5" and its decisions list. Two new hint fields (`walkInto`, `activated`), HUD row rule, column headers. No new upstream hooks. Phase 4 merged; next: Phase 5 polish.

**Dec 7, 2026 — Ben's Phase 4 playtest: smooth, no major friction.** All provisional defaults confirmed (`ProvisionalDefaults` renamed `ControllerDecisions`); the end-turn hold drops to 0.35 s. Phase 5 starts on `controller/phase-5`: known rough edges, then button prompts, then the Controller options tab.

**Dec 7, 2026 — Phase 5, session 1: the Phase 3/4 rough edges fixed and tested on the Odin with injected input.** See "As built in Phase 5, session 1". New hint field `refocus`; lost focus is re-found after the layout settles; text fields prefer the row's default button; sideways tab bars can be left at their edge. No new upstream hooks. City screen tiles and portrait layouts remain; button prompts proposed to Ben before building.

**Dec 7, 2026 — Phase 5, session 1 (continued): on-screen button prompts and the City screen's map cursor.** Ben approved the prompt design, chose the map cursor for the City screen's tiles, confirmed the no-red-default rule and dropped portrait layouts. Both built and checked on the Odin; see section 7 and section 5's Phase 5 notes. One upstream hook fewer: `WorldMapHolder.tileGroupAt` was replaced by `CursorMap`. The interim prompt glyphs were then replaced with Kenney's Input Prompts (Xbox Series), which Ben downloaded by hand.

**Dec 18, 2026 — Phase 5, session 2: Claude ran Ben's Odin checklist (Monoco 5274) with injected input.** Nearly every pass/fail item passed; three fixes (tech tree default, Civilopedia link refocus, no red button on refocus), see "As built in Phase 5, session 2". The feel items stay with Ben.
