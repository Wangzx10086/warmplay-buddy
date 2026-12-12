# GitHub 上传包清单

本目录是一个完整仓库工作树，上传时将目录内文件作为仓库根目录，不要把 `work/` 或 `outputs/` 目录整体套在项目外层。

## 包含内容

- 根目录 Web 演示及所需的 HTML、CSS、JavaScript、演示 JSON、角色素材和文件名匹配复盘样例。
- `android/` 下的完整 Android Studio 工程、源代码、运行资源、单元测试和工程文档。
- `.gitignore` 已排除 Android Studio 本地产物、Gradle 构建目录、签名密钥和 `.env` 文件。

## 清理记录

- 移除不再被网页入口引用的旧 `js/reminder.js` 和 `data/events.json`。当前提醒实现由 `js/notifications.js` 使用 `data/sample-activities.json`。
- 移除只被旧 README 引用的 `assets/demo-screenshots/persona.png`、`reminder.png`、`review.png`。仍在 `data/review-samples.json` 中使用的复盘样例图保留。
- 删除 Web 与 Android 草稿里空的 `src/` 骨架目录。
- 移除 Android 运行时代码未引用的旧整图 SVG 备份，以及未使用的 `WAKE_LOCK` 权限和 BuildConfig 生成开关。
- 替换旧版测试和路演文档，避免把过往快照中的浏览器结果、图片识别能力或已删除修复写成当前状态。
- 修复 Android 源码的 Bundle 导入、视觉响应返回值、悬浮区域几何类型、贴纸目录 JVM 解析和人物卡测试调用。

## 尚未完成

- 当前目录没有 `.git` 元数据。用户需在自己的仓库中创建分支、复制此目录内容并提交。
- Android 项目没有 Gradle Wrapper。目标为 Gradle 8.9、JDK 17、AGP 8.7.3、Kotlin 2.0.21 和 SDK 35。此环境未能下载构建工具，因此 Android 编译、单测和真机验收仍未完成。
- 根目录没有添加软件许可证。公开发布前需选择许可证并确认游戏截图和第三方依赖素材的分发权限。

## 建议验证

在仓库根目录检查 Web 离线 fallback：

```powershell
python tools/sync-fallbacks.py
```

在 `android/` 内生成并提交 Gradle Wrapper 后执行：

```powershell
.\gradlew.bat :app:test :app:assembleDebug
```
