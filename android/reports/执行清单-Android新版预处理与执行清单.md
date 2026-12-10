# 暖游搭子 Android 新版预处理与执行清单

依据：用户提供的《暖游搭子-露娜快跑2(2).md》。本文将其作为新版本需求基线。上一版网页任务书仅用于识别可复用内容。

## 当前预处理结论

- 正确的 `warmplay-buddy-feat-luna-run-p0.zip` 已找到并解压到 `work/warmplay-buddy-feat-luna-run-p0`，包含升级模块和素材。此前下载的 `main` 版本也已保留用于比较。
- 已根据旧分支迁移纯 Kotlin 逻辑并集成到 `work/android-port-draft/app/src/main/java/com/warmplaybuddy/domain/`。
- 已完成贴纸角色素材第一版：3 种轮廓 × 5 色、4 种表情、3 套服装、3 个配件，另复制旧分支 9 个完整角色状态 SVG。浏览器组合预览和素材目录说明已生成。
- 已补齐 Android 业务逻辑和页面草稿：人设/指令、贴纸目录、道具建议、内存胜负去重、固定提醒、三档话术、Keystore 密钥存储和可选 HTTP Provider。
- 已建立 Gradle/Manifest 配置、Compose 首页、贴纸定制与 SVG 叠绘、提醒编辑/通知动作、道具局势输入、有限聊天和设置页。搭子资料使用 Preferences DataStore 保存。
- 已加入 MediaProjection 前台服务、本地 ML Kit 中文 OCR、关键词默认关闭与校准界面、系统悬浮角色及通知隐藏/恢复/安静/停止动作。
- 已加入本地 AlarmManager 提醒调度、精确闹钟访问入口、重启/时区重排、完成/稍后处理及模型请求的本地话术兜底。
- 已整理数据来源、权限/采集/悬浮窗/隐私说明、待验证缺陷和路演脚本。
- 用户刚下载的 `warmplay-buddy-main.zip` 已解压到 `work/warmplay-buddy-main`。根据压缩包文件列表和 README，它是基础 `main` 版本，不是目标 `feat/luna-run-p0`。
- 当前环境未找到 `java`、`gradle`、`adb`、`kotlinc` 或 Android SDK/Studio；GitHub 与 Gradle 官方站点的终端网络连接不可用。
- Android 工程、UI 和系统服务代码已写入草稿项目，未进行 Kotlin/Gradle 编译；真实运行效果未验证。胜负自动回应默认关闭，需真实结算画面校准后才能启用。
- 已按《离线测试报告.md》第三部分落实 P1–P5 修改，并完成一次静态核对。提醒分钟恢复和单色贴纸选项回退已修正，更新后的离线 ZIP 已重建；尚未编译或运行 Android 工程。

## GitHub 开源参考检索

检索日期：2026-12-08。以下结论来自 GitHub 仓库页面和 README。依赖引入前仍要固定版本并复核许可证文件与 Android 版本兼容性。

