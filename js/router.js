// 页面切换：tab 按钮 + URL hash（刷新后停在同一页）
const Router = (function () {
  const ROUTES = ['home', 'play', 'history', 'persona', 'review'];
  let cur = 'home';

  function show(name) {
    document.querySelectorAll('.tab').forEach(t => {
      const on = t.dataset.route === name;
      t.classList.toggle('active', on);
      t.setAttribute('aria-current', on ? 'page' : 'false');
    });
    document.querySelectorAll('.panel').forEach(p => p.classList.toggle('active', p.dataset.route === name));
  }

  function go(name) {
    if (!ROUTES.includes(name)) name = 'home';
    const changed = name !== cur;
    cur = name;
    show(name);
    try { history.replaceState(null, '', '#' + name); } catch (e) { /* file:// 个别浏览器不允许，忽略 */ }
    if (changed) window.scrollTo(0, 0);
    Bus.emit('route', name);
  }

  function init() {
    document.querySelectorAll('.tab').forEach(t => t.addEventListener('click', () => go(t.dataset.route)));
    window.addEventListener('hashchange', () => {
      const n = location.hash.replace('#', '');
      if (ROUTES.includes(n) && n !== cur) go(n);
    });
    const start = location.hash.replace('#', '');
    cur = ROUTES.includes(start) ? start : 'home';
    show(cur);
  }

  return { init, go, current: () => cur };
})();
