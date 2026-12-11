# Warmplay Buddy Android 源码包复验报告（P0 修复后）

复验时间：2026-12-12 00:00（GMT+8）
源码包：`C:\Users\万思涵\Downloads\warmplay-buddy-android-draft.zip`（覆盖了上一版同名文件）
SHA-256：`E9470EB1211C3534E02EEE9F36B6FCD68D3B20F2DD5E8C3D4AFCB1027446C458`（与提供值一致）
解压目录：`C:\Users\万思涵\WorkBuddy\2026-12-11-16-14-40\.tmp-warmplay-v2\`
对比基线：上一版 `A772966F...B84F3A969`（`.tmp-warmplay-eval\`）
初验报告：`WarmplayBuddy-测评报告.md`

## 总体结论

**3 个 P0 已在源码层全部修复，可进入下一阶段验收；但当前环境仍无法编译和跑测试，因此“真机通过”尚不能宣布。** 本次只改了 5 个文件，改动精确对应三项 P0 与一处假测试，无额外夹带。剩余均为非阻断的 P1/P2 观察项。

## 验证范围

- 已做：SHA-256 校验、解压、与上一版逐文件 diff、5 个改动文件的逐行静态审查、偏好 key 一致性核对、import 完整性核对、停止路径追踪、隐私声明与实际 payload 交叉核对、贴纸一致性脚本、测试改动有效性审查。
- 未做：Gradle 编译、JVM 单测执行、真机权限/OCR/语音链路验证。
- 原因（与初验相同）：本机无 `java`、无 `gradle`、无 `ANDROID_HOME` / `ANDROID_SDK_ROOT`，包内无 `gradlew`。README 亦自述未编译、未做设备验证。

## 已执行检查

| 检查 | 结果 |
|---|---|
| SHA-256 | 一致（`E9470EB1...446C458`） |
| 与上一版 diff | 仅 5 个文件变化：`CompanionService.kt`、`MainActivity.kt`、`LineGenerator.kt`、`PersonaCardTest.kt`、`docs/bugs.md` |
| `python assets/check_sticker_previews.py` | 通过：`Sticker previews match: 34859bc0e...`（与上一版相同） |
| Gradle 编译 / `:app:test` | 无法执行，工具链缺失 |
| JVM 单测（10 个测试类） | 无法执行，仅静态审阅 |

## P0 复验结论（逐条）

### P0-1 关卡结束仍持续收音 —— 已修复 ✅

初验问题：识别到 WIN/LOSE 走 `respond()` 分支，不更新 `inGameLevel`，收音每 250ms 继续重启。

本次改动（`CompanionService.kt`）：
- `:302-305` 每帧先解析 `GameInfo`，`timeLeftSec != null` 时刷新 `lastInGameSignalAt`。
- `:309-311` 检测到结算事件时，**先调用 `updateContinuousListening(false)` 再 `respond()`**，`inGameLevel` 置 false 并停止识别。
- `:316-322` 无倒计时信号时 post 8 秒超时检查，`elapsedRealtime() - lastInGameSignalAt > GAME_SIGNAL_TIMEOUT_MS` 则停收音。
- `:730` 新增常量 `GAME_SIGNAL_TIMEOUT_MS = 8_000L`。

判定：**通过**。结算立即停 + 8 秒超时兜底双保险，直接覆盖了初验指出的 WIN/LOSE 分支与 OCR 空文本两条漏停路径。

### P0-2 持续收音无独立权限门禁 —— 已修复 ✅

初验问题：开关只写偏好、服务启动前不查权限、拒权时 `onError` 无限重启。

本次改动：
- `MainActivity.kt:241-245` 新增 `voicePermissionLauncher`（`ActivityResultContracts.RequestPermission()`），回调里按授予结果设置开关并写偏好，同时给出“已允许/未获得权限”提示。
- `MainActivity.kt:258-265` 勾选开关时先 `ContextCompat.checkSelfPermission(RECORD_AUDIO)`，未授权走 launcher 申请，已授权才写入偏好。
- `CompanionService.kt:524-529` `startContinuousListening()` 入口二次校验权限；不足则关闭偏好 + `stopContinuousListening()` + return。
- `CompanionService.kt:538-543` `onError` 仅在 `ERROR_INSUFFICIENT_PERMISSIONS` 时关闭偏好并停止，不再重试；其余错误仍重启。
- import 已核对齐全（`Manifest`、`PackageManager`、`ActivityResultContracts`、`rememberLauncherForActivityResult`、`ContextCompat`）；`AndroidManifest.xml:3` 有 `RECORD_AUDIO`。

判定：**通过**。申请 → 服务启动前校验 → 拒权停重试，三层闭环完整。

### P0-3 隐私声明与实际发送不一致 —— 已修复 ✅

初验问题：`MainActivity.kt:802` 称“不发送聊天记录”，但 `chat()` 会发最近 8 条、FULL_CARD 会发人物卡全部字段。

本次改动（`MainActivity.kt:813`）：声明改为“启用后会发送……闲聊开启时会发送最近几条聊天记录，完整人物卡模式会发送人物卡内容。不会发送屏幕画面、OCR 全文、成绩或提醒以外的游戏记录。”

交叉核对实际 payload：
- `LineGenerator.kt:53-62` `chat()` 写入 `chatHistory`（`takeLast(8)`）；`HttpModelLineProvider.kt:79-81` 逐条写入 messages（每条 `take(500)`）。声明的“最近几条聊天记录”属实。
- FULL_CARD 注入人物卡字段，声明已明确列出。属实。
- `considerItemAdvice`（`CompanionService.kt:652`）发送的是解析后的 `GameInfo`（关卡类型/关卡号/倒计时/特殊事件），不是 OCR 全文；隐私声明“不发送 OCR 全文”仍成立。

判定：**通过**。声明与实际发送内容一致。

### 附加修复：人物卡假测试 —— 已修复 ✅

- `LineGenerator.kt:89` `fullCardDescription` 由 `private` 改为 `internal`。
- `PersonaCardTest.kt:31` 由 `listOf(card.identity, card.traits).joinToString(" ")` 改为真实调用 `fullCardDescription(card)`。

判定：**通过**。测试现在真正走到被测函数。`internal` 对同 module 的 test source set 可见，可见性改动合理。

## 初验非阻断项状态

| 初验建议 | 本次状态 |
|---|---|
| 关卡判定不要只靠 `timeLeftSec != null` | 部分缓解：加了 8 秒超时，但仍可能把普通文字里的时间戳误判为关卡中 |
| 关闭开关应立即停当前识别 | 未改：关闭偏好后仍等下一次 OCR 帧才停；现在开关页会申请权限但关闭路径无主动通知服务 |
| 红线输出侧兜底过滤 | 未改：仍只在提示词层 |
| 人物卡按 token 而非字符限长 | 未改：仍为字符级 |
| 补 Gradle Wrapper 与真机验证 | 未改：仍无 Wrapper、无编译记录 |

以上均为 P1/P2，不影响本次三项 P0 的验收结论。

## 最终判定

| 维度 | 初验 | 复验 |
|---|---|---|
| P0-1 关卡结束停收音 | 不通过 | **通过** |
| P0-2 权限门禁与拒权 | 部分不通过 | **通过** |
| P0-3 隐私声明一致性 | 不通过 | **通过** |
| 假测试 | 部分通过 | **通过** |
| 可编译/可跑测试 | 无法验证 | 无法验证（环境限制，未改善） |
| 真机行为 | 未验证 | 未验证 |

**建议结论：源码层 P0 全部关闭，验收意见由“退回修复”改为“有条件通过”。** 放行前仍需在项目环境（JDK 17 + AGP 8.7.3 + SDK 35）补一次 Gradle 编译与 `:app:test`，并在真机上验证：结算立即停收音、8 秒超时、拒权后开关自动关闭且不反复弹权限、隐私文案与实际网络请求一致。源码解压副本保留在 `.tmp-warmplay-v2\`，供复查。
