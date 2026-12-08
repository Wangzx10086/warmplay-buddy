// 小工具：DOM 构建、事件总线、状态提示
// 所有用户输入都通过 textContent 进入页面，不拼接 innerHTML。

function h(tag, props, ...kids) {
  const el = document.createElement(tag);
  Object.keys(props || {}).forEach(k => {
    const v = props[k];
    if (v == null || v === false) return;
    if (k === 'class') el.className = v;
    else if (k === 'text') el.textContent = v;
    else if (k.slice(0, 2) === 'on' && typeof v === 'function') el.addEventListener(k.slice(2), v);
    else if (['value', 'checked', 'disabled', 'selected', 'hidden'].includes(k)) el[k] = v;
    else el.setAttribute(k, v === true ? '' : v);
  });
  appendKids(el, kids);
  return el;
}

function appendKids(el, kids) {
  kids.forEach(k => {
    if (k == null || k === false) return;
    if (Array.isArray(k)) appendKids(el, k);
    else el.appendChild(k.nodeType ? k : document.createTextNode(String(k)));
  });
}

function mount(el, ...kids) {
  while (el.firstChild) el.removeChild(el.firstChild);
  appendKids(el, kids);
  return el;
}

const Bus = {
  _h: {},
  on(evt, fn) { (this._h[evt] = this._h[evt] || []).push(fn); },
  emit(evt, payload) {
    (this._h[evt] || []).forEach(fn => {
      try { fn(payload); } catch (err) { console.error('[' + evt + ']', err); }
    });
  }
};

const SOURCE_LABELS = { demo: '演示数据', pending: '待确认', verified: '已核实', manual: '手动填写' };

function chip(text, kind) {
  return h('span', { class: 'chip ' + (kind || '') , text });
}

function sourceChip(status) {
  const key = SOURCE_LABELS[status] ? status : 'pending';
  return chip(SOURCE_LABELS[key], 'src-' + key);
}

// 在状态行里显示一句话，kind: ok / error
function flash(el, text, kind) {
  if (!el) return;
  el.textContent = text;
  el.className = 'status ' + (kind || 'ok');
}

// 重新渲染后把焦点还给同一个控件（控件上用 data-fk 标记）
function keepFocus(container, renderFn) {
  const a = document.activeElement;
  const fk = a && container.contains(a) && a.dataset ? a.dataset.fk : null;
  renderFn();
  if (fk) {
    const again = Array.from(container.querySelectorAll('[data-fk]')).find(e => e.dataset.fk === fk);
    if (again) again.focus();
  }
}

// 三态选择：未知 / 是 / 否。null 表示未知，false 是真实的"否"
function triState(label, value, onChange, fk) {
  const opts = [['未知', null], ['是', true], ['否', false]];
  const group = h('div', { class: 'tri', role: 'group', 'aria-label': label },
    opts.map(([text, val]) => h('button', {
      type: 'button', class: 'tri-btn', text, 'data-fk': fk + ':' + text,
      'aria-pressed': value === val ? 'true' : 'false',
      onclick: () => onChange(val)
    })));
  return h('div', { class: 'field-row' }, h('span', { class: 'field-label', text: label }), group);
}

function twoDigits(n) { return String(n).padStart(2, '0'); }

// 取近似的"今天"文字，例如 12月8日
function todayText() {
  const d = Clock.now();
  return (d.getMonth() + 1) + '月' + d.getDate() + '日';
}
