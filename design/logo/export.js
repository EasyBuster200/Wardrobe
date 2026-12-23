// Turns the SVGs from build.py into PNGs and favicon.ico. Needs Playwright with Chromium.
// Run after build.py: node design/logo/export.js
const fs = require('fs'), path = require('path');
const { chromium } = require('playwright');
const at = (...p) => path.join(__dirname, ...p);

(async () => {
  const browser = await chromium.launch();
  const page = await browser.newPage();
  const render = async (from, width) => {
    const svg = fs.readFileSync(at(from), 'utf8');
    const [, , w, h] = svg.match(/viewBox="([^"]+)"/)[1].split(' ').map(Number);
    const height = Math.round(width * h / w);
    await page.setViewportSize({ width, height });
    await page.setContent(`<style>body{margin:0}svg{display:block;width:${width}px;height:${height}px}</style>${svg}`);
    return page.screenshot({ omitBackground: true });
  };
  fs.mkdirSync(at('png'), { recursive: true });
  for (const colour of ['denim', 'black', 'white'])
    for (const [file, width] of [['symbol', 1024], ['horizontal', 1600], ['stacked', 1200]])
      fs.writeFileSync(at('png', `wardrobe-${file}-${colour}.png`), await render(`svg/wardrobe-${file}-${colour}.svg`, width));

  for (const [out, from, width] of [
    ['apple-touch-icon', 'tile-square', 180], ['icon-192', 'tile-rounded', 192],
    ['icon-512', 'tile-rounded', 512], ['icon-maskable-512', 'tile-maskable', 512],
  ]) fs.writeFileSync(at('web', `${out}.png`), await render(`web/${from}.svg`, width));

  // An .ico file is a small directory followed by ordinary PNGs.
  const sizes = [16, 32, 48], pngs = [];
  for (const s of sizes) pngs.push(await render('svg/wardrobe-symbol-small-denim.svg', s));
  const head = Buffer.alloc(6 + 16 * sizes.length);
  head.writeUInt16LE(1, 2); head.writeUInt16LE(sizes.length, 4);
  let offset = head.length;
  sizes.forEach((s, i) => {
    const e = 6 + 16 * i;
    head[e] = head[e + 1] = s;
    head.writeUInt16LE(1, e + 4); head.writeUInt16LE(32, e + 6);
    head.writeUInt32LE(pngs[i].length, e + 8); head.writeUInt32LE(offset, e + 12);
    offset += pngs[i].length;
  });
  fs.writeFileSync(at('web', 'favicon.ico'), Buffer.concat([head, ...pngs]));
  await browser.close();
})();
