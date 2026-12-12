// 游戏配置、演示活动、话术数据
// 先同步使用 data-fallback.js 里的内置数据，再尝试 fetch 对应 JSON 覆盖。
// 双击 index.html（file://）时 fetch 会被浏览器拦截，页面继续用内置的演示数据。
const Data = {
  config: FALLBACK_DATA['luna-game-config'],
  activities: FALLBACK_DATA['sample-activities'],
  dialogue: FALLBACK_DATA['buddy-dialogue'],
  source: 'builtin' // builtin 内置演示数据 | json 已读取 data/*.json | partial 只读到一部分
};

const DATA_FILES = [
  ['luna-game-config', 'config'],
  ['sample-activities', 'activities'],
  ['buddy-dialogue', 'dialogue']
];

function loadData() {
  return Promise.all(DATA_FILES.map(([file, key]) =>
    fetch('data/' + file + '.json')
      .then(res => {
        if (!res.ok) throw new Error('HTTP ' + res.status);
        return res.json();
      })
      .then(data => (data && typeof data === 'object' ? { key, data } : null))
      .catch(() => null)
  )).then(list => {
    let ok = 0;
    list.forEach(item => { if (item) { Data[item.key] = item.data; ok++; } });
    Data.source = ok === DATA_FILES.length ? 'json' : (ok === 0 ? 'builtin' : 'partial');
    Bus.emit('data');
  });
}

function dataSourceNote() {
  if (Data.source === 'json') return '数据来源：data/ 下的 JSON（均为演示数据，未经游戏内核实）';
  if (Data.source === 'partial') return '数据来源：部分 JSON 读取失败，缺失部分使用内置演示数据';
  return '数据来源：内置演示数据（直接双击打开页面时无法读取 JSON，属正常现象）';
}

function gameItem(id) {
  return (Data.config.items || []).find(i => i.id === id) || { id, name: id };
}

function stageName(id) {
  const s = (Data.config.stages || []).find(x => x.id === id);
  return s ? s.name : id;
}
