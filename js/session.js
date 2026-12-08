// 单局状态：同一时间只保留一局进行中，刷新后恢复；结束保存按局 ID 幂等（同一局只有一条历史）。
// 局势字段为 null 表示"未知"，false 和 0 是真实的值，不能混为一谈。
const ITEM_IDS = ['grow', 'magnet', 'guide', 'time'];
const STAGE_IDS = ['open', 'mid', 'stuck', 'sprint'];
const RESULT_IDS = ['clear', 'close', 'fail', 'quit'];
const EFFECT_IDS = ['helped', 'nohelp', 'missed'];
const REMAINING_IDS = ['few', 'some', 'many'];
const STOCK_IDS = ['available', 'out', 'unknown'];

function blankSituation() {
  return {
    grown: null,        // 黑洞是否已变大
    bigNearby: null,    // 附近是否有暂时吞不下的大目标
    growClears: null,   // 玩家认为变大后能否清理一片
    scattered: null,    // 小目标是否分散
    cantFind: null,     // 是否找不到目标或反复绕圈
    remaining: null,    // few / some / many
    timeCritical: null, // 玩家报告时间告急
    timeHalf: null,     // 玩家确认剩余时间不超过本局一半
    secondsLeft: null   // 玩家手动填写的剩余秒数
  };
}

function blankStock() {
  return { grow: 'unknown', magnet: 'unknown', guide: 'unknown', time: 'unknown' };
}

const SITUATION_KINDS = {
  grown: 'bool', bigNearby: 'bool', growClears: 'bool', scattered: 'bool', cantFind: 'bool',
  timeCritical: 'bool', timeHalf: 'bool', remaining: 'enum', secondsLeft: 'num'
};

// 把存储里读出的数据规整成合法的局势；非法值当作未知
function normalizeSituation(raw) {
  const out = blankSituation();
  if (!raw || typeof raw !== 'object') return out;
  Object.keys(SITUATION_KINDS).forEach(k => {
    const v = raw[k], kind = SITUATION_KINDS[k];
    if (kind === 'bool' && typeof v === 'boolean') out[k] = v;
    else if (kind === 'enum' && REMAINING_IDS.includes(v)) out[k] = v;
    else if (kind === 'num' && typeof v === 'number' && isFinite(v) && v >= 0) out[k] = Math.floor(v);
  });
  return out;
}

function normalizeStock(raw) {
  const out = blankStock();
  if (raw && typeof raw === 'object') ITEM_IDS.forEach(i => { if (STOCK_IDS.includes(raw[i])) out[i] = raw[i]; });
  return out;
}

// 最近一条建议的快照：只保留文字类字段，来自存储的内容一律按纯文本处理
function normalizeAdviceSnap(raw) {
  if (!raw || typeof raw !== 'object' || typeof raw.text !== 'string' || !raw.text) return null;
  return {
    text: raw.text.slice(0, 200),
    reason: typeof raw.reason === 'string' ? raw.reason.slice(0, 400) : '',
    facts: Array.isArray(raw.facts) ? raw.facts.filter(x => typeof x === 'string').slice(0, 14).map(x => x.slice(0, 60)) : [],
    type: typeof raw.type === 'string' ? raw.type.slice(0, 20) : '',
    stage: STAGE_IDS.includes(raw.stage) ? raw.stage : null,
    manual: raw.manual === true,
    at: typeof raw.at === 'string' ? raw.at : ''
  };
}

