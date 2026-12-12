# 暖游搭子 WarmPlay Buddy

暖游搭子是《露娜快跑》陪伴原型，提供 Web 演示和 Android 原生应用两种运行入口。

## 目录

- `index.html`、`css/`、`js/`、`data/` 和 `assets/` 构成离线优先的 Web 演示。
- [`android/`](android/README.md) 是 Kotlin/Compose 原生应用工程。
- `docs/` 包含 Web 演示脚本和当前验收记录。

## Web 演示

双击 `index.html` 可使用内置演示数据。要读取 `data/` 下的 JSON，可在仓库根目录运行：

```powershell
python -m http.server 8000
```

然后访问 `http://localhost:8000`。保存 `data/*.json` 后运行以下命令同步 `file://` 回退数据：

```powershell
python tools/sync-fallbacks.py
```

截图复盘是按文件名查找本地演示样例，不读取图片内容，也不调用视觉模型。演示图片位于 `assets/demo-screenshots/`，文件名需与 `data/review-samples.json` 中的值相同。

## Android 应用

在 Android Studio 中打开 `android/`。工程目标 JDK 17、Android Gradle Plugin 8.7.3、Kotlin 2.0.21 和 Android SDK 35。当前项目未包含 Gradle Wrapper。首次构建需在开发环境生成并提交 Wrapper，然后运行 Gradle Sync 和构建。

Android 版本支持本机 OCR、系统悬浮角色、角色人设、提醒和按需模型话术。视觉模型截图识别默认为关闭，需要单独同意。代码和设备验收状态见 [`android/docs/bugs.md`](android/docs/bugs.md)。

## 验收状态

此上传包来自本地源码快照。Web 素材做过静态引用核对。Android 源码已做静态修改，但尚未完成 Gradle 构建或真机验收。旧 Web 快照中的历史测试记录不代表当前 Android 代码的验收结果。

## 许可证

当前目录没有附加软件许可证。发布方应在公开分发前添加适用的许可证，并核对第三方依赖及演示截图素材的使用范围。
