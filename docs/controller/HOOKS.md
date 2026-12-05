# Hooks into upstream files

Every change to a file that also exists upstream is listed here, so merges of upstream release tags
stay predictable. Keep each hook to a few lines; if one grows, move the logic into
`core/src/com/unciv/ui/components/input/controller/`.

Files added by the fork (whole files, no merge risk) are not listed: `CLAUDE.md`, `docs/controller/*`,
the `controller` package, `ControllerSettings.kt`, `android/res-couch/`, and controller tests.

| File | Where | Change | Why | Phase |
| --- | --- | --- | --- | --- |
