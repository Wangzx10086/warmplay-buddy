// 局外管家首页：今日目标、今日待办、两张进度卡、最近记录、开始陪玩
// 首页不会启动或操控游戏；"开始陪玩"只创建一局本地记录并展开陪玩面板。
const STATUS_TEXT = { active: '进行中', upcoming: '未开始', done: '已完成', expired: '已过期', off: '已关闭' };

function renderTodoRow(row) {
  const rule = row.rule;
  const now = Clock.now();
  const meta = [row.timeText];
  if (row.status !== 'off') meta.push('今天已提醒 ' + row.inst.count + '/' + row.cap + ' 次');
  if (row.snoozeUntil) meta.push('稍后提醒 ' + hhmm(new Date(row.snoozeUntil)));
  const buttons = [];
  if (row.status === 'done') {
    buttons.push(h('button', { type: 'button', class: 'btn small', text: '重新打开', 'data-fk': 'td-' + rule.id + '-reopen', onclick: () => Reminders.reopen(rule.id) }));
  } else if (row.status === 'expired') {
    // 已过期只显示状态，不再有任何会弹窗的操作
  } else if (row.status !== 'off') {
    buttons.push(h('button', { type: 'button', class: 'btn small primary', text: '完成', 'data-fk': 'td-' + rule.id + '-done', onclick: () => Reminders.complete(rule.id) }));
    if (row.canSnooze) {
      buttons.push(h('button', { type: 'button', class: 'btn small', text: '稍后处理', 'data-fk': 'td-' + rule.id + '-snz', onclick: () => Reminders.snooze(rule.id) }));
    }
  }
  if (row.status !== 'expired' && row.status !== 'done') {
    buttons.push(h('button', {
      type: 'button', class: 'btn small', 'data-fk': 'td-' + rule.id + '-toggle',
      text: row.enabled ? '关闭这条提醒' : '重新开启',
      onclick: () => Reminders.setEnabled(rule.id, !row.enabled)
    }));
  }
  return h('li', { class: 'todo ' + row.status },
    h('div', { class: 'todo-main' },
      h('div', { class: 'todo-title' },
        h('strong', { text: rule.title }),
        chip(STATUS_TEXT[row.status] || '', 'st-' + row.status),
        rule.important ? chip('重要截止', 'important') : null,
        sourceChip(rule.source && rule.source.status)),
      h('small', { class: 'muted', text: meta.join(' · ') + (rule.reward ? ' · ' + rule.reward : '') })),
    h('div', { class: 'btn-row tight todo-actions' }, buttons));
}

function renderProgressItem(card, it) {
  if (it.kind === 'note') {
    const input = h('input', { type: 'text', maxlength: '40', value: it.note || '', placeholder: '知道了再填，例如 20:00', 'aria-label': it.label, 'data-fk': 'note-' + it.id });
    return h('li', { class: 'pitem' },
      h('div', { class: 'pitem-head' }, h('span', { text: it.label }), h('strong', { text: it.note || it.pendingText }), sourceChip(it.source)),
      h('div', { class: 'tone-cmd' }, input,
        h('button', { type: 'button', class: 'btn small', text: '保存', 'data-fk': 'note-save-' + it.id, onclick: () => { Cards.setNote(it.id, input.value); } })),
      h('small', { class: 'muted', text: '未核实的刷新时间不填也可以，不会当成事实。' }));
  }
  const pct = Math.min(100, Math.round(it.progress / it.target * 100));
  const num = h('input', { type: 'number', min: '0', value: String(it.progress), 'aria-label': it.label + ' 进度', class: 'num-input', 'data-fk': 'num-' + it.id });
  return h('li', { class: 'pitem' + (it.done ? ' done' : '') },
    h('div', { class: 'pitem-head' },
      h('span', { text: it.label }),
      h('strong', { text: it.progress + '/' + it.target + ' ' + it.unit + (it.done ? ' · 已完成' : '') }),
      sourceChip(it.source)),
    h('div', { class: 'bar', role: 'progressbar', 'aria-valuemin': '0', 'aria-valuemax': String(it.target), 'aria-valuenow': String(Math.min(it.progress, it.target)), 'aria-label': it.label },
      h('span', { style: 'width:' + pct + '%' })),
    h('div', { class: 'btn-row tight' },
      h('button', { type: 'button', class: 'btn small', text: '−1', 'data-fk': 'm-' + it.id, onclick: () => Cards.setProgress(it.id, it.progress - 1, it.target), disabled: it.progress <= 0 }),
      h('button', { type: 'button', class: 'btn small', text: '+1', 'data-fk': 'p-' + it.id, onclick: () => Cards.setProgress(it.id, it.progress + 1, it.target) }),
      num,
      h('button', { type: 'button', class: 'btn small', text: '设为这个数', 'data-fk': 'set-' + it.id, onclick: () => Cards.setProgress(it.id, num.value, it.target) }),
      h('button', { type: 'button', class: 'btn small' + (it.done ? '' : ' primary'), text: it.done ? '取消完成' : '标记完成', 'data-fk': 'dn-' + it.id, onclick: () => Cards.setDone(it.id, !it.done, it.target) })));
}

