# 当前待验证和缺陷记录

更新：2026-12-09

| ID | 状态 | 事项 | 复现/验证要求 |
|---|---|---|---|
| AND-000 | 已修复（源码，待编译） | P1 去重此前作用域是 Service 全生命周期 | 通知“新的一局”操作生成新 round ID，调用 `beginSession` 清理旧轮次去重标记。需连续两局实机验证 |
| AND-000B | 已修复（源码，待编译） | P2 关键词保存/启用对胜败词重叠判定不一致 | 保存和启用共用双向包含检查，提示冲突词对。需用“通关/未通关”复现验收 |
| AND-000C | 已修复（源码，待编译） | P3 reminders/catalog JSON 先前没有运行时读取 | `AndroidReminderStore` 加载提醒 JSON，`StickerCatalog` 启动时加载 sticker catalog。需在修改 JSON 后构建验证界面更新 |
| AND-000D | 已修复（源码，待浏览器验证） | P4 贴纸预览 file:// 路径多拼一层目录 | 预览根路径改为空字符串，从同目录读取 `body/` 等子目录 |
| AND-000E | 已修复（源码，待编译） | P5 Persona appearance/贴纸选择重复建模且读取会丢外观 | 移除 Persona appearance 与旧形象字段重复状态，统一使用 `StickerSelection`；ProfileRepository 保留旧 appearance/avatar 到新部件映射 |
| AND-000F | 已处理（源码，待编译） | P5 无调用方的 CompanionStore/ReminderRules 草稿 | 删除无调用方接口和规则文件；Keystore 接口仍保留，因为 AndroidKeystoreSecretStore 使用 |
| AND-001A | 已修复（源码，待编译） | 删除 ReminderRules.kt 时误删 ReminderRule、ReminderKind、DataStatus 模型 | 已恢复到 `domain/ReminderModels.kt`；需由 Kotlin 编译确认 |
| AND-001B | 已修复（源码，待编译） | ProfileRepository 将 Gson JsonObject 当作 org.json.JSONObject 调用 | 迁移读取逻辑统一使用 Gson JsonObject 与类型安全的字段默认值；需由 Kotlin 编译确认 |
| AND-001C | 已修复（源码，待界面验证） | 提醒只可设置小时，修改小时会清零分钟 | 增加分钟滑块，小时变更保留分钟；需检查分钟输入与闹钟重排 |
| AND-001D | 已修复（源码，待系统通知验证） | 前台服务通知有四个动作，停止入口可能折叠隐藏 | 前台通知保留停止/新一局/显示隐藏三个动作；不同 Android 版本的折叠显示需设备验证 |
| AND-001E | 已修复（源码，待并发验证） | sessionId 在主线程和抓帧线程间传递但缺少可见性保证 | 字段增加 `@Volatile`；轮次切换与迟到帧仍需设备验证 |
| AND-010 | 已修复（源码，待广播验证） | 提醒 BroadcastReceiver 返回后协程可能被进程回收 | Receiver 使用 `goAsync()`；先同步展示本地提醒，再限时生成模型文案更新；回调使用一次性完成器并在主线程 finish |
| AND-011 | 已修复（源码，待超时测试） | 各模型调用缺少统一超时 | `LineGenerator` 统一 3000 ms 预算并回退本地模板；HTTP connect/read 各设 2500 ms |
| AND-012 | 已修复（源码，待 OCR 验证） | ML Kit process 同步抛异常会让抓帧标记无法复位 | process 调用外层捕获同步异常并释放 bitmap、复位 in-flight |
| AND-013 | 已修复（源码，待校准验收） | 关键词来源硬编码且 OCR 成功回调每帧读偏好/资产 | 新增 `KeywordConfigRepository`；设置保存/启用通知服务刷新缓存；长关键词优先，同长度异结果等待下一帧，相同词禁止，包含冲突需确认 |
| AND-014 | 已修复（源码，待档案测试） | 损坏 persona 字段会连带丢失贴纸或整份档案 | persona 解析、贴纸读取分开容错；非对象的 persona 不阻断贴纸读取 |
| AND-015 | 已修复（源码，待权限生命周期验证） | MediaProjection callback 未注销 | callback 保存为字段，释放投屏资源前注销 |
| AND-016 | 已修复（源码，待调度测试） | 提醒下次触发时间逻辑内嵌，稍后闹钟可能覆盖日常排程 | 增加 `nextTriggerAt` 纯函数；snooze 使用独立 PendingIntent request code |
| AND-017 | 已修复（源码，待模型验收） | 无法区分模型失败类型 | 增加内存 `ModelErrorState` 并在模型设置页展示网络、HTTP、JSON、超时类别 |
| AND-018 | 已修复（源码，待设备旋转验证） | 旋转/尺寸变化后悬浮角色可能越界 | 新增纯函数夹取位置，拖动、布局变化和配置变化共用 |
| AND-019 | 已修复（源码，待通知验证） | 前台通知折叠态动作超出 3 个 | 保留停止/新局/显示隐藏三个动作；安静切换放入悬浮角色的按钮 |
| AND-020 | 已修复（源码，CI 待运行） | 预览页副本可能与生成源不同 | 生成脚本同步两份预览；新增哈希检查脚本与 GitHub Actions 工作流 |
| AND-021 | 已添加（待运行） | 纯逻辑关键路径没有 JVM 单测 | 增加 JUnit 与 coroutines-test，并覆盖结果检测、超时兜底、提醒触发时间、模型错误类型、档案字段容错、悬浮位置与一次性完成回调 |
| AND-001 | 待构建 | 工程没有 Gradle Wrapper，当前环境无 JDK/SDK，Android/Kotlin 源码未编译 | 用 JDK 17、AGP 8.7.3、SDK 35 执行 Gradle Sync 和 debug 构建 |
| AND-002 | 待设备验证 | MediaProjection 授权、PixelCopy/ImageReader 帧生命周期和 Android 14+ 前台服务类型 | 真机开始/停止/撤销投屏权限，确认资源释放和服务通知 |
| AND-003 | 待实画面校准 | 中文 OCR、关键字误判、识别遗漏和置信度策略 | 用真实胜负各至少五次，并测普通局内画面 |
| AND-004 | 待设备验证 | 系统悬浮窗拖动点击、横竖屏变化、可见边界和游戏触控点透 | 不同分辨率测试拖动、贴边、切应用、旋转屏幕 |
| AND-005 | 待设备验证 | Android 电池管理可能停止前台服务或闹钟延迟 | 锁屏、后台运行、重启和 OEM 省电设置测试 |
| AND-006 | 待设备验证 | 精确闹钟权限不可用时当前退回非精确 AlarmManager | 验证 Android 12+ 无精确闹钟特殊权限时的实际延迟 |
| AND-007 | 待安全/功能验收 | OpenAI 兼容接口、模型名、Keystore 恢复和服务商错误响应 | 使用用户配置的 HTTPS 服务验证超时、断网、401、错误 JSON 回退 |
| AND-008 | 已知产品限制 | 自动识别默认关闭，关键词未由《露娜快跑》真实画面确认 | 完成真实截图校准前保持 `pending-calibration` |

截至本记录更新时间，未完成新版 20 条任务书验收用例，未构建 APK。新增 JVM 测试与 CI 检查尚未运行。此表记录源码层待验证项，不代表相应功能已在设备上通过。
