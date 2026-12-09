# 暖游搭子 Android 离线开发阶段记录

更新日期：2026-12-09

## 本阶段完成

- 从旧版 `feat/luna-run-p0` 迁移三档语气兼容、语气指令、四类道具规则和角色状态素材。
- 新增完整贴纸选项：3 种轮廓、5 种颜色、4 种表情、3 套服装、3 个配件。Android 页面已有 SVG 即时组合渲染草稿。
- 建立 Android Gradle/Compose 工程骨架、首页、人设/贴纸、提醒、更多辅助、道具建议、闲聊和模型/识别词设置页面。
- 加入 Preferences DataStore 人设保存，提醒设置使用本地偏好存储。
- 加入 MediaProjection 前台服务、ML Kit 中文 OCR、内存胜负去重、系统悬浮角色、拖动/隐藏/恢复/安静陪伴代码。
- 加入固定时间 AlarmManager、重启和时区重排、完成/稍后处理、演示提醒。
- 加入三档话术、本地失败回退、HTTPS OpenAI 兼容 Provider、Keystore API 密钥保护和发送字段说明。
- 未核实的提醒和识别关键词保持演示/待校准状态。输赢自动回应默认关闭，需真实结算画面校准后再由用户启用。
- 单局结果、成绩、OCR 文本、道具使用记录、复盘、成长数据和跨局记忆不写入本地存储。
- 已添加第三方依赖版本与许可证核对待办清单。

## 本地结构检查

- Android Manifest 可解析。
- 本地提醒和识别词 JSON 可解析。
- 贴纸资源 34 个 SVG 可解析，图层数量符合 15/4/3/3。

这些检查只确认 XML、JSON 和 SVG 结构，不是 Android 构建或设备运行结果。

## 尚未完成

- 当前执行环境没有 JDK、Android SDK、Gradle、ADB 或 Kotlin 编译器，Gradle Wrapper 也未生成，Android 工程未编译。
- 当前执行环境无法访问 GitHub 或 Gradle 官方下载站点，不能在此会话安装构建工具。
- 尚未有 Android 真机或模拟器运行记录。MediaProjection、前台服务、精确闹钟、通知权限、悬浮窗点透/拖动、后台保活和 OCR 准确率均未验证。
- 未取得游戏胜负结算画面，关键词配置仍待校准，自动输赢回应保持关闭。
- 模型服务端点、模型名和密钥尚未由用户配置，网络模型路径未实际验证。
- 新版任务书 20 条验收用例尚未执行，APK 和 SHA-256 尚未生成。

## 工程位置

完整草稿目录为 `work/android-port-draft/`。打包交付物位于 `outputs/warmplay-buddy-android-draft.zip`，便于迁移到装有 Android Studio/JDK 的环境继续编译。
