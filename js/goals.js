// 今日目标：玩家自选或自填，不冒充游戏官方任务。每天一条，次日自动不再显示。
const Goals = {
  today() {
    const g = Store.get('goal', null);
    if (g && typeof g === 'object' && g.date === dateKey() && typeof g.text === 'string' && g.text.trim()) {
      return { text: g.text.slice(0, 60), date: g.date };
    }
    return null;
  },
  save(text) {
    const t = String(text || '').trim().slice(0, 60);
    if (!t) return false;
    const ok = Store.set('goal', { date: dateKey(), text: t, source: 'player' });
    if (ok) Bus.emit('goal');
    return ok;
  },
  clear() {
    Store.remove('goal');
    Bus.emit('goal');
  }
};

// 目标卡片：预设按钮 + 自填输入
function buildGoalCard() {
  const goal = Goals.today();
  const status = h('p', { class: 'status', 'aria-live': 'polite' });
  const input = h('input', { type: 'text', maxlength: '60', placeholder: '自己写一个今天的小目标', 'aria-label': '自定义今日目标', 'data-fk': 'goal-input' });
  const presets = (Data.config.goalPresets || []).map((t, i) => h('button', {
    type: 'button', class: 'btn small', text: t, 'data-fk': 'goal-p' + i,
    onclick: () => { if (!Goals.save(t)) flash(status, '目标没能保存，请再试一次。', 'error'); }
  }));
  return h('div', { class: 'card' },
    h('h2', { text: '今日目标' }),
    goal
      ? h('p', { class: 'goal-text' }, '“' + goal.text + '”', ' ', chip('玩家自定义', 'src-manual'))
      : h('p', { class: 'placeholder', text: '还没有今天的目标。目标由你自己定，不是游戏官方任务。' }),
    h('div', { class: 'btn-row tight' }, presets),
    h('div', { class: 'tone-cmd' }, input,
      h('button', {
        type: 'button', class: 'btn small primary', text: '设为目标', 'data-fk': 'goal-save',
        onclick: () => { if (!Goals.save(input.value)) flash(status, input.value.trim() ? '目标没能保存，请再试一次。' : '先写一句目标再保存。', 'error'); }
      }),
      goal ? h('button', { type: 'button', class: 'btn small', text: '清除', 'data-fk': 'goal-clear', onclick: () => Goals.clear() }) : null),
    status);
}
