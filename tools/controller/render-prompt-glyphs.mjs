// Renders the controller prompt glyphs (Xbox layout) to transparent PNGs, 64 px high, for android/assets/ControllerPrompts/xbox.
// Usage (needs playwright-core and a Chromium): node render-prompt-glyphs.mjs <output dir>
import { chromium } from 'playwright-core';
const out = process.argv[2];
const dark = '#1c1c1c', rim = '#ffffff';
const face = (letter, color) => ({ w: 64, svg: `
  <circle cx="32" cy="32" r="29" fill="${dark}" stroke="${rim}" stroke-width="3"/>
  <text x="32" y="44" text-anchor="middle" font-family="DejaVu Sans" font-weight="bold" font-size="34" fill="${color}">${letter}</text>` });
const pill = (label, top) => ({ w: 96, svg: `
  <path d="${top
    ? 'M4,58 L4,22 Q4,6 20,6 L76,6 Q92,6 92,22 L92,58 Z'
    : 'M20,10 L76,10 Q92,10 92,32 Q92,54 76,54 L20,54 Q4,54 4,32 Q4,10 20,10 Z'}" fill="${dark}" stroke="${rim}" stroke-width="3"/>
  <text x="48" y="${top ? 44 : 43}" text-anchor="middle" font-family="DejaVu Sans" font-weight="bold" font-size="28" fill="#ffffff">${label}</text>` });
const round = inner => ({ w: 64, svg: `<circle cx="32" cy="32" r="29" fill="${dark}" stroke="${rim}" stroke-width="3"/>${inner}` });
const glyphs = {
  A: face('A', '#6cc24a'), B: face('B', '#ef4b3f'), X: face('X', '#3f8cff'), Y: face('Y', '#f5c518'),
  LB: pill('LB', false), RB: pill('RB', false), LT: pill('LT', true), RT: pill('RT', true),
  Start: round(`<g stroke="#fff" stroke-width="4" stroke-linecap="round"><line x1="20" y1="23" x2="44" y2="23"/><line x1="20" y1="32" x2="44" y2="32"/><line x1="20" y1="41" x2="44" y2="41"/></g>`),
  View: round(`<g fill="none" stroke="#fff" stroke-width="3.5"><rect x="17" y="19" width="18" height="16" rx="3"/><rect x="27" y="28" width="18" height="16" rx="3" fill="${dark}"/></g>`),
  L3: round(`<text x="32" y="43" text-anchor="middle" font-family="DejaVu Sans" font-weight="bold" font-size="28" fill="#fff">LS</text>`),
  R3: round(`<text x="32" y="43" text-anchor="middle" font-family="DejaVu Sans" font-weight="bold" font-size="28" fill="#fff">RS</text>`),
  Dpad: { w: 64, svg: `<path d="M24,4 L40,4 L40,24 L60,24 L60,40 L40,40 L40,60 L24,60 L24,40 L4,40 L4,24 L24,24 Z" fill="${dark}" stroke="${rim}" stroke-width="3" stroke-linejoin="round"/>` },
};
const browser = await chromium.launch();
const page = await browser.newPage({ deviceScaleFactor: 1 });
for (const [name, g] of Object.entries(glyphs)) {
  await page.setViewportSize({ width: g.w, height: 64 });
  await page.setContent(`<html><body style="margin:0;background:transparent"><svg xmlns="http://www.w3.org/2000/svg" width="${g.w}" height="64" viewBox="0 0 ${g.w} 64">${g.svg}</svg></body></html>`);
  await page.screenshot({ path: `${out}/${name}.png`, omitBackground: true });
}
await browser.close();
