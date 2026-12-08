// 人设与偏好模块
// 存储兼容：沿用旧键 localStorage['persona']，字段 name/style/catchphrase/avatar 不变，
// 在同一个对象里追加 tone/call/joke。旧版页面读到新数据也不会出错（多出的字段被忽略）。
// 语气映射：gentle→温柔鼓励，calm→干脆教练，sarcastic→吐槽陪玩，energetic→沿用鼓励风格（并入温柔鼓励）。

// ---------- 旧版文案配置（复盘模块仍在使用） ----------
const STYLE_CONFIG = {
  gentle:    { prefix: '别着急，', suffix: '～', line: '慢慢来，我已经帮你看好了' },
  sarcastic: { prefix: '就这？',   suffix: '哼', line: '这波确实有点东西，不过还能救' },
  energetic: { prefix: '冲鸭！',   suffix: '★', line: '下一把一定行，我给你打气！' },
  calm:      { prefix: '稳住，',   suffix: '。', line: '数据分析完毕，建议如下' }
};

const AVATAR_NAMES = { snowman: '雪人', cat: '小猫', fox: '小狐狸' };

const TONES = {
  gentle: { id: 'gentle', name: '温柔鼓励', legacyStyle: 'gentle' },
  coach:  { id: 'coach',  name: '干脆教练', legacyStyle: 'calm' },
  roast:  { id: 'roast',  name: '吐槽陪玩', legacyStyle: 'sarcastic' }
};
const LEGACY_STYLE_TO_TONE = { gentle: 'gentle', calm: 'coach', sarcastic: 'roast', energetic: 'gentle' };

const DEFAULT_PERSONA = {
  name: '小雪', style: 'gentle', catchphrase: '别着急～', avatar: 'snowman',
  tone: 'gentle', call: '', joke: true
};

function toneOfPersona(p) {
  if (p && TONES[p.tone]) return p.tone;
  return (p && LEGACY_STYLE_TO_TONE[p.style]) || 'gentle';
}

// 读取已保存的人设。按字段恢复：某个字段损坏只回退那一项，其余仍保留。
function getPersona() {
  let saved = null;
  try { saved = JSON.parse(localStorage.getItem('persona')); } catch (e) { saved = null; }
  const out = Object.assign({}, DEFAULT_PERSONA);
  if (saved && typeof saved === 'object') {
    if (typeof saved.name === 'string' && saved.name.trim()) out.name = saved.name.slice(0, 12);
    if (STYLE_CONFIG[saved.style]) out.style = saved.style;
    if (typeof saved.catchphrase === 'string') out.catchphrase = saved.catchphrase.slice(0, 20);
    if (AVATAR_NAMES[saved.avatar]) out.avatar = saved.avatar;
    if (typeof saved.call === 'string') out.call = saved.call.slice(0, 8);
    if (typeof saved.joke === 'boolean') out.joke = saved.joke;
    out.tone = TONES[saved.tone] ? saved.tone : (LEGACY_STYLE_TO_TONE[out.style] || 'gentle');
  } else {
    out.tone = toneOfPersona(out);
  }
  return out;
}

function personaStored() {
  try { return !!localStorage.getItem('persona'); } catch (e) { return false; }
}

// 写入人设；返回 true/false。改了语气时同步旧的 style 字段，复盘模块继续按旧字段取语气。
function writePersona(p) {
  const old = getPersona();
  const out = Object.assign({}, p);
  out.tone = TONES[out.tone] ? out.tone : old.tone;
  out.style = (toneOfPersona(old) === out.tone && STYLE_CONFIG[old.style]) ? old.style : TONES[out.tone].legacyStyle;
  try {
    localStorage.setItem('persona', JSON.stringify(out));
  } catch (e) {
    return false;
  }
  Bus.emit('persona', out);
  return true;
}

function getStyleConfig(persona) {
  return STYLE_CONFIG[(persona || getPersona()).style] || STYLE_CONFIG.gentle;
}

// mood: 'comfort' 安慰，'cheer' 庆祝，其他为待机
function avatarSrc(avatar, mood) {
  const name = AVATAR_NAMES[avatar] ? avatar : 'snowman';
  const suffix = mood === 'comfort' ? '-comfort' : (mood === 'cheer' ? '-cheer' : '');
  return 'assets/' + name + suffix + '.svg';
}

