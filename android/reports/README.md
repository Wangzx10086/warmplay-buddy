# 离线验证成果索引

本目录收录暖游搭子 Android 离线工程包从初测到第五轮的验证成果，用于追溯每一轮发现、修复与回归结果。

## 轮次总览

| 轮次 | 报告 | 脚本 / 输出 | 结果 |
|---|---|---|---|
| R1 | `R1-离线测试报告.md` | `R1-run_offline_tests.py` | 65 条断言全过；发现 P1–P5 |
| R2 | `R2-回归测试报告.md` | `R2-run_regression_tests.py`、`R2-regression_output.txt` | 97 通过 / 4 失败（发现两个编译阻断） |
| R3 | `R3-第三轮回归测试报告.md` | `R3-run_regression_tests.py`、`R3-regression_output.txt` | 117 通过 / 0 失败 |
| R4 | `R4-第四轮回归测试报告.md` | `R4-run_regression_tests.py`、`R4-regression_output.txt` | 178 通过 / 1 失败（org.json 测试依赖） |
| R5 | `R5-第五轮评估报告.md` | `R5-run_regression_tests.py`、`R5-regression_output.txt` | 194 通过 / 0 失败 / 5 警告 |

R5 的 5 条警告均为已知且要求忽略的配置/环境项：org.json 测试依赖、JVM 未真实执行、StickerCatalogTest 全局状态、S9 等价性在独立脚本验证。

## 清单与记录

- `执行清单-Android新版预处理与执行清单.md` — 20 条验收用例与任务拆解
- `阶段记录-Android离线开发阶段记录.md` — 各阶段交付与状态
- `落实记录-第三部分修改.md` — P1–P5 落实说明
- `落实记录-代码待办.md` — 五个代码任务包与 S1–S9 落实说明
- `R3-未完成与改进清单.md` — 代码层待修复/提升清单（C1–C9 / Q1–Q7）
- `R4-当前可精简清单.md` — S1–S9 精简项清单

## 复跑说明

- 脚本为 Python 3 编写，无需第三方依赖；在各轮工程包根目录下运行 `python run_regression_tests.py`。
- 脚本中的 ZIP 路径为作者本机绝对路径，在其他机器复跑前需改为本地 ZIP 路径。
- 本机无 JDK / Gradle / Android SDK，所有结论为静态审查与纯逻辑移植测试结果，不代表真实编译或设备行为。

## 关键结论

- 输赢识别默认关闭（`status=pending-calibration`），需真实胜负画面校准后启用。
- 已闭环：P1–P5、4 项编译阻断、五个代码任务包、S1–S9 精简。
- S9 关键词预归一化缓存经 10 个定向用例 + 300 个随机组合验证，与旧版行为完全等价。
- 剩余为工具链/真机验收事项与 5 个未使用 import（可选清理，非缺陷）。
