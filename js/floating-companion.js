// 页面内悬浮陪伴角色
// - 复用 Companion 的动作和 Session 的局状态，不创建第二套阶段计时或提醒器。
// - 角色按钮只创建一次，状态变化只改它的属性，避免拖动、聚焦中途被重建。
// - 弹出层同一时刻只有一条气泡；菜单和气泡共用一个弹出层。
// - 位置保存为"角色中心点占视口的比例"，窗口变化后重新换算并限制在可见区域。
const FloatCompanion = (function () {
  const SIZE = 64;
  const MARGIN = 8;
  const BOTTOM_RESERVE = 72;   // 给底部导航或手势条留出的空间
  const AUTO_HIDE_MS = 5000;

  let root, wrap, btn, img, badge, pop, bubbleBox, menuBox;
  let bubbleMsg = null;
  let reasonOpen = false;
  let menuOpen = false;
  let sub = null;            // null | 'items'
  let pickedItem = null;
  let timer = null;
  let expirePending = false;
  let dragging = false;
  let suppressClick = false;
  let live = null;           // 拖动中的临时位置 {left, top}
  let drag = null;

  function vw() { return document.documentElement.clientWidth; }
  function vh() { return document.documentElement.clientHeight; }

  function shouldShow() {
    return getPrefs().floatVisible && !!Session.current();
  }

  function clampPos(left, top) {
    const maxL = Math.max(MARGIN, vw() - SIZE - MARGIN);
    const maxT = Math.max(MARGIN, vh() - SIZE - BOTTOM_RESERVE);
    return { left: Math.min(Math.max(MARGIN, left), maxL), top: Math.min(Math.max(MARGIN, top), maxT) };
  }

  function defaultPos() {
    return clampPos(vw() - SIZE - 16, vh() - SIZE - BOTTOM_RESERVE - 24);
  }

  function currentPos() {
    if (live) return live;
    const p = getPrefs().pos;
    if (!p) return defaultPos();
    return clampPos(p.x * vw() - SIZE / 2, p.y * vh() - SIZE / 2);
  }

  function savePos(pos) {
    const c = clampPos(pos.left, pos.top);
    return updatePrefs({ pos: { x: (c.left + SIZE / 2) / vw(), y: (c.top + SIZE / 2) / vh() } });
  }

  // ---------- 布局 ----------
  function layout() {
    if (!wrap) return;
    const on = shouldShow();
    root.hidden = !on;
    if (!on) return;
    const pos = currentPos();
    wrap.style.left = pos.left + 'px';
    wrap.style.top = pos.top + 'px';
    placePop(pos);
  }

  function placePop(pos) {
    const open = !pop.hidden;
    if (!open) return;
    const W = vw(), H = vh();
    pop.style.maxWidth = Math.min(300, W - 2 * MARGIN) + 'px';
    pop.style.maxHeight = (H - 2 * MARGIN) + 'px';
    pop.style.left = '0px';
    pop.style.top = '0px';
    const pw = pop.offsetWidth, ph = pop.offsetHeight;
    const above = pos.top - MARGIN, below = H - (pos.top + SIZE) - MARGIN;
    let top = (above >= ph || above >= below) ? pos.top - ph - 6 : pos.top + SIZE + 6;
    top = Math.min(Math.max(MARGIN, top), Math.max(MARGIN, H - ph - MARGIN));
    let left = (pos.left + SIZE / 2 < W / 2) ? pos.left : pos.left + SIZE - pw;
    left = Math.min(Math.max(MARGIN, left), Math.max(MARGIN, W - pw - MARGIN));
    pop.style.left = left + 'px';
    pop.style.top = top + 'px';
  }

  // ---------- 角色状态 ----------
  function paintChar() {
    const p = getPersona();
    const mood = Companion.moodNow();
    const prefs = getPrefs();
    const src = avatarSrc(p.avatar, mood === 'cheer' ? 'cheer' : (mood === 'comfort' ? 'comfort' : ''));
    if (img.getAttribute('src') !== src) img.setAttribute('src', src);
    btn.dataset.mood = mood;
    btn.setAttribute('aria-label', p.name + '，陪玩搭子' + (prefs.quiet ? '，安静陪伴中' : '') + '。按 Enter 展开快捷菜单');
    btn.setAttribute('aria-expanded', menuOpen ? 'true' : 'false');
    badge.hidden = !prefs.quiet;
  }

  // ---------- 气泡 ----------
  function armTimer(ms) {
    clearTimeout(timer);
    timer = setTimeout(expire, ms == null ? AUTO_HIDE_MS : ms);
  }

  function blocked() {
    if (!bubbleMsg) return false;
    return bubbleMsg.sticky || reasonOpen || menuOpen || pop.matches(':hover') || pop.contains(document.activeElement);
  }

  function expire() {
    if (!bubbleMsg) return;
    if (blocked()) { expirePending = true; return; }
    expirePending = false;
    closeBubble();
  }

  function rearmIfPending() {
    if (expirePending && bubbleMsg && !blocked()) armTimer(2000);
  }

  function closeBubble() {
    clearTimeout(timer);
    bubbleMsg = null;
    reasonOpen = false;
    expirePending = false;
    Companion.dismiss();
    renderPop();
  }

  function onSay(m) {
    if (!m) {
      clearTimeout(timer);
      bubbleMsg = null; reasonOpen = false; expirePending = false;
      renderPop();
      return;
    }
    if (!shouldShow() || m.bubble === false) return;
    if (m.proactive && !Companion.canProactive()) return; // 安静陪伴或主动提示关闭时，不弹主动气泡
    bubbleMsg = m;
    reasonOpen = false;
    expirePending = false;
    armTimer();
    paintChar();
    renderPop();
  }

  // ---------- 弹出层内容 ----------
  function menuBtn(label, fk, fn, cls) {
    return h('button', { type: 'button', class: 'btn small' + (cls ? ' ' + cls : ''), text: label, 'data-fk': fk, onclick: fn });
  }

  function closeMenu(refocus) {
    if (!menuOpen) return;
    menuOpen = false; sub = null; pickedItem = null;
    renderPop();
    paintChar();
    if (refocus) btn.focus();
    rearmIfPending();
  }

  function act(fn) {
    return () => { closeMenu(true); fn(); };
  }

  function menuContent(s) {
    const prefs = getPrefs();
    const st = Companion.status();
    const kids = [];
    if (st && st.error) kids.push(h('p', { class: 'float-error', role: 'alert', text: st.text }));

    if (sub === 'items' && s.phase === 'playing') {
      kids.push(h('p', { class: 'float-title', text: '用了哪个道具？' }));
      kids.push(h('div', { class: 'float-grid' }, (Data.config.items || []).map(it => h('button', {
        type: 'button', class: 'btn small', text: it.name, 'data-fk': 'pick-' + it.id,
        'aria-pressed': pickedItem === it.id ? 'true' : 'false',
        onclick: () => { pickedItem = it.id; renderPop(); }
      }))));
      kids.push(h('div', { class: 'btn-row tight' },
        h('button', {
          type: 'button', class: 'btn small primary', text: pickedItem ? '确认用了' + gameItem(pickedItem).name : '先选一个道具', 'data-fk': 'confirm-use',
          disabled: !pickedItem,
          onclick: () => { const id = pickedItem; closeMenu(true); Companion.useItem(id); }
        }),
        menuBtn('返回', 'items-back', () => { sub = null; pickedItem = null; renderPop(); })));
      return kids;
    }

    if (s.phase === 'playing') {
      kids.push(h('p', { class: 'float-title', text: '报告一下' }));
      kids.push(h('div', { class: 'float-grid' },
        menuBtn('我卡住了', 'm-stuck', act(() => Companion.reportStuck())),
        menuBtn('时间快到了', 'm-time', act(() => Companion.reportTimeCritical())),
        menuBtn('给个建议', 'm-ask', act(() => Companion.askAdvice())),
        menuBtn('用了道具', 'm-use', () => { sub = 'items'; pickedItem = null; renderPop(); })));
      kids.push(h('p', { class: 'float-title', text: '这一局结束了' }));
      kids.push(h('div', { class: 'float-grid' },
        menuBtn('通关了', 'm-clear', act(() => Companion.finishRun('clear'))),
        menuBtn('这局差一点', 'm-close', act(() => Companion.finishRun('close'))),
        menuBtn('没通关', 'm-fail', act(() => Companion.finishRun('fail')))));
    } else {
      kids.push(h('p', { class: 'float-title', text: '这一局已结束' }));
      const grid = [];
      if (s.result === 'close' || s.result === 'fail') {
        grid.push(menuBtn('听一句建议', 'm-tip', act(() => Companion.hearTip())));
        grid.push(menuBtn('先歇会儿', 'm-rest', act(() => Companion.rest())));
      }
      grid.push(menuBtn('去保存记录', 'm-save', act(() => Router.go('play'))));
      kids.push(h('div', { class: 'float-grid' }, grid));
    }

    kids.push(h('p', { class: 'float-title', text: '陪伴' }));
    kids.push(h('div', { class: 'float-grid' },
      menuBtn(prefs.quiet ? '恢复提示' : '先安静陪着', 'm-quiet', () => { Companion.setQuiet(!prefs.quiet); closeMenu(true); }, prefs.quiet ? '' : ''),
      menuBtn('打开陪玩面板', 'm-panel', act(() => Router.go('play'))),
      menuBtn('恢复默认位置', 'm-reset', () => { live = null; updatePrefs({ pos: null }); closeMenu(true); }),
      menuBtn('隐藏角色', 'm-hide', () => {
        closeMenu(false);
        updatePrefs({ floatVisible: false });
        Companion.setStatus('悬浮角色已隐藏。想再显示，在“陪玩”页点“显示悬浮角色”。');
      })));
    return kids;
  }

  function bubbleContent(m) {
    return [
      h('div', { class: 'bubble-body' },
        h('p', { class: 'bubble-text', text: m.text }),
        h('button', { type: 'button', class: 'bubble-x', 'aria-label': '关闭气泡', text: '×', 'data-fk': 'bubble-x', onclick: () => { closeBubble(); btn.focus(); } })),
      m.reason ? h('button', {
        type: 'button', class: 'link', 'data-fk': 'bubble-why', 'aria-expanded': reasonOpen ? 'true' : 'false',
        text: reasonOpen ? '收起理由' : '为什么这么建议',
        onclick: () => { reasonOpen = !reasonOpen; clearTimeout(timer); if (!reasonOpen) armTimer(); renderPop(); }
      }) : null,
      reasonOpen ? h('div', { class: 'reason' },
        h('p', { text: m.reason }),
        m.facts && m.facts.length ? h('p', { class: 'muted', text: '依据你填写的：' + m.facts.join('；') }) : null) : null,
      m.choices ? h('div', { class: 'btn-row tight' }, m.choices.map((c, i) => h('button', {
        type: 'button', class: 'btn small' + (i === 0 ? ' primary' : ''), text: c.label, 'data-fk': 'bc-' + i,
        onclick: () => { c.run(); }
      }))) : null
    ];
  }

  function renderPop() {
    const s = Session.current();
    if (!pop) return;
    if (!s || !shouldShow()) {
      pop.hidden = true;
      return;
    }
    keepFocus(pop, () => {
      mount(bubbleBox, bubbleMsg ? bubbleContent(bubbleMsg) : null);
      bubbleBox.hidden = !bubbleMsg;
      mount(menuBox, menuOpen ? menuContent(s) : null);
      menuBox.hidden = !menuOpen;
      pop.hidden = !(bubbleMsg || menuOpen);
    });
    layout();
  }

  // ---------- 拖动 ----------
  function onPointerDown(e) {
    if (e.pointerType === 'mouse' && e.button !== 0) return;
    const pos = currentPos();
    drag = { id: e.pointerId, sx: e.clientX, sy: e.clientY, left: pos.left, top: pos.top };
    try { btn.setPointerCapture(e.pointerId); } catch (err) { /* 个别环境不支持，忽略 */ }
  }

  function onPointerMove(e) {
    if (!drag || e.pointerId !== drag.id) return;
    const dx = e.clientX - drag.sx, dy = e.clientY - drag.sy;
    if (!dragging && Math.hypot(dx, dy) < 6) return;
    if (!dragging) { dragging = true; wrap.classList.add('dragging'); }
    live = clampPos(drag.left + dx, drag.top + dy);
    wrap.style.left = live.left + 'px';
    wrap.style.top = live.top + 'px';
    placePop(live);
    e.preventDefault();
  }

  function endDrag(e) {
    if (!drag || (e && e.pointerId !== drag.id)) return;
    try { btn.releasePointerCapture(drag.id); } catch (err) { /* 忽略 */ }
    const wasDragging = dragging;
    drag = null; dragging = false;
    wrap.classList.remove('dragging');
    if (wasDragging) {
      suppressClick = true;                       // 吃掉拖动结束时紧跟着的那次 click，避免误开菜单
      setTimeout(() => { suppressClick = false; }, 350);
      const pos = live; live = null;
      if (pos && !savePos(pos)) Companion.setStatus('位置没能保存，刷新后会回到上一次的位置。', true);
      layout();
    }
  }

  function onClick(e) {
    if (suppressClick) { suppressClick = false; e.preventDefault(); return; }
    if (menuOpen) { closeMenu(true); return; }
    menuOpen = true; sub = null; pickedItem = null;
    paintChar();
    renderPop();
    const first = menuBox.querySelector('button');
    if (first) first.focus();
  }

  function onKeyDown(e) {
    if (e.key !== 'Escape' || !shouldShow()) return;
    if (document.getElementById('reminder-modal') && !document.getElementById('reminder-modal').classList.contains('hidden')) return;
    if (menuOpen) { e.preventDefault(); closeMenu(true); return; }
    if (bubbleMsg && (pop.contains(document.activeElement) || document.activeElement === btn)) {
      e.preventDefault(); closeBubble(); btn.focus();
    }
  }

  function onOutside(e) {
    if (!menuOpen || !shouldShow()) return;
    if (wrap.contains(e.target) || pop.contains(e.target)) return;
    closeMenu(false);
  }

  // ---------- 初始化 ----------
  function init() {
    root = document.getElementById('float-root');
    if (!root) return;
    img = h('img', { alt: '', draggable: 'false' });
    badge = h('span', { class: 'float-badge', text: '静', 'aria-hidden': 'true' });
    badge.hidden = true;
    btn = h('button', { type: 'button', class: 'float-char', 'aria-haspopup': 'true', 'aria-expanded': 'false', 'aria-controls': 'float-pop' }, img, badge);
    wrap = h('div', { class: 'float-wrap' }, btn);
    bubbleBox = h('div', { class: 'float-bubble', role: 'status', 'aria-live': 'polite' });
    menuBox = h('div', { class: 'float-menu', role: 'group', 'aria-label': '搭子快捷菜单' });
    pop = h('div', { id: 'float-pop', class: 'float-pop' }, bubbleBox, menuBox);
    pop.hidden = true;
    mount(root, wrap, pop);

    btn.addEventListener('pointerdown', onPointerDown);
    btn.addEventListener('pointermove', onPointerMove);
    btn.addEventListener('pointerup', endDrag);
    btn.addEventListener('pointercancel', endDrag);
    btn.addEventListener('click', onClick);
    document.addEventListener('keydown', onKeyDown);
    document.addEventListener('pointerdown', onOutside, true);
    pop.addEventListener('mouseleave', rearmIfPending);
    pop.addEventListener('focusout', () => setTimeout(rearmIfPending, 0));
    window.addEventListener('resize', layout);
    window.addEventListener('orientationchange', () => setTimeout(layout, 100));

    Bus.on('say', onSay);
    ['session', 'prefs', 'persona', 'companion', 'status', 'data'].forEach(evt => Bus.on(evt, () => {
      if (!shouldShow()) { menuOpen = false; sub = null; bubbleMsg = null; }
      paintChar();
      renderPop();
      layout();
    }));
    paintChar();
    renderPop();
    layout();
  }

  return { init, layout, isMenuOpen: () => menuOpen, currentPos };
})();