// 把用户输入当纯文本插入页面，避免 XSS（旧模块仍在用）
function escapeHtml(str) {
  return String(str == null ? '' : str).replace(/[&<>"']/g, c => ({
    '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
  })[c]);
}

// ---------- 话术 ----------
function dialogueFor(toneId) {
  const tones = (Data.dialogue && Data.dialogue.tones) || {};
  return tones[toneId] || tones.gentle || {};
}

function fillText(str, vars) {
  return String(str == null ? '' : str).replace(/\{(\w+)\}/g, (m, k) => (vars && vars[k] != null ? vars[k] : ''));
}

// 玩笑关闭时，吐槽语气改用教练措辞（事实和规则不变）
function wordingTone(toneId, persona) {
  const p = persona || getPersona();
  return (toneId === 'roast' && p.joke === false) ? 'coach' : toneId;
}

// 当前生效语气：本局临时 > 下一局待用 > 默认
function activeToneId() {
  const p = getPersona();
  const s = (typeof Session !== 'undefined') ? Session.current() : null;
  if (s && TONES[s.toneOverride]) return s.toneOverride;
  const pending = getPrefs().pendingTone;
  if (TONES[pending]) return pending;
  return p.tone;
}

function toneBaseVars(persona) {
  const p = persona || getPersona();
  return { call: p.call ? p.call + '，' : '', name: p.name };
}

// say('system', 'start', {…}) 取当前语气下的话术；toneId 可显式指定
function say(group, key, vars, toneId) {
  const p = getPersona();
  const t = wordingTone(toneId || activeToneId(), p);
  const raw = (dialogueFor(t)[group] || {})[key];
  const fallback = (dialogueFor('gentle')[group] || {})[key];
  const text = raw != null ? raw : fallback;
  if (typeof text !== 'string') return '';
  return fillText(text, Object.assign(toneBaseVars(p), vars || {}));
}

function toneLabel(toneId) {
  const p = getPersona();
  const t = wordingTone(toneId, p);
  const base = TONES[toneId] ? TONES[toneId].name : toneId;
  return t === toneId ? base : base + '（玩笑已关闭，用教练措辞）';
}

// ---------- 陪伴偏好 ----------
const DEFAULT_PREFS = {
  v: 1,
  floatVisible: true,
  pos: null,               // {x, y} 相对视口的 0~1 比例，null 表示默认位置
  proactive: true,         // 主动提示总开关
  quiet: false,            // 静音陪伴（"先陪我待会儿"），新开一局时自动解除
  quietHours: { enabled: false, start: '22:30', end: '08:00' },
  remindersPaused: false,
  pendingTone: null        // 没有进行中的局时说的"这次用某语气"，下一局开始时带入
};

function getPrefs() {
  const s = Store.get('prefs', null);
  const out = clone(DEFAULT_PREFS);
  if (s && typeof s === 'object') {
    ['floatVisible', 'proactive', 'quiet', 'remindersPaused'].forEach(k => { if (typeof s[k] === 'boolean') out[k] = s[k]; });
    if (s.pos && typeof s.pos.x === 'number' && typeof s.pos.y === 'number'
        && isFinite(s.pos.x) && isFinite(s.pos.y)) {
      out.pos = { x: Math.min(1, Math.max(0, s.pos.x)), y: Math.min(1, Math.max(0, s.pos.y)) };
    }
    if (TONES[s.pendingTone]) out.pendingTone = s.pendingTone;
    const q = s.quietHours;
    if (q && typeof q === 'object') {
      if (typeof q.enabled === 'boolean') out.quietHours.enabled = q.enabled;
      if (toMinutes(q.start) != null) out.quietHours.start = q.start;
      if (toMinutes(q.end) != null) out.quietHours.end = q.end;
    }
  }
  return out;
}

function updatePrefs(patch) {
  const next = Object.assign(getPrefs(), patch);
  const ok = Store.set('prefs', next);
  if (ok) Bus.emit('prefs', next);
  return ok;
}

// 当前是否处于安静时段（可跨午夜）
function inQuietHours(now, prefs) {
  const q = (prefs || getPrefs()).quietHours;
  if (!q.enabled) return false;
  const d = now || Clock.now();
  const cur = d.getHours() * 60 + d.getMinutes();
  const a = toMinutes(q.start), b = toMinutes(q.end);
  if (a == null || b == null || a === b) return false;
  return a < b ? (cur >= a && cur < b) : (cur >= a || cur < b);
}

