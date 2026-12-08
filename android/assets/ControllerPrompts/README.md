# Controller button prompt glyphs

Small PNGs (64 px high) drawn beside widgets by `ButtonPrompts` in the controller fork. They are loaded as plain
textures, not packed into an atlas. One folder per button style; `xbox/` is the only one so far.

The `xbox/` glyphs come from Kenney's "Input Prompts" pack, version 1.5 (https://kenney.nl/assets/input-prompts,
"Xbox Series" set; CC0 1.0, attribution not required: thanks, Kenney). They were imported with
`tools/controller/import-kenney-glyphs.mjs`, which trims each one, fills the letter cut-outs dark, adds a thin dark
outline and scales it to 64 px high. To redo it, download the pack by hand (kenney.nl refuses automated downloads),
unzip it and run the script with the unzipped folder and this `xbox/` folder.

File names: A, B, X, Y, LB, RB, LT, RT, View, Start (Kenney's "menu"), L3 (LS), R3 (RS), Dpad.
