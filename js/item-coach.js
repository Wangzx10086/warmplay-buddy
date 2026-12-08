// 道具规则引擎：只做判断，不碰页面，不扣库存。
// 规则与事实与语气无关，语气只影响 render() 里的措辞。
// 规则顺序对应任务书 12.4 的表，命中第一条即返回；道具库存为"用完"则跳到下一条。
// 所有道具时机都是待游戏内验证的设计假设。

const ITEM_RULE_TEXT = {
  add_time: { item: 'time',   reasonKey: 'add_time' },
  guide:    { item: 'guide',  reasonKey: 'guide' },
  magnet:   { item: 'magnet', reasonKey: 'magnet' },
  hold_grow:{ item: 'grow',   reasonKey: 'hold_grow' },
  grow:     { item: 'grow',   reasonKey: 'grow' }
};

const REMAINING_LABELS = { few: '只差少量', some: '还差一些', many: '还差很多' };

// 玩家填的剩余秒数在阈值内，也算"玩家报告了时间告急"；按钮明确选择优先。
function effectiveTimeCritical(sit) {
  if (typeof sit.timeCritical === 'boolean') return sit.timeCritical;
  if (typeof sit.secondsLeft === 'number') {
    const th = Number(Data.config && Data.config.thresholds && Data.config.thresholds.urgentSecondsDemo) || 30;
    return sit.secondsLeft <= th;
  }
  return null;
}

function stockOf(stock, item) {
  return (stock && stock[item]) || 'unknown';
}

function describeSituation(sit, stage) {
  const facts = [];
  if (stage) facts.push('阶段：' + stageName(stage));
  if (sit.grown === true) facts.push('黑洞已变大');
  if (sit.grown === false) facts.push('黑洞还没变大');
  if (sit.bigNearby === true) facts.push('附近有吞不下的大目标');
  if (sit.bigNearby === false) facts.push('附近没有吞不下的大目标');
  if (sit.growClears === true) facts.push('你认为变大后能清理一片');
  if (sit.growClears === false) facts.push('你认为变大后清不了一片');
  if (sit.scattered === true) facts.push('小目标分散');
  if (sit.scattered === false) facts.push('小目标不分散');
  if (sit.cantFind === true) facts.push('找不到目标或在绕圈');
  if (sit.remaining) facts.push(REMAINING_LABELS[sit.remaining]);
  if (sit.timeCritical === true) facts.push('你报告时间告急');
  if (sit.timeHalf === true) facts.push('你确认剩余时间不超过本局一半');
  if (typeof sit.secondsLeft === 'number') facts.push('你填的剩余时间：' + sit.secondsLeft + ' 秒（玩家填写，不是游戏读数）');
  return facts;
}

// 返回 { rule, type, item, availability, askField, stage, facts }
// availability: available（玩家标了可用）| unknown（玩家没标，用"如果还有……"）
function computeAdvice(session) {
  const sit = session.situation || blankSituation();
  const stock = session.stock || blankStock();
  const stage = session.stage;
  const crit = effectiveTimeCritical(sit);
  const base = { stage, facts: describeSituation(sit, stage) };
  const usable = item => stockOf(stock, item) !== 'out';
  const hit = (rule, type, item) => Object.assign({ rule, type, item, availability: stockOf(stock, item) }, base);

  // 1 冲刺 + 玩家报告时间告急 + 只差少量 → 加时间
  if (stage === 'sprint' && crit === true && sit.remaining === 'few' && usable('time')) {
    return hit(1, 'add_time', 'time');
  }
  // 2 找不到目标/绕圈，或冲刺只差少量且加时间条件不成立 → 方向指引
  if ((sit.cantFind === true || (stage === 'sprint' && sit.remaining === 'few')) && usable('guide')) {
    return hit(2, 'guide', 'guide');
  }
  // 3 小目标分散，或玩家确认剩余时间不超过一半且仍差很多 → 磁铁
  if ((sit.scattered === true || (sit.timeHalf === true && sit.remaining === 'many')) && usable('magnet')) {
    return hit(3, 'magnet', 'magnet');
  }
  // 4 开局且玩家没有报告附近有大目标 → 先留着变大道具
  if (stage === 'open' && sit.bigNearby !== true && usable('grow')) {
    return hit(4, 'hold_grow', 'grow');
  }
  // 5 附近有吞不下的大目标，且玩家认为变大后能清理一片 → 黑洞变大
  if (sit.bigNearby === true && sit.growClears === true && usable('grow')) {
    return hit(5, 'grow', 'grow');
  }
  // 6 无匹配或关键信息未知：只问一个必要字段，或给一条阶段走位提示
  if (stage === 'sprint' && sit.remaining == null) {
    return Object.assign({ rule: 6, type: 'ask', item: null, availability: null, askField: 'remaining' }, base);
  }
  if (sit.bigNearby === true && sit.growClears == null && usable('grow')) {
    return Object.assign({ rule: 6, type: 'ask', item: null, availability: null, askField: 'growClears' }, base);
  }
  return Object.assign({ rule: 6, type: 'tip', item: null, availability: null }, base);
}

