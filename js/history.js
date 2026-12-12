// 历史记录：按新到旧列出已保存的局，可展开道具使用详情，可删除
let historyOpenId = null;

function renderHistoryItem(r) {
  const open = historyOpenId === r.id;
  const cleared = r.result === 'clear';
  return h('li', { class: 'hist' + (open ? ' open' : '') },
    h('div', { class: 'hist-head' },
      h('div', {},
        h('strong', { text: resultLabel(r.result) || '未选结果' }),
        chip(cleared ? '通关' : (r.result === 'close' ? '差一点' : '已记录'), cleared ? 'st-done' : ''),
        h('div', { class: 'muted', text: formatTime(r.savedAt || r.startedAt) + ' · 道具记录 ' + r.items.length + ' 条' + (r.goal ? ' · 目标：' + r.goal : '') })),
      h('button', {
        type: 'button', class: 'btn small', 'data-fk': 'h-' + r.id, 'aria-expanded': open ? 'true' : 'false',
        text: open ? '收起' : '看详情', onclick: () => { historyOpenId = open ? null : r.id; renderHistory(); }
      })),
    open ? h('div', { class: 'hist-body' },
      h('p', { class: 'muted', text: '局 ID：' + r.id + ' · 来源：手动记录' }),
      r.progress ? h('p', { class: 'banner ok', text: '小进步：' + r.progress.text }) : null,
      r.note ? h('p', {}, h('strong', { text: '当时的感受：' }), r.note) : h('p', { class: 'muted', text: '没有留下感受。' }),
      h('h3', { text: '道具使用' }),
      r.items.length
        ? h('ul', { class: 'use-list' }, r.items.map(it => itemRecordRow(it, false)))
        : h('p', { class: 'muted', text: '这一局没有记录道具使用。' }),
      r.items.length && r.items.some(it => it.situation && describeSituation(it.situation, null).length)
        ? h('details', {}, h('summary', { text: '使用时你填写的局势' }),
            h('ul', { class: 'facts' }, r.items.filter(it => describeSituation(it.situation, null).length).map(it =>
              h('li', { text: gameItem(it.item).name + '：' + describeSituation(it.situation, it.stage).join('；') }))))
        : null,
      r.lastAdvice ? h('p', { class: 'muted', text: '最后一条建议：' + r.lastAdvice.text }) : null,
      h('div', { class: 'btn-row tight' },
        h('button', {
          type: 'button', class: 'btn small', text: '删除这条记录', 'data-fk': 'hd-' + r.id,
          onclick: () => { if (confirm('删除这条记录后无法恢复，确定吗？')) { if (!History.remove(r.id)) flashHistory('删除失败：浏览器没有允许写入本地存储。', true); } }
        }))) : null);
}

let historyNote = null;
function flashHistory(text, isError) {
  historyNote = { text, error: !!isError };
  renderHistory();
}

function renderHistory() {
  const root = document.getElementById('history-root');
  if (!root) return;
  keepFocus(root, () => {
    const list = History.sorted();
    mount(root,
      h('div', { class: 'card' },
        h('div', { class: 'card-head' }, h('h2', { text: '历史记录' }), h('span', { class: 'muted', text: list.length ? '共 ' + list.length + ' 局，新的在前' : '' })),
        historyNote ? h('p', { class: 'banner' + (historyNote.error ? ' error' : ''), role: historyNote.error ? 'alert' : 'status', text: historyNote.text }) : null,
        list.length
          ? h('ul', { class: 'hist-list' }, list.map(renderHistoryItem))
          : h('div', { class: 'empty' },
              h('p', { class: 'placeholder', text: '还没有记录。去“陪玩”开始一局，结束后点“保存这一局”，就会出现在这里。' }),
              h('button', { type: 'button', class: 'btn primary', text: '开始陪玩', onclick: () => Companion.startRun() })),
        h('p', { class: 'hint', text: '记录只保存在这个浏览器里，没有上传。道具使用样本太少时，不会生成“习惯总结”（后续阶段再做）。' })));
  });
}

function initHistory() {
  let pending = false;
  const schedule = () => { if (!pending) { pending = true; requestAnimationFrame(() => { pending = false; renderHistory(); }); } };
  Bus.on('history', () => { historyNote = null; schedule(); });
  Bus.on('data', schedule);
  renderHistory();
}