// ---------- 文本语气指令（明确短语匹配，不做自由意图分类） ----------
const TONE_PHRASES = {
  gentle: ['温柔一点', '温柔点', '温柔版', '温柔模式'],
  coach:  ['教练模式', '严格点', '严格一点', '严格版'],
  roast:  ['吐槽一下', '吐槽一点', '吐槽模式', '吐槽版']
};
const PERSIST_PHRASES = ['以后', '设为默认', '设成默认'];
const RESET_PHRASES = ['换回默认'];
const MOOD_PHRASES = ['有点烦', '好烦', '有点累', '好累', '心情不好'];

function parseToneCommand(raw) {
  const text = String(raw == null ? '' : raw).replace(/\s+/g, '');
  if (!text) return { type: 'empty' };
  const hits = Object.keys(TONE_PHRASES).filter(t => TONE_PHRASES[t].some(ph => text.includes(ph)));
  const reset = RESET_PHRASES.some(ph => text.includes(ph));
  const persist = PERSIST_PHRASES.some(ph => text.includes(ph));
  if (hits.length + (reset ? 1 : 0) > 1) return { type: 'ambiguous' };
  if (hits.length === 1) return { type: 'tone', tone: hits[0], persist };
  if (reset) return { type: 'reset' };
  if (MOOD_PHRASES.some(ph => text.includes(ph))) return { type: 'mood' };
  return { type: 'unknown' };
}

// 执行指令，返回 {ok, message}；message 用新语气说出，让切换立刻可见
function applyToneCommand(raw) {
  const cmd = parseToneCommand(raw);
  const p = getPersona();
  if (cmd.type === 'empty') return { ok: false, message: '先输入一句指令，例如“温柔一点”。' };
  if (cmd.type === 'ambiguous') return { ok: false, message: say('system', 'toneAsk') };
  if (cmd.type === 'unknown') return { ok: false, message: say('system', 'unknown') };
  if (cmd.type === 'mood') return { ok: true, mood: true, message: say('system', 'moodTired') };
  if (cmd.type === 'reset') {
    const s = Session.current();
    if (s) Session.setTone(null);
    updatePrefs({ pendingTone: null });
    Bus.emit('tone');
    return { ok: true, message: say('system', 'toneBack', { tone: TONES[p.tone].name }, p.tone) };
  }
  return setTone(cmd.tone, cmd.persist);
}

// persist=true 写入默认人设；否则只改当前局（没有进行中的局就记为下一局的临时语气）
function setTone(tone, persist) {
  if (!TONES[tone]) return { ok: false, message: say('system', 'toneAsk') };
  const p = getPersona();
  const name = TONES[tone].name;
  if (persist) {
    if (!writePersona(Object.assign({}, p, { tone }))) {
      return { ok: false, message: '保存失败：浏览器没有允许写入本地存储，语气没有改成默认。' };
    }
    if (Session.current()) Session.setTone(null);
    updatePrefs({ pendingTone: null });
    Bus.emit('tone');
    return { ok: true, message: say('system', 'toneDefault', { tone: name }, tone) };
  }
  if (Session.current()) {
    if (!Session.setTone(tone)) return { ok: false, message: '保存失败：这一局的语气没有改成功，请再试一次。' };
  } else if (!updatePrefs({ pendingTone: tone })) {
    return { ok: false, message: '保存失败：浏览器没有允许写入本地存储。' };
  }
  Bus.emit('tone');
  return { ok: true, message: say('system', 'toneSession', { tone: name }, tone) };
}

// ---------- 语气切换控件（首页/陪玩面板/人设页共用） ----------
const toneBoxes = [];

