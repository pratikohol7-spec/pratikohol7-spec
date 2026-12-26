/* Written in older JavaScript (ES5) on purpose, so it also runs on old Android WebViews. */
(function () {
  'use strict';
  var N = window.Native;
  var SYSTEM = 'You are Mitra AI, a friendly and clear assistant in a phone app. ' +
    'Reply in the language the user writes in. Keep answers short unless asked for detail. ' +
    'Use simple Markdown. Say so when you are not sure.';
  var IDEAS = ['Explain a topic in simple words', 'Help me write a message', 'Translate something for me', 'Give me ideas for today'];
  var HISTORY = 20; // messages sent with each request

  function $(id) { return document.getElementById(id); }
  var data = { chats: [], model: '', models: [] };
  try { data = JSON.parse(N.load()) || data; } catch (e) { /* first run */ }
  var chat = null, photo = null, busy = null, nextId = 1, handlers = {};

  // ---------- Network ----------
  window.onNet = function (id, type, payload) {
    var h = handlers[id];
    if (!h) return; // cancelled
    if (type !== 'data') delete handlers[id];
    h(type, payload);
  };
  function request(path, body, handler) {
    var id = nextId++;
    handlers[id] = handler;
    N.request(id, path, body ? JSON.stringify(body) : '');
    return id;
  }

  function fetchModels(cb) {
    var text = '';
    request('models?pageSize=1000', null, function (type, payload) {
      if (type === 'data') { text += payload; return; }
      if (type === 'error') { cb(explain(payload)); return; }
      var list = [];
      try {
        JSON.parse(text).models.forEach(function (m) {
          var name = m.name.replace('models/', '');
          if ((m.supportedGenerationMethods || []).indexOf('generateContent') < 0) return;
          if (/image|tts|audio|live|embed|robotics|computer|transcribe|veo|lyria/.test(name)) return;
          list.push(name);
        });
      } catch (e) { cb('Google sent a reply the app could not read. Try again.'); return; }
      if (!list.length) { cb('This key has no chat models available.'); return; }
      data.models = list;
      save();
      cb(null);
    });
  }

  // Newest stable Flash first, then previews, then Flash-Lite as a fallback.
  function score(name) {
    var m = /^gemini-(\d+(?:\.\d+)?)-flash/.exec(name);
    if (!m) return -1;
    return parseFloat(m[1]) + (/lite/.test(name) ? 0 : 1000) + (/preview|exp/.test(name) ? 0 : 500);
  }
  function candidates() {
    var auto = data.models.filter(function (n) { return score(n) >= 0; })
      .sort(function (a, b) { return score(b) - score(a); });
    if (data.model) return [data.model];
    // A mix: the best few, plus the best Lite model, which usually has a larger free limit.
    var picks = auto.slice(0, 3);
    auto.some(function (n) { if (/lite/.test(n)) { if (picks.indexOf(n) < 0) picks.push(n); return true; } return false; });
    return picks.length ? picks : data.models.slice(0, 1);
  }

  function explain(payload) {
    var status = 0, msg = '';
    try {
      var e = JSON.parse(payload);
      status = e.status;
      msg = JSON.parse(e.body).error.message || '';
    } catch (x) { /* no readable detail */ }
    if (status === 0) return 'No connection. Check your internet and try again.';
    if (/api key/i.test(msg) || status === 401) return 'Google did not accept this API key. Check it, or create a new one.';
    if (status === 429) return 'You have reached the free limit for now. Wait a minute and try again. If it keeps happening, the daily limit is used up until tomorrow.';
    if (status === 403) return 'Google refused this key. ' + msg;
    if (status >= 500) return 'The AI service is busy. Try again in a moment.';
    return 'The request failed (' + status + '). ' + msg;
  }

  // ---------- Markdown (text is escaped first, so replies can never add HTML) ----------
  function esc(s) {
    return s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
  }
  function inline(s) {
    return esc(s).split(/(`[^`]+`)/).map(function (part) {
      if (/^`[^`]+`$/.test(part)) return '<code>' + part.slice(1, -1) + '</code>';
      return part
        .replace(/\*\*(.+?)\*\*/g, '<b>$1</b>')
        .replace(/(^|[^*\w])\*([^*\s][^*]*?)\*(?!\w)/g, '$1<i>$2</i>')
        .replace(/\[([^\]]+)\]\((https?:\/\/[^\s)]+)\)/g, '<a href="$2">$1</a>');
    }).join('');
  }
  function cells(line) {
    return line.trim().replace(/^\||\|$/g, '').split('|').map(function (c) { return inline(c.trim()); });
  }
  function markdown(src) {
    var lines = src.replace(/\r/g, '').split('\n'), out = [], para = [], list = null, i, m;
    function flush() {
      if (para.length) { out.push('<p>' + para.map(inline).join('<br>') + '</p>'); para = []; }
      if (list) { out.push('</' + list + '>'); list = null; }
    }
    for (i = 0; i < lines.length; i++) {
      var line = lines[i];
      if (/^\s*```/.test(line)) {
        flush();
        var code = [];
        while (++i < lines.length && !/^\s*```/.test(lines[i])) code.push(lines[i]);
        out.push('<pre><code>' + esc(code.join('\n')) + '</code></pre>');
      } else if (/^\s*\|.*\|\s*$/.test(line) && /^\s*\|?[\s:|-]*-[\s:|-]*$/.test(lines[i + 1] || '')) {
        flush();
        var t = '<div class="scroll"><table><tr><th>' + cells(line).join('</th><th>') + '</th></tr>';
        i++;
        while (i + 1 < lines.length && /^\s*\|.*\|\s*$/.test(lines[i + 1])) t += '<tr><td>' + cells(lines[++i]).join('</td><td>') + '</td></tr>';
        out.push(t + '</table></div>');
      } else if ((m = /^#{1,6}\s+(.*)/.exec(line))) {
        flush();
        out.push('<h3>' + inline(m[1]) + '</h3>');
      } else if ((m = /^\s*(?:[-*+]|(\d+)[.)])\s+(.*)/.exec(line))) {
        var tag = m[1] ? 'ol' : 'ul';
        if (list !== tag) { flush(); list = tag; out.push(m[1] ? '<ol start="' + m[1] + '">' : '<ul>'); }
        out.push('<li>' + inline(m[2]) + '</li>');
      } else if (/^\s*$/.test(line)) {
        // Keep a list open across blank lines when it carries on.
        if (!(list && /^\s*([-*+]|\d+[.)])\s/.test(lines[i + 1] || ''))) flush();
      } else {
        if (list) flush();
        para.push(line);
      }
    }
    flush();
    return out.join('');
  }

  // ---------- Screen ----------
  function save() {
    if (!N.save(JSON.stringify(data))) window.alert('Could not save. Your phone may be out of storage.');
  }
  function button(label, fn, cls) {
    var b = document.createElement('button');
    b.textContent = label;
    if (cls) b.className = cls;
    b.onclick = fn;
    return b;
  }
  function nearEnd() { var l = $('log'); return l.scrollHeight - l.scrollTop - l.clientHeight < 80; }
  function toEnd() { $('log').scrollTop = $('log').scrollHeight; }

  function messageNode(msg, last) {
    var d = document.createElement('div');
    if (msg.role === 'user') {
      d.className = 'user';
      if (msg.image) {
        var img = document.createElement('img');
        img.src = 'data:image/jpeg;base64,' + msg.image;
        img.alt = 'Your photo';
        img.onload = function () { if (nearEnd()) toEnd(); };
        d.appendChild(img);
      }
      if (msg.text) {
        var s = document.createElement('span');
        s.className = 'text';
        s.textContent = msg.text;
        d.appendChild(s);
      }
      return d;
    }
    d.className = 'ai';
    var body = document.createElement('div');
    body.innerHTML = markdown(msg.text);
    d.appendChild(body);
    if (msg.error) {
      var p = document.createElement('p');
      p.className = 'err';
      p.textContent = msg.error;
      d.appendChild(p);
    }
    var tools = document.createElement('div');
    tools.className = 'tools';
    if (msg.text) {
      tools.appendChild(button('Copy', function () { N.copy(msg.text); }));
      tools.appendChild(button('Share', function () { N.share(msg.text); }));
    }
    if (last) tools.appendChild(button('Try again', function () { if (!busy) { chat.messages.pop(); ask(); } }));
    d.appendChild(tools);
    return d;
  }

  function render() {
    var log = $('log');
    log.innerHTML = '';
    $('title').textContent = chat ? chat.title : 'Mitra AI';
    if (!chat) {
      var e = document.createElement('div'), h = document.createElement('h2');
      e.className = 'empty';
      h.textContent = 'What do you want to know?';
      e.appendChild(h);
      IDEAS.forEach(function (idea) {
        e.appendChild(button(idea, function () { $('input').value = idea + ': '; grow(); $('input').focus(); }, 'idea'));
      });
      log.appendChild(e);
      return;
    }
    chat.messages.forEach(function (m, i) { log.appendChild(messageNode(m, i === chat.messages.length - 1)); });
    toEnd();
  }

  function setBusy(b) {
    busy = b;
    $('send').setAttribute('aria-label', b ? 'Stop' : 'Send');
    $('sendpath').setAttribute('d', b ? 'M7 7h10v10H7z' : 'M12 19V5M6 11l6-6 6 6');
  }

  // ---------- Asking ----------
  function ask() {
    var mine = chat, models = candidates(), text = '', timer = null, finish = '';
    render();
    var live = document.createElement('div');
    live.className = 'ai wait';
    live.textContent = 'Thinking…';
    $('log').appendChild(live);
    toEnd();

    function paint() {
      timer = null;
      var stick = nearEnd();
      live.className = 'ai';
      live.innerHTML = markdown(text);
      if (stick) toEnd();
    }
    function end(error) {
      if (timer) clearTimeout(timer);
      setBusy(null);
      if (!text && !error) error = 'No answer came back. Try asking in a different way.';
      mine.messages.push({ role: 'model', text: text, error: error || undefined });
      save();
      if (chat === mine) render();
    }
    var body = {
      systemInstruction: { parts: [{ text: SYSTEM }] },
      contents: mine.messages.filter(function (m) { return m.text || m.image; }).slice(-HISTORY).map(function (m) {
        var parts = [];
        if (m.image) parts.push({ inlineData: { mimeType: 'image/jpeg', data: m.image } });
        if (m.text) parts.push({ text: m.text });
        return { role: m.role, parts: parts };
      })
    };
    while (body.contents.length && body.contents[0].role !== 'user') body.contents.shift();

    function attempt(i, firstError) {
      var id = request('models/' + models[i] + ':streamGenerateContent?alt=sse', body, function (type, payload) {
        if (type === 'data') {
          var c;
          try { c = JSON.parse(payload); } catch (e) { return; }
          if (c.promptFeedback && c.promptFeedback.blockReason) finish = 'SAFETY';
          var cand = (c.candidates || [])[0] || {};
          if (cand.finishReason) finish = cand.finishReason;
          ((cand.content || {}).parts || []).forEach(function (p) { if (p.text && !p.thought) text += p.text; });
          if (text && !timer) timer = setTimeout(paint, 80);
        } else if (type === 'error') {
          var status = 0;
          try { status = JSON.parse(payload).status; } catch (e2) { /* treat as offline */ }
          var error = firstError || explain(payload);
          // Busy, out of free messages, or retired: quietly try the next model.
          if (!text && (status === 429 || status === 404 || status >= 500) && i + 1 < models.length) attempt(i + 1, error);
          else end(text ? 'The answer was cut off. Check your internet and try again.' : error);
        } else if (finish === 'MAX_TOKENS') end('The answer was too long and got cut off.');
        else if (finish && finish !== 'STOP') end('Google stopped this answer because of its content rules.');
        else end();
      });
      setBusy({ stop: function () { delete handlers[id]; N.cancel(id); end(text ? null : 'Stopped.'); } });
    }
    attempt(0, null);
  }

  function submit() {
    if (busy) { busy.stop(); return; }
    var text = $('input').value.trim();
    if (!text && !photo) return;
    if (!chat) {
      chat = { title: (text || 'Photo').slice(0, 60), messages: [] };
      data.chats.unshift(chat);
    } else {
      data.chats.splice(data.chats.indexOf(chat), 1);
      data.chats.unshift(chat);
    }
    chat.messages.push({ role: 'user', text: text, image: photo || undefined });
    $('input').value = '';
    setPhoto(null);
    grow();
    save();
    ask();
  }

  function grow() {
    var t = $('input');
    t.style.height = '48px';
    t.style.height = Math.min(140, Math.max(48, t.scrollHeight + 2)) + 'px';
  }

  function setPhoto(b64) {
    photo = b64;
    $('preview').hidden = !b64;
    if (b64) $('thumb').src = 'data:image/jpeg;base64,' + b64;
  }

  // ---------- Panels ----------
  function openChat(c) { if (busy) busy.stop(); chat = c; closeDrawer(); render(); }
  function closeDrawer() { $('drawer').hidden = $('shade').hidden = true; }
  function openDrawer() {
    var box = $('chats');
    box.innerHTML = '';
    if (!data.chats.length) {
      var p = document.createElement('p');
      p.className = 'note';
      p.style.padding = '0 16px';
      p.textContent = 'Your chats will appear here.';
      box.appendChild(p);
    }
    data.chats.forEach(function (c) {
      var row = document.createElement('div');
      row.className = 'chat' + (c === chat ? ' on' : '');
      row.appendChild(button(c.title, function () { openChat(c); }, 'open'));
      var del = button('×', function () {
        if (!window.confirm('Delete "' + c.title + '"?')) return;
        if (c === chat) { if (busy) busy.stop(); chat = null; render(); }
        data.chats.splice(data.chats.indexOf(c), 1);
        save();
        openDrawer();
      }, 'icon');
      del.style.lineHeight = '24px';
      del.setAttribute('aria-label', 'Delete ' + c.title);
      row.appendChild(del);
      box.appendChild(row);
    });
    $('drawer').hidden = $('shade').hidden = false;
  }
  function openSetup() {
    $('key').value = '';
    $('keyerr').textContent = '';
    $('cancelkey').hidden = !ready();
    $('setup').hidden = false;
  }
  function openPrefs() {
    var sel = $('model');
    sel.innerHTML = '';
    [''].concat(data.models).forEach(function (n) {
      var o = document.createElement('option');
      o.value = n;
      o.textContent = n || 'Automatic';
      sel.appendChild(o);
    });
    sel.value = data.model;
    closeDrawer();
    $('prefs').hidden = false;
  }
  function ready() { return N.hasKey() && data.models.length > 0; }

  $('menu').onclick = openDrawer;
  $('shade').onclick = closeDrawer;
  $('new').onclick = function () { openChat(null); };
  $('send').onclick = submit;
  $('mic').onclick = function () { N.listen(); };
  $('input').oninput = grow;
  $('settings').onclick = openPrefs;
  $('closeprefs').onclick = function () { $('prefs').hidden = true; };
  $('model').onchange = function () { data.model = this.value; save(); };
  $('changekey').onclick = function () { $('prefs').hidden = true; openSetup(); };
  $('wipe').onclick = function () {
    if (!window.confirm('Delete all chats? This cannot be undone.')) return;
    if (busy) busy.stop();
    data.chats = [];
    chat = null;
    save();
    render();
    $('prefs').hidden = true;
  };
  $('getkey').onclick = function () { N.open('https://aistudio.google.com/app/apikey'); };
  $('cancelkey').onclick = function () { $('setup').hidden = true; };
  $('savekey').onclick = function () {
    var b = this, key = $('key').value.trim();
    if (!key) { $('keyerr').textContent = 'Paste your key first.'; return; }
    b.disabled = true;
    b.textContent = 'Checking…';
    $('keyerr').textContent = '';
    N.setKey(key);
    fetchModels(function (error) {
      b.disabled = false;
      b.textContent = 'Connect';
      if (error) { $('keyerr').textContent = error; $('cancelkey').hidden = true; return; }
      if (data.models.indexOf(data.model) < 0) data.model = '';
      save();
      $('setup').hidden = true;
    });
  };
  $('photo').onclick = function () { $('file').click(); };
  $('unpin').onclick = function () { setPhoto(null); };
  $('file').onchange = function () {
    var f = this.files[0];
    this.value = '';
    if (!f) return;
    var url = URL.createObjectURL(f), img = new Image();
    img.onload = function () {
      // Shrink photos so they send quickly and don't fill the phone.
      var k = Math.min(1, 1024 / Math.max(img.width, img.height)), c = document.createElement('canvas');
      c.width = Math.max(1, Math.round(img.width * k));
      c.height = Math.max(1, Math.round(img.height * k));
      var g = c.getContext('2d');
      g.fillStyle = '#fff';
      g.fillRect(0, 0, c.width, c.height);
      g.drawImage(img, 0, 0, c.width, c.height);
      URL.revokeObjectURL(url);
      setPhoto(c.toDataURL('image/jpeg', 0.8).split(',')[1]);
    };
    img.onerror = function () { URL.revokeObjectURL(url); window.alert('This photo could not be opened.'); };
    img.src = url;
  };

  window.onSpeech = function (s) { var t = $('input'); t.value = (t.value ? t.value + ' ' : '') + s; grow(); };
  window.setDark = function (on) { document.body.className = on ? 'dark' : ''; };
  window.onBack = function () {
    if (!$('prefs').hidden) { $('prefs').hidden = true; return true; }
    if (!$('setup').hidden && ready()) { $('setup').hidden = true; return true; }
    if (!$('drawer').hidden) { closeDrawer(); return true; }
    if ($('setup').hidden && chat) { openChat(null); return true; }
    return false;
  };

  window.setDark(N.isDark());
  render();
  if (!ready()) openSetup();
  else fetchModels(function () { /* refresh quietly; keep the old list if offline */ });
})();
