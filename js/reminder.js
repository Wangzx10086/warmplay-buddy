// 提醒模块：读取活动、定时检查、弹出提醒
// 双击打开 index.html（file:// 协议）时浏览器会拦截 fetch，此时用这份内置数据兜底。
// 内容与 data/events.json 保持一致，B 改了 JSON 后记得同步这里。
const FALLBACK_EVENTS = [
  { id: 'e1', game: '露娜快跑', name: '每日签到',     time: '09:00', reward: '金币×10' },
  { id: 'e2', game: '露娜快跑', name: '午间领金币',   time: '12:00', reward: '金币×50' },
  { id: 'e3', game: '和平精英', name: '限时空投活动', time: '20:00', reward: '空投宝箱×1' },
  { id: 'e4', game: '和平精英', name: '周末双倍经验', time: '21:30', reward: '双倍经验卡×1' }
];

let events = [];
const firedToday = new Set(); // 每 30 秒检查一次，同一分钟内会命中两次，用它去重

function loadEvents() {
  return fetch('data/events.json')
    .then(res => {
      if (!res.ok) throw new Error('HTTP ' + res.status);
      return res.json();
    })
    .then(data => Array.isArray(data) && data.length ? data : FALLBACK_EVENTS)
    .catch(() => FALLBACK_EVENTS);
}

function currentHHMM() {
  const d = new Date();
  return String(d.getHours()).padStart(2, '0') + ':' + String(d.getMinutes()).padStart(2, '0');
}

function todayKey(event) {
  return new Date().toDateString() + '|' + event.id;
}

function checkReminders() {
  const now = currentHHMM();
  events.forEach(ev => {
    const key = todayKey(ev);
    if (ev.time === now && !firedToday.has(key)) {
      firedToday.add(key);
      showReminder(ev);
    }
  });
}

function showReminder(event) {
  if (!event) return;
  const p = getPersona();
  const cfg = getStyleConfig(p);
  document.getElementById('reminder-avatar').src = avatarSrc(p.avatar);
  document.getElementById('reminder-title').textContent = event.game + ' · ' + event.name;
  document.getElementById('reminder-text').textContent =
    cfg.prefix + p.name + '提醒你：' + event.name + '开始啦' + cfg.suffix;
  document.getElementById('reminder-reward').textContent = '奖励：' + event.reward;
  document.getElementById('reminder-modal').classList.remove('hidden');
}

function hideReminder() {
  document.getElementById('reminder-modal').classList.add('hidden');
}

function renderEventList() {
  const list = document.getElementById('event-list');
  list.innerHTML = events.map(ev =>
    '<li class="event-item">' +
      '<span class="event-time">' + escapeHtml(ev.time) + '</span>' +
      '<span class="event-info"><strong>' + escapeHtml(ev.name) + '</strong>' +
      '<small>' + escapeHtml(ev.game) + '</small></span>' +
      '<span class="event-reward">' + escapeHtml(ev.reward) + '</span>' +
    '</li>'
  ).join('');
}

function initReminder() {
  document.getElementById('test-reminder').addEventListener('click', () => showReminder(events[0]));
  document.getElementById('reminder-close').addEventListener('click', hideReminder);
  document.getElementById('reminder-modal').addEventListener('click', e => {
    if (e.target.id === 'reminder-modal') hideReminder();
  });

  loadEvents().then(data => {
    events = data;
    renderEventList();
    checkReminders();
    setInterval(checkReminders, 30 * 1000);
  });
}
