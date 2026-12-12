// 入口：按顺序初始化各模块
console.log('warmplay ready');

document.addEventListener('DOMContentLoaded', () => {
  Router.init();
  Session.init();
  initPersona();
  Reminders.init();
  initHome();
  initPlayPanel();
  initHistory();
  FloatCompanion.init();
  initReview();

  const note = document.getElementById('data-note');
  const paintNote = () => { note.textContent = dataSourceNote(); };
  paintNote();
  Bus.on('data', paintNote);

  // 页面从后台回来时刷新一遍显示（日期可能已经跨天）
  document.addEventListener('visibilitychange', () => { if (!document.hidden) { Bus.emit('cards'); } });

  // 异步读取 data/*.json；失败时已经在用内置演示数据，不影响使用
  loadData();
});
