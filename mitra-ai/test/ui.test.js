// Runs the chat screen in Chromium with a pretend phone and a pretend Gemini.
// Usage: node test/ui.test.js [folder for screenshots]
const { chromium } = require('playwright');
const assert = require('assert');
const path = require('path');
const shots = process.argv[2];

function fakePhone() {
  const st = window.__st = { key: '', file: '', calls: [], actions: [], mode: 'ok', copied: '' };
  const out = (id, t, d) => setTimeout(() => window.onNet(id, t, d), 5);
  const chunk = t => JSON.stringify({ candidates: [{ content: { parts: [{ text: t }] } }] });
  const err = (s, m) => JSON.stringify({ status: s, body: JSON.stringify({ error: { message: m } }) });
  window.Native = {
    isDark: () => !!window.__dark, hasKey: () => !!st.key, setKey: k => { st.key = k; },
    load: () => st.file, save: j => { st.file = j; return true; },
    copy: t => { st.copied = t; }, share() {}, open() {}, cancel(id) { st.cancelled = id; },
    listen: l => { st.listening = (st.listening || 0) + 1; st.lang = l; }, speak: (t, l) => { st.spoken = [t, l]; }, stopVoice() {},
    reminders: () => '[{"id":7,"at":1798300000000,"text":"Pay rent"}]', cancelReminder() {}, openMain() {}, close() { st.closed = 1; },
    find: (kind, n) => JSON.stringify({ contact: { 'रमेश': ['Ramesh Patil'], Amit: ['Amit Joshi', 'Amit Shah'] }, app: { WhatsApp: ['WhatsApp'] } }[kind][n] || []),
    action(id, n, a) { st.actions.push([n, JSON.parse(a)]); setTimeout(() => window.onAction(id, '{"ok":true}'), 5); },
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
      if (st.mode === 'tool') {
        const last = JSON.parse(body).contents.pop().parts[0];
        if (last.functionResponse) { out(id, 'data', chunk(last.functionResponse.response.ok ? 'All set.' : 'Okay, I left it.')); return out(id, 'done', ''); }
        out(id, 'data', JSON.stringify({ candidates: [{ content: { parts: [{ functionCall: st.call, thoughtSignature: 'SIG' }] }, finishReason: 'STOP' }] }));
        return out(id, 'done', '');
      }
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

  await page.waitForSelector('[aria-label=Send]');

  // Phone actions: nothing happens until the person says yes.
  const count = () => page.evaluate(() => __st.actions.length);
  const call = (name, args) => page.evaluate(c => { __st.call = c; }, { name, args });
  await mode('tool');
  await call('send_message', { app: 'whatsapp', to: 'Rahul', text: 'I am <b>late</b>' });
  await say('tell Rahul');
  await page.waitForSelector('.card');
  assert.match(await page.textContent('.card'), /WhatsApp message to Rahul:\n"I am <b>late<\/b>"/);
  assert.equal(await count(), 0);
  await shot('6-confirm');
  await page.click('.card >> text=Cancel');
  await page.waitForSelector('text=Okay, I left it.');
  assert.equal(await count(), 0, 'cancel must not act');
  await say('tell Rahul again'); await page.click('.card .yes');
  await page.waitForSelector('text=All set.');
  assert.deepEqual(await page.evaluate(() => __st.actions[0][0]), 'send_message');
  assert.match(await page.evaluate(() => __st.calls[__st.calls.length - 1].body), /"thoughtSignature":"SIG"/);
  await call('torch', { on: true }); await say('torch on');
  await page.waitForSelector('text=Turn the torch on'); assert.equal(await count(), 2, 'torch needs no question');
  await page.waitForSelector('[aria-label=Send]');

  // Stopping while a question is open cancels it.
  await call('call', { to: 'Mum' }); await say('call mum'); await page.waitForSelector('.card');
  await page.click('[aria-label=Stop]'); await page.waitForSelector('.card', { state: 'detached' });
  assert.equal(await count(), 2);

  // Voice: listen, confirm by speech, speak the answer, listen again.
  const heard = t => page.evaluate(x => onVoice('final', x), t);
  await call('cancel_reminder', { id: 7, text: 'something else' });
  await page.click('#mic'); assert.equal(await page.isVisible('#composer'), false);
  await heard('delete my reminder'); await page.waitForSelector('.card');
  assert.match(await page.textContent('.card'), /Pay rent/, 'shows the real reminder');
  await page.evaluate(() => onVoice('spoken', ''));
  await heard('I know'); assert.equal(await count(), 2, '"I know" is neither yes nor no');
  await heard('हो');
  await page.waitForFunction(() => __st.spoken[0] === 'All set.');
  assert.equal(await count(), 3);
  const before = await page.evaluate(() => __st.listening);
  await page.evaluate(() => onVoice('spoken', ''));
  assert.equal(await page.evaluate(() => __st.listening), before + 1);
  await shot('7-voice');
  await page.evaluate(() => onVoice('none', '')); assert.equal(await page.isVisible('#composer'), true);

  // No internet: simple commands still work, after the same question.
  await mode('offline'); await say('wake me at 6:30 pm'); await page.click('.card .yes');
  await page.waitForFunction(() => __st.actions.length === 4);
  assert.deepEqual(await page.evaluate(() => __st.actions[3]), ['set_alarm', { hour: 18, minute: 30 }]);
  await page.waitForSelector('[aria-label=Send]');

  // Commands the phone understands itself never reach Gemini, and show the real contact name.
  await mode('ok');
  const asked = await page.evaluate(() => __st.calls.length), idle = () => page.waitForSelector('[aria-label=Send]');
  await say('रमेशला फोन लाव'); await page.waitForSelector('.card');
  assert.equal(await page.textContent('.card p'), 'Ramesh Patil ला फोन लावू?');
  await shot('9-marathi');
  await page.click('.card .yes'); await page.waitForSelector('text=झालं.');
  assert.deepEqual(await page.evaluate(() => __st.actions.pop()), ['call', { to: 'Ramesh Patil' }]);
  await say('call Amit'); await page.waitForSelector('text=Amit Joshi, Amit Shah?'); await idle();
  await say('what is 25 times 4'); await page.waitForSelector('text=25 × 4 = 100'); await idle();
  assert.equal(await page.evaluate(() => __st.calls.length), asked);
  await page.click('#mic'); await page.evaluate(() => onVoice('final', 'सुबह सात बजे का अलार्म लगाओ')); await page.waitForSelector('.card');
  assert.deepEqual(await page.evaluate(() => __st.spoken), ['7:00 AM का अलार्म लगाऊँ?', 'hi-IN']);
  await page.evaluate(() => { onVoice('spoken', ''); onVoice('final', 'नहीं'); });
  await page.evaluate(() => onVoice('none', '')); await idle();
  await say('call me Pratik'); await page.waitForFunction(n => __st.calls.length === n + 1, asked); await idle();
  await say('start a business'); await page.waitForFunction(n => __st.calls.length === n + 2, asked); await idle();

  // A chat saved by the pop-up is kept and shown; a backup is restored without duplicates.
  await page.evaluate(() => { const d = JSON.parse(__st.file); d.chats.unshift({ id: 'pop', title: 'From pop-up', messages: [] }); __st.file = JSON.stringify(d); onShow(); });
  await mode('ok'); await say('one more'); await page.waitForSelector('[aria-label=Send]');
  await page.evaluate(() => { onImport(__st.file); onImport('junk'); onImport('{"chats":[{"id":"old","title":"Old","messages":[{"role":"user","text":"hi"}]}]}'); });
  assert.deepEqual(await page.evaluate(() => JSON.parse(__st.file).chats.map(c => c.id).slice(1).sort()), ['old', 'pop']);

  await page.click('#menu'); await shot('4-chats');
  assert.equal(await page.evaluate(() => onBack()), true);
  assert.equal(await page.evaluate(() => JSON.parse(__st.file).chats.length), 3);
  await page.click('#menu'); await page.click('#settings');
  await page.evaluate(() => setDark(true)); await shot('5-settings-dark');
  assert.match(await page.textContent('#reminders'), /Pay rent/);
  await page.click('#wipe');
  await page.waitForSelector('.empty');
  assert.equal(await page.evaluate(() => JSON.parse(__st.file).chats.length), 0);
  assert.equal(await page.evaluate(() => onBack()), false);
  assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth));

  // The pop-up starts listening straight away, and a tap outside closes it.
  const pop = await browser.newPage({ viewport: { width: 360, height: 640 }, deviceScaleFactor: 2 });
  pop.on('pageerror', e => errors.push(e.message));
  await pop.addInitScript(fakePhone);
  await pop.addInitScript(() => { __st.key = 'k'; __st.file = '{"chats":[],"models":["gemini-3.8-flash"]}'; });
  await pop.goto('file://' + path.resolve(__dirname, '../app/src/main/assets/index.html') + '#assist');
  assert.equal(await pop.evaluate(() => __st.listening), 1);
  await pop.evaluate(() => onVoice('final', 'tea')); await pop.waitForSelector('.tools');
  if (shots) await pop.screenshot({ path: path.join(shots, '8-popup.png') });
  await pop.mouse.click(180, 40); assert.equal(await pop.evaluate(() => __st.closed), 1);
  assert.deepEqual(errors, []);
  await browser.close();
  console.log('All UI checks passed');
})().catch(e => { console.error(e); process.exit(1); });