| 项目 | 可参考内容 | 许可/状态 | 对本项目的决策 |
|---|---|---|---|
| [googlesamples/mlkit](https://github.com/googlesamples/mlkit) | 官方 Android ML Kit 示例。仓库 README 指向 Android `vision-quickstart`，可借鉴识别器初始化、InputImage 输入和识别结果处理；ML Kit 适合本地识别画面文字 | 仓库显示 Apache-2.0，Google 官方示例，约 4.3k stars。样例不是 MediaProjection 服务范例 | 采用 ML Kit Text Recognition v2 作为 OCR 首选评估方案。参考官方样例写法，自己的 MediaProjection 帧转图片并送 OCR。只摘取必要代码并保留许可证/版权声明 |
| [yhaolpz/FloatWindow](https://github.com/yhaolpz/FloatWindow) | 具备拖动、贴边、位置百分比、显示/隐藏、权限结果监听及拖动点击冲突处理 | 仓库标 Apache-2.0，约 4.2k stars；README 使用旧 Gradle/JitPack 接入示例，更新较久，主要兼容旧 Android 版本 | 只参考拖动状态、位置限制和点击抑制思路。先用 Android 原生 `WindowManager` + `TYPE_APPLICATION_OVERLAY` 做最小实现，不直接加这个依赖，以免旧权限和旧依赖增加兼容负担 |
| [MaxxxDong/game-companion-android](https://github.com/MaxxxDong/game-companion-android) | 主题最接近：MediaProjection、设备端 OCR/视觉、事件仲裁、overlay、模型请求分层、离线回放和大量纯逻辑测试 | GitHub 页面描述为只读游戏搭子原型，0 stars；页面没有显示许可证入口或仓库 LICENSE 文件 | 不复制/改写其源码，直到仓库明确提供允许再利用的许可证。可把其 README 中的模块切分、只读边界和验收思路作为架构参考。注意其 YOLO/MNN/Qwen 和金铲铲策略远超本项目需求，不搬入 |
| [catmo-h/android-local-ocr](https://github.com/catmo-h/android-local-ocr) | 搜索结果描述为 MediaProjection + ML Kit 屏幕 OCR | 搜索页显示 0 stars，未从仓库主页核实许可证和质量 | 暂不列为代码依赖。可在拿到旧仓库和 Android 环境后再核验源码、许可证、维护情况 |

### 参考后的低工作量技术选择

- **OCR**：使用 ML Kit Text Recognition v2，不训练模型、不接 YOLO。先验证中文结算字样识别，再决定是否需英文识别器。逐帧只处理必要分辨率/区域，保留一帧在途，识别完成后再采下一帧，避免任务堆积。
- **抓屏**：MediaProjection 和 Android 前台服务自行实现。这部分紧贴 Android API 版本与用户授权生命周期，不从不明项目整段移植。
- **悬浮窗**：原生 WindowManager 自行实现最薄一层。可复用 FloatWindow 的交互经验，但不要把权限申请、生命周期和游戏覆盖行为交给旧库封装。
- **事件判断**：新建纯 Kotlin `ResultDetector`，输入 OCR 文本与会话状态，输出 `WIN` / `LOSE` / `NONE`。通过时间窗口和会话内标记去重，不持久化结果。
- **话术**：保留 `LineGenerator` 接口与规则模板。云端模型只收到事件类型和用户明确设置的人设字段，OCR 原文/帧不发出。
- **避免过度建设**：不引入目标检测、游戏自动化、AccessibilityService 控制、TTS、向量库、账号系统或云端识图。它们不是新版 P0 所需。

### 来源与许可处理

1. 对采用的第三方库，锁定具体 Maven artifact/version，保存对应 LICENSE 和 NOTICE（若有），在 README 的第三方组件表中记录用途和修改。
2. 对仅参考的仓库，不复制代码、图标、截图或文案。若未来要移植代码，先确认仓库根目录和子模块许可证都允许，再保留版权与许可声明。
3. Google ML Kit SDK 的使用条款、模型下载行为与离线可用性，需在选定具体文本识别依赖版本后核对。代码样例许可证不等于 SDK 本身条款。
4. 目标分支源码已下载到本地。后续从该 ZIP 移植逻辑和素材时，保留原目录作为只读参考，迁移到新的 Android 工程。

## 旧仓库 `feat/luna-run-p0` 实际盘点

分支入口：[Wangzx10086/warmplay-buddy/tree/feat/luna-run-p0](https://github.com/Wangzx10086/warmplay-buddy/tree/feat/luna-run-p0)。远程文件树包含 `js/`、`data/`、`assets/`、`css/`、`docs/`、`tools/`、`index.html` 和 README。已检查 `persona.js`、`item-coach.js`、`reminder.js`、`storage.js` 与 README。

| Android 新模块 | 旧版可直接参考的来源 | 迁移方式与删除项 |
|---|---|---|
| `PersonaStore` / 语气控制 | [`js/persona.js`](https://github.com/Wangzx10086/warmplay-buddy/blob/feat/luna-run-p0/js/persona.js) | 将 gentle/coach/roast 映射、旧 style 兼容、默认人设、明确短语匹配、一次性/默认切换策略移植成 Kotlin。剔除依赖网页 DOM、`Session` 和浏览器 `Store` 的部分。旧 `STYLE_CONFIG` 中复盘语句不进入 Android |
| `ItemCoach` | [`js/item-coach.js`](https://github.com/Wangzx10086/warmplay-buddy/blob/feat/luna-run-p0/js/item-coach.js) | 按现有顺序移植规则 1–6、未知库存条件措辞和 facts/reason 结构。移除阶段作为玩家触发入口的 UI，但保留会影响规则判断的玩家报告局势字段。不要接道具使用历史或行为习惯 |
| `ReminderScheduler` | [`js/reminder.js`](https://github.com/Wangzx10086/warmplay-buddy/blob/feat/luna-run-p0/js/reminder.js)、[`data/events.json`](https://github.com/Wangzx10086/warmplay-buddy/blob/feat/luna-run-p0/data/events.json) | 复用提醒数据字段、固定时刻和演示提醒概念。把 `setInterval`/页面弹窗改成 Android `AlarmManager` 或适用的系统调度方案及通知通道。新版不要迁移网页的每日限频、安静时段或旧的双人游戏提醒样例 |
| `PersonaStore` 数据兼容 | [`js/storage.js`](https://github.com/Wangzx10086/warmplay-buddy/blob/feat/luna-run-p0/js/storage.js) | 沿用字段恢复、损坏值回退、版本化 key 的思想。Android 改用 DataStore/SharedPreferences；不移植 `localStorage`、全局 `Clock.offsetMs` 或网页总线 |
| 话术模板 | [`data/buddy-dialogue.json`](https://github.com/Wangzx10086/warmplay-buddy/tree/feat/luna-run-p0/data) 与 [`js/persona.js`](https://github.com/Wangzx10086/warmplay-buddy/blob/feat/luna-run-p0/js/persona.js) | 迁移三档语气并清理所有成绩评价、复盘建议、下局约定和养成提醒。拆为 win/lose/reminder/chat 四类，补齐缺失条目再接模型兜底 |
| 贴纸角色资源 | [`assets/`](https://github.com/Wangzx10086/warmplay-buddy/tree/feat/luna-run-p0/assets) | 已保留 9 个旧 SVG，并新增符合新版选项数量的独立原创图层。完成素材规格；Android UI 接入和设备视觉走查仍待进行 |
| OCR 与输赢识别 | 旧版无自动识别实现 | 新增模块。用官方 ML Kit 示例处理 OCR API；MediaProjection 抓屏、帧生命周期、胜负匹配和会话去重由 Android 项目新增 |
| 系统悬浮窗 | [`js/floating-companion.js`](https://github.com/Wangzx10086/warmplay-buddy/blob/feat/luna-run-p0/js/floating-companion.js) | 复用角色状态、拖动、菜单收起和相对位置体验定义。网页 DOM 代码需原生重写为 WindowManager overlay |

### 移植时应作为纯逻辑复用的第一批内容

1. 从 `item-coach.js` 移植 `effectiveTimeCritical`、剩余目标枚举、库存未知/用完判断、按序首条命中和事实说明。让 Kotlin 函数保持无 UI、无存储副作用。
2. 从 `persona.js` 移植 `LEGACY_STYLE_TO_TONE`、`parseToneCommand` 的明确短语冲突判定与默认偏好写入边界。
3. 从提醒 JSON 迁移可编辑提醒条目与演示数据标记。调度实现替换为 Android 方案，业务数据保持统一结构。
4. 从 `assets/` 复用原创素材并由 Android 组件承载；不要将旧网页页面或 DOM 组件塞进 WebView 来假装系统悬浮窗。

目标分支 ZIP 已在本地，纯逻辑迁移草稿已创建。直接 `git clone` 仍受当前终端网络限制，但这不影响使用 ZIP 中的源码。旧仓库 README 未见许可证声明；这是用户自己的项目代码与素材。第三方库仍需单独审查许可证。

用户先下载的 ZIP 是 `warmplay-buddy-main.zip`，仅包含基础 `index.html`、`js/app.js`、`js/persona.js`、`js/reminder.js`、`js/review.js`、旧截图样例和基础素材。它不含升级分支的 `item-coach.js`、`floating-companion.js`、`storage.js`、`session.js` 等模块，已保留在 `work/warmplay-buddy-main` 供比对。随后下载的正确 ZIP 是 `warmplay-buddy-feat-luna-run-p0.zip`，已解压到 `work/warmplay-buddy-feat-luna-run-p0`，并验证包含上述升级模块。

Android 迁移代码已集成到 `work/android-port-draft/app/src/main/java/com/warmplaybuddy/domain/`：`Persona.kt` 处理旧语气映射与指令解析，`ItemCoach.kt` 移植道具优先规则并移除了手动阶段入口和道具使用记录。工程未编译。

## 新版范围基线

### P0 必须交付

1. Android 原生 Kotlin App 和可安装 APK。
2. 搭子档案、贴纸形象定制、三档语气、文本指令、陪伴偏好、即时预览和本地保存。
3. 固定时间日常提醒、提醒操作和演示提醒。
4. MediaProjection 授权、前台服务抓屏、本地 OCR、输赢关键字检测和每局去重。
5. 系统悬浮窗、角色状态、自动气泡、拖动、收起、隐藏、恢复和位置保存。
6. 话术接口。大模型可选配置，规则模板在无密钥、断网或请求失败时兜底。
7. 四类道具的即时规则建议，不落使用记录。
8. 有限主题闲聊、权限引导、错误状态和本地数据恢复。
9. README、数据来源说明、真机验证记录和新版路演稿。

### 必须从旧版移除

局内四阶段手动触发、手动输赢按钮、单局与道具记录、复盘、成长档案、徽章、露娜小屋养成、萌鸭摘要、提醒限频与安静时段、下局约定、玩家上传结算截图的流程。输赢识别结果只保留在内存中用于当前会话去重和回应。

## 可复用内容映射

| 旧版内容 | 新版处理 |
|---|---|
| 三档语气、persona 字段、话术文案 | 迁移到 Android 数据模型和模板兜底，逐条确认不含复盘/成绩话术 |
| 贴纸角色和素材 | 迁移并补齐新版规格数量，检查授权、分辨率和资源命名 |
| 四类道具规则 | 迁移规则条件与理由，移除使用结果写入、库存扣减和习惯总结 |
| 签到/金币/活动样例 | 迁移固定提醒配置；小屋只保留金币提醒，全部注明来源/演示状态 |
| 网页悬浮角色交互 | 仅复用视觉与交互参考，Android 悬浮窗须原生重做 |
| 网页局内/局后流程和历史 | 不迁移到新版产品；从新 App 的导航、持久化和演示脚本中排除 |
| 旧 README、旧路演稿、旧截图 | 按新版安装、授权、OCR 和不记录成绩的主线重写 |

## 实施步骤

### 阶段 0：环境和输入准备

- [x] 获取旧网页仓库源码，核对 `feat/luna-run-p0` 的模块与素材。
- [ ] 安装并确认 JDK、Android Studio/SDK、Gradle、ADB，记录版本与 SDK 路径。
- [ ] 连接目标 Android 真机，确认系统版本、品牌型号、分辨率及 USB 调试可用。
- [ ] 收集胜利与失败结算画面样本、清晰度不同的模糊画面，以及游戏内四类道具实际名称/效果证据。
- [x] 选择 ML Kit 中文文本识别依赖并加入 Gradle 配置。实际模型初始化、下载和离线情况需设备验证。
- [x] 添加可配置 OpenAI 兼容接口、Keystore 密钥存储和数据发送告知。真实供应商、模型和密钥由用户设置。
- [x] 暂定应用 ID `com.warmplaybuddy`、最低 Android API 26、目标/编译 API 35、版本 0.1.0。

### 阶段 1：建立可运行基线

- [ ] 完成 Android 工程并编译空首页；Gradle 工程骨架已建，尚无 Wrapper 或构建验证。
- [x] 建立领域模块边界：persona、贴纸、道具建议、OCR 文本结果、提醒、话术和存储接口。
- [x] 编写 Android 系统模块草稿：`CompanionService`、MediaProjection、OCR、悬浮窗、通知与 AlarmManager。尚无编译结果。
- [x] 持久化范围限制在人设、提醒状态/配置、识别词和悬浮位置；不包含成绩、局记录、统计。
- [x] 加入首页、权限入口和通知中的恢复/停止路径。仍需编译与交互验收。

### 阶段 2：搭子定制

- [x] 完成 persona 字段模型、旧 `gentle/calm/sarcastic/energetic` 映射和文本语气指令解析草稿。
- [x] 完成角色素材、选项目录和浏览器即时组合预览。
- [x] 搭子定制页接入五类选择、语气命令、偏好、DataStore 保存和分层 SVG 即时渲染草稿。
- [x] 准备至少三种轮廓、五种底色、四种表情、三套服装、三个配件素材。
- [ ] 编译并验收人设页面；模型与选择逻辑已写入，尚未构建确认。
- [ ] 覆盖赢、输、提醒、闲聊四场景预览，重启后验证配置恢复。

### 当前尚余工作（不连接手机）

1. 获取 JDK 17 与 Android SDK 35，生成/补齐 Gradle Wrapper，执行首次 Gradle Sync 和源码编译；本环境未找到 JDK、Gradle 或 Android SDK。
2. 修复编译器报告的问题，并用模拟器或设备验证 Compose 页面和 DataStore 恢复。当前源码没有任何构建结果。
3. 校对 Android 12–15 的 exact alarm、MediaProjection、前台服务、通知权限和 boot receiver API 行为。
4. 选定并实际连通 HTTPS 模型服务，确认响应格式、断网/超时/401 兜底；模型供应商和密钥由用户配置。
5. 真实游戏胜负画面尚未提供。自动输赢回应保持关闭；准备真实校准图后再决定关键词和启用状态。
6. Android 真机连接按当前要求暂缓。后续需验收 OCR 识别率、悬浮窗点击穿透/边界、后台保活、精确提醒和权限撤销。

当前环境没有发现 JDK、Gradle、ADB、Kotlin 编译器或 Android SDK，且无法连接 Gradle 官方下载站点。源码已备好但无法编译确认。手机连接和设备验收按当前要求暂不执行。

### 角色素材阶段产物

- 源素材与组合预览：[贴纸素材目录](../work/android-port-draft/assets/sticker/README.md)、[预览页面](../work/android-port-draft/assets/sticker/preview.html)。目录包含 15 个身体底层、4 个表情层、3 个服装层、3 个配件层、9 个旧角色 SVG、生成脚本和选项目录 `catalog.json`。
- Android 数据映射：[StickerCatalog.kt](../work/android-port-draft/app/src/main/java/com/warmplaybuddy/domain/StickerCatalog.kt) 和 [Persona.kt](../work/android-port-draft/app/src/main/java/com/warmplaybuddy/domain/Persona.kt)。形象选择以五个部件 ID 保存。
- 所有图层统一为 120×120 SVG 画布。工程已配置 AndroidSVG 并加入分层 View，真实屏幕观感仍待构建和设备走查。
- 资源检查结果：25 个分层 SVG 加 9 个旧素材共 34 个 SVG 均能解析；分类数量为 15/4/3/3。素材可访问性和实际 Android 屏幕观感尚未在真机确认。

### 阶段 3：授权与自动识别

- [x] 权限引导解释屏幕采集、悬浮窗、前台通知和后台限制。
- [x] 接入 MediaProjection 首次授权及拒绝时不启动提示。
- [x] 加入前台服务抓帧、本地 ML Kit OCR 和关键词设置 UI。
- [x] 识别结果只在内存保存，以会话 ID + 结果类型去重。
- [x] 增加通知栏“新的一局”入口，切换 round ID 并忽略上一局迟到的 OCR 回调；待编译及连续两局验证。
- [x] 无关键词、未校准关键词时不回应并等待后续帧。
- [ ] 真实胜负画面校准、误判记录、低清晰度与弱识别表现待手机验收。

### 阶段 4：系统悬浮与话术

- [x] 加入 `TYPE_APPLICATION_OVERLAY` 角色视图、拖动、隐藏/通知恢复、安静和停止动作。
- [x] 拖动阈值、可见区域约束和归一化位置保存已写入；旋转/窗口尺寸变化行为待设备核验。
- [x] 加入识别后切换表情和话术气泡。
- [x] 加入五秒气泡与安静陪伴。
- [x] `LineGenerator` 覆盖三种语气与赢/输/提醒/聊天模板。
- [x] 加入 OpenAI 兼容 Provider、失败兜底和 Keystore 密钥存储。
- [x] 设置页说明模型请求字段，不上传图像和 OCR 全文。

### 阶段 5：提醒、道具与闲聊

- [x] 配置签到、金币、小屋金币、限时活动样例，支持本地时间/名称/内容编辑和启停。
- [x] 新调度不包含限频和安静时段，也无萌鸭或小屋养成提醒。
- [x] 演示提醒使用独立 ID，不修改真实待办。
- [x] 四类道具即时计算，不写使用结果或历史。
- [x] 有限主题聊天接本地模板，并可切换模型 Provider。
- [ ] 通知准点性、权限拒绝、跨日/重启、模型错误码和页面流程仍未运行验收。

### 阶段 6：验收与交付

- [ ] 完成新版 20 条验收用例，当前没有构建结果。
- [ ] 按完整路径演示：定制 → 授权 → 胜利识别 → 鼓励 → 失败识别 → 安慰 → 安静陪伴 → 提醒 → 闲聊。
- [ ] 补测断网/无密钥模板兜底、权限关闭、模糊画面、后台切换和服务恢复。
- [ ] 检查应用存储中不存在成绩、局记录、统计和跨局记忆。
- [ ] 构建 APK，记录 SHA-256、版本、安装步骤和权限说明。
- [x] 已建立新版 README、数据来源说明、缺陷清单和三分钟路演稿。
- [x] 已落实离线报告第三部分 P1–P5 修改并重建源码 ZIP；源码检查不代表 Android 构建通过，详见 [第三部分修改落实记录](./第三部分修改落实记录.md)。

## 新版验收记录表

每个新版任务书用例均按以下字段留证：`用例编号 | 设备/Android 版本 | 前置条件 | 操作步骤 | 预期 | 实际 | 通过/失败/未测 | 证据路径 | 缺陷编号`。

新版用例共 20 条，覆盖人设、定制、截屏权限、识别正确性和去重、未识别、输赢情绪、语气差异、模型兜底、延迟掩盖、悬浮窗、提醒、道具、闲聊、安静陪伴、后台保活、权限关闭及能力边界。识别准确性需分别使用真实胜负画面多次验证，不能用网页预览或静态假数据替代。

## 执行顺序与依赖

`旧仓库/环境确认 → 原生空工程安装 → 定制与存储 → 权限和抓屏 → OCR 与识别去重 → 系统悬浮窗 → 话术 → 提醒/道具/闲聊 → 真机全量验收 → APK/文档/路演交付`

识别和悬浮窗联调依赖 Android 真机授权。胜负识别验收依赖真实结算画面。大模型主路径验收依赖明确的供应商和密钥，模板兜底可先独立验收。
