# Issue 编号取号簿

新建 issue 前**必须先经户主拍板立项**，再读本文件取号；取号后**立即回写**。规范见 [`README.md`](README.md) 规则 3 与规则 10（编号即全局变更编号，T 前缀连续递增、closed 不复用）。

| 项 | 值 |
| --- | --- |
| 下一个可用编号 | **T109** |
| 最后已用编号 | T108（2026-12-03 取号：lint 终态余量治理 StaticFieldLeak 修复 + GradleDependency 处置，户主会话拍板） |
| 最近更新 | 2026-12-03（T108 取号：RemoteInputServerManager 静态态去 Context 化（改存 ConnectivityManager，受阻回退 @Suppress 留痕）+ GradleDependency 5 条处置拍板点；下一编号 T109） |

## 取号规则

1. 新建 issue 前先读本文件，取「下一个可用编号」作为新 issue 编号（全局变更编号，T 前缀连续递增、closed 不复用）。
2. 取号同时回写本文件：「下一个可用编号」+1、「最后已用编号」改为取走的编号、更新「最近更新」。**先写回、再开始填充 issue 正文**，避免并发撞号。
3. 若本记录与目录实况冲突（如 `open/`、`closed/` 中已存在更大编号），以目录实况为准，先修正本记录再取号。
4. 纯文档调整不建 issue，不取号（README 规则 1）。
