# SofaType 输入法

[![CI](https://github.com/zsxh/sofatype/actions/workflows/ci.yml/badge.svg)](https://github.com/zsxh/sofatype/actions/workflows/ci.yml)
[![License: Apache-2.0](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](LICENSE)
![minSdk 23](https://img.shields.io/badge/minSdk-23-3DDC84.svg)
![Android TV 6.0+](https://img.shields.io/badge/Android_TV-6.0%2B-3DDC84.svg)
![Kotlin](https://img.shields.io/badge/Kotlin-1.9.24-7F52FF.svg)

Android TV 输入法：电视端键盘 + 跨屏输入（电视出二维码、手机 H5 远程打字）+ 设置页。

## 功能

- **TV 键盘**：拼音（词组级候选）/ 英文 / 符号三模式，遥控器焦点导航。
- **跨屏输入**：电视端起局域网 HTTP/WS 服务并展示二维码，手机扫码打开 H5 页远程打字，实时上屏电视焦点输入框。
- **设置页**：输入法设置，含测试打字页与调试日志（release 同样可用）。

技术要点：纯 Kotlin，运行库仅 ZXing core（二维码）与 Timber（日志）；自研拼音引擎 + 内置 AOSP 谷歌拼音词库（Apache-2.0）；H5 纯原生 HTML/CSS/JS、打包进 APK 本地下发，不依赖任何外部服务；输入内容不出电视，服务仅监听局域网接口。

## 界面

<p align="center">
  <img src="assets/tv-keyboard.webp" alt="TV 键盘" width="600"><br>
  TV 键盘（拼音 / 英文 / 符号 · 遥控器焦点导航）
</p>

**跨屏输入**：电视端出二维码，手机扫码（同一 Wi-Fi）打开 H5 页远程打字，实时上屏电视输入框。

| 跨屏输入 · TV 端（远程模式 · 已连接） | 手机 H5 · 远程输入 |
| :---: | :---: |
| <img src="assets/remote-tv.webp" alt="跨屏输入 TV 端" width="480"> | <img src="assets/remote-h5.webp" alt="手机 H5 远程输入" width="125"> |

| 项 | 值 |
| --- | --- |
| 语言 | Kotlin |
| minSdk / compileSdk | 23 / 34 |
| 兼容基线 | Android TV 6.0+（验收机小米电视4） |
| 当前状态 | v1.2 及后续变更全部归档（T1~T92）；变更走 issue 制，见 [docs/issues/](docs/issues/) 与 [docs/HANDOFF.md](docs/HANDOFF.md) |

## 开发

构建、本地开发与测试（Nix 工具链、TV 模拟器、H5 调试、真机安装、单元 / 集成 / 性能回归测试）见 [DEVELOP.md](DEVELOP.md)。

## 文档

| 文档 | 内容 |
| --- | --- |
| [DEVELOP.md](DEVELOP.md) | 开发指南：本地构建 / 工具链 / 模拟器 / H5 调试 / 真机安装 / 测试 |
| [`docs/PRD_20261104.md`](docs/PRD_20261104.md) | v1.2 需求基线快照（冻结只读，含拍板决策 1~78） |
| [`docs/TASKS_20261104.md`](docs/TASKS_20261104.md) | v1.2 施工拆解历史快照（冻结只读） |
| [docs/HANDOFF.md](docs/HANDOFF.md) | 开发交接：关键决策 / 坑清单 / 当前状态 |
| [docs/issues/](docs/issues/) | 变更记录（一变更一档，issue 即需求） |
| [docs/devices/](docs/devices/) | 验收设备档案 |
| [designs/](designs/) | 设计稿定稿（视觉参考） |

AI agent 协作规范见 [AGENTS.md](AGENTS.md)。

## 许可

本项目代码以 [Apache License 2.0](LICENSE) 发布。内置词库数据各有条款：AOSP 谷歌拼音词库（Apache-2.0）、THUOCL（MIT）等，逐源登记见 [NOTICE](NOTICE) 与 [docs/DICTS.md](docs/DICTS.md)。

## 致谢

本项目受益于以下开源项目与开放数据，一并致谢：

| 项目 | 用途 | 许可 |
| --- | --- | --- |
| [DeepSeek Harness](https://www.deepseek.com/harness/)（[GitHub](https://github.com/deepseek-ai/deepseek-harness)） | AI Agent 协作开发环境（本仓库开发所用） | MIT |
| [Open Artifact](https://github.com/JimLiu/open-artifact) | AI 协作产物工具（文档 / 看板等，本地纯文件保存） | Apache-2.0 |
| [Oink](https://oink.pgsty.com/)（[GitHub](https://github.com/pgsty/oink)） | 官网 Hugo 主题（[site/](site/)，发布于 GitHub Pages） | Apache-2.0 |
| [AOSP 谷歌拼音词库](https://android.googlesource.com/platform/packages/inputmethods/PinyinIME/) | 主词库来源 | Apache-2.0 |
| [THUOCL 清华大学开放中文词库](https://github.com/thunlp/THUOCL) | 热词源 | MIT |

其他第三方词库数据（国家语言资源监测中心年度网络用语、《咬文嚼字》年度流行语等）与逐源条款见 [NOTICE](NOTICE) 与 [docs/DICTS.md](docs/DICTS.md)。
