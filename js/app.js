// 入口：tab 切换 + 各模块初始化
console.log('warmplay ready');

function initTabs() {
  const tabs = document.querySelectorAll('.tab');
  const panels = document.querySelectorAll('.panel');
  tabs.forEach(tab => {
    tab.addEventListener('click', () => {
      tabs.forEach(t => t.classList.toggle('active', t === tab));
      panels.forEach(p => p.classList.toggle('active', p.id === tab.dataset.target));
    });
  });
}

document.addEventListener('DOMContentLoaded', () => {
  initTabs();
  initPersona();
  initReminder();
  initReview();
});