function renderProgressCard(cardId) {
  const v = Cards.view(cardId);
  if (!v) return h('div', { class: 'card' }, h('h2', { text: cardId }), h('p', { class: 'hint error', text: '没有找到这张卡片的配置，已跳过。' }));
  const sum = Reminders.summaryStatus(cardId);
  let sumText = '';
  if (sum) {
    if (sum.status === 'off') sumText = '每日汇总提醒已关闭。';
    else if (sum.status === 'done') sumText = '今天的项目都完成了，不再提醒。';
    else if (sum.count >= 1) sumText = '今天的汇总提醒已出现过一次，不会重复。';
    else sumText = '每日汇总提醒：' + sum.at + ' 之后出现一次（页面开着、且不在安静时段或陪玩中时）。';
  }
  return h('div', { class: 'card progress-card' },
    h('div', { class: 'card-head' }, h('h2', { text: v.name }), sourceChip(v.status)),
    h('p', { class: 'summary-line', text: Cards.summaryLine(cardId) }),
    h('ul', { class: 'pitems' }, v.items.map(it => renderProgressItem(v, it))),
    h('p', { class: 'hint', text: v.source + '。' + v.resetNote }),
    sumText ? h('p', { class: 'hint', text: sumText }) : null,
    sum && sum.rule ? h('div', { class: 'btn-row tight' },
      h('button', {
        type: 'button', class: 'btn small', 'data-fk': 'sum-' + cardId,
        text: sum.enabled ? '关闭这张卡的汇总提醒' : '重新开启汇总提醒',
        onclick: () => Reminders.setEnabled(sum.rule.id, !sum.enabled)
      })) : null);
}

function renderRecentRows() {
  const list = History.sorted().slice(0, 3);
  if (!list.length) return h('p', { class: 'placeholder', text: '还没有记录。开始一局陪玩并保存后，会出现在这里。' });
  return h('ul', { class: 'recent' }, list.map(r => h('li', {},
    h('strong', { text: resultLabel(r.result) || '未选结果' }),
    h('span', { class: 'muted', text: ' · ' + formatTime(r.savedAt || r.startedAt) + ' · 道具记录 ' + r.items.length + ' 条' }),
    r.goal ? h('div', { class: 'muted', text: '目标：' + r.goal }) : null)));
}

function renderHome() {
  const root = document.getElementById('home-root');
  if (!root) return;
  keepFocus(root, () => {
    const p = getPersona();
    const s = Session.current();
    const reason = Reminders.blockReason();
    const rows = Reminders.todayRows();
    const saved = Companion.lastSaved();
    const rest = Companion.restNote();
    const pendingToneNote = !s && getPrefs().pendingTone ? '下一局会先用“' + TONES[getPrefs().pendingTone].name + '”语气。' : '';

    mount(root,
      h('div', { class: 'card hero' },
        h('img', { class: 'avatar', src: avatarSrc(p.avatar, Companion.moodNow() === 'comfort' ? 'comfort' : (Companion.moodNow() === 'cheer' ? 'cheer' : '')), alt: AVATAR_NAMES[p.avatar] }),
        h('div', { class: 'hero-main' },
          h('div', { class: 'bubble', text: p.name + '：' + say('reminder', 'greet') + (p.catchphrase ? ' ' + p.catchphrase : '') }),
          h('div', { class: 'btn-row' },
            h('button', { id: 'btn-start', type: 'button', class: 'btn primary big', text: s ? '回到当前这一局' : '开始陪玩', onclick: () => Companion.startRun() }),
            h('button', { id: 'test-reminder', type: 'button', class: 'btn', text: '测试提醒', onclick: () => Reminders.showTest() })),
          h('p', { class: 'hint', text: '“开始陪玩”只会展开陪玩面板，不会启动或操控抖音游戏。' + pendingToneNote }),
          saved ? h('p', { class: 'banner ok', role: 'status' }, '已保存这一局（' + resultLabel(saved.result) + '）。', saved.nudge ? ' ' + saved.nudge : '',
            ' ', h('button', { type: 'button', class: 'link', text: '知道了', onclick: () => Companion.clearBanner() })) : null,
          rest ? h('p', { class: 'banner', role: 'status' }, rest,
            s ? [' ', h('button', { type: 'button', class: 'link', text: '回去继续处理记录', onclick: () => Router.go('play') })] : null) : null)),
      Store.errors.length ? h('p', { class: 'banner error', role: 'alert', text: '有一部分本地数据读不出来（' + Store.errors.join('、') + '），已按空数据继续，其他数据不受影响。' }) : null,
      buildGoalCard(),
      h('div', { class: 'card' },
        h('div', { class: 'card-head' }, h('h2', { text: '今日待办' }), h('span', { class: 'muted', text: todayText() })),
        reason ? h('p', { class: 'banner', role: 'status', text: Reminders.blockText(reason) }) : null,
        Reminders.lastError() ? h('p', { class: 'banner error', role: 'alert', text: Reminders.lastError() }) : null,
        rows.length ? h('ul', { class: 'todos' }, rows.map(renderTodoRow)) : h('p', { class: 'placeholder', text: '没有读到待办配置。可以检查 data/sample-activities.json。' }),
        h('p', { class: 'hint', text: '活动名称、时间和奖励都是演示数据，不代表游戏内真实活动。同一条提醒一天最多出现 2 次，标为“重要截止”的最多 3 次；页面关闭后不会提醒。' })),
      renderProgressCard('house'),
      renderProgressCard('duck'),
      h('div', { class: 'card' },
        h('div', { class: 'card-head' }, h('h2', { text: '最近记录' }),
          h('button', { type: 'button', class: 'btn small', text: '全部记录', onclick: () => Router.go('history') })),
        renderRecentRows()));
  });
}

function initHome() {
  let pending = false;
  const schedule = () => {
    if (pending) return;
    pending = true;
    requestAnimationFrame(() => { pending = false; renderHome(); });
  };
  ['data', 'persona', 'tone', 'prefs', 'session', 'cards', 'goal', 'history', 'reminders', 'companion', 'route'].forEach(e => Bus.on(e, schedule));
  renderHome();
}
