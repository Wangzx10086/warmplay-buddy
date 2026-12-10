# 暖游搭子 Android 原型

本目录包含新版 Android 原生 App 的工程草稿。它已覆盖核心页面和系统功能代码，但没有安装包，也没有编译或设备验证记录。

## 工程范围

- Kotlin、Android SDK 35、Compose、最低 API 26、应用 ID `com.warmplaybuddy`。
- 人设和贴纸选择由 Preferences DataStore 持久化，包含三档语气、文本指令和安静/适度/主动偏好。
- 贴纸使用 AndroidSVG 分层绘制。预览和各部件素材位于 `app/src/main/assets/sticker/`。
- 胜负关键词规则和识别启用标志由用户在“更多 → 输赢识别词校准”编辑。默认配置为待校准，未标记校准前自动输赢回应关闭。
- MediaProjection 前台服务、ML Kit 中文 OCR、系统悬浮角色、通知动作和 AlarmManager 调度已写入代码。
- 提醒规则支持本地时间编辑、启停、完成、稍后处理和独立演示提醒。
- 规则话术覆盖赢、输、提醒、开跑、心情和安静陪伴。可选 OpenAI 兼容接口，密钥用 Android Keystore 加密后存储，请求失败回退到本地模板。
- 单局结果、OCR 文本、道具使用记录、复盘和跨局记忆不写入持久化层。

## 目录

- `app/src/main/java/com/warmplaybuddy/`：Activity、Compose 页面、DataStore、Keystore、通知调度、OCR 和悬浮服务。
- `app/src/main/java/com/warmplaybuddy/domain/`：平台无关的人设、贴纸目录、规则建议、提醒规则、胜负识别和话术生成逻辑。
- `app/src/main/assets/`：提醒样例、待校准关键词和 SVG 贴纸图层。
- `app/src/main/assets/reminders.json`：提醒默认运行时配置。用户覆盖按 reminder ID 持久化。
- `app/src/main/assets/sticker/catalog.json`：贴纸选项 ID 和显示标签的运行时配置。
- `assets/sticker/`：素材生成脚本、素材目录和本地浏览器预览。
- `docs/`：权限生命周期、运行边界和第三方依赖清单。

旧版 `avatar` / `appearance` 字段读取时会映射到新版统一的贴纸部件 ID，写入新结构后由 `sticker` 字段维护外观，避免 persona 内出现第二套状态。

## 构建环境

工程目标 JDK 17、Android Gradle Plugin 8.7.3、Kotlin 2.0.21 和 Android SDK 35。当前未包含 Gradle Wrapper。此环境没有 JDK、Android SDK、Gradle 或 Kotlin 编译器，代码尚未编译。取得 Android Studio 或等效工具链后，先同步依赖、编译 debug APK，再开始设备验证。

纯逻辑 JVM 单测位于 `app/src/test/java/`，工具链就绪后从工程目录运行 `gradle :app:test` 或生成 Wrapper 后运行 `./gradlew :app:test`。角色预览一致性可用 `python assets/check_sticker_previews.py` 检查，生成脚本会同时更新网页预览与 Android assets 副本。

## 设备权限流程

首次点击“开始陪玩”会说明悬浮窗、屏幕采集、本地 OCR 和前台服务通知的用途，然后依次请求悬浮窗、通知和系统 MediaProjection 授权。用户拒绝屏幕采集时服务不启动。用户拒绝通知权限时仍可继续授权采集，系统可能不在通知抽屉展示前台服务通知。

完整操作和数据发送边界见 `docs/permission-and-runtime-flow.md`。演示值和关键字在真实游戏画面校准前均属于待确认内容。

## 本分支新增：离线验证成果

本分支 `android-offline-draft` 在工程包之外附带 `reports/`，收录五轮离线测试报告、可重跑脚本与执行记录，详见 [`reports/README.md`](reports/README.md)。

- 工程包 SHA-256：`F77A131A0DA24DBB197EA13B06037244F5465856126122D61B4568C2C13A7B80`（117 个文件，未改动）。
- 第五轮结果：194 条离线断言全部通过、0 失败；结论来自静态审查与行为移植测试，**未做真实 Gradle 编译或真机验收**。
- 输赢识别默认关闭（待真实画面校准）；S1–S9 精简与五个代码任务包均已落实并通过断言。
