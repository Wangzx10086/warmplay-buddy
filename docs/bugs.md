# 当前验收记录

更新于 2026-12-13。

## Web 演示

- 页面入口加载 `js/notifications.js` 作为提醒调度器。
- `data/sample-activities.json`、`data/luna-game-config.json` 和 `data/buddy-dialogue.json` 是运行数据。双击打开时使用 `js/data-fallback.js` 的内置副本。
- `tools/sync-fallbacks.py` 从三个运行时 JSON 重新生成回退数据。
- 截图复盘只按图片文件名匹配 `data/review-samples.json`，不分析图像像素。复盘样例图为 PUBG 与露娜快跑演示素材。
- 旧版 `js/reminder.js`、`data/events.json` 已从上传树移除，当前入口没有引用。

Web 源码尚需在 Chrome 和 Edge 分别检查双击打开与本地服务器模式。之前旧文档中的 T1–T10 记录来自较早的网页快照，不能视为当前完整项目的回归结果。

## Android

| 状态 | 验收项 |
|---|---|
| 待构建 | 使用 JDK 17、Gradle Wrapper、AGP 8.7.3、SDK 35 执行 Debug/Release 构建和 JVM 单测 |
| 待真机 | MediaProjection 授权/停止、悬浮窗拖动与关键区域避让、Android 14+ 服务类型、屏幕旋转与窄屏布局 |
| 待 OCR 标注 | 关卡选择、开局目标、局内计时、六类关卡标题、道具库存和胜负结算 |
| 默认关闭，待专项验收 | 向视觉模型发送截图；需要配置服务端点、密钥并在应用中单独同意 |
| 默认关闭，待专项验收 | 关卡持续收音；需要麦克风权限、麦克风前台服务类型和电量/后台测试 |

此仓库没有 `git` 元数据。当前包是可上传的源码目录，不代表已经提交或推送到 GitHub。
