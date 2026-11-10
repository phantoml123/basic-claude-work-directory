// Render print/paperpy-kit.html to print-ready PDFs (A4 + US Letter).
//   python3 sheets.py && node tools/build_pdf.js [--png DIR]
// The pages are 190 x 260 mm, so they fit both paper sizes; this centres them.
const path = require('path');
const fs = require('fs');
const { chromium } = require('playwright');

const root = path.join(__dirname, '..');
const src = path.join(root, 'print', 'paperpy-kit.html');
const sizes = {
  A4: { w: 210, h: 297 },
  Letter: { w: 215.9, h: 279.4 },
};
const PAGE = { w: 190, h: 260 };

(async () => {
  const at = process.argv.indexOf('--png');
  const pngDir = at > -1 ? process.argv[at + 1] : null;
  const browser = await chromium.launch();
  const page = await browser.newPage({ viewport: { width: 900, height: 1200 }, deviceScaleFactor: 2 });
  await page.goto('file://' + src);
  await page.evaluate(() => document.fonts.ready);

  for (const [name, s] of Object.entries(sizes)) {
    const mx = ((s.w - PAGE.w) / 2).toFixed(2) + 'mm';
    const my = ((s.h - PAGE.h) / 2 - 0.4).toFixed(2) + 'mm';
    const out = path.join(root, 'print', `paperpy-kit-${name}.pdf`);
    await page.pdf({ path: out, format: name, printBackground: true,
      margin: { top: my, bottom: my, left: mx, right: mx } });
    console.log('wrote', path.relative(root, out));
  }

  if (pngDir) {
    fs.mkdirSync(pngDir, { recursive: true });
    await page.emulateMedia({ media: 'print' });
    const pages = await page.$$('.page');
    for (let i = 0; i < pages.length; i++) {
      const f = path.join(pngDir, `page-${i + 1}.png`);
      await pages[i].screenshot({ path: f });
      console.log('preview', f);
    }
  }
  await browser.close();
})().catch((err) => { console.error(err); process.exit(1); });
