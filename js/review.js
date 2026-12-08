// 复盘模块：按截图文件名匹配样例数据，用规则模板生成带人设语气的复盘
// file:// 下 fetch 会失败，用内置数据兜底；与 data/review-samples.json 保持一致。
const FALLBACK_SAMPLES = [
  { file: 'pubg-win.png',      game: '和平精英', kills: 8, rank: 1,  survival: '22:30', damage: 1240 },
  { file: 'pubg-top10.png',    game: '和平精英', kills: 3, rank: 7,  survival: '18:05', damage: 420 },
  { file: 'pubg-early.png',    game: '和平精英', kills: 0, rank: 63, survival: '03:12', damage: 85 },
  { file: 'luna-progress.png', game: '露娜快跑', kills: 0, rank: 2,  survival: '05:40', damage: 0 }
];

const LOW_DAMAGE = 500; // 伤害低于这个值建议练枪

let reviewSamples = FALLBACK_SAMPLES;

function loadReviewSamples() {
  return fetch('data/review-samples.json')
    .then(res => {
      if (!res.ok) throw new Error('HTTP ' + res.status);
      return res.json();
    })
    .then(data => { if (Array.isArray(data) && data.length) reviewSamples = data; })
    .catch(() => { /* 保持兜底数据 */ });
}

function matchSample(fileName) {
  return reviewSamples.find(s => s.file === fileName) || reviewSamples[0];
}

const REVIEW_TEMPLATE = {
  summary(d) {
    if (d.game === '和平精英') {
      return ['击杀 ' + d.kills, '排名 第' + d.rank + '名', '存活 ' + d.survival, '伤害 ' + d.damage];
    }
    return ['排名 第' + d.rank + '名', '用时 ' + d.survival];
  },
  highlights(d) {
    const list = [];
    if (d.rank === 1) list.push('拿下第一名，这把节奏非常好');
    else if (d.rank <= 3) list.push('排进前 3，已经是顶尖水平');
    else if (d.rank <= 10) list.push('稳进前 10，运营意识在线');
    if (d.game === '和平精英' && d.kills >= 5) list.push('击杀 ' + d.kills + '，火力压制到位');
    if (!list.length) list.push('坚持打完了这一局，信息都记下来了');
    return list;
  },
  suggestions(d) {
    const list = [];
    if (d.game === '和平精英') {
      if (d.damage < LOW_DAMAGE) list.push('伤害偏低，建议去训练场练练压枪和跟枪');
      if (d.rank > 10) list.push('前期落地太激进，可以先避开热门点，稳住发育');
      if (d.kills === 0) list.push('先找掩体再开枪，争取打出第一个击杀');
    } else if (d.rank > 1) {
      list.push('离第一只差一点，多练几次弯道和跳跃时机');
    }
    if (!list.length) list.push('保持这个状态，下一把可以尝试更积极的打法');
    return list;
  },
  ending(d, persona) {
    const cfg = getStyleConfig(persona);
    const tail = persona.catchphrase ? ' ' + persona.catchphrase : '';
    return cfg.prefix + cfg.line + cfg.suffix + tail;
  }
};

function renderReview(d, fileName) {
  const p = getPersona();
  const t = REVIEW_TEMPLATE;
  const li = arr => arr.map(x => '<li>' + escapeHtml(x) + '</li>').join('');
  const matched = reviewSamples.some(s => s.file === fileName);

  document.getElementById('review-result').innerHTML =
    (matched ? '' : '<p class="hint">未识别到这张截图，先用示例战绩演示。</p>') +
    '<div class="card review-card"><h3>战绩摘要 · ' + escapeHtml(d.game) + '</h3>' +
      '<div class="stats">' + t.summary(d).map(s => '<span class="stat">' + escapeHtml(s) + '</span>').join('') + '</div></div>' +
    '<div class="card review-card"><h3>亮点</h3><ul>' + li(t.highlights(d)) + '</ul></div>' +
    '<div class="card review-card"><h3>改进建议</h3><ul>' + li(t.suggestions(d)) + '</ul></div>' +
    '<div class="card review-card ending">' +
      '<img class="avatar small" src="' + avatarSrc(p.avatar, d.rank > 10 ? 'comfort' : '') + '" alt="">' +
      '<div class="bubble">' + escapeHtml(p.name) + '：' + escapeHtml(t.ending(d, p)) + '</div></div>';
}

function runReview() {
  const input = document.getElementById('screenshot');
  const file = input.files && input.files[0];
  const result = document.getElementById('review-result');
  if (!file) {
    result.innerHTML = '<p class="hint error">请先选择一张游戏截图。</p>';
    return;
  }
  if (!file.type.startsWith('image/')) {
    result.innerHTML = '<p class="hint error">只支持图片文件（png / jpg），请重新选择。</p>';
    input.value = '';
    return;
  }
  renderReview(matchSample(file.name), file.name);
}

function initReview() {
  loadReviewSamples();
  document.getElementById('run-review').addEventListener('click', runReview);
}
