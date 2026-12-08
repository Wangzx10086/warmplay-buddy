// 陪玩控制器：陪玩面板和悬浮角色调用同一组动作，局状态只在 Session 里，没有第二套计时或提醒器。
// 话术来自 data/buddy-dialogue.json，规则来自 item-coach.js；这里只负责把"动作"串起来。
const Companion = (function () {
  let msg = null;        // 最近一条要展示的话（内存里，刷新后由 Session.lastAdvice 兜底）
  let status = null;     // 面板和悬浮菜单底部的一行状态：{ text, error }
  let seq = 0;
  let lastSaved = null;  // 刚保存的那条记录，用于显示"已保存"
  let restNote = '';     // 选了"先歇会儿"之后首页显示的那句话
  let tipText = '';      // 局后"听一句建议"的内容

  function canProactive() {
    const p = getPrefs();
    return p.proactive && !p.quiet;
  }

  function deliver(m) {
    msg = Object.assign({ id: ++seq, text: '', reason: '', facts: [], mood: null, choices: null, proactive: false, bubble: true }, m);
    Bus.emit('say', msg);
    return msg;
  }

  function dismiss() {
    msg = null;
    Bus.emit('say', null);
  }

  function setStatus(text, isError) {
    status = text ? { text, error: !!isError } : null;
    Bus.emit('status', status);
  }

  function needSession() {
    const s = Session.current();
    if (!s) setStatus('还没有进行中的一局，先点“开始陪玩”。', true);
    return s;
  }

  // 角色表情由局状态推出来：刷新后自动恢复，不依赖某次点击
  function moodNow() {
    const s = Session.current();
    if (!s) return 'idle';
    if (s.phase === 'after') {
      if (s.result === 'clear') return 'cheer';
      return (s.result === 'close' || s.result === 'fail') ? 'comfort' : 'idle';
    }
    if (s.stage === 'sprint' && effectiveTimeCritical(s.situation) === true) return 'worry';
    return s.stage ? 'focus' : 'idle';
  }

  function stageText(stage) { return stage ? stageName(stage) : '未选'; }

  function snapshot(adv, manual) {
    return { text: adv.text, reason: adv.reason, facts: adv.facts, type: adv.type, stage: adv.stage, manual: !!manual, at: new Date().toISOString() };
  }

  // 需要玩家补一个字段时，直接在气泡/面板里给选项，悬浮窗不用回到面板也能答
  function choicesFor(adv) {
    if (adv.type !== 'ask') return null;
    const answer = patch => () => { Session.setSituation(patch); askAdvice(); };
    if (adv.askField === 'remaining') {
      return (Data.config.remaining || []).map(r => ({ label: r.label, run: answer({ remaining: r.id }) }));
    }
    return [
      { label: '能清理一片', run: answer({ growClears: true }) },
      { label: '清不了', run: answer({ growClears: false }) }
    ];
  }

  // 手动要建议：每次都按当前局势重新计算，安静陪伴时也照常回应
  function askAdvice(opts) {
    const s = needSession();
    if (!s) return null;
    if (s.phase !== 'playing') { setStatus('这一局已经结束，建议只在陪玩中给。可以点“听一句建议”。', true); return null; }
    const adv = renderAdvice(computeAdvice(s));
    const saved = Session.recordPrompt(opts && opts.markStage ? Session.current().stage : null, snapshot(adv, true));
    setStatus(saved ? null : '这条建议没能写入本地记录，但可以先照着看。', !saved);
    const choices = choicesFor(adv);
    return deliver({ text: adv.text, reason: adv.reason, facts: adv.facts, manual: true, choices, sticky: !!choices, mood: moodNow() });
  }

  // 进入阶段：同一局同一阶段只主动提示一次；再次进入只更新布局
  function enterStage(stage) {
    const s = needSession();
    if (!s) return false;
    if (s.phase !== 'playing') { setStatus('这一局已经结束，不能再切换阶段。', true); return false; }
    const r = Session.setStage(stage);
    if (!r.ok) { setStatus('阶段没能保存，请再试一次。', true); return false; }
    setStatus(null);
    if (r.first && canProactive()) {
      const adv = renderAdvice(computeAdvice(Session.current()));
      Session.recordPrompt(stage, snapshot(adv, false));
      const choices = choicesFor(adv);
      deliver({ text: adv.text, reason: adv.reason, facts: adv.facts, proactive: true, choices, sticky: !!choices, mood: moodNow() });
    }
    Bus.emit('companion');
    return true;
  }

  function startRun() {
    const r = Session.start();
    if (!r.ok) { setStatus(r.error, true); return false; }
    lastSaved = null; restNote = ''; tipText = '';
    if (typeof Router !== 'undefined') Router.go('play');
    if (r.existing) {
      setStatus('已回到进行中的这一局。');
    } else {
      setStatus(say('system', 'start'));
      enterStage('open');
    }
    Bus.emit('companion');
    return true;
  }

  // "我卡住了"：只切到卡住阶段，不替玩家假设"找不到目标"
  function reportStuck() {
    const s = needSession();
    if (!s || !Session.report('stuck', {})) return null;
    return askAdvice({ markStage: true });
  }

  // "时间快到了"：玩家明确报告时间告急；剩余目标没填时，建议会先问一个字段
  function reportTimeCritical() {
    const s = needSession();
    if (!s || !Session.report('sprint', { timeCritical: true })) return null;
    return askAdvice({ markStage: true });
  }

  function useItem(item) {
    const s = needSession();
    if (!s) return null;
    if (s.phase !== 'playing') { setStatus('这一局已经结束，可以在下面补充道具的效果。', true); return null; }
    const rec = Session.recordItem(item);
    if (!rec) { setStatus('这次使用没能保存，请再试一次。', true); return null; }
    setStatus(null);
    deliver({ text: say('system', 'used', { item: gameItem(item).name, stage: stageText(rec.stage) }), mood: moodNow() });
    return rec;
  }

  function setEffect(recordId, effect) {
    if (!Session.setEffect(recordId, effect)) { setStatus('效果没能保存，请再试一次。', true); return false; }
    setStatus(null);
    return true;
  }

  function setQuiet(on) {
    if (!updatePrefs({ quiet: on })) { setStatus('设置没能保存，请再试一次。', true); return false; }
    if (on && msg && msg.proactive) dismiss(); // 立刻收起现有主动气泡；玩家自己点开的提示保留
    setStatus(say('system', on ? 'quietOn' : 'quietOff'));
    Bus.emit('companion');
    return true;
  }

  // 局后：先接住情绪，再给选择
  function finishRun(result) {
    const s = needSession();
    if (!s) return false;
    if (s.phase === 'after' && s.result === result) return true;
    if (!Session.finish(result)) { setStatus('结果没能保存，请再试一次。', true); return false; }
    tipText = ''; restNote = '';
    setStatus(null);
    const cur = Session.current();
    let choices = null;
    if (result === 'clear') {
      const prog = computeProgress(cur);
      if (prog) {
        choices = [
          { label: '记下来', run: keepProgress },
          { label: '不用了', run: () => dismiss() }
        ];
      }
    } else {
      choices = [
        { label: '听一句建议', run: hearTip },
        { label: '先歇会儿', run: rest }
      ];
    }
    const prog = result === 'clear' ? computeProgress(cur) : null;
    const text = say('result', result) + (prog ? ' ' + say('result', 'progress', { item: prog.item, stage: prog.stage }) : '');
    deliver({ text, mood: result === 'clear' ? 'cheer' : (result === 'quit' ? 'idle' : 'comfort'), choices, sticky: !!choices });
    Bus.emit('companion');
    return true;
  }

  function keepProgress() {
    const cur = Session.current();
    const prog = cur && computeProgress(cur);
    if (!prog) { dismiss(); return false; }
    const ok = Session.setProgress('在' + prog.stage + '阶段用了' + prog.item + '，帮上了忙');
    setStatus(ok ? '已记下这个小进步，保存这一局时会一起存下来。' : '没能记下来，请再试一次。', !ok);
    dismiss();
    return ok;
  }

  function hearTip() {
    const s = Session.current();
    if (!s || s.phase !== 'after') { setStatus('先选择这一局的结果，再听建议。', true); return null; }
    const tip = computePostTip(s);
    tipText = say('result', 'tipIntro') + renderPostTip(tip);
    const rs = (Data.dialogue && Data.dialogue.reasons) || {};
    deliver({ text: tipText, reason: tip.basis + '。' + (rs.basis || ''), facts: computeAdvice(s).facts, mood: 'comfort', choices: [{ label: '先歇会儿', run: rest }], sticky: true });
    Bus.emit('companion');
    return tipText;
  }

  // 先歇会儿：收起气泡、回局外；这一局的局后记录保留，可以回来继续编辑
  function rest() {
    dismiss();
    restNote = say('result', 'rest');
    setStatus(null);
    if (typeof Router !== 'undefined') Router.go('home');
    Bus.emit('companion');
  }

  function maybeBreakNudge() {
    const today = dateKey();
    const n = History.all().filter(r => dateKey(new Date(r.startedAt)) === today).length;
    const shown = Store.get('nudge', null);
    if (n >= 3 && !(shown && shown.date === today)) {
      Store.set('nudge', { date: today });
      return say('system', 'breakNudge');
    }
    return '';
  }

  // 保存：按局 ID 幂等，同一局无论点几次都只有一条历史
  function saveRun(id, note) {
    const r = Session.save(id, note);
    if (!r.ok) { setStatus(r.error, true); return false; }
    dismiss();
    restNote = ''; tipText = '';
    lastSaved = { id: r.record.id, result: r.record.result, at: r.record.savedAt, nudge: r.already ? '' : maybeBreakNudge() };
    setStatus(null);
    Bus.emit('companion');
    return true;
  }

  function discardRun() {
    Session.discard();
    dismiss();
    restNote = ''; tipText = ''; lastSaved = null;
    setStatus(null);
    Bus.emit('companion');
    return true;
  }

  function clearBanner() { lastSaved = null; restNote = ''; Bus.emit('companion'); }

  // 玩家说"今天有点烦"这类话：不劝，不分析，让玩家选
  function moodReply() {
    deliver({
      text: say('system', 'moodTired'),
      choices: [
        { label: '先安静陪着', run: () => setQuiet(true) },
        { label: '我没事', run: () => dismiss() }
      ],
      sticky: true
    });
  }

  function restoreFloat() {
    updatePrefs({ floatVisible: true });
  }

  return {
    startRun, enterStage, askAdvice, reportStuck, reportTimeCritical, useItem, setEffect, setQuiet,
    finishRun, keepProgress, hearTip, rest, saveRun, discardRun, clearBanner, moodReply, restoreFloat,
    deliver, dismiss, setStatus, canProactive, moodNow,
    message: () => msg, status: () => status, lastSaved: () => lastSaved, restNote: () => restNote, tipText: () => tipText
  };
}());
