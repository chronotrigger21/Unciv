# Controller button prompt glyphs

Small PNGs (64 px high) drawn beside widgets by `ButtonPrompts` in the controller fork. They are loaded as plain
textures, not packed into an atlas. One folder per button style; `xbox/` is the only one so far.

The current `xbox/` glyphs were drawn for this fork (simple shapes and DejaVu Sans Bold text, rendered from SVG by
`tools/controller/render-prompt-glyphs.mjs`). They fall under the repository's license.

Planned: replace them with Kenney's "Input Prompts" pack (https://kenney.nl/assets/input-prompts, CC0 1.0, no
attribution required; checked Dec 7, 2026). Keep the file names: A, B, X, Y, LB, RB, LT, RT, View, Start, L3, R3, Dpad.
