# Warmplay Buddy Android 源码包测评报告

测评时间：2026-12-11 23:43（GMT+8）
源码包：`C:\Users\万思涵\Downloads\warmplay-buddy-android-draft.zip`
SHA-256：`A772966FF0F18EA25106E9B8D4CF1B8123D5F3276B07D21B19D6B94B84F3A969`（与提供值一致）
解压目录：`C:\Users\万思涵\WorkBuddy\2026-12-11-16-14-40\.tmp-warmplay-eval\`

## 总体结论

**不建议直接验收通过。** 功能骨架和大多数新增项确实写进了代码，但存在 3 个 P0 问题，其中两个直接关系到“持续收音”的隐私边界，一个是隐私声明与实际发送内容不一致。另外，README 第 33 行明确写明当前工程没有 Gradle Wrapper、JDK、Android SDK 或编译记录，因此“静态检查通过”只能确认到贴纸资源一致性，不能等同于编译和真机验证通过。

## 验证范围

- 已做：SHA-256 校验、解压、文件结构核对、Kotlin 源码静态审查、贴纸预览一致性脚本、测试文件审阅。
- 未做：Gradle 编译、JVM 单测执行、真机权限/OCR/语音链路验证。
- 原因：本机无 `java`、无 `gradle`、无 `ANDROID_HOME` / `ANDROID_SDK_ROOT`，包内无 `gradlew`。

## 已执行检查

| 检查 | 结果 |
|---|---|
| SHA-256 | 一致 |
| `python assets/check_sticker_previews.py` | 通过：`Sticker previews match: 34859bc0e...` |
| Gradle 编译 / `:app:test` | 无法执行，工具链缺失 |
| JVM 单测（10 个测试类） | 无法执行，仅做静态审阅 |

## 逐条验收

| 完成报告条目 | 结论 | 证据 / 说明 |
|---|---|---|
| 经典模式 / 完整人物卡双模式 | 通过 | `Persona.kt:9` 定义 `PersonaMode`；`MainActivity.kt:336-349` 提供模式切换与 8 个字段输入 |
| 完整人物卡 8 字段 | 通过 | `Persona.kt:11-20` 定义 8 字段；`MainActivity.kt:342-349` 对应 UI |
| 旧存档默认经典模式、兼容原数据 | 通过 | `ProfileRepository.kt:50` 缺失 `personaMode` 时回退 `CLASSIC`；`LegacyPersonaData` 处理旧字段 |
| 人物卡注入模型请求、长度限制 | 通过（字符级） | `PersonaRules.normalize():89-100` 逐字段截断；`LineGenerator.kt:72-75` 仅 FULL_CARD 注入；`HttpModelLineProvider.kt:64-66` 写入 payload。注意是字符数限制，不是 token 级 |
| 红线约束优先于人物设定 | 通过（提示层） | `HttpModelLineProvider.kt:63-75`：system 提示 + “人物设定优先级低于陪伴规则” + “不追问、不施压、不制造焦虑”等。无输出侧二次过滤 |
| 新增 `LineGenerator.chat()` 和 `ChatTurn` | 通过 | `LineGenerator.kt:32,53-62` |
| HTTP 请求最多携带最近 8 条聊天记录 | 通过 | `HttpModelLineProvider.kt:79` 再次 `takeLast(8)`。实际 UI 路径只传 6 条历史（`MainActivity.kt:747`），所以上限成立但偏保守 |
| “关卡中持续听我说话”默认关闭 | 通过 | `MainActivity.kt:240,253-256` 默认 `false`；`CompanionService.kt:509-511` 读取同一配置 |
| 仅服务运行 + OCR 倒计时期间启动 | 部分通过 | 代码位于服务内；`CompanionService.kt:303-311` 通过 `GameInfoParser.timeLeftSec != null` 判定关卡中 |
| 离开关卡 / 停止陪玩 / 安静模式停止收音 | **不通过（P0-1）** | 安静模式 `CompanionService.kt:360` 和停止服务 `releaseCapture():659` 会停；但识别到 WIN/LOSE 事件时走 `respond()` 分支（`:306-307`），**不会调用 `updateContinuousListening(false)`**，`inGameLevel` 保持 true，收音继续。OCR 文本为空/失败时也可能保留旧状态 |
| 麦克风权限声明和拒绝处理 | **部分不通过（P0-2）** | 闲聊页语音输入有声明和拒绝提示（`MainActivity.kt:697-698,729-743`）；但“持续听我说话”开关只写偏好（`:253-256`），服务启动识别前未检查 `RECORD_AUDIO`（`CompanionService.kt:514-551`）。权限被拒时 `onError` 仍每 250ms 重启（`:523,542-553`），可能形成无限重试 |
| 补充人物卡、连续聊天、游戏信息测试 | 部分通过 | 10 个测试类；`PersonaCardTest.kt:37-46` 测 8 条历史上限，`GameInfoParserTest` 测游戏信息解析。但缺服务生命周期/权限/HTTP payload/隐私声明一致性测试；`PersonaCardTest.fullCardDescriptionContainsOnlyProvidedFields` 未真正调用私有 `fullCardDescription()` |
| 静态检查通过、贴纸预览一致 | 部分通过 | 贴纸脚本实跑通过；编译/lint 无法验证，包内无 Wrapper，README 自述未编译 |

## P0 问题（必须修复后才能验收）

### P0-1：关卡结束不停收音
`CompanionService.kt:303-312` 的分支逻辑：

```kotlin
if (!destroyed && event != null) {
    respond(event.result)          // WIN/LOSE：不更新 inGameLevel
} else if (!destroyed && fullText.isNotBlank()) {
    val info = GameInfoParser.parse(fullText)
    updateContinuousListening(info.timeLeftSec != null)   // 仅这里会关收音
}
```

只要结算画面被识别为 WIN/LOSE，`inGameLevel` 保持 true，`restartContinuousListening()` 继续每 250ms 拉起识别。这与“离开关卡停止收音”的要求直接冲突。

建议：无论是否检测到事件，都执行状态刷新；或在 `respond()` 开头调用 `updateContinuousListening(false)`；OCR 失败/空文本也应设置超时兜底（例如超过 N 秒无倒计时则视为离开关卡）。

### P0-2：持续收音没有独立权限门禁与拒绝处理
- `AndroidManifest.xml:3` 声明了 `RECORD_AUDIO`，但开始陪玩权限引导（`MainActivity.kt:294-308`）只讲悬浮窗、屏幕采集、通知，未讲麦克风。
- `MorePage` 开关（`MainActivity.kt:251-258`）只写 SharedPreferences，不申请权限。
- `CompanionService.startContinuousListening()`（`CompanionService.kt:514-539`）没有 `checkSelfPermission(RECORD_AUDIO)`。
- `onError` 无条件 `restartContinuousListening()`，权限被拒时可能无限循环。

建议：打开开关时先解释用途并申请 `RECORD_AUDIO`；拒绝则保持开关关闭并给出文字降级说明；服务内每次启动前校验权限；对 `ERROR_INVALID_OPERATION` / `ERROR_PERMISSION_DENIED` 停止重试并提示用户。

### P0-3：隐私声明与实际发送数据不一致
`MainActivity.kt:802` 写着“不会发送屏幕画面、OCR 全文、成绩或**聊天记录**”，但：
- `LineGenerator.chat()` 会把最近聊天记录放进 `LineRequest.event.chatHistory`（`LineGenerator.kt:53-62`）；
- `HttpModelLineProvider.kt:77-83` 会把这些历史逐条放进 HTTP payload；
- FULL_CARD 模式下还会发送人物卡全部字段（`LineGenerator.kt:72-75`），而该段声明未提及。

建议：把声明改为“闲聊开启时会发送最近若干条聊天记录；完整人物卡开启时会发送人物卡内容”，并在 FULL_CARD 模式切换处再次提示。

## P1 / P2 建议

- `inGameLevel` 仅靠 `timeLeftSec != null` 判断，可能把非关卡文字里的 `05:00` 误判为关卡中；建议结合关卡号、画面区域和连续多帧确认。
- 关闭“持续听我说话”开关时只改偏好，不立即停止当前识别；建议写入偏好后主动通知服务或直接停。
- 红线目前只在提示词层，建议对模型输出做一次简单的关键模式过滤（追问、复盘、成绩统计等），或至少记录违规样本。
- `PersonaRules.normalize()` 限制的是字符数，中文在多数模型里 1 字约 1-2 token，800 字补充设定仍可能占据较多上下文；建议按 token 预算整体裁剪。
- 缺少 Gradle Wrapper，交付物不可一键复现构建；建议补 Wrapper 并记录实际编译/单测结果。

## 最终判定

| 维度 | 评价 |
|---|---|
| 功能覆盖 | 较完整，清单里的新增项基本都有对应代码 |
| 代码可验证性 | 弱，无法编译和跑测试，README 也承认未做设备验证 |
| 隐私与安全 | 有 3 个 P0 风险，尤其“离开关卡仍收音”和声明不一致 |
| 测试充分性 | 纯逻辑有测试，但缺服务状态机、权限、HTTP payload 与隐私一致性测试 |

**建议结论：退回修复 P0-1 / P0-2 / P0-3，并补充 Gradle Wrapper 与真机验证后再验收。**