const TIP_BY_STAGE = { open: 'tip_open', mid: 'tip_mid', stuck: 'tip_stuck', sprint: 'tip_sprint' };

// 按语气渲染。返回 { text, reason, facts, type, item, rule, availability }
function renderAdvice(adv, toneId) {
  const rs = (Data.dialogue && Data.dialogue.reasons) || {};
  const tone = wordingTone(toneId || activeToneId());
  const advice = (dialogueFor(tone).advice) || {};
  const fallbackAdvice = (dialogueFor('gentle').advice) || {};
  const pickLine = key => {
    const node = advice[key] != null ? advice[key] : fallbackAdvice[key];
    if (node && typeof node === 'object') return adv.availability === 'available' ? node.yes : node.maybe;
    return node;
  };
  let key, reason;
  if (adv.type === 'ask') {
    key = adv.askField === 'remaining' ? 'ask_remaining' : 'ask_growClears';
    reason = rs.ask;
  } else if (adv.type === 'tip') {
    key = TIP_BY_STAGE[adv.stage] || 'tip_open';
    reason = rs.tip;
  } else {
    key = adv.type;
    reason = rs[ITEM_RULE_TEXT[adv.type].reasonKey];
  }
  const vars = { call: '' };
  return {
    type: adv.type, rule: adv.rule, item: adv.item, availability: adv.availability, stage: adv.stage, askField: adv.askField || null,
    text: fillText(pickLine(key) || '', vars),
    reason: (reason || '') + (rs.basis ? ' ' + rs.basis : ''),
    facts: adv.facts
  };
}

// 局后建议：只用已记录的局势和道具记录，不推断看不到的操作
function computePostTip(session) {
  const sit = session.situation || blankSituation();
  const early = (session.items || []).find(r => r.stage === 'open' && (r.effect === 'nohelp' || r.effect === 'missed'));
  if (early) return { key: 'earlyUse', item: gameItem(early.item).name, basis: '你记录了开局阶段使用' + gameItem(early.item).name + '，效果是“' + effectLabel(early.effect) + '”' };
  if (sit.cantFind === true) return { key: 'cantFind', basis: '你报告过找不到目标或在绕圈' };
  if (sit.scattered === true) return { key: 'scattered', basis: '你报告过小目标分散' };
  if (sit.remaining === 'few') return { key: 'few', basis: '你报告过只差少量目标' };
  return { key: 'default', basis: '这一局记录的局势还不多' };
}

function renderPostTip(tip, toneId) {
  const tone = wordingTone(toneId || activeToneId());
  const tips = (Data.dialogue && Data.dialogue.postTips) || {};
  const set = tips[tone] || tips.gentle || {};
  return fillText(set[tip.key] || (tips.gentle || {}).default || '', { item: tip.item || '' });
}

// 已保存的小进步：必须有玩家标记"帮助通关"的道具记录才点具体事件
function computeProgress(session) {
  if (session.result !== 'clear') return null;
  const r = (session.items || []).find(x => x.effect === 'helped' && x.stage);
  if (!r) return null;
  return { item: gameItem(r.item).name, stage: stageName(r.stage) };
}

function effectLabel(id) {
  const e = (Data.config.effects || []).find(x => x.id === id);
  return e ? e.label : '未记录';
}

function resultLabel(id) {
  const r = (Data.config.results || []).find(x => x.id === id);
  return r ? r.label : '';
}
