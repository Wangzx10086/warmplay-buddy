# 暖游搭子 Android 原型

本目录包含新版 Android 原生 App 的工程草稿。当前代码增加了四维方案中的视觉、角色表现和本机 Agent 编排改进。工程仍没有安装包，本轮改动尚未编译或设备验证。

## 工程范围

- Kotlin、Android SDK 35、Compose、最低 API 26、应用 ID `com.warmplaybuddy`。
- 人设和贴纸选择由 Preferences DataStore 持久化，包含三档语气、文本指令和安静/适度/主动偏好。
- 贴纸使用 AndroidSVG 分层绘制，新增聆听、说话、加油、困倦表情以及待机呼吸、随机眨眼和事件动作。素材生成脚本会同步更新网页预览和 Android 资源。
- 胜负关键词规则和识别启用标志由用户在“更多 → 输赢识别词校准”编辑。随包默认词已依据目标游戏结算画面核实，包含“闯关成功”和“闯关失败”；更换游戏或字样变化时应先关闭识别并重新校准。
- MediaProjection 前台服务、ML Kit 中文 OCR、系统悬浮角色、通知动作和 AlarmManager 调度已写入代码。识别链路区分关卡选择、开局目标、局内和结算，时间、目标、事件字段带来源与置信度，并按状态调整 OCR 间隔。
- 提醒规则支持本地时间编辑、启停、完成、稍后处理和独立演示提醒。
- 规则话术覆盖赢、输、提醒、开跑、心情和安静陪伴。可选 OpenAI 兼容接口，密钥用 Android Keystore 加密后存储，请求失败回退到本地模板。
- 单局结果、OCR 文本、道具使用记录、复盘和跨局记忆不写入持久化层。
- 陪玩过程中可配置偶尔/适中主动陪伴、连续陪玩休息提醒和道具时机主动提醒。六类关卡各有对应话术，事件由冷却与限频调度器管理。识别依据不足时不猜测道具库存。
- 视觉模型截图识别默认关闭。用户完成单独告知与授权并配置视觉端点和密钥后，每局最多发送 5 张截图，单次间隔至少 45 秒，识别失败继续使用本机 OCR。
- 闲聊页支持可关闭的文字输入、按键语音转文字和最近消息上下文。关卡持续收音保留为默认关闭的实验选项，并说明 Android 语音识别可能使用远端服务。
- 人设页保留经典单性格模式，并新增完整人物卡模式，可填写身份、性格、说话风格、爱好习惯、常用表达、雷区、关系和补充设定。人物卡本地保存，启用模型时发送给模型服务商，红线规则优先于人物扮演。

## 目录

- `app/src/main/java/com/warmplaybuddy/`：Activity、Compose 页面、DataStore、Keystore、通知调度、OCR 和悬浮服务。
- `app/src/main/java/com/warmplaybuddy/domain/`：平台无关的人设、贴纸目录、规则建议、提醒规则、胜负识别和话术生成逻辑。
- `app/src/main/assets/`：提醒样例、已核实的初始识别词配置和 SVG 贴纸图层。
- `app/src/main/assets/reminders.json`：提醒默认运行时配置。用户覆盖按 reminder ID 持久化。
- `app/src/main/assets/sticker/catalog.json`：贴纸选项 ID 和显示标签的运行时配置。
- `assets/sticker/`：素材生成脚本、素材目录和本地浏览器预览。
- `docs/`：权限生命周期、运行边界、第三方依赖清单和人工标注的实机画面样例。

旧版 `avatar` / `appearance` 字段读取时会映射到新版统一的贴纸部件 ID，写入新结构后由 `sticker` 字段维护外观，避免 persona 内出现第二套状态。

## 构建环境

工程目标 JDK 17、Gradle 8.9、Android Gradle Plugin 8.7.3、Kotlin 2.0.21 和 Android SDK 35。当前未包含 Gradle Wrapper。使用 Android Studio 打开本目录后，先为 Gradle 8.9 生成 Wrapper 并提交 `gradlew`、`gradlew.bat`、`gradle/wrapper/`，再同步依赖、构建 APK 并进行设备验证。

纯逻辑 JVM 单测位于 `app/src/test/java/`，Wrapper 生成后从本目录运行 `./gradlew :app:test`，Windows 可运行 `gradlew.bat :app:test`。角色预览一致性可用 `python assets/check_sticker_previews.py` 检查，生成脚本会同时更新网页预览与 Android assets 副本。

## 设备权限流程

首次点击“开始陪玩”会说明悬浮窗、屏幕采集、本地 OCR 和前台服务通知的用途，然后依次请求悬浮窗、通知和系统 MediaProjection 授权。用户拒绝屏幕采集时服务不启动。用户拒绝通知权限时仍可继续授权采集，系统可能不在通知抽屉展示前台服务通知。

完整操作和数据发送边界见 `docs/permission-and-runtime-flow.md`。演示值和关键字在真实游戏画面校准前均属于待确认内容。
