// 露娜小屋 / 萌鸭乐园 进度卡状态
// 条目的目标值、单位、来源来自 data/luna-game-config.json（全部是演示数据）；
// 玩家的进度、完成状态、手动编辑保存在本地。每日条目按本地自然日重置，长期条目不重置。
const Cards = (function () {
  function config(cardId) {
    return (Data.config.progressCards || {})[cardId] || null;
  }

  // 读取状态并执行"跨日重置"。返回 {date, items:{id:{progress, done, target, source, note}}}
  function load() {
    const raw = Store.get('cards', null);
    const st = { v: 1, date: dateKey(), items: {} };
    if (raw && typeof raw === 'object' && raw.items && typeof raw.items === 'object') {
      Object.keys(raw.items).forEach(id => {
        const it = raw.items[id];
        if (!it || typeof it !== 'object') return;
        const clean = {};
        if (typeof it.progress === 'number' && isFinite(it.progress) && it.progress >= 0) clean.progress = Math.floor(it.progress);
        if (typeof it.target === 'number' && isFinite(it.target) && it.target > 0) clean.target = Math.floor(it.target);
        if (typeof it.done === 'boolean') clean.done = it.done;
        if (typeof it.note === 'string') clean.note = it.note.slice(0, 40);
        if (it.source === 'manual') clean.source = 'manual';
        st.items[id] = clean;
      });
      const prevDate = typeof raw.date === 'string' ? raw.date : st.date;
      if (prevDate !== st.date) resetDaily(st);
    }
    return st;
  }

  function resetDaily(st) {
    Object.keys(Data.config.progressCards || {}).forEach(cid => {
      (config(cid).items || []).forEach(it => {
        if (it.daily && st.items[it.id]) {
          delete st.items[it.id].progress;
          delete st.items[it.id].done;
        }
      });
    });
  }

  function save(st) { return Store.set('cards', st); }

  // 合并配置与玩家状态，得到用于显示的条目
  function view(cardId) {
    const cfg = config(cardId);
    if (!cfg) return null;
    const st = load();
    const items = (cfg.items || []).map(it => {
      const s = st.items[it.id] || {};
      if (it.kind === 'note') {
        const note = s.note || null;
        return { id: it.id, kind: 'note', label: it.label, note, pendingText: it.pendingText || '待确认', source: note ? 'manual' : 'pending', daily: false };
      }
      const target = s.target || it.target;
      const progress = typeof s.progress === 'number' ? s.progress : (it.progress || 0);
      const done = s.done === true || progress >= target;
      const edited = s.source === 'manual' || typeof s.progress === 'number' || typeof s.target === 'number';
      return {
        id: it.id, kind: it.kind, label: it.label, unit: it.unit, daily: !!it.daily,
        target, progress, done, source: edited ? 'manual' : (cfg.status || 'demo')
      };
    });
    return { id: cardId, name: cfg.name, status: cfg.status || 'demo', source: cfg.source, resetNote: cfg.resetNote, items };
  }

  function patch(itemId, change) {
    const st = load();
    st.items[itemId] = Object.assign({}, st.items[itemId], change, { source: 'manual' });
    const ok = save(st);
    if (ok) Bus.emit('cards');
    return ok;
  }

  function setProgress(itemId, value, target) {
    const v = Math.max(0, Math.floor(Number(value)));
    if (!isFinite(v)) return false;
    return patch(itemId, { progress: v, done: v >= target });
  }

  function setDone(itemId, done, target) {
    return patch(itemId, done ? { done: true, progress: target } : { done: false, progress: 0 });
  }

  function setNote(itemId, text) {
    return patch(itemId, { note: String(text || '').trim().slice(0, 40) });
  }

  // 每日汇总只数"每日"条目里还没完成的
  function incompleteDaily(cardId) {
    const v = view(cardId);
    if (!v) return 0;
    return v.items.filter(i => i.kind !== 'note' && i.daily && !i.done).length;
  }

  function summaryLine(cardId) {
    const v = view(cardId);
    if (!v) return '';
    const daily = v.items.filter(i => i.kind !== 'note' && i.daily);
    const done = daily.filter(i => i.done).length;
    return daily.length ? '今日 ' + done + '/' + daily.length + ' 项完成' : '暂无每日项目';
  }

  return { config, view, setProgress, setDone, setNote, incompleteDaily, summaryLine, load };
})();
