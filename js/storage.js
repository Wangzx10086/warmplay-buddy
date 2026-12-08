// 本地存储与时间工具
// 新数据统一放在 wb.v1.* 下；旧版 persona 键保持原样，便于兼容一日 Demo 的数据。
const STORE_PREFIX = 'wb.v1.';

const Store = {
  errors: [], // 读到损坏数据的键，页面据此提示"已恢复为空"
  get(key, fallback) {
    let raw = null;
    try { raw = localStorage.getItem(STORE_PREFIX + key); } catch (e) { return clone(fallback); }
    if (raw == null) return clone(fallback);
    try {
      return JSON.parse(raw);
    } catch (e) {
      if (!Store.errors.includes(key)) Store.errors.push(key);
      return clone(fallback);
    }
  },
  // 返回 true 表示写入成功；调用方只在成功后更新页面上的完成状态
  set(key, value) {
    try {
      localStorage.setItem(STORE_PREFIX + key, JSON.stringify(value));
      return true;
    } catch (e) {
      return false;
    }
  },
  remove(key) {
    try { localStorage.removeItem(STORE_PREFIX + key); } catch (e) { /* 忽略 */ }
  }
};

function clone(v) {
  return v == null ? v : JSON.parse(JSON.stringify(v));
}

// 可控时钟：测试时可设置 Clock.offsetMs 模拟其他时间，业务代码一律用 Clock.now()
const Clock = {
  offsetMs: 0,
  now() { return new Date(Date.now() + Clock.offsetMs); }
};

function pad2(n) { return String(n).padStart(2, '0'); }

// 本地自然日，例如 2026-12-08
function dateKey(d) {
  d = d || Clock.now();
  return d.getFullYear() + '-' + pad2(d.getMonth() + 1) + '-' + pad2(d.getDate());
}

function hhmm(d) {
  d = d || Clock.now();
  return pad2(d.getHours()) + ':' + pad2(d.getMinutes());
}

function toMinutes(t) {
  const m = /^(\d{1,2}):(\d{2})$/.exec(t || '');
  return m ? Number(m[1]) * 60 + Number(m[2]) : null;
}

function formatTime(iso) {
  if (!iso) return '';
  const d = new Date(iso);
  return (d.getMonth() + 1) + '月' + d.getDate() + '日 ' + hhmm(d);
}

function uid(prefix) {
  return prefix + '-' + Date.now().toString(36) + '-' + Math.random().toString(36).slice(2, 7);
}
