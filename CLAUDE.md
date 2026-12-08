# Unciv controller fork - notes for Claude Code

## What this fork is
Personal fork of Unciv (open-source Civ V remake; Kotlin, libGDX 1.14.2, Gradle) adding native gamepad
support: a virtual pointer, a Civ-console-style map cursor, and d-pad focus navigation for menus.
Read docs/controller/DESIGN.md before changing anything in the controller package.
Main target device: AYN Odin 2 Mini (Android handheld with built-in gamepad controls). Secondary: desktop + Xbox pad.

## Golden rules
- New code lives in core/src/com/unciv/ui/components/input/controller/ (settings in models/metadata,
  the options tab in ui/popups/options). Being in the core module gives access to `internal` helpers
  such as Actor.activate().
- Hooks into existing upstream files stay tiny (a few lines at most). Record every hook in
  docs/controller/HOOKS.md with file, line context and reason.
- Only GamepadBackend.kt may import com.badlogic.gdx.controllers.* (launchers may also touch their own
  platform backend class, e.g. AndroidControllers). Nothing reachable from the web launcher may reference
  GamepadBackend; launchers wire it in through ControllerSupport.starter.
- Never call game logic directly for player actions. Reuse existing input paths: synthesized touch/mouse
  events, Actor.activate(ActivationTypes...), or KeyShortcutListener.dispatch(binding).
- Send synthesized events to Gdx.input.inputProcessor (null while InputDisabling is active), never
  straight to a Stage, and set ControllerInput.isSynthesizing while doing it.
- Touch, mouse and keyboard behavior must not change.
- Follow docs/Developers/Coding-standards.md: exit early; `for (x in list)` rather than forEach;
  no .let / ?: chains in multi-line functions; no interface with a single implementation.

## Branches
- `master` mirrors upstream (remote `upstream` = yairm210/Unciv); never commit to it.
- `controller/main` is the fork's long-lived branch (started at tag 5.0.5); one branch per phase off it.
- Merge upstream only at release tags: `git fetch upstream --tags && git merge <tag>`.
- Commit workflow (Ben, Dec 5, 2026): Ben's playtest is NOT a gate. Commit each piece of work once it passes the
  unit tests, the compile check and Claude's own Odin checks, and push the phase branch. At the end of each session,
  merge the phase branch into `controller/main` with `--no-ff` (so a phase can be backed out with
  `git revert -m 1 <merge>`) and push it. Bugs from Ben's later playtests become follow-up fixes. The playtest
  checklist in Monoco is a list of things to try, not an approval step.

## Commands (this machine: masamune, headless, no display, no controller)
Use the `ugradle` wrapper instead of `./gradlew`: it sets JAVA_HOME/ANDROID_HOME, runs Gradle without a
daemon in its own 6 GB systemd scope (so a build can't OOM-kill Claude sessions), and supplies a user-space
libfontconfig so the font-dependent tests pass headless.
- Compile check: ugradle core:compileKotlin desktop:compileKotlin   (~3 min cold)
- Unit tests: ugradle tests:test   (one class: --tests '*StickMathTest*')
- Android APK: ugradle android:assembleCouch -> android/build/outputs/apk/couch/
- Desktop fat JAR for Ben's PC: ugradle desktop:dist -> desktop/build/libs/
- Odin over wireless adb (paired with masamune; Odin at 192.168.0.147, the connect port changes whenever Wireless
  debugging is toggled - ask Ben for the new one if `adb devices` shows nothing):
  adb connect 192.168.0.147:<port>; adb install -r android/build/outputs/apk/couch/Unciv-couch.apk
- Launch it and turn on the controller debug overlay by tapping through Options: unciv-odin-overlay [screenshot.png]
- Drive the Odin's controller yourself (sendevent into its evdev node; no Ben needed): unciv-odin-pad press A|B|X|Y|LB|RB|LT|RT|VIEW|START|L3|R3|UP...
  [hold_s]; unciv-odin-pad stick L|R <x> <y> <seconds>; unciv-odin-pad move <dx> <dy> (virtual pointer, ~5 px accuracy)
- Screenshot: adb exec-out screencap -p > shot.png   (1920x1080 landscape; `adb shell input tap/swipe` use the same coordinates)
- Raw controller events: adb shell getevent -lt /dev/input/event7   (the "Xbox Wireless Controller" device; check with getevent -p)
- Device logs: adb logcat -s Unciv (or filter by the app's pid)
- Web compile check (only before an upstream PR): ugradle -Pweb :web:compileKotlin
- Never run desktop:run here (no display).
- Kill stray Kotlin compile daemons after long sessions: pkill -f '[K]otlinCompileDaemon'
  (always bracket the first letter with pkill -f: a plain pattern also matches the shell running the command and kills it)

## Testing expectations
- Pure logic (spatial scoring, layouts, deadzone and repeat timing) gets JUnit tests under
  tests/src/com/unciv/ui/components/input/controller/.
- For anything visual, end with a short checklist of what Ben should try on the Odin, and separately
  what to try with a controller on desktop.

## Current phase
Phase 5 - polish, branch controller/phase-5 (off controller/main). Session 1 (Dec 7, 2026, merged): fixed the Phase 3/4 rough edges, built the on-screen button prompts (DESIGN.md section 7) and the map cursor on the City screen's tiles (Y from its panels; section 5, Phase 5 notes). The prompt glyphs are Kenney's Input Prompts (Xbox Series, CC0), imported with tools/controller/import-kenney-glyphs.mjs from a zip Ben downloaded by hand (kenney.nl blocks automated downloads). Ben's decisions: focus never defaults to a red button (keep); portrait layouts dropped (gamepad players are in landscape). Next: the Controller options tab (section 8; home for showPrompts and the A/B swap), then Y tooltips, hover tile info, path preview, rebinding. New bugs surface through Ben's play and become fixes; add new screens or behavior to his playtest checklists (Monoco 5274 Odin, 5258 desktop)   <- update this line every session