function buildToneBox() {
  const label = h('p', { class: 'tone-current', 'aria-live': 'polite' });
  const feedback = h('p', { class: 'hint tone-feedback', 'aria-live': 'polite' });
  const input = h('input', { type: 'text', class: 'tone-input', maxlength: '30', placeholder: '输入指令，例如：温柔一点 / 严格点 / 吐槽一下 / 换回默认', 'aria-label': '语气指令' });
  const persist = h('input', { type: 'checkbox', class: 'tone-persist' });

  function refresh() {
    const p = getPersona();
    const cur = activeToneId();
    const temp = cur !== p.tone;
    label.textContent = '当前语气：' + toneLabel(cur) + (temp ? '（本次临时，默认是' + TONES[p.tone].name + '）' : '（默认）');
    toneButtons.forEach(b => b.setAttribute('aria-pressed', b.dataset.tone === cur ? 'true' : 'false'));
  }
  function run(text) {
    const r = applyToneCommand(text);
    feedback.textContent = r.message;
    feedback.className = 'hint tone-feedback' + (r.ok ? '' : ' error');
    if (r.ok) input.value = '';
    if (r.mood && typeof Companion !== 'undefined') Companion.moodReply();
  }
  const toneButtons = Object.keys(TONES).map(t => h('button', {
    type: 'button', class: 'btn small', 'data-tone': t, text: TONES[t].name,
    onclick: () => {
      const r = setTone(t, persist.checked);
      feedback.textContent = r.message;
      feedback.className = 'hint tone-feedback' + (r.ok ? '' : ' error');
    }
  }));
  input.addEventListener('keydown', e => { if (e.key === 'Enter') { e.preventDefault(); run(input.value); } });

  const box = h('div', { class: 'tone-box' },
    label,
    h('div', { class: 'btn-row tight' }, toneButtons,
      h('button', { type: 'button', class: 'btn small', text: '换回默认', onclick: () => run('换回默认') })),
    h('label', { class: 'inline-check' }, persist, ' 以后都这样（设为默认语气）'),
    h('div', { class: 'tone-cmd' }, input,
      h('button', { type: 'button', class: 'btn small primary', text: '发送指令', onclick: () => run(input.value) })),
    feedback);
  refresh.anchor = label;
  toneBoxes.push(refresh);
  refresh();
  return box;
}

// 面板重渲染会丢掉旧的控件，只刷新还在页面上的；脱离页面的顺手清掉，避免越积越多
function refreshToneBoxes() {
  for (let i = toneBoxes.length - 1; i >= 0; i--) {
    if (!toneBoxes[i].anchor.isConnected) toneBoxes.splice(i, 1);
  }
  toneBoxes.forEach(fn => fn());
}
Bus.on('tone', refreshToneBoxes);
Bus.on('persona', refreshToneBoxes);
Bus.on('session', refreshToneBoxes);

// ---------- 人设页 ----------
function readPersonaForm() {
  const old = getPersona();
  return {
    name: document.getElementById('persona-name').value.trim() || DEFAULT_PERSONA.name,
    style: old.style,
    tone: document.getElementById('persona-style').value,
    catchphrase: document.getElementById('persona-catchphrase').value.trim(),
    avatar: document.getElementById('persona-avatar').value,
    call: document.getElementById('persona-call').value.trim(),
    joke: document.getElementById('persona-joke').checked
  };
}

function fillPersonaForm(p) {
  document.getElementById('persona-name').value = p.name;
  document.getElementById('persona-style').value = p.tone || toneOfPersona(p);
  document.getElementById('persona-catchphrase').value = p.catchphrase;
  document.getElementById('persona-avatar').value = p.avatar;
  document.getElementById('persona-call').value = p.call || '';
  document.getElementById('persona-joke').checked = p.joke !== false;
}

// 开场白：保留旧版"前缀 + 我是XX + 一句话 + 口头禅"格式
function buildPersonaLine(p) {
  const style = STYLE_CONFIG[p.style] ? p.style : (TONES[p.tone] ? TONES[p.tone].legacyStyle : 'gentle');
  const cfg = STYLE_CONFIG[style];
  const tail = p.catchphrase ? ' ' + p.catchphrase : '';
  return cfg.prefix + '我是' + p.name + '，' + cfg.line + cfg.suffix + tail;
}

function sceneLines(p) {
  const tone = wordingTone(p.tone, p);
  const d = dialogueFor(tone);
  const v = { call: p.call ? p.call + '，' : '' };
  const adv = d.advice || {}, res = d.result || {};
  const pick = x => (x && typeof x === 'object' ? x.yes : x) || '';
  return [
    ['开局', pick(adv.hold_grow)],
    ['道具建议', pick(adv.magnet)],
    ['时间告急', pick(adv.add_time)],
    ['通关', fillText(res.clear, v)],
    ['未通关', fillText(res.close, v)]
  ];
}

