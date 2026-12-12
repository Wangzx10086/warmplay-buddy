// 局内陪玩面板：四阶段入口、局势填写、道具建议、道具使用记录、局后流程
// 面板与悬浮角色调用同一组 Companion 动作，状态只在 Session 里。
let panelMsg = null;      // 面板里显示的最近一条话（悬浮气泡自动收起后仍保留）
let reasonOpenFor = null; // 展开了理由的那条话的 id

function triField(sit, key, label, fk) {
  return triState(label, sit[key], val => Session.setSituation({ [key]: val }), fk);
}

function choiceGroup(label, options, value, onPick, fk) {
  return h('div', { class: 'field-row' },
    h('span', { class: 'field-label', text: label }),
    h('div', { class: 'tri', role: 'group', 'aria-label': label },
      options.map(([text, val]) => h('button', {
        type: 'button', class: 'tri-btn', text, 'data-fk': fk + ':' + text,
        'aria-pressed': value === val ? 'true' : 'false', onclick: () => onPick(val)
      }))));
}

function renderMessage(m, s) {
  if (!m) {
    if (s && s.phase === 'playing' && s.lastAdvice) {
      return h('div', { class: 'card advice' },
        h('h2', { text: '上一条建议' }),
        h('p', { class: 'advice-text', text: s.lastAdvice.text }),
        h('p', { class: 'hint', text: '这是刷新前的最近一条建议。局势变了可以再点“给个建议”重新计算。' }));
    }
    return h('div', { class: 'card advice' },
      h('h2', { text: '建议' }),
      h('p', { class: 'placeholder', text: '选好阶段、填几项局势，再点“给个建议”。不填也可以，我会只问一个必要的信息。' }));
  }
  const open = reasonOpenFor === m.id;
  return h('div', { class: 'card advice' },
    h('h2', { text: '建议' }),
    h('p', { class: 'advice-text', text: m.text }),
    m.reason ? h('div', {},
      h('button', {
        type: 'button', class: 'link', 'data-fk': 'reason-toggle', 'aria-expanded': open ? 'true' : 'false',
        text: open ? '收起理由' : '为什么这么建议',
        onclick: () => { reasonOpenFor = open ? null : m.id; renderPlay(); }
      }),
      open ? h('div', { class: 'reason' },
        h('p', { text: m.reason }),
        m.facts && m.facts.length ? h('p', { class: 'muted', text: '依据你填写的：' + m.facts.join('；') }) : h('p', { class: 'muted', text: '你还没有填写任何局势，所以这条只是通用提示。' })) : null) : null,
    m.choices ? h('div', { class: 'btn-row tight' }, m.choices.map((c, i) => h('button', {
      type: 'button', class: 'btn small' + (i === 0 ? ' primary' : ''), text: c.label, 'data-fk': 'choice-' + i, onclick: () => c.run()
    }))) : null);
}

function itemRecordRow(r, editable) {
  const effects = [['未记录', null]].concat((Data.config.effects || []).map(e => [e.label, e.id]));
  return h('li', { class: 'use-row' },
    h('div', { class: 'use-head' },
      h('strong', { text: gameItem(r.item).name }),
      h('span', { class: 'muted', text: ' · ' + (r.stage ? stageName(r.stage) + '阶段' : '阶段未选') + ' · ' + hhmm(new Date(r.usedAt)) })),
    editable
      ? h('div', { class: 'tri wrap', role: 'group', 'aria-label': gameItem(r.item).name + ' 的效果' },
          effects.map(([text, val]) => h('button', {
            type: 'button', class: 'tri-btn', text, 'data-fk': 'eff-' + r.id + ':' + text,
            'aria-pressed': r.effect === val ? 'true' : 'false', onclick: () => Companion.setEffect(r.id, val)
          })).concat(h('button', { type: 'button', class: 'link', text: '删除这条', 'data-fk': 'del-' + r.id, onclick: () => Session.removeItemRecord(r.id) })))
      : h('p', { class: 'muted', text: '效果：' + effectLabel(r.effect) }));
}

