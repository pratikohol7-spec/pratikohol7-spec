/* Understands simple commands on the phone itself, without internet, using the words in words.js.
 * It looks for an action word, then a time, number or name around it, so the word order does not matter.
 * Older JavaScript (ES5) on purpose, like app.js. */
window.MitraCommands = (function () {
  'use strict';
  var WORDS = window.MitraWords, packs = {};
  // Nouns are matched whole when short, because many longer words start with them.
  var NOUNS = { alarm: 1, timer: 1, call: 1, msg: 1, wa: 1, vol: 1, bat: 1, song: 1, time: 1, date: 1, coin: 1, dice: 1, wifi: 1, bt: 1, data: 1, torch: 1 };
  var KEYS = 'alarm wake timer remind call msg wa send open torch vol bat play song time date coin dice next pause resume on off up down full mute wifi bt data after neg q that quote plus minus times over eq sec min hour day today tom dat am noon eve night clock point'.split(' ');
  var SCRIPTS = [
    [/[\u0900-\u097F]/, ['hi', 'mr', 'ne']], [/[\u0980-\u09FF]/, ['bn', 'as']], [/[\u0A00-\u0A7F]/, ['pa']],
    [/[\u0A80-\u0AFF]/, ['gu']], [/[\u0B00-\u0B7F]/, ['or']], [/[\u0B80-\u0BFF]/, ['ta']], [/[\u0C00-\u0C7F]/, ['te']],
    [/[\u0C80-\u0CFF]/, ['kn']], [/[\u0D00-\u0D7F]/, ['ml']], [/[\u0600-\u06FF]/, ['ur']]
  ];

  // ---------- Words ----------
  /** The same word can be typed in several ways. This makes them equal. */
  function norm(s) {
    s = s.toLowerCase();
    if (s.normalize) s = s.normalize('NFC');
    return s
      .replace(/\u0D28\u0D4D\u200D/g, '\u0D7B').replace(/\u0D23\u0D4D\u200D/g, '\u0D7A').replace(/\u0D30\u0D4D\u200D/g, '\u0D7C')
      .replace(/\u0D32\u0D4D\u200D/g, '\u0D7D').replace(/\u0D33\u0D4D\u200D/g, '\u0D7E')
      .replace(/[\u200B-\u200F\uFEFF\u093C\u09BC\u0A3C\u0ABC\u0B3C\u064B-\u0652]/g, '')
      .replace(/[\u0958-\u095F]/g, function (c) { return 'कखगजडढफय'.charAt(c.charCodeAt(0) - 0x958); })
      .replace(/\u09DC/g, '\u09A1').replace(/\u09DD/g, '\u09A2').replace(/\u09DF/g, '\u09AF')
      .replace(/\u0901/g, '\u0902').replace(/\u0972/g, '\u0905\u0945')
      .replace(/ي/g, 'ی').replace(/ك/g, 'ک').replace(/[’‘ʼ]/g, "'")
      .replace(/[०-९০-৯੦-੯૦-૯୦-୯௦-௯౦-౯೦-೯൦-൯]/g, function (c) { return (c.charCodeAt(0) & 0x7F) - 0x66; })
      .replace(/[۰-۹]/g, function (c) { return c.charCodeAt(0) - 0x6F0; });
  }
  function split(text) {
    return text.replace(/(\d),(?=\d)/g, '$1').replace(/\b([ap])\.\s?m\b\.?/gi, ' $1m ')
      .replace(/([\d०-९])\s*([-+*\/×÷])\s*(?=[\d०-९])/g, '$1 $2 ')
      .replace(/([^\s\d०-९.:])([\d०-९])/g, '$1 $2').replace(/([\d०-९])([^\s\d०-९.:])/g, '$1 $2')
      .replace(/(\S)(?=മണി|மணி)/g, '$1 ')
      .replace(/([^\d०-९])[.:]|[.:](?![\d०-९])/g, '$1 ').replace(/[,!?;"“”।()=%؟،۔]/g, ' ')
      .replace(/([^\s\d])-(?=\S)/g, '$1 ')
      .split(/\s+/).filter(Boolean);
  }
  function list(s) { return s ? s.split('|').map(function (w) { return norm(w).split(' '); }) : []; }
  function set(s) { var o = {}; (s || '').split('|').forEach(function (w) { o[norm(w)] = 1; }); return o; }
  function numbers(w, into, type) {
    if (!w) return;
    w.split(', ').forEach(function (x) {
      var at = x.indexOf(' ');
      x.slice(at + 1).split('|').forEach(function (n) { into[norm(n)] = { type: type, v: +x.slice(0, at) }; });
    });
  }
  function pack(id) {
    if (packs[id]) return packs[id];
    var w = WORDS[id], p = packs[id] = { id: id, w: w, drop: set(w.drop), nums: {}, suf: w.suf ? w.suf.split('|').map(norm) : [], nsuf: w.nsuf ? w.nsuf.split('|').map(norm) : [] };
    KEYS.forEach(function (k) {
      p[k] = list(w[k]);
      // People mix English words such as "alarm" and "WhatsApp" into every language.
      p[k + 'En'] = id !== 'en' && NOUNS[k] ? list(WORDS.en[k]) : [];
    });
    SCRIPTS.forEach(function (s) {
      if (s[1].length < 2 || s[1].indexOf(id) < 0) return;
      p.near = {};
      s[1].forEach(function (other) {
        if (other !== id) WORDS[other].q.split('|').forEach(function (q) { if (q.length > 2 && !p.drop[norm(q)]) p.near[norm(q)] = 1; });
      });
    });
    numbers(w.small, p.nums, 'n'); numbers(w.half, p.nums, 'n'); numbers(w.add, p.nums, 'a'); numbers(w.scale, p.nums, 's');
    w.hundred.split('|').forEach(function (h) { p.nums[norm(h)] = { type: 'h', v: 100 }; });
    return p;
  }

  function same(word, key, exact, noun) {
    return word === key || (!exact && key.length >= (noun ? 4 : 3) && word.lastIndexOf(key, 0) === 0);
  }
  function at(p, name, t, i) {
    var both = [p[name], p[name + 'En']], best = 0;
    both.forEach(function (keys, english) {
      keys.forEach(function (k) {
        if (k.length <= best || i + k.length > t.length) return;
        for (var j = 0; j < k.length; j++) {
          if (!same(t[i + j].n, k[j], p.id === 'en' || name === 'q' || english || j < k.length - 1, NOUNS[name])) return;
        }
        best = k.length;
      });
    });
    return best;
  }
  function find(p, name, t) {
    for (var i = 0; i < t.length; i++) { var n = at(p, name, t, i); if (n) return { i: i, n: n }; }
    return null;
  }

  // ---------- Numbers and times ----------
  function lookup(p, word) {
    if (/^\d+(\.\d+)?$/.test(word)) return { type: 'n', v: +word, digits: true };
    var x = p.nums[word] || (/\u0D41$/.test(word) && p.nums[word.slice(0, -1) + '\u0D4D']);
    if (x) return x;
    for (var i = 0; i < p.nsuf.length; i++) {
      var s = p.nsuf[i], stem = word.slice(0, -s.length);
      if (stem && word.slice(-s.length) === s && p.nums[stem] && p.nums[stem].type === 'n') return { type: 'n', v: p.nums[stem].v, clock: true };
    }
    return null;
  }
  /** In Hindi and Urdu "do" is both two and give, as in "laga do". */
  function giveNotTwo(p, t, i) {
    if (t[i].n !== 'दो' && t[i].n !== 'دو' || i === 0) return false;
    if (lookup(p, t[i - 1].n) || op(p, t, i - 1)) return false;
    var next = t[i + 1];
    return !next || !(lookup(p, next.n) || op(p, t, i + 1) || ['clock', 'sec', 'min', 'hour', 'day'].some(function (k) { return at(p, k, t, i + 1); }));
  }
  function number(p, t, i) {
    var total = 0, cur = null, add = 0, start = i, clock = false, digits = false;
    for (; i < t.length; i++) {
      var x = lookup(p, t[i].n);
      if (!x || giveNotTwo(p, t, i)) break;
      if (x.type === 'a') { if (cur !== null || add) break; add = x.v; if (!t[i + 1] || !lookup(p, t[i + 1].n)) cur = 1; continue; }
      if (x.type === 'h') cur = (cur === null ? 1 : cur + add) * 100;
      else if (x.type === 's') { total += (cur === null ? 1 : cur + add) * x.v; cur = null; }
      else {
        if (digits || (cur !== null && !(cur % 100 === 0 && cur && x.v < 100) && !(cur % 10 === 0 && cur % 100 >= 20 && x.v < 10 && x.v >= 1))) break;
        if (cur !== null && x.digits) break;
        cur = (cur || 0) + x.v;
        digits = x.digits;
        clock = x.clock;
      }
      if (x.type !== 'n') add = 0;
      if (clock) { i++; break; }
    }
    if (i === start || (cur === null && !total)) return null;
    return { v: total + (cur || 0) + add, next: i, clock: clock };
  }
  function use(t, from, to) { for (; from < to; from++) t[from].used = true; }

  /** Finds a clock time, a length of time and a day. Marks the words it used. */
  function when(p, t, wantLength) {
    var o = { part: null, day: null, clock: null, length: 0, bare: null }, i = 0, n, m;
    while (i < t.length) {
      if (t[i].used) { i++; continue; }
      if ((m = /^(\d{1,2})[:.](\d\d)$/.exec(t[i].n)) && !o.clock && +m[1] < 24 && +m[2] < 60 && !wantLength) {
        o.clock = [+m[1], +m[2]];
        t[i].used = true;
        n = at(p, 'clock', t, i + 1);
        use(t, i + 1, i + 1 + n);
        i += 1 + n;
        continue;
      }
      var x = number(p, t, i);
      if (x) {
        var j = x.next, unit = null;
        [['sec', 1], ['min', 60], ['hour', 3600], ['day', 86400]].some(function (u) {
          n = at(p, u[0], t, j);
          if (n) unit = u;
          return n;
        });
        var clock = t[j] && p.clock.some(function (k) { return k[0] === t[j].n; });
        var gap = unit ? j + n : j, after = at(p, 'after', t, gap) || (i && at(p, 'after', t, i - 1));
        if (/గంట/.test(t[i].n) && j === i + 1) { unit = ['hour', 3600]; n = 0; clock = false; } // "half an hour" as one Telugu word
        if (unit && clock && !wantLength && !after) unit = null; // "7 gante" is both seven o'clock and seven hours
        if (unit) {
          if (o.clock && unit[0] === 'min' && !after && !wantLength && x.v < 60) o.clock[1] = x.v;
          else o.length += x.v * unit[1];
          use(t, i, j + n);
          if (at(p, 'after', t, j + n)) use(t, j + n, j + n + at(p, 'after', t, j + n));
          else if (i && at(p, 'after', t, i - 1)) t[i - 1].used = true;
          i = j + n;
          continue;
        }
        if ((clock || x.clock) && x.v < 24 && !o.clock) {
          o.clock = [Math.floor(x.v), Math.round(x.v % 1 * 60)];
          use(t, i, j + (clock ? 1 : 0));
          i = j + (clock ? 1 : 0);
          continue;
        }
        var y = x.v % 1 === 0 && x.v < 24 && t[j] && number(p, t, j);
        if (y && y.v % 1 === 0 && y.v >= 10 && y.v < 60 && !wantLength && !o.clock) {
          o.clock = [x.v, y.v];
          n = at(p, 'clock', t, y.next);
          use(t, i, y.next + n);
          i = y.next + n;
          continue;
        }
        // "one" is often just "a", as in "ek alarm"
        if (!o.bare && !(x.v === 1 && p.drop[t[i].n])) { o.bare = x.v; use(t, i, j); }
        i = j;
        continue;
      }
      n = 0;
      ['dat', 'tom', 'today'].some(function (k, d) { n = at(p, k, t, i); if (n) o.day = 2 - d; return n; });
      if (!n || p.id === 'en') ['am', 'noon', 'eve', 'night'].some(function (k) { var c = at(p, k, t, i); if (c) { n = c; o.part = o.part || k; } return c; });
      use(t, i, i + n);
      i += n || 1;
    }
    return o;
  }
  /** The next moment that fits, or null. */
  function moment(o, now) {
    var d = new Date(now.getTime()), h, m;
    if (!o.clock && o.length) return new Date(now.getTime() + o.length * 1000);
    if (!o.clock) {
      if (o.bare === null || o.bare >= 24) return null;
      o.clock = [Math.floor(o.bare), Math.round(o.bare % 1 * 60)];
    }
    h = o.clock[0]; m = o.clock[1];
    if (o.part && h <= 12) {
      if (o.part === 'am') h = h % 12;
      else if (o.part === 'noon') h = h < 7 ? h + 12 : h;
      else if (o.part === 'eve') h = h % 12 + 12;
      else if (h === 12 || h < 5) { h = h % 12; if (o.day === 0) o.day = 1; }
      else h += 12;
    }
    d.setHours(h, m, 0, 0);
    if (o.day) d.setDate(d.getDate() + o.day);
    if (!o.part && h <= 12 && h > 0) {
      // No morning or evening was said: take whichever comes first, but not the middle of the night.
      var pm = new Date(d.getTime());
      pm.setHours(h % 12 + 12);
      if (o.day ? h < 6 : d <= now && pm > now) d = pm;
    }
    if (d <= now) {
      if (o.day !== null) return null;
      d.setDate(d.getDate() + 1);
    }
    return d;
  }

  // ---------- Sums ----------
  var SIGNS = { plus: '+', minus: '−', times: '×', over: '÷' };
  function op(p, t, i) {
    var s = t[i] && { '+': 'plus', '-': 'minus', '−': 'minus', '*': 'times', '×': 'times', '/': 'over', '÷': 'over' }[t[i].n], k;
    if (s) return { k: s, n: 1 };
    for (k in SIGNS) { var n = at(p, k, t, i); if (n) return { k: k, n: n }; }
    return null;
  }
  function sum(p, t) {
    var items = [], i = 0, x, n;
    while (i < t.length) {
      if ((x = op(p, t, i))) { items.push(x.k); i += x.n; } else if ((x = number(p, t, i))) { items.push(x.v); i = x.next; } else if ((n = at(p, 'eq', t, i))) i += n;
      else if (p.drop[t[i].n] || at(p, 'after', t, i)) i++;
      else return null;
    }
    if (items.length === 3 && typeof items[0] === 'number' && typeof items[1] === 'number') items = [items[0], items[2], items[1]];
    if (items.length === 3 && (items[0] === 'plus' || items[0] === 'times') && typeof items[1] === 'number') items = [items[1], items[0], items[2]];
    if (items.length < 3 || items.length % 2 === 0) return null;
    for (i = 0; i < items.length; i++) if ((typeof items[i] === 'number') !== (i % 2 === 0)) return null;
    var shown = items.map(function (v) { return SIGNS[v] || String(v); }).join(' ');
    for (i = 1; i < items.length;) {
      if (items[i] === 'times' || items[i] === 'over') {
        if (items[i] === 'over' && items[i + 1] === 0) return null;
        items.splice(i - 1, 3, items[i] === 'times' ? items[i - 1] * items[i + 1] : items[i - 1] / items[i + 1]);
      } else i += 2;
    }
    var total = items[0];
    for (i = 1; i < items.length; i += 2) total += (items[i] === 'plus' ? 1 : -1) * items[i + 1];
    return shown + ' = ' + String(+total.toPrecision(12));
  }

  // ---------- Names ----------
  function bare(p, raw) {
    var w = norm(raw);
    for (var i = 0; i < p.suf.length; i++) {
      var s = p.suf[i];
      if (w.length >= s.length + 2 && w.slice(-s.length) === s) {
        w = w.slice(0, -s.length);
        return /[\u0B80-\u0BFF]/.test(w) && /^[\u0BC1\u0BBF]/.test(s) ? w + '\u0BCD' : /^\u0D3F/.test(s) ? w + '\u0D4D' : /^\u0CBF/.test(s) ? w + '\u0CCD' : w;
      }
    }
    return raw;
  }
  function name(p, words) {
    var keep = words.filter(function (w) { return !w.used && !p.drop[w.n]; }).map(function (w) { return w.raw; });
    if (keep.length) keep[keep.length - 1] = bare(p, keep[keep.length - 1]);
    return keep;
  }
  function trim(p, words) {
    words = words.filter(function (w) { return !w.used; });
    while (words.length && p.drop[words[0].n]) words.shift();
    while (words.length && p.drop[words[words.length - 1].n]) words.pop();
    return words.map(function (w) { return w.raw; }).join(' ');
  }

  // ---------- Showing ----------
  function two(n) { return (n < 10 ? '0' : '') + n; }
  function hm(d) { return (d.getHours() % 12 || 12) + ':' + two(d.getMinutes()) + (d.getHours() < 12 ? ' AM' : ' PM'); }
  function first(s) { return s.split('|')[0]; }
  function long(w, s) {
    return [['hour', 3600], ['min', 60], ['sec', 1]].map(function (u) {
      var n = Math.floor(s / u[1]);
      s -= n * u[1];
      return n ? n + ' ' + first(w[u[0]]) : '';
    }).filter(Boolean).join(' ');
  }
  function fill(s, o) { return s.replace(/\{(\w)\}/g, function (_, k) { return o[k]; }); }

  // ---------- Understanding ----------
  function read(p, text, now) {
    var w = p.w, en = p.id === 'en', hit = {};
    if (en) {
      text = text.replace(/\bhalf an? (hour|minute)/i, '0.5 $1').replace(/\ban? (hour|minute)/i, '1 $1')
        .replace(/\bhalf past (\w+)/i, '$1 30').replace(/\bquarter past (\w+)/i, '$1 15');
    }
    var t = split(text).map(function (raw) { return { raw: raw, n: norm(raw), used: false }; });
    if (!t.length || t.length > 40) return null;
    function has(k) { return k in hit ? hit[k] : (hit[k] = find(p, k, t)); }
    function eat(k) { for (var i = 0; i < t.length;) { var n = at(p, k, t, i); use(t, i, i + n); i += n || 1; } }
    function unknown(also) {
      (also || []).forEach(eat);
      return t.filter(function (x) { return !x.used && !p.drop[x.n]; }).length;
    }
    function done(action, args, left, ask) {
      return { name: action, args: args, sure: left === 0, score: left * 100, ask: ask, done: w.done, lang: w.tag, bat: first(w.bat) };
    }
    function answer(s) { return { answer: s, sure: true, score: 0, lang: w.tag }; }
    /** Nothing but small words before the action word (or, outside English, after it). */
    function edge(k) {
      function small(x) { return p.drop[x.n]; }
      return t.slice(0, k.i).every(small) || (!en && t.slice(k.i + k.n).every(small));
    }
    var o, d, k, who, left, i, x;

    x = /%/.test(text) ? null : sum(p, t);
    if (x) return answer(x);
    if (has('neg')) return null;
    // A question in a language that shares this script, such as Hindi read as Marathi.
    if (p.near && t.some(function (y) { return p.near[y.n]; })) return null;

    if (has('timer')) {
      eat('timer');
      o = when(p, t, true);
      if (!o.length || o.length > 86400 || o.clock) return null;
      return done('set_timer', { seconds: Math.round(o.length) }, unknown(['on']) + (o.bare !== null ? 1 : 0), fill(w.Timer, { d: long(w, Math.round(o.length)) }));
    }
    if (has('alarm') || has('wake')) {
      if (has('off')) return null;
      eat('alarm'); eat('wake');
      o = when(p, t);
      d = moment(o, now);
      if (!d) return null;
      // The clock app only knows "the next time it is 7:00", so other days are left to the AI.
      x = new Date(now.getTime()); x.setHours(d.getHours(), d.getMinutes(), 0, 0);
      if (x <= now) x.setDate(x.getDate() + 1);
      if (x.toDateString() !== d.toDateString()) return null;
      return done('set_alarm', { hour: d.getHours(), minute: d.getMinutes() }, unknown(['on']), fill(w.Alarm, { t: hm(d) }));
    }
    if (has('remind')) {
      eat('remind');
      o = when(p, t);
      if (!o.clock && !o.length && !o.part) return null;
      d = moment(o, now);
      x = trim(p, t);
      if (!d || !x) return null;
      x = x.charAt(0).toUpperCase() + x.slice(1);
      k = d.toDateString() === now.toDateString() ? '' : first(o.day === 1 ? w.tom : w.dat) + ' ';
      if (k && !o.day) k = new Date(now.getTime() + 864e5).toDateString() === d.toDateString() ? first(w.tom) + ' ' : d.toDateString() + ' ';
      return done('create_reminder', { time: d.getFullYear() + '-' + two(d.getMonth() + 1) + '-' + two(d.getDate()) + 'T' + two(d.getHours()) + ':' + two(d.getMinutes()), text: x }, 1, fill(w.Remind, { t: k + hm(d), x: x }));
    }
    if (has('msg') || (has('wa') && (has('that') || has('quote') || has('send')))) {
      k = has('msg') || has('wa');
      var that = null, quote = null, text2, head;
      for (i = 0; i < t.length && !that; i++) if (i > k.i && at(p, 'that', t, i)) that = { i: i };
      for (i = 1; i < t.length && !quote; i++) if (p.quote.some(function (q) { return q[0] === t[i].n; })) quote = { i: i };
      if (that) { head = t.slice(0, that.i); text2 = t.slice(that.i + 1); } else if (quote) {
        for (i = 0; i < Math.min(4, quote.i) && !head; i++) {
          if (bare(p, t[i].raw) !== t[i].raw) { head = t.slice(0, i + 1); text2 = t.slice(i + 1, quote.i); } else if (i && p.drop[t[i].n] && !p.drop[t[i - 1].n]) { head = t.slice(0, i); text2 = t.slice(i + 1, quote.i); }
        }
        if (head) text2 = text2.filter(function (y, n) { return !at(p, 'msg', text2, n) && !at(p, 'wa', text2, n); });
      } else if (en && k.i === 0 && t.length > 2) { head = t.slice(1, 2); text2 = t.slice(2); }
      if (!head || !text2 || !text2.length || (!that && has('q') && has('q').i < k.i)) return null;
      var app = has('wa') ? 'whatsapp' : 'sms';
      text2 = text2.map(function (y) { return y.raw; }).join(' ');
      ['msg', 'wa', 'send'].forEach(function (key) { for (i = 0; i < head.length;) { var n = at(p, key, head, i); use(head, i, i + n); i += n || 1; } });
      who = name(p, head);
      if (!who.length || who.length > 3) return null;
      who = who.join(' ');
      return done('send_message', { app: app, to: who, text: text2 }, 1, fill(w.Msg, { w: who, x: text2 }));
    }
    if (has('torch')) {
      if (has('q')) return null;
      eat('torch');
      x = !has('off');
      return done('torch', { on: x }, unknown(['on', 'off']));
    }
    k = has('wifi') ? 'wifi' : has('bt') ? 'bluetooth' : has('data') ? 'mobile_data' : null;
    if (k && (has('on') || has('off') || has('open')) && !has('q')) {
      return done('open_settings', { page: k }, unknown(['wifi', 'bt', 'data', 'on', 'off', 'open']));
    }
    if (has('next') || has('pause') || has('resume')) {
      if (has('song')) {
        k = has('next') ? 'next' : has('resume') ? 'play' : 'pause';
        left = unknown(['song', 'next', 'pause', 'resume', 'play', 'on']);
        if (!left) return done('media', { key: k }, 0);
      }
    }
    if (has('vol')) {
      if (has('q')) return null;
      eat('vol');
      for (i = 0, x = null; i < t.length && !x; i++) x = number(p, t, i);
      if (x && (x.v > 100 || x.v % 1)) return null;
      if (x) use(t, i - 1, x.next);
      var step = has('up') ? 20 : has('down') ? -20 : 0;
      if (x && step && / by /.test(text)) k = { step: step < 0 ? -x.v : x.v };
      else if (x) k = { percent: x.v };
      else if (has('mute')) k = { percent: 0 };
      else if (has('full')) k = { percent: 100 };
      else if (step) k = { step: step };
      else return null;
      return done('set_volume', k, unknown(['up', 'down', 'full', 'mute', 'on']));
    }
    if (has('play') && !has('q')) {
      var song = !!has('song'), youtube = /youtube|यूट्यूब|युट्यूब|यूट्युब/i.test(text);
      if (en ? edge(has('play')) : song) {
        eat('play');
        k = t.filter(function (y) { return !y.used && !p.drop[y.n]; }).map(function (y) { return y.raw; });
        if (song && k.length === 1) return done('media', { key: 'play' }, 0);
        if (k.length && k.length < 8 && !youtube) return done('play_music', { query: k.join(' ') }, song ? 0 : 1);
        return null;
      }
    }
    if (has('bat')) return unknown(['bat']) ? null : done('battery', {}, 0);
    if (has('coin') && t.length < 7 && !has('q')) return answer(Math.random() < 0.5 ? w.heads : w.tails);
    if (has('dice') && t.length < 7 && !has('q')) return answer('🎲 ' + (1 + Math.floor(Math.random() * 6)));
    if (has('date') && !unknown(['date'])) return answer(now.toLocaleDateString(w.tag + '-u-nu-latn', { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' }));
    if (has('time') && !unknown(['time'])) return answer(hm(now));

    if (has('q')) return null;
    if ((k = has('open')) && edge(k)) {
      eat('open');
      who = name(p, t);
      if (!who.length || who.length > 3) return null;
      x = done('open_app', { name: who.join(' ') }, 0, fill(w.Open, { w: who.join(' ') }));
      x.score = who.join('').length;
      return x;
    }
    if ((k = has('call')) && edge(k)) {
      eat('call');
      who = name(p, t);
      if (/^[\d+]+$/.test(who.join(''))) who = [who.join('')];
      if (!who.length || who.length > 3) return null;
      x = done('call', { to: who.join(' ') }, 0, fill(w.Call, { w: who.join(' ') }));
      x.score = who.join('').length;
      return x;
    }
    return null;
  }

  /**
   * Returns null if the text is not a command, otherwise either {answer} or {name, args, ask, done}.
   * sure is false if some words were not understood: then the AI should be asked first.
   */
  function parse(text, lang, now) {
    var ids = ['en'], best = null;
    lang = (lang || '').slice(0, 2);
    SCRIPTS.some(function (s) { if (s[0].test(text)) ids = s[1].slice(); return s[0].test(text); });
    if (ids.indexOf(lang) > 0) ids.unshift(ids.splice(ids.indexOf(lang), 1)[0]);
    ids.forEach(function (id) {
      var r = read(pack(id), text, now || new Date());
      if (r && (!best || r.score < best.score)) best = r;
    });
    return best;
  }

  /** true for yes, false for no, null for anything else, in any of the languages. */
  function yesNo(text) {
    var t = split(text).map(function (r) { return { n: norm(r) }; }), id, found = null;
    function any(key) {
      for (id in WORDS) {
        if (list(WORDS[id][key]).some(function (k) {
          return t.some(function (_, i) { return k.every(function (x, j) { return t[i + j] && t[i + j].n === x; }); });
        })) return true;
      }
      return false;
    }
    if (any('no')) found = false; else if (any('yes')) found = true;
    return found;
  }

  function languageOf(text, lang) {
    var ids = null;
    SCRIPTS.some(function (s) { if (s[0].test(text)) ids = s[1]; return ids; });
    if (!ids) return 'en-IN';
    return WORDS[ids.indexOf((lang || '').slice(0, 2)) >= 0 ? lang.slice(0, 2) : ids[0]].tag;
  }

  return { parse: parse, yesNo: yesNo, languageOf: languageOf };
})();
