# 暖游搭子 WarmPlay Buddy

一句话介绍：可自定义人设与卡通形象的游戏陪伴智能体。

## 功能

- 人设创建：设定性格、说话方式、卡通形象
- 任务提醒：签到、金币、限时活动提醒
- 截图复盘：上传截图，生成带人设语气的复盘

## 运行方式

1. 下载本仓库
2. 用浏览器打开 index.html
3. （若提醒功能受影响）在本地启动静态服务器：python -m http.server 8000，访问 http://localhost:8000

## 演示截图

![人设创建](assets/demo-screenshots/persona.png)
![任务提醒](assets/demo-screenshots/reminder.png)
![截图复盘](assets/demo-screenshots/review.png)

## 技术栈

HTML / CSS / 原生 JavaScript / localStorage / JSON

## 团队分工

- A：前端开发、功能实现、接口
- B：交互设计、形象素材、测试、文档与演示

## 演示数据

- 活动日历在 [data/events.json](data/events.json)，4 条：每日签到、午间领金币、限时空投活动、周末双倍经验。
- 复盘样例在 [data/review-samples.json](data/review-samples.json)，按截图文件名匹配。演示时上传 [assets/demo-screenshots/](assets/demo-screenshots/) 里的 pubg-win.png、pubg-top10.png、pubg-early.png、luna-progress.png，文件名必须和 JSON 里的 file 字段完全一致。
- 上传其他名字的图片也能出复盘，会用第一条样例数据，并提示"未识别到这张截图"。
- 双击打开时浏览器会拦截本地 JSON 读取，程序会自动用内置数据兜底，演示不受影响。改 JSON 时同步改 js/reminder.js 和 js/review.js 里的 FALLBACK 数据。
