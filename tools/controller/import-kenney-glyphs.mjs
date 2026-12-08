// Imports the controller prompt glyphs from Kenney's "Input Prompts" pack (CC0; https://kenney.nl/assets/input-prompts)
// into android/assets/ControllerPrompts/xbox: each glyph is trimmed to its visible pixels, given a thin dark outline so
// the white ones stay readable on light terrain, and scaled to 64 px high (width follows the glyph's shape). Kenney's
// letters are cut out of the button shapes, so they'd show the terrain behind them: the cut-outs are filled dark.
// Usage (needs playwright-core and a Chromium): node import-kenney-glyphs.mjs <unzipped pack dir> <output dir>
import { chromium } from 'playwright-core';
import { readFileSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';

const [packDir, out] = process.argv.slice(2);
const source = join(packDir, 'Xbox Series', 'Double');
// Our file name -> Kenney's (Xbox Series, "Double" = 128 px)
const glyphs = {
  A: 'xbox_button_color_a', B: 'xbox_button_color_b', X: 'xbox_button_color_x', Y: 'xbox_button_color_y',
  LB: 'xbox_lb', RB: 'xbox_rb', LT: 'xbox_lt', RT: 'xbox_rt',
  Start: 'xbox_button_menu', View: 'xbox_button_view', L3: 'xbox_ls', R3: 'xbox_rs', Dpad: 'xbox_dpad',
};
const HEIGHT = 64, OUTLINE = 3, OUTLINE_ALPHA = 0.6, CUTOUT_FILL = [28, 28, 28];

const browser = await chromium.launch();
const page = await browser.newPage();
for (const [name, file] of Object.entries(glyphs)) {
  const dataUrl = 'data:image/png;base64,' + readFileSync(join(source, file + '.png')).toString('base64');
  const png = await page.evaluate(async ({ dataUrl, HEIGHT, OUTLINE, OUTLINE_ALPHA, CUTOUT_FILL }) => {
    const img = new Image();
    img.src = dataUrl;
    await img.decode();
    const src = document.createElement('canvas');
    src.width = img.width; src.height = img.height;
    const sctx = src.getContext('2d');
    sctx.drawImage(img, 0, 0);
    const pixels = sctx.getImageData(0, 0, src.width, src.height).data;
    let minX = src.width, minY = src.height, maxX = -1, maxY = -1;
    for (let y = 0; y < src.height; y++)
      for (let x = 0; x < src.width; x++)
        if (pixels[(y * src.width + x) * 4 + 3] > 10) {
          minX = Math.min(minX, x); maxX = Math.max(maxX, x); minY = Math.min(minY, y); maxY = Math.max(maxY, y);
        }
    const bw = maxX - minX + 1, bh = maxY - minY + 1;
    const scale = (HEIGHT - 2 * OUTLINE) / bh;
    const w = Math.round(bw * scale), h = HEIGHT - 2 * OUTLINE;
    const glyph = document.createElement('canvas');
    glyph.width = w; glyph.height = h;
    const gctx = glyph.getContext('2d');
    gctx.imageSmoothingQuality = 'high';
    gctx.drawImage(src, minX, minY, bw, bh, 0, 0, w, h);
    // Cut-outs: transparent pixels that can't be reached from the edge by flood fill through transparent pixels
    const data = gctx.getImageData(0, 0, w, h);
    const px = data.data;
    const outside = new Uint8Array(w * h);
    const stack = [];
    const solid = i => px[i * 4 + 3] > 128;
    for (let x = 0; x < w; x++) { stack.push(x, (h - 1) * w + x); }
    for (let y = 0; y < h; y++) { stack.push(y * w, y * w + w - 1); }
    while (stack.length) {
      const i = stack.pop();
      if (outside[i] || solid(i)) continue;
      outside[i] = 1;
      const x = i % w, y = (i - x) / w;
      if (x > 0) stack.push(i - 1);
      if (x < w - 1) stack.push(i + 1);
      if (y > 0) stack.push(i - w);
      if (y < h - 1) stack.push(i + w);
    }
    // Dark under the cut-outs, the glyph's own pixels on top (alpha-blended, so the letters' edges stay smooth)
    for (let i = 0; i < w * h; i++) {
      if (outside[i]) continue;
      const a = px[i * 4 + 3] / 255;
      for (let c = 0; c < 3; c++) px[i * 4 + c] = Math.round(px[i * 4 + c] * a + CUTOUT_FILL[c] * (1 - a));
      px[i * 4 + 3] = 255;
    }
    gctx.putImageData(data, 0, 0);
    // Black silhouette of the glyph, stamped around a circle for the outline
    const silhouette = document.createElement('canvas');
    silhouette.width = w; silhouette.height = h;
    const sil = silhouette.getContext('2d');
    sil.drawImage(glyph, 0, 0);
    sil.globalCompositeOperation = 'source-in';
    sil.fillStyle = '#000';
    sil.fillRect(0, 0, w, h);
    const outline = document.createElement('canvas');
    outline.width = w + 2 * OUTLINE; outline.height = HEIGHT;
    const octx = outline.getContext('2d');
    for (let i = 0; i < 16; i++) {
      const a = i * Math.PI / 8;
      octx.drawImage(silhouette, OUTLINE + Math.cos(a) * OUTLINE, OUTLINE + Math.sin(a) * OUTLINE);
    }
    const result = document.createElement('canvas');
    result.width = outline.width; result.height = HEIGHT;
    const rctx = result.getContext('2d');
    rctx.globalAlpha = OUTLINE_ALPHA;
    rctx.drawImage(outline, 0, 0);
    rctx.globalAlpha = 1;
    rctx.drawImage(glyph, OUTLINE, OUTLINE);
    return result.toDataURL('image/png');
  }, { dataUrl, HEIGHT, OUTLINE, OUTLINE_ALPHA, CUTOUT_FILL });
  writeFileSync(join(out, name + '.png'), Buffer.from(png.split(',')[1], 'base64'));
}
await browser.close();
