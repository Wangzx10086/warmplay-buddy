// 提醒调度（局外管家）
// 设计要点：
// - 以本地日期 + 提醒规则 ID 作为"实例"（rule|YYYY-MM-DD），在实例上累计次数，防止同一天超限。
// - 每个触发时刻是一个"槽位"（at / start / end / snzN），显示后写入 shown，轮询、刷新、稍后处理都不会重复弹出。
// - 暂停、安静时段、局内：不消耗槽位，条件解除后下一次检查时仍在有效窗口内的会补发（不单独持久化队列）。
// - 次数只在弹窗真正显示、且写入本地成功后才增加；玩家主动查看详情不增加。
// - 页面打开、恢复可见、偏好或局状态变化时检查，并沿用 30 秒轮询。
// - 只有页面内弹窗；不使用浏览器通知，页面关闭后不会提醒。
const Reminders = (function () {
  let rules = [];
  let current = null;      // 正在显示的弹窗：{ ruleId, key, test }
  let lastError = null;
  let returnFocus = null;
  let pollTimer = null;

  const KINDS = ['daily', 'event', 'summary'];

  function num(key, dflt) {
    const t = (Data.config && Data.config.thresholds) || {};
    return Number(t[key]) > 0 ? Number(t[key]) : dflt;
  }

  function parseRules() {
    const list = (Data.activities && Array.isArray(Data.activities.rules)) ? Data.activities.rules : [];
    const seen = new Set();
    const out = [];
    list.forEach(r => {
      if (!r || typeof r.id !== 'string' || !r.id || r.id.includes('|') || seen.has(r.id)) return;
      if (!KINDS.includes(r.kind) || typeof r.title !== 'string') return;
      if (r.kind === 'event' && (toMinutes(r.start) == null || toMinutes(r.end) == null || toMinutes(r.end) <= toMinutes(r.start))) return;
      if (r.kind !== 'event' && toMinutes(r.at) == null) return;
      seen.add(r.id);
      out.push(r);
    });
    return out;
  }

  function capOf(rule) {
    if (rule.kind === 'summary') return num('summaryCap', 1);
    return rule.important ? num('dailyCapImportant', 3) : num('dailyCapNormal', 2);
  }

  function blankInst() { return { count: 0, done: false, snoozeUntil: null, snoozeSeq: 0, shown: [] }; }

  function loadState() {
    const raw = Store.get('reminders', null);
    const st = { v: 1, disabled: {}, inst: {} };
    if (raw && typeof raw === 'object') {
      if (raw.disabled && typeof raw.disabled === 'object') {
        Object.keys(raw.disabled).forEach(k => { if (raw.disabled[k] === true) st.disabled[k] = true; });
      }
      if (raw.inst && typeof raw.inst === 'object') {
        Object.keys(raw.inst).forEach(k => {
          const i = raw.inst[k];
          if (!i || typeof i !== 'object') return;
          st.inst[k] = {
            count: Number.isInteger(i.count) && i.count >= 0 ? i.count : 0,
            done: i.done === true,
            snoozeUntil: typeof i.snoozeUntil === 'string' ? i.snoozeUntil : null,
            snoozeSeq: Number.isInteger(i.snoozeSeq) && i.snoozeSeq >= 0 ? i.snoozeSeq : 0,
            shown: Array.isArray(i.shown) ? i.shown.filter(x => typeof x === 'string').slice(0, 12) : []
          };
        });
      }
    }
    return st;
  }

  function saveState(st) {
    // 只保留最近 3 天的实例，避免存储越积越多
    const d = Clock.now();
    d.setDate(d.getDate() - 3);
    const oldest = dateKey(d);
    Object.keys(st.inst).forEach(k => { if (k.split('|')[1] < oldest) delete st.inst[k]; });
    return Store.set('reminders', st);
  }

  function minutesOf(d) { return d.getHours() * 60 + d.getMinutes(); }

  function blockReason(now) {
    const p = getPrefs();
    if (p.remindersPaused) return 'paused';
    if (inQuietHours(now, p)) return 'quiet';
    const s = Session.current();
    if (s && s.phase === 'playing') return 'playing';
    if (s && s.phase === 'after' && typeof Router !== 'undefined' && Router.current() === 'play') return 'after';
    return null;
  }

  const BLOCK_TEXT = {
    paused: '提醒已暂停：到期的提醒不会弹出，恢复后仍在有效时间内的会补发。',
    quiet: '正处于安静时段：提醒先攒着，时段结束后再看。',
    playing: '陪玩进行中：签到和养成待办先留在这里，本局结束后再提醒。',
    after: '正在处理局后记录：提醒先攒着，回到首页后再看。'
  };

  // 计算某条规则今天的状态，以及此刻是否有该弹的候选
  function evalRule(rule, now, st) {
    const date = dateKey(now);
    const key = rule.id + '|' + date;
    const inst = st.inst[key] || blankInst();
    const nowMin = minutesOf(now);
    const cap = capOf(rule);
    const row = { rule, key, date, inst, cap, status: 'upcoming', cand: null, timeText: '', n: 0 };
    const canShow = inst.count < cap;
    const snoozeDue = !!(inst.snoozeUntil && now >= new Date(inst.snoozeUntil) && !inst.shown.includes('snz' + inst.snoozeSeq));
    const snzSlot = 'snz' + inst.snoozeSeq;

    if (rule.kind === 'summary') {
      const left = Cards.incompleteDaily(rule.card);
      row.n = left;
      row.timeText = rule.at;
      if (st.disabled[rule.id]) row.status = 'off';
      else if (left === 0) row.status = 'done';
      else row.status = nowMin >= toMinutes(rule.at) ? 'active' : 'upcoming';
      if (row.status === 'active' && canShow && !inst.shown.includes('at')) {
        row.cand = { kind: 'summary', consume: ['at'] };
      }
      return row;
    }

    if (rule.kind === 'daily') {
      const at = toMinutes(rule.at);
      row.timeText = rule.at;
      if (st.disabled[rule.id]) row.status = 'off';
      else if (inst.done) row.status = 'done';
      else row.status = nowMin >= at ? 'active' : 'upcoming';
      if (row.status === 'active' || row.status === 'upcoming') {
        const consume = [];
        if (nowMin >= at && !inst.shown.includes('at')) consume.push('at');
        if (snoozeDue) consume.push(snzSlot);
        if (consume.length && canShow) row.cand = { kind: 'daily', consume };
      }
      return row;
    }

    // event：有开始和结束时间的限时活动
    const s = toMinutes(rule.start), e = toMinutes(rule.end);
    const leadStart = Number(rule.leadStart) || 0, leadEnd = Number(rule.leadEnd) || 0;
    row.timeText = rule.start + '–' + rule.end;
    if (st.disabled[rule.id]) row.status = 'off';
    else if (inst.done) row.status = 'done';
    else if (nowMin >= e) row.status = 'expired';
    else row.status = nowMin >= s ? 'active' : 'upcoming';
    if ((row.status === 'active' || row.status === 'upcoming') && canShow) {
      const consume = [];
      const startDue = rule.notifyStart !== false && nowMin >= s - leadStart && !inst.shown.includes('start');
      const endDue = nowMin >= e - leadEnd && !inst.shown.includes('end');
      if (startDue) consume.push('start');
      if (endDue) consume.push('end');
      if (snoozeDue) consume.push(snzSlot);
      if (consume.length) {
        const kind = nowMin >= e - leadEnd ? 'eventEnd' : 'eventStart';
        row.cand = { kind, consume };
      }
    }
    return row;
  }

  function sortedRules() {
    return rules.slice().sort((a, b) => (b.important ? 1 : 0) - (a.important ? 1 : 0));
  }

  function tick() {
    if (current || !rules.length) return;
    const now = Clock.now();
    if (blockReason(now)) return;
    const st = loadState();
    const list = sortedRules();
    for (let i = 0; i < list.length; i++) {
      const row = evalRule(list[i], now, st);
      if (row.cand && present(row, st)) return; // 一次只弹一条，其余等关闭后下一轮检查
    }
  }

  // 先落盘再弹窗：写入失败就不弹，避免每次轮询重复弹出
  function present(row, st) {
    const inst = st.inst[row.key] || (st.inst[row.key] = blankInst());
    row.cand.consume.forEach(s => { if (!inst.shown.includes(s)) inst.shown.push(s); });
    if (row.cand.consume.some(s => s.indexOf('snz') === 0)) inst.snoozeUntil = null;
    inst.count += 1;
    if (!saveState(st)) {
      lastError = '提醒状态没能保存到本地，为避免重复弹出，这条提醒先不显示。请检查浏览器是否允许写入本地存储。';
      Bus.emit('reminders');
      return false;
    }
    lastError = null;
    openModal({ rule: row.rule, key: row.key, kind: row.cand.kind, n: row.n, inst, cap: row.cap, test: false });
    Bus.emit('reminders');
    return true;
  }

  // ---------- 弹窗 ----------
  function modalEls() {
    return {
      modal: document.getElementById('reminder-modal'),
      avatar: document.getElementById('reminder-avatar'),
      title: document.getElementById('reminder-title'),
      source: document.getElementById('reminder-source'),
      text: document.getElementById('reminder-text'),
      reward: document.getElementById('reminder-reward'),
      actions: document.getElementById('reminder-actions')
    };
  }

  function reminderText(rule, kind, n) {
    return say('reminder', kind, {
      title: rule.title, end: rule.end || '', start: rule.start || '', n: String(n || 0)
    });
  }

  function openModal(ctx) {
    const el = modalEls();
    const p = getPersona();
    const rule = ctx.rule;
    el.avatar.src = avatarSrc(p.avatar);
    el.title.textContent = ctx.test ? '测试提醒（示例，不计入次数）' : rule.title;
    mount(el.source, sourceChip(rule.source && rule.source.status), ctx.test ? chip('测试', 'src-demo') : null);
    el.text.textContent = ctx.test ? say('reminder', 'test') : reminderText(rule, ctx.kind, ctx.n);
    el.reward.textContent = !ctx.test && rule.reward ? '奖励：' + rule.reward : '';
    el.reward.style.display = el.reward.textContent ? '' : 'none';

    const acts = [];
    if (!ctx.test && rule.kind === 'summary') {
      acts.push(h('button', { type: 'button', class: 'btn primary', text: '去看看', onclick: () => { close(); if (typeof Router !== 'undefined') Router.go('home'); } }));
    } else if (!ctx.test) {
      acts.push(h('button', { type: 'button', class: 'btn primary', text: '已完成', onclick: () => { complete(rule.id); close(); } }));
      if (canSnooze(rule, ctx.inst, ctx.cap, Clock.now())) {
        acts.push(h('button', { type: 'button', class: 'btn', text: '稍后提醒', onclick: () => { snooze(rule.id); close(); } }));
      }
    }
    acts.push(h('button', { id: 'reminder-close', type: 'button', class: 'btn', text: '知道了', onclick: () => close() }));
    mount(el.actions, acts);

    current = ctx;
    returnFocus = document.activeElement;
    el.modal.classList.remove('hidden');
    const first = el.actions.querySelector('button');
    if (first) first.focus();
  }

  function close() {
    const el = modalEls();
    if (!el.modal) return;
    el.modal.classList.add('hidden');
    current = null;
    if (returnFocus && returnFocus.focus && document.contains(returnFocus)) returnFocus.focus();
    returnFocus = null;
    setTimeout(tick, 0); // 还有到期的提醒就继续显示下一条
  }

  function showTest() {
    if (current) return;
    openModal({ rule: { id: 'test', title: '测试提醒', kind: 'daily', source: { status: 'demo' } }, kind: 'test', test: true });
  }

  // ---------- 操作 ----------
  function mutateInst(ruleId, mutator) {
    const st = loadState();
    const key = ruleId + '|' + dateKey();
    const inst = st.inst[key] || (st.inst[key] = blankInst());
    mutator(inst, st);
    if (!saveState(st)) return false;
    Bus.emit('reminders');
    return true;
  }

  function canSnooze(rule, inst, cap, now) {
    if (rule.kind === 'summary') return false;
    if ((inst ? inst.count : 0) >= cap) return false;
    if (rule.kind === 'event') return snoozeTarget(rule, now) > now;
    return true;
  }

  // 稍后提醒的时间：默认 10 分钟；限时活动不晚于结束前 1 分钟
  function snoozeTarget(rule, now) {
    const t = new Date(now.getTime() + num('snoozeMinutes', 10) * 60000);
    if (rule.kind === 'event') {
      const end = new Date(now);
      const e = toMinutes(rule.end) - 1;
      end.setHours(Math.floor(e / 60), e % 60, 0, 0);
      if (end < t) return end;
    }
    return t;
  }

  function complete(ruleId) {
    return mutateInst(ruleId, inst => { inst.done = true; inst.snoozeUntil = null; });
  }

  function reopen(ruleId) {
    return mutateInst(ruleId, inst => { inst.done = false; });
  }

  function snooze(ruleId) {
    const rule = rules.find(r => r.id === ruleId);
    if (!rule) return false;
    const now = Clock.now();
    const st = loadState();
    const inst = st.inst[ruleId + '|' + dateKey(now)] || blankInst();
    if (!canSnooze(rule, inst, capOf(rule), now)) return false;
    return mutateInst(ruleId, i => {
      i.snoozeSeq += 1;
      i.snoozeUntil = snoozeTarget(rule, now).toISOString();
    });
  }

  function setEnabled(ruleId, enabled) {
    const st = loadState();
    if (enabled) delete st.disabled[ruleId]; else st.disabled[ruleId] = true;
    if (!saveState(st)) return false;
    Bus.emit('reminders');
    return true;
  }

  // ---------- 供首页显示 ----------
  function todayRows() {
    const now = Clock.now();
    const st = loadState();
    const order = { active: 0, upcoming: 1, done: 2, expired: 3, off: 4 };
    return sortedRules().filter(r => r.kind !== 'summary').map(rule => {
      const row = evalRule(rule, now, st);
      row.canSnooze = row.status !== 'done' && row.status !== 'expired' && row.status !== 'off' && canSnooze(rule, row.inst, row.cap, now);
      row.snoozeUntil = row.inst.snoozeUntil && new Date(row.inst.snoozeUntil) > now ? row.inst.snoozeUntil : null;
      row.enabled = !st.disabled[rule.id];
      return row;
    }).sort((a, b) => (order[a.status] - order[b.status]) || ((b.rule.important ? 1 : 0) - (a.rule.important ? 1 : 0)));
  }

  // 两张养成卡的汇总提醒状态：今天是否已经提醒过
  function summaryStatus(cardId) {
    const rule = rules.find(r => r.kind === 'summary' && r.card === cardId);
    if (!rule) return null;
    const row = evalRule(rule, Clock.now(), loadState());
    return { rule, status: row.status, count: row.inst.count, at: rule.at, left: row.n, enabled: row.status !== 'off' };
  }

  function init() {
    rules = parseRules();
    Bus.on('data', () => { rules = parseRules(); Bus.emit('reminders'); tick(); });
    ['prefs', 'session', 'cards', 'route', 'history'].forEach(evt => Bus.on(evt, () => setTimeout(tick, 0)));
    document.addEventListener('visibilitychange', () => { if (!document.hidden) tick(); });
    document.addEventListener('keydown', e => { if (e.key === 'Escape' && current) close(); });
    const modal = document.getElementById('reminder-modal');
    modal.addEventListener('click', e => { if (e.target.id === 'reminder-modal') close(); });
    tick();
    pollTimer = setInterval(tick, 30 * 1000);
  }

  return {
    init, tick, showTest, complete, reopen, snooze, setEnabled, todayRows, summaryStatus,
    blockReason: () => blockReason(Clock.now()), blockText: r => BLOCK_TEXT[r] || '',
    lastError: () => lastError, isOpen: () => !!current, rules: () => rules.slice()
  };
})();