function renderPlayingView(s) {
  const sit = s.situation;
  const prefs = getPrefs();
  const stageBtns = (Data.config.stages || []).map(st => h('button', {
    type: 'button', class: 'stage-btn', text: st.name, 'data-fk': 'stage-' + st.id,
    'aria-pressed': s.stage === st.id ? 'true' : 'false',
    onclick: () => Companion.enterStage(st.id)
  }));
  const stockBtns = (Data.config.items || []).map(it => choiceGroup(
    it.name + ' 库存', [['未知', 'unknown'], ['可用', 'available'], ['用完', 'out']], s.stock[it.id],
    v => Session.setStock(it.id, v), 'stock-' + it.id));
  const secs = h('input', {
    type: 'number', min: '0', max: '600', inputmode: 'numeric', class: 'num-input', 'aria-label': '剩余秒数（你自己填写）',
    value: typeof sit.secondsLeft === 'number' ? String(sit.secondsLeft) : '', placeholder: '留空=未知', 'data-fk': 'secs'
  });
  secs.addEventListener('change', () => {
    const t = secs.value.trim();
    const n = Number(t);
    Session.setSituation({ secondsLeft: t === '' || !isFinite(n) || n < 0 ? null : n }, true);
  });
  const remainingOpts = [['未知', null]].concat((Data.config.remaining || []).map(r => [r.label, r.id]));

  return [
    h('div', { class: 'card' },
      h('div', { class: 'card-head' }, h('h2', { text: '陪玩中' }), chip('演示', 'src-demo')),
      h('p', { class: 'muted', text: '开始于 ' + formatTime(s.startedAt) + ' · 局 ID ' + s.id + (s.goal ? ' · 目标：' + s.goal : '') }),
      h('p', { class: 'hint', text: '你在抖音里玩，在这里点阶段、填局势。我只给文字建议，不会操作游戏，也读不到游戏画面。' }),
      h('div', { class: 'stages', role: 'group', 'aria-label': '局内阶段' }, stageBtns),
      h('p', { class: 'hint', text: '当前阶段：' + (s.stage ? stageName(s.stage) : '还没选') + '。同一阶段只主动提示一次，再次切回只更新布局。' }),
      h('div', { class: 'btn-row' },
        h('button', { type: 'button', class: 'btn primary', text: '给个建议', 'data-fk': 'ask', onclick: () => Companion.askAdvice() }),
        h('button', { type: 'button', class: 'btn', 'data-fk': 'quiet', text: prefs.quiet ? '恢复提示' : '先陪我待会儿', 'aria-pressed': prefs.quiet ? 'true' : 'false', onclick: () => Companion.setQuiet(!prefs.quiet) }),
        h('button', { type: 'button', class: 'btn', 'data-fk': 'float', text: prefs.floatVisible ? '隐藏悬浮角色' : '显示悬浮角色', onclick: () => updatePrefs({ floatVisible: !prefs.floatVisible }) })),
      prefs.quiet ? h('p', { class: 'banner', role: 'status', text: '安静陪伴中：不会主动弹气泡，但点“给个建议”仍然会回应。' }) : null),
    renderMessage(panelMsg, s),
    h('div', { class: 'card' },
      h('h2', { text: '现在的局势' }),
      h('p', { class: 'hint', text: '都是你自己判断后点选，不确定就留“未知”，我不会替你猜。' }),
      triField(sit, 'grown', '黑洞已经变大了吗', 'f-grown'),
      triField(sit, 'bigNearby', '附近有暂时吞不下的大目标', 'f-big'),
      sit.bigNearby === true ? triField(sit, 'growClears', '变大后能清理一片吗', 'f-clears') : null,
      triField(sit, 'scattered', '小目标比较分散', 'f-scatter'),
      triField(sit, 'cantFind', '找不到目标或在绕圈', 'f-find'),
      choiceGroup('还差多少目标', remainingOpts, sit.remaining, v => Session.setSituation({ remaining: v }), 'f-remain'),
      triField(sit, 'timeCritical', '时间告急', 'f-crit'),
      triField(sit, 'timeHalf', '剩余时间不超过本局一半', 'f-half'),
      h('div', { class: 'field-row' }, h('span', { class: 'field-label', text: '剩余秒数（选填）' }), secs,
        h('small', { class: 'muted', text: '你自己估的数，不是游戏读数。' })),
      h('h3', { text: '道具库存（你来标）' }),
      stockBtns),
    h('div', { class: 'card' },
      h('h2', { text: '用了道具' }),
      h('p', { class: 'hint', text: '建议不会扣库存。你在游戏里真的用了，再点下面的按钮记一笔，效果可以局后再补。' }),
      h('div', { class: 'btn-row tight' }, (Data.config.items || []).map(it => h('button', {
        type: 'button', class: 'btn small', text: '用了 ' + it.name, 'data-fk': 'use-' + it.id, onclick: () => Companion.useItem(it.id)
      }))),
      s.items.length ? h('ul', { class: 'use-list' }, s.items.map(r => itemRecordRow(r, true))) : h('p', { class: 'placeholder', text: '这一局还没有道具使用记录。' }),
      h('p', { class: 'hint', text: '道具名称和效果是待游戏内验证的设计假设（演示数据）。' })),
    h('div', { class: 'card' },
      h('h2', { text: '这一局结束了' }),
      h('div', { class: 'btn-row' }, (Data.config.results || []).map(r => h('button', {
        type: 'button', class: 'btn' + (r.id === 'clear' ? ' primary' : ''), text: r.id === 'close' ? '这局差一点' : (r.id === 'clear' ? '通关了' : r.label), 'data-fk': 'res-' + r.id,
        onclick: () => Companion.finishRun(r.id)
      }))),
      h('p', { class: 'hint', text: '选完结果后，我先回应你的心情，再决定要不要听建议。' }))
  ];
}

