# 第三方依赖记录

当前工程仅声明 Maven 依赖，没有复制 GitHub 示例仓库的源文件。由于工程尚未 Gradle Sync，下面清单仅基于 `app/build.gradle.kts` 声明，未解析完整传递依赖或校验每个制品许可证。

| 组件 | 当前声明 | 用途 | 交付前动作 |
|---|---|---|---|
| AndroidX Compose / Activity / Core / Lifecycle / DataStore | Compose BOM `2024.12.01`；Activity Compose `1.10.0`；Core KTX `1.15.0`；Lifecycle `2.8.7`；DataStore Preferences `1.1.2` | 页面、生命周期和本地设置 | Gradle Sync 后生成依赖清单并附带对应许可证 |
| Kotlin / Android Gradle Plugin | Kotlin `2.0.21`；AGP `8.7.3` | 编译工具 | 使用官方发行版，记录 Gradle Wrapper 版本和插件许可证 |
| Google ML Kit Text Recognition Chinese | `16.0.1` | 本地中文 OCR | 核对 ML Kit 条款、模型下载/离线行为和设备服务要求 |
| AndroidSVG | `1.4` | 在 Android View 中绘制 SVG 贴纸图层 | 核对该制品的 LICENSE/NOTICE，并将其随发行包记录 |
| Gson | `2.11.0` | 本地结构化配置序列化 | 记录许可证及传递依赖 |

构建环境可用后运行依赖报告，固定解析出的完整版本，并将所用二进制的许可证文件汇总到 `app/src/main/assets/third-party/` 或发行包附带的 NOTICE。不要从参考仓库复制角色图、截图或实现代码。