function normalizeSession(raw) {
  if (!raw || typeof raw !== 'object' || typeof raw.id !== 'string' || !raw.id) return null;
  const s = {
    v: 1,
    id: raw.id,
    startedAt: typeof raw.startedAt === 'string' ? raw.startedAt : new Date().toISOString(),
    phase: raw.phase === 'after' ? 'after' : 'playing',
    stage: STAGE_IDS.includes(raw.stage) ? raw.stage : null,
    promptedStages: Array.isArray(raw.promptedStages) ? raw.promptedStages.filter(x => STAGE_IDS.includes(x)) : [],
    situation: normalizeSituation(raw.situation),
    stock: normalizeStock(raw.stock),
    items: [],
    result: RESULT_IDS.includes(raw.result) ? raw.result : null,
    endedAt: typeof raw.endedAt === 'string' ? raw.endedAt : null,
    note: typeof raw.note === 'string' ? raw.note.slice(0, 200) : '',
    toneOverride: TONES[raw.toneOverride] ? raw.toneOverride : null,
    goal: typeof raw.goal === 'string' ? raw.goal.slice(0, 60) : '',
    progress: raw.progress && typeof raw.progress.text === 'string' ? { text: raw.progress.text.slice(0, 120) } : null,
    lastAdvice: normalizeAdviceSnap(raw.lastAdvice),
    savedAt: typeof raw.savedAt === 'string' ? raw.savedAt : null,
    source: 'manual'
  };
  if (Array.isArray(raw.items)) {
    raw.items.forEach(it => {
      if (!it || typeof it.id !== 'string' || !ITEM_IDS.includes(it.item)) return;
      s.items.push({
        id: it.id,
        sessionId: s.id,
        item: it.item,
        stage: STAGE_IDS.includes(it.stage) ? it.stage : null,
        usedAt: typeof it.usedAt === 'string' ? it.usedAt : s.startedAt,
        situation: normalizeSituation(it.situation),
        effect: EFFECT_IDS.includes(it.effect) ? it.effect : null,
        source: 'manual'
      });
    });
  }
  return s;
}