function renderAfterView(s) {
  const mood = Companion.moodNow();
  const p = getPersona();
  const prog = computeProgress(s);
  const msg = panelMsg || { text: say('result', s.result), choices: null };
  const noteBox = h('textarea', { id: 'run-note', rows: '3', maxlength: '200', placeholder: '想留一句感受也可以（选填，最多 200 字）', 'aria-label': '这一局的感受', 'data-fk': 'note' });
  noteBox.value = s.note || '';
  noteBox.addEventListener('input', () => Session.setNote(noteBox.value));
  const after = [];

  after.push(h('div', { class: 'card hero after' },
    h('img', { class: 'avatar', src: avatarSrc(p.avatar, mood === 'cheer' ? 'cheer' : (mood === 'comfort' ? 'comfort' : '')), alt: AVATAR_NAMES[p.avatar] }),
    h('div', { class: 'hero-main' },
      h('p', { class: 'muted', text: '结果：' + resultLabel(s.result) }),
      h('div', { class: 'bubble', text: p.name + '：' + msg.text }),
      msg.reason && reasonOpenFor === msg.id ? h('p', { class: 'hint', text: msg.reason }) : null,
      s.result !== 'clear' && s.result !== 'quit' ? h('div', { class: 'btn-row tight' },
        h('button', { type: 'button', class: 'btn small primary', text: '听一句建议', 'data-fk': 'tip', onclick: () => Companion.hearTip() }),
        h('button', { type: 'button', class: 'btn small', text: '先歇会儿', 'data-fk': 'rest', onclick: () => Companion.rest() })) : null,
      s.result === 'clear' && prog && !s.progress ? h('div', { class: 'btn-row tight' },
        h('button', { type: 'button', class: 'btn small primary', text: '记下这个小进步', 'data-fk': 'keep', onclick: () => Companion.keepProgress() })) : null,
      s.progress ? h('p', { class: 'banner ok', text: '已记下小进步：' + s.progress.text }) : null,
      msg.reason ? h('button', {
        type: 'button', class: 'link', 'data-fk': 'reason-toggle', text: reasonOpenFor === msg.id ? '收起理由' : '为什么这么建议',
        onclick: () => { reasonOpenFor = reasonOpenFor === msg.id ? null : msg.id; renderPlay(); }
      }) : null)));

  after.push(h('div', { class: 'card' },
    h('h2', { text: '道具使用与效果' }),
    s.items.length ? h('ul', { class: 'use-list' }, s.items.map(r => itemRecordRow(r, true))) : h('p', { class: 'placeholder', text: '这一局没有记录道具使用。没用也没关系。' }),
    h('p', { class: 'hint', text: '样本不足时，我不会据此总结你的习惯。' })));

  after.push(h('div', { class: 'card' },
    h('h2', { text: '保存这一局' }),
    noteBox,
    h('div', { class: 'btn-row' },
      h('button', { id: 'save-run', type: 'button', class: 'btn primary', text: '保存这一局', 'data-fk': 'save', onclick: () => Companion.saveRun(s.id, noteBox.value) }),
      h('button', { type: 'button', class: 'btn', text: '不保存，丢弃这一局', 'data-fk': 'discard', onclick: () => { if (confirm('确定丢弃这一局吗？局势和道具记录都不会保留。')) Companion.discardRun(); } })),
    h('p', { class: 'hint', text: '保存后同一局只会有一条记录，重复点击也不会多出来。' }),
    h('div', { class: 'tri wrap', role: 'group', 'aria-label': '修改结果' },
      h('span', { class: 'muted', text: '选错了？改结果：' }),
      (Data.config.results || []).map(r => h('button', {
        type: 'button', class: 'tri-btn', text: r.label, 'data-fk': 'chg-' + r.id, 'aria-pressed': s.result === r.id ? 'true' : 'false', onclick: () => Companion.finishRun(r.id)
      })))));
  return after;
}

