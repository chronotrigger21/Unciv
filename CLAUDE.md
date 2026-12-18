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
- Press a sequence and screenshot in one go: unciv-odin-seq <name|-> A DOWN sleep3 ...  -> /tmp/unciv-shots/<name>.png
  (launch without the overlay: adb shell am force-stop com.unciv.app.couch; adb shell am start -n
  com.unciv.app.couch/com.unciv.app.AndroidLauncher; sleep 12. From the main menu, Load game = DOWN DOWN DOWN A;
  in the list, Phase4Overview is one DOWN from the top (Ben's "France - ..." game is the top entry: never load or
  overwrite it); START loads the selected save; on its map, START opens the City screen via "Pick construction".)
- Odin asleep (pad presses land on the lock screen; no PIN): adb shell input keyevent KEYCODE_WAKEUP; adb shell input
  keyevent 82. While testing: adb shell svc power stayon true; set it back to false when done.
- Screenshot: adb exec-out screencap -p > shot.png   (1920x1080 landscape; `adb shell input tap/swipe` use the same coordinates)
- Raw controller events: adb shell getevent -lt /dev/input/event7   (the "Xbox Wireless Controller" device; check with getevent -p)
- Device logs: adb logcat -s Unciv (or filter by the app's pid)
- Web compile check (only before an upstream PR): ugradle -Pweb :web:compileKotlin
- Toolchain (installed 2026-12-04, no root): Temurin in `~/.local/share/jdk/current`, SDK (platform 37, build-tools 37, `adb`) in `~/.local/share/android-sdk` (managed with its new `cmdline-tools/latest/bin/android sdk` CLI; `sdkmanager` is deprecated). Run Unciv's Gradle only through `~/.local/bin/ugradle`: it runs in its own 6 GB systemd user scope so builds can't OOM the Claude Code cgroup, and adds a user-space `libfontconfig` (`~/.local/share/jdk/fontconfig-deps`, extracted from the Debian deb) because the box has none and AWT font tests need it. `~/.gradle/gradle.properties` caps Gradle at 3 GB and the Kotlin daemon at 2 GB.
- `adb` isn't on PATH: use `~/.local/share/android-sdk/platform-tools/adb` (or a wrapper above).
- Two Remote Control sessions can share this working tree: before committing, check `git status` for files you didn't write.
- Never run desktop:run here (no display).
- Kill stray Kotlin compile daemons after long sessions: pkill -f '[K]otlinCompileDaemon'
  (always bracket the first letter with pkill -f: a plain pattern also matches the shell running the command and kills it)

## Testing expectations
- Ben's real games are on the Odin ("France - ..." saves, plus Autosave and rotated Autosave-France-NN files in
  /sdcard/Android/data/com.unciv.app.couch/files/SaveFiles). Before loading any test save, back that folder up to
  ~/projects/unciv-odin-backup/SaveFiles-<date> (adb pull); afterwards compare md5sums with the backup and restore
  Autosave and any rotated autosaves that changed. Test saves (Phase3*, Phase4*) are on the Odin and in the backups;
  which save exercises what is listed in the Monoco 5274 checklist items.
- Odin testing extras: after `adb push`ing a save, `chmod 660` it or the app can't overwrite it. Test saves are plain JSON: pull one, edit fields with Python (e.g. `religionManager.storedFaith`, `greatPeople.freeGreatPeople`), push it back. `unciv-odin-pad press LT/RT` always sends full travel, so test partial trigger pulls with raw `sendevent /dev/input/event7 3 9|10 <0-32767>` ramps. With the debug overlay on, `adb logcat -s System.out | grep UncivFocus` lists focus candidates and moves (the Odin stage is 1066x600). The crash screen's stack trace isn't in logcat: scroll it with `adb shell input swipe 960 680 960 230 300`. A 1080x1920 portrait / tiny screenshot means the Odin is asleep.
- Pure logic (spatial scoring, layouts, deadzone and repeat timing) gets JUnit tests under
  tests/src/com/unciv/ui/components/input/controller/.
- For anything visual, end with a short checklist of what Ben should try on the Odin, and separately
  what to try with a controller on desktop.

## Current phase
Phase 5 - polish, branch controller/phase-5 (off controller/main; both pushed, phase-5 merged into main as 808490341). PAUSED Dec 16, 2026: Ben is playtesting for a while before the next session. Built so far in Phase 5 (session 1, Dec 7): the Phase 3/4 rough-edge fixes, on-screen button prompts (DESIGN.md section 7) with Kenney's Input Prompts glyphs (Xbox Series, CC0; re-import with tools/controller/import-kenney-glyphs.mjs from a zip downloaded by hand, since kenney.nl blocks automated downloads), and the map cursor on the City screen's tiles (Y from its panels; section 5, Phase 5 notes). Ben's decisions: focus never defaults to a red button (keep); portrait layouts dropped (gamepad players are in landscape). TO RESUME: read Ben's playtest notes (he'll paste them, and/or they're in Monoco 5274 Odin / 5258 desktop: ticked items and log entries) and fix what felt wrong first, on controller/phase-5 (or a new phase branch if Phase 5 is declared done). Then: the Controller options tab (section 8; home for showPrompts and the A/B swap), Y tooltips, hover tile info, path preview, rebinding. New screens or behavior go into those playtest checklists   <- update this line every session