function renderPersonaPreview(p) {
  const box = document.getElementById('persona-preview');
  const full = Object.assign({}, getPersona(), p);
  full.tone = TONES[full.tone] ? full.tone : toneOfPersona(full);
  mount(box,
    h('img', { class: 'avatar', src: avatarSrc(full.avatar), alt: AVATAR_NAMES[full.avatar] }),
    h('div', { class: 'preview-main' },
      h('div', { class: 'bubble', text: buildPersonaLine(full) }),
      h('ul', { class: 'scene-list' }, sceneLines(full).map(([k, v]) =>
        h('li', {}, h('strong', { text: k + '：' }), v)))));
}

function savePersona() {
  const status = document.getElementById('persona-status');
  const p = readPersonaForm();
  if (!writePersona(p)) {
    flash(status, '保存失败：浏览器没有允许写入本地存储（可能是隐私模式或空间已满）。你填的内容还在表单里，可以再试一次。', 'error');
    return;
  }
  flash(status, '已保存 · ' + hhmm() + '（刷新后会自动恢复）', 'ok');
  renderPersonaPreview(getPersona());
  Bus.emit('tone');
}

function initPersona() {
  if (personaStored()) {
    const saved = getPersona();
    fillPersonaForm(saved);
    renderPersonaPreview(saved);
  }
  document.getElementById('save-persona').addEventListener('click', savePersona);
  // 预览用表单当前值，方便切换语气立刻对比（未保存也能看）
  document.getElementById('preview-persona').addEventListener('click', () => {
    renderPersonaPreview(readPersonaForm());
  });

  mount(document.getElementById('tone-box-host'), buildToneBox());

  const proactive = document.getElementById('pref-proactive');
  const floatVisible = document.getElementById('pref-float');
  const prefStatus = document.getElementById('pref-status');
  function syncPrefs() {
    const pr = getPrefs();
    proactive.checked = pr.proactive;
    floatVisible.checked = pr.floatVisible;
  }
  syncPrefs();
  Bus.on('prefs', syncPrefs);
  proactive.addEventListener('change', () => {
    flash(prefStatus, updatePrefs({ proactive: proactive.checked }) ? '已保存' : '保存失败，请重试', 'ok');
  });
  floatVisible.addEventListener('change', () => {
    flash(prefStatus, updatePrefs({ floatVisible: floatVisible.checked }) ? '已保存' : '保存失败，请重试', 'ok');
  });
  document.getElementById('pref-reset-pos').addEventListener('click', () => {
    flash(prefStatus, updatePrefs({ pos: null }) ? '悬浮角色已回到默认位置' : '保存失败，请重试', 'ok');
  });

  // 提醒暂停与安静时段
  const paused = document.getElementById('pref-paused');
  const quietOn = document.getElementById('pref-quiet-on');
  const qStart = document.getElementById('pref-quiet-start');
  const qEnd = document.getElementById('pref-quiet-end');
  function syncReminderPrefs() {
    const pr = getPrefs();
    paused.checked = pr.remindersPaused;
    quietOn.checked = pr.quietHours.enabled;
    qStart.value = pr.quietHours.start;
    qEnd.value = pr.quietHours.end;
  }
  syncReminderPrefs();
  Bus.on('prefs', syncReminderPrefs);
  paused.addEventListener('change', () => {
    flash(prefStatus, updatePrefs({ remindersPaused: paused.checked }) ? (paused.checked ? '提醒已暂停' : '提醒已恢复') : '保存失败，请重试', 'ok');
  });
  function saveQuiet() {
    if (quietOn.checked && (!qStart.value || !qEnd.value)) {
      flash(prefStatus, '请把开始和结束时间都填上。', 'error');
      return;
    }
    const q = { enabled: quietOn.checked, start: qStart.value || getPrefs().quietHours.start, end: qEnd.value || getPrefs().quietHours.end };
    flash(prefStatus, updatePrefs({ quietHours: q }) ? '安静时段已保存' : '保存失败，请重试', 'ok');
  }
  [quietOn, qStart, qEnd].forEach(el => el.addEventListener('change', saveQuiet));
}
