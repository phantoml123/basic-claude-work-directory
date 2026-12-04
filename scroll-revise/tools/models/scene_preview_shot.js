// Screenshot scene_preview.html with the scene in [dir] (from scene_preview.py) into [png]. Files are served from disk.
const { chromium } = require('playwright');
const fs = require('fs');
const path = require('path');

(async () => {
  const [dir, png] = process.argv.slice(2);
  const meta = JSON.parse(fs.readFileSync(path.join(dir, 'scene.json'), 'utf8'));
  const browser = await chromium.launch({ args: ['--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist'] });
  const page = await browser.newPage({ viewport: { width: meta.width, height: meta.height }, deviceScaleFactor: 1 });
  const types = { '.json': 'application/json', '.bin': 'application/octet-stream', '.png': 'image/png', '.jpg': 'image/jpeg', '.html': 'text/html' };
  await page.route('http://preview.local/**', route => {
    const name = decodeURIComponent(new URL(route.request().url()).pathname.slice(1));
    const file = name === 'index.html' ? path.join(__dirname, 'scene_preview.html') : path.join(dir, name);
    if (!fs.existsSync(file)) return route.fulfill({ status: 404, body: 'missing ' + name });
    route.fulfill({ status: 200, body: fs.readFileSync(file), contentType: types[path.extname(file)] || 'application/octet-stream' });
  });
  page.on('console', m => { if (m.type() === 'error') console.error('page:', m.text()); });
  await page.goto('http://preview.local/index.html');
  await page.waitForFunction(() => document.title === 'done' || document.title.startsWith('error'), null, { timeout: 180000 });
  const title = await page.title();
  if (title !== 'done') { console.error(title); process.exit(1); }
  const frames = meta.frameCount || 1;
  if (frames <= 1) await page.locator('canvas').screenshot({ path: png });
  else for (let k = 0; k < frames; k++) {
    await page.evaluate(k => window.drawFrame(k), k);
    await page.locator('canvas').screenshot({ path: png.replace(/\.png$/, '_' + String(k).padStart(3, '0') + '.png') });
  }
  await browser.close();
})();
