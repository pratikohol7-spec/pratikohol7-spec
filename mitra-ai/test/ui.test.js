// Runs the chat screen in Chromium with a pretend phone and a pretend Gemini.
// Usage: node test/ui.test.js [folder for screenshots]
const { chromium } = require('playwright');
const assert = require('assert');
const path = require('path');
const shots = process.argv[2];

function fakePhone() {
  const st = window.__st = { key: '', file: '', calls: [], mode: 'ok', copied: '' };
  const out = (id, t, d) => setTimeout(() => window.onNet(id, t, d), 5);
  const chunk = t => JSON.stringify({ candidates: [{ content: { parts: [{ text: t }] } }] });
  const err = (s, m) => JSON.stringify({ status: s, body: JSON.stringify({ error: { message: m } }) });
  window.Native = {
    isDark: () => !!window.__dark, hasKey: () => !!st.key, setKey: k => { st.key = k; },
    load: () => st.file, save: j => { st.file = j; return true; },
    copy: t => { st.copied = t; }, share() {}, open() {}, listen() {}, cancel(id) { st.cancelled = id; },
    request(id, p, body) {
      st.calls.push({ p, body });
      if (p.startsWith('models?')) {
        if (st.key === 'bad') return out(id, 'error', err(400, 'API key not valid.'));
        const m = n => ({ name: 'models/' + n, supportedGenerationMethods: ['generateContent'] });
        out(id, 'data', JSON.stringify({ models: ['gemini-2.5-flash', 'gemini-3.6-flash', 'gemini-3.8-flash', 'gemini-3.8-flash-lite', 'gemini-3.8-flash-image', 'gemini-4-neon'].map(m) }));
        return out(id, 'done', '');
      }
      if (st.mode === 'offline') return out(id, 'error', '{"status":0,"body":""}');
      if (st.mode === 'limit') return out(id, 'error', err(429, 'quota'));
      if (st.mode === 'fallback' && p.includes('3.8-flash:')) return out(id, 'error', err(429, 'quota'));
      if (st.mode === 'hang') return out(id, 'data', chunk('Partial answer'));
      out(id, 'data', chunk('## Tea\n\nHere is **how**:\n\n1. Boil `water`\n\n2. Add tea\n\n<img src=x onerror="window.__xss=1">\n\n[x](javascript:alert(1)) [ok](https://example.com)\n\n'));
      out(id, 'data', chunk('| Type | Minutes |\n|---|---|\n| Green | 2 |\n\n```\na < b\n```'));
      out(id, 'done', '');
    }
  };
}

(async () => {
  const browser = await chromium.launch();
  const page = await browser.newPage({ viewport: { width: 360, height: 640 }, deviceScaleFactor: 2 });
  const errors = [];
  page.setDefaultTimeout(5000);
  page.on('pageerror', e => errors.push(e.message));
  page.on('dialog', d => d.accept());
  await page.addInitScript(fakePhone);
  await page.goto('file://' + path.resolve(__dirname, '../app/src/main/assets/index.html'));
  const shot = n => shots && page.screenshot({ path: path.join(shots, n + '.png') });
  const mode = m => page.evaluate(x => { __st.mode = x; }, m);
  const say = async t => { await page.fill('#input', t); await page.click('#send'); };

  await shot('1-setup');
  await page.fill('#key', 'bad'); await page.click('#savekey');
  await page.waitForFunction(() => /did not accept/.test(document.querySelector('#keyerr').textContent));
  await page.fill('#key', 'good'); await page.click('#savekey');
  await page.waitForSelector('#setup', { state: 'hidden' });
  await shot('2-home');

  await say('How do I make tea?');
  await page.waitForSelector('.tools');
  assert.equal(await page.locator('.ai li').count(), 2);
  assert.equal(await page.locator('.ai ol').count(), 1);
  assert.equal(await page.locator('.ai td').count(), 2);
  assert.equal(await page.locator('.ai a').count(), 1, 'only https links become links');
  assert.equal(await page.locator('.ai img').count(), 0);
  assert.equal(await page.evaluate(() => window.__xss), undefined);
  assert.match(await page.evaluate(() => __st.calls.pop().p), /gemini-3\.8-flash:stream/);
  await shot('3-answer');
  await page.click('text=Copy');
  assert.match(await page.evaluate(() => __st.copied), /## Tea/);

  await mode('fallback'); await say('again');
  await page.waitForFunction(() => document.querySelectorAll('.tools').length === 2);
  assert.match(await page.evaluate(() => __st.calls.pop().p), /gemini-3\.6-flash:/, 'moves to the next model');

  await mode('limit'); await say('more');
  await page.waitForSelector('text=reached the free limit');
  await mode('offline'); await page.click('button:text-is("Try again")');
  await page.waitForSelector('text=No connection');
  await mode('ok'); await page.click('button:text-is("Try again")');
  await page.waitForFunction(() => document.querySelectorAll('.tools').length === 3 && !document.querySelector('.err:not(#keyerr)'));

  await mode('hang'); await say('long one');
  await page.waitForSelector('text=Partial answer');
  await page.click('[aria-label=Stop]');
  await page.waitForSelector('[aria-label=Send]');
  assert.ok(await page.evaluate(() => __st.cancelled));

  await mode('ok');
  const png = Buffer.from(await page.screenshot());
  await page.setInputFiles('#file', { name: 'a.png', mimeType: 'image/png', buffer: png });
  await page.waitForSelector('#preview', { state: 'visible' });
  await say('What is this?');
  await page.waitForFunction(() => /inlineData/.test(__st.calls[__st.calls.length - 1].body));

  await page.click('#menu'); await shot('4-chats');
  assert.equal(await page.evaluate(() => onBack()), true);
  assert.equal(await page.evaluate(() => JSON.parse(__st.file).chats.length), 1);
  await page.click('#menu'); await page.click('#settings');
  await page.evaluate(() => setDark(true)); await shot('5-settings-dark');
  await page.click('#wipe');
  await page.waitForSelector('.empty');
  assert.equal(await page.evaluate(() => JSON.parse(__st.file).chats.length), 0);
  assert.equal(await page.evaluate(() => onBack()), false);
  assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth));
  assert.deepEqual(errors, []);
  await browser.close();
  console.log('All UI checks passed');
})().catch(e => { console.error(e); process.exit(1); });
