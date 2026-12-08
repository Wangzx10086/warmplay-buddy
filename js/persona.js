// 人设模块：创建、保存、回填、预览
const STYLE_CONFIG = {
  gentle:    { prefix: '别着急，', suffix: '～', line: '慢慢来，我已经帮你看好了' },
  sarcastic: { prefix: '就这？',   suffix: '哼', line: '这波确实有点东西，不过还能救' },
  energetic: { prefix: '冲鸭！',   suffix: '★', line: '下一把一定行，我给你打气！' },
  calm:      { prefix: '稳住，',   suffix: '。', line: '数据分析完毕，建议如下' }
};

const AVATAR_NAMES = { snowman: '雪人', cat: '小猫', fox: '小狐狸' };

const DEFAULT_PERSONA = { name: '小雪', style: 'gentle', catchphrase: '别着急～', avatar: 'snowman' };

// 读取已保存的人设；没有或数据损坏时返回默认人设，保证其他模块总能拿到可用对象
function getPersona() {
  try {
    const saved = JSON.parse(localStorage.getItem('persona'));
    if (saved && STYLE_CONFIG[saved.style] && AVATAR_NAMES[saved.avatar]) {
      return Object.assign({}, DEFAULT_PERSONA, saved);
    }
  } catch (e) { /* 忽略，走默认 */ }
  return Object.assign({}, DEFAULT_PERSONA);
}

function getStyleConfig(persona) {
  return STYLE_CONFIG[(persona || getPersona()).style] || STYLE_CONFIG.gentle;
}

// mood 传 'comfort' 用安慰表情，默认开心
function avatarSrc(avatar, mood) {
  const name = AVATAR_NAMES[avatar] ? avatar : 'snowman';
  return 'assets/' + name + (mood === 'comfort' ? '-comfort' : '') + '.svg';
}

// 把用户输入当纯文本插入页面，避免 XSS
function escapeHtml(str) {
  return String(str == null ? '' : str).replace(/[&<>"']/g, c => ({
    '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
  })[c]);
}

function readPersonaForm() {
  return {
    name: document.getElementById('persona-name').value.trim() || DEFAULT_PERSONA.name,
    style: document.getElementById('persona-style').value,
    catchphrase: document.getElementById('persona-catchphrase').value.trim(),
    avatar: document.getElementById('persona-avatar').value
  };
}

function fillPersonaForm(p) {
  document.getElementById('persona-name').value = p.name;
  document.getElementById('persona-style').value = p.style;
  document.getElementById('persona-catchphrase').value = p.catchphrase;
  document.getElementById('persona-avatar').value = p.avatar;
}

function buildPersonaLine(p) {
  const cfg = STYLE_CONFIG[p.style] || STYLE_CONFIG.gentle;
  const tail = p.catchphrase ? ' ' + p.catchphrase : '';
  return cfg.prefix + '我是' + p.name + '，' + cfg.line + cfg.suffix + tail;
}

function savePersona() {
  const p = readPersonaForm();
  localStorage.setItem('persona', JSON.stringify(p));
  alert('保存成功');
  renderPersonaPreview(p);
}

function renderPersonaPreview(p) {
  const box = document.getElementById('persona-preview');
  box.innerHTML =
    '<img class="avatar" src="' + avatarSrc(p.avatar) + '" alt="' + AVATAR_NAMES[p.avatar] + '">' +
    '<div class="bubble">' + escapeHtml(buildPersonaLine(p)) + '</div>';
}

function initPersona() {
  const saved = localStorage.getItem('persona') ? getPersona() : null;
  if (saved) {
    fillPersonaForm(saved);
    renderPersonaPreview(saved);
  }
  document.getElementById('save-persona').addEventListener('click', savePersona);
  // 预览用表单当前值，方便切换性格立刻对比语气（未保存也能看）
  document.getElementById('preview-persona').addEventListener('click', () => {
    renderPersonaPreview(readPersonaForm());
  });
}