const Session = (function () {
  let cur = null;

  function init() {
    const raw = Store.get('session', null);
    cur = normalizeSession(raw);
    if (raw != null && !cur && !Store.errors.includes('session')) Store.errors.push('session');
    Bus.emit('session', cur);
  }

  // silent=true：只落盘不通知页面重渲染。文本输入框用它，避免失焦时重绘把紧接着的按钮点击吞掉。
  function commit(next, silent) {
    if (!Store.set('session', next)) return false;
    cur = next;
    if (!silent) Bus.emit('session', cur);
    return true;
  }

  function update(mutator, silent) {
    if (!cur) return false;
    const next = clone(cur);
    mutator(next);
    return commit(next, silent);
  }

  function start() {
    if (cur) return { ok: true, session: cur, existing: true };
    const prefs = getPrefs();
    const goal = Store.get('goal', null);
    const s = normalizeSession({
      id: uid('run'),
      startedAt: new Date().toISOString(),
      toneOverride: prefs.pendingTone,
      goal: goal && goal.date === dateKey() && typeof goal.text === 'string' ? goal.text : ''
    });
    if (!commit(s)) return { ok: false, error: '浏览器没有允许写入本地存储，这一局没能创建。可以检查是否在隐私模式，或清理一下站点数据后再试。' };
    updatePrefs({ pendingTone: null, quiet: false });
    return { ok: true, session: cur, existing: false };
  }

  // 切换阶段；返回 { ok, first }，first 表示这个阶段本局还没提示过
  function setStage(stage) {
    if (!cur || !STAGE_IDS.includes(stage)) return { ok: false, first: false };
    const first = !cur.promptedStages.includes(stage);
    const ok = update(s => { s.stage = stage; });
    return { ok, first };
  }

  // 阶段提示真正显示后记一笔：已提示阶段 + 最近一条建议，一次写入
  function recordPrompt(stage, snapshot) {
    if (!cur) return false;
    return update(s => {
      if (stage && !s.promptedStages.includes(stage)) s.promptedStages.push(stage);
      s.lastAdvice = normalizeAdviceSnap(snapshot);
    });
  }

  // 悬浮窗"我卡住了/时间快到了"：阶段和局势一次改完
  function report(stage, situationPatch) {
    if (!cur || !STAGE_IDS.includes(stage)) return false;
    return update(s => {
      s.stage = stage;
      s.situation = normalizeSituation(Object.assign({}, s.situation, situationPatch || {}));
    });
  }

  function setSituation(patch, silent) {
    return update(s => { s.situation = normalizeSituation(Object.assign({}, s.situation, patch)); }, silent);
  }

  function setStock(item, state) {
    if (!ITEM_IDS.includes(item) || !STOCK_IDS.includes(state)) return false;
    return update(s => { s.stock[item] = state; });
  }

  function setLastAdvice(adv) {
    return update(s => { s.lastAdvice = normalizeAdviceSnap(adv); });
  }

  // 玩家点"用了"才写记录；建议本身不扣库存。1.5 秒内对同一道具的重复点击只记一次。
  function recordItem(item) {
    if (!cur || !ITEM_IDS.includes(item)) return null;
    const last = cur.items[cur.items.length - 1];
    if (last && last.item === item && Date.now() - new Date(last.usedAt).getTime() < 1500) return last;
    const rec = {
      id: uid('use'), sessionId: cur.id, item, stage: cur.stage,
      usedAt: new Date().toISOString(), situation: clone(cur.situation), effect: null, source: 'manual'
    };
    return update(s => { s.items.push(rec); }) ? rec : null;
  }

  function setEffect(recordId, effect) {
    if (effect !== null && !EFFECT_IDS.includes(effect)) return false;
    return update(s => {
      const r = s.items.find(x => x.id === recordId);
      if (r) r.effect = effect;
    });
  }

  function removeItemRecord(recordId) {
    return update(s => { s.items = s.items.filter(x => x.id !== recordId); });
  }

  function setTone(tone) {
    return update(s => { s.toneOverride = TONES[tone] ? tone : null; });
  }

  function finish(result) {
    if (!cur || !RESULT_IDS.includes(result)) return false;
    return update(s => {
      s.phase = 'after';
      s.result = result;
      if (!s.endedAt) s.endedAt = new Date().toISOString();
      if (result !== 'clear') s.progress = null;
    });
  }

  function setNote(note) {
    return update(s => { s.note = String(note || '').slice(0, 200); }, true);
  }

  function setProgress(text) {
    return update(s => { s.progress = text ? { text: String(text).slice(0, 120) } : null; });
  }

  // 保存历史：按局 ID 更新或新增，重复调用只会得到同一条记录
  function save(sessionId, note) {
    const hist = History.all();
    const existing = hist.find(r => r.id === sessionId);
    if (!cur || cur.id !== sessionId) {
      return existing ? { ok: true, already: true, record: existing } : { ok: false, error: '找不到这一局，可能已经保存过了。' };
    }
    if (!cur.result) return { ok: false, error: '请先选择这一局的结果（通关、差一点、未通关或提前结束）。' };
    const rec = clone(cur);
    rec.note = String(note != null ? note : cur.note).slice(0, 200);
    rec.savedAt = new Date().toISOString();
    rec.phase = 'saved';
    const idx = hist.findIndex(r => r.id === rec.id);
    if (idx >= 0) hist[idx] = rec; else hist.push(rec);
    if (!History.write(hist)) return { ok: false, error: '保存失败：浏览器没有允许写入本地存储。这一局和你填的内容还在，可以再点一次保存。' };
    Store.remove('session');
    cur = null;
    Bus.emit('session', null);
    Bus.emit('history');
    return { ok: true, already: false, record: rec };
  }

  // 放弃当前局但不写历史（仅用于进行中误点的情况）
  function discard() {
    Store.remove('session');
    cur = null;
    Bus.emit('session', null);
    return true;
  }

  return {
    init, current: () => cur, start, setStage, recordPrompt, report, setSituation, setStock, setLastAdvice,
    recordItem, setEffect, removeItemRecord, setTone, finish, setNote, setProgress, save, discard
  };
})();

// 历史记录：已保存的局，新到旧
const History = {
  all() {
    const raw = Store.get('history', []);
    if (!Array.isArray(raw)) { if (!Store.errors.includes('history')) Store.errors.push('history'); return []; }
    const seen = new Set();
    const out = [];
    raw.forEach(r => {
      const n = normalizeSession(r);
      if (!n || seen.has(n.id)) return;
      seen.add(n.id);
      n.savedAt = typeof r.savedAt === 'string' ? r.savedAt : n.endedAt;
      n.phase = 'saved';
      out.push(n);
    });
    return out;
  },
  sorted() {
    return History.all().sort((a, b) => String(b.savedAt || b.startedAt).localeCompare(String(a.savedAt || a.startedAt)));
  },
  write(list) { return Store.set('history', list); },
  remove(id) {
    const ok = History.write(History.all().filter(r => r.id !== id));
    if (ok) Bus.emit('history');
    return ok;
  }
};
