# Issue 编号取号簿

新建 issue 前**必须先经户主拍板立项**，再读本文件取号；取号后**立即回写**。规范见 [`README.md`](README.md) 规则 3 与规则 10（编号即全局变更编号，T 前缀连续递增、closed 不复用）。

| 项 | 值 |
| --- | --- |
| 下一个可用编号 | **T124** |
| 最后已用编号 | T123（2026-12-29 取号：integration_runner 模拟器启动改走 tv-emulator-headless，移除 default_boot 快照删除，同步文档） |
| 最近更新 | 2026-12-29（T123 = integration_runner 自动测试链模拟器启动改走 `tv-emulator-headless`（-no-window -no-snapshot -no-metrics），移除 default_boot 快照删除与 avd_snapshots_dir 死代码，模块 docstring 与 tools/integration/README.md 同步；户主 2026-12-29 会话拍板；下一编号 T124） |

## 取号规则

1. 新建 issue 前先读本文件，取「下一个可用编号」作为新 issue 编号（全局变更编号，T 前缀连续递增、closed 不复用）。
2. 取号同时回写本文件：「下一个可用编号」+1、「最后已用编号」改为取走的编号、更新「最近更新」。**先写回、再开始填充 issue 正文**，避免并发撞号。
3. 若本记录与目录实况冲突（如 `open/`、`closed/` 中已存在更大编号），以目录实况为准，先修正本记录再取号。
4. 纯文档调整不建 issue，不取号（README 规则 1）。