function renderPlay() {
  const root = document.getElementById('play-root');
  if (!root) return;
  keepFocus(root, () => {
    const s = Session.current();
    const st = Companion.status();
    const statusEl = st ? h('p', { class: 'banner' + (st.error ? ' error' : ''), role: st.error ? 'alert' : 'status', text: st.text }) : null;
    if (!s) {
      mount(root,
        h('div', { class: 'card empty' },
          h('h2', { text: '还没有进行中的一局' }),
          h('p', { class: 'placeholder', text: '点“开始陪玩”创建一局。这只会在本页记录，不会启动或操控游戏。' }),
          h('div', { class: 'btn-row' }, h('button', { type: 'button', class: 'btn primary', text: '开始陪玩', 'data-fk': 'start', onclick: () => Companion.startRun() }),
            h('button', { type: 'button', class: 'btn', text: '看历史记录', onclick: () => Router.go('history') }))),
        statusEl);
      return;
    }
    mount(root,
      statusEl,
      h('div', { class: 'card' }, h('h2', { text: '语气' }), buildToneBox()),
      s.phase === 'after' ? renderAfterView(s) : renderPlayingView(s));
  });
}

function initPlayPanel() {
  let pending = false;
  const schedule = () => { if (!pending) { pending = true; requestAnimationFrame(() => { pending = false; renderPlay(); }); } };
  Bus.on('say', m => { if (m) { panelMsg = m; schedule(); } });
  Bus.on('session', s => { if (!s) { panelMsg = null; reasonOpenFor = null; } schedule(); });
  ['status', 'prefs', 'persona', 'tone', 'companion', 'data'].forEach(e => Bus.on(e, schedule));
  renderPlay();
}
