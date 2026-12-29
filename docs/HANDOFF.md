# Handoff · 开发交接文档

给 agent 和人看的开发注意事项。核心价值：关键决策、踩过的坑、代码接入点。

细节出处（本文不重复）：

- 简版差异：根目录 `CHANGELOG.md`
- 实机参数与坑：`docs/devices/` 设备档案
- 原则与红线：`AGENTS.md`
- 任务制已废止（2026-11-19 起基线冻结、issue 制）：变更状态即 issue 状态（`docs/issues/`）；决策全文：1~78 见 `docs/PRD_20261104.md` 第 12 章（基线已冻结），其后拍板见对应 issue
- 各变更细节：`docs/issues/` 对应 issue（open / closed）

## 维护约定（三处记录分工）

1. **issue（`docs/issues/`）**：单次变更的唯一记录，issue 即需求；编号即全局变更编号。`open/` 进行中，户主验收拍板后挪入 `closed/`。纯文档调整不建 issue。规范见 `docs/issues/README.md`（2026-11-19 修订：TASKS 冻结、任务制废止）。
2. **本文（HANDOFF）**：只留关键决策、踩过的坑、当前状态与待办，细节指向 issue。**不记录工作过程**——干了什么事的过程叙事不进本文（归 issue 与 git 历史）；**已归档（closed）任务的结果不在本文复述**（2026-11-12 户主指令，含真机 PASS 与归档明细）；任务状态只以 bullet 列「已归档 / 进行中 / 未进行」，不写归档原因与过程（2026-11-15 户主指令）；与 issue 重复的内容用指针代替；每次更新顺手收缩，发现膨胀先整理再收笔。
3. **`CHANGELOG.md`**：发版时更新，一版一节，按该版本 issue 汇总。
4. 实机新坑写入对应设备档案；同一事实只在设备档案维护，本文只写指向。
5. 需求 / 设计变更与新拍板一律入对应 issue（issue 即需求），本文决策速查表按 issue 号登记一行。**基线 PRD（`docs/PRD_20261104.md`）已冻结，开发环境工具链拍板不入基线**，记录于本文决策速查与对应 issue。

## 当前快照（截至 2026-12-29）

- 工程基线：仓库根 Gradle 工程，Kotlin 2.3.21 / AGP 8.13.2（T109 / T110）；minSdk 23 / compileSdk 34 / targetSdk 34 / versionName 0.2.4(6)（首版 0.1.0(1)）；compileSdk / targetSdk 钉 34 为确定不变的长期基线（2026-12-04 户主拍板，不再作为升级议题）。构建一律 `nix develop` 内 `./gradlew`。
- 工具链：纯 Kotlin、无第三方 SDK（例外：二维码 ZXing core、日志 Timber 决策 60；测试域第三方测试库经 T91 拍板放开，限 test / androidTest / 插件作用域不进 APK）；拼音引擎自研 + 内置词库；跨屏 HTTP/WS 自研。一切 CLI 工具由 `flake.nix` 声明（新工具先进 flake 再用），`flake.lock` 锁 nixpkgs-unstable、必须随批提交；H5 页调试用本机支持 CDP 的无头浏览器（chrome / chromium / brave / firefox 等）；支持 aarch64-darwin/linux 与 x86_64-linux，TV arm64 镜像 API 31 起；不装 NDK/CMake（坑见构建与环境 3/4）。
- 词库：AOSP 谷歌拼音词库（65 105 条，Apache-2.0），源文件入库 + sha256 门禁 + 构建零网络（决策 28→29）。热词库（T96 内置，T99 频次档位治理，T101 换开源源）：THUOCL 清华开放中文词库（MIT，上游 10 域 DF 前 12000 派生）+ 语监中心 / 咬文嚼字年度词表（事实性榜单，NOTICE 逐源登记），构建期转 SPD1 内置 `assets/dict/hotwords.bin` 并按词长写入档位频次（2~3 字 2500 / ≥4 字 300），运行时按包内频次原样并入（不再 ×10）；逐词库 gradle 开关默认全内置；搜狗 scel（限个人使用条款，公开仓库冲突）与百度两源已出库（git 历史留证）；词库档案与开关用法见 `docs/DICTS.md`。
- 评审口径：双 agent 盲审（`dev` 实现 / `review-qa` 审查，沟通经 lead 中转），同一 issue 上限 3 轮，评审通过经户主验收拍板后归档；交接以消息经 lead 中转，仓库不落交接文件。**证据纪律（T33 起）：交接与验收记录写「已验证」必附对应证据；条件式分支未触发须如实标注，描述与证据失实按评审不通过处理。**
- 变更状态（任务制已废止，以 `docs/issues/` 目录为准）：closed T1~T118 与 T120 归档（T96~T99 真机已验证 2026-11-23；T100 双流水线、T101~T105 单测/模拟器/真机已验证，均 2026-11-24；T105 明细：Release 签名直发上线 + 真机迁章 + 应用内更新全链闭环，归档见 `docs/issues/closed/T105.md`；T106~T112 静态检查门禁 / 存量治理 / lint 终态余量治理 / Kotlin 工具链升级 / AGP 工具链升级 / detekt 存量治理 / C 类余量收敛单测/CI 已验证 2026-12-03 / 2026-12-04；T113 SofatypeImeService 主链重构 + NOTE 注释机制单测/模拟器已验证 2026-12-04（CI run 47278886010 全绿）；T114 detekt 维持项终局收敛（baseline 16 → 0 全清）单测/模拟器/CI 已验证 2026-12-04（CI run 47335858719 全绿）；T115 影视热词外部源单测/覆盖构建/模拟器端到端已验证（含 instrumented 双轮补跑功能面零回归），真机批次未执行即归档（2026-12-28 户主拍板，归档见 `docs/issues/closed/T115.md`）；T116 黄金图重录 + 录制时池态固定模拟器已验证 2026-12-29（dev-review Round 1 PASS，真机黄金图批次不在范围未执行，归档见 `docs/issues/closed/T116.md`）；T118 flake tv-emulator 参数透传 + 本机 headless 启动支持模拟器已验证 2026-12-28（dev-review Round 1 PASS，构建脚本变更无真机环节，归档见 `docs/issues/closed/T118.md`）；T120 flake tv-emulator-headless 场景入口模拟器已验证 2026-12-28（编排方实施 + review-qa 独立复验 PASS，构建脚本变更无真机环节，归档见 `docs/issues/closed/T120.md`），归档明细见各 issue）。T117（引擎候选排序完整度语义·方案 B 标准惩罚式，λ=2.5 落地）已归档 closed（2026-12-29 dev-review Round 1 PASS，模拟器已验证、真机沿 T115 先例未执行，归档见 `docs/issues/closed/T117.md`）。另在册 T119（CI 接入模拟器 instrumented 测试试点·android-emulator-runner，2026-12-28 立项即挂起，与 T117→T116 排序线无依赖）。真机当前装机 0.2.4(6) release（2026-11-24 23:08 应用内更新升级装机，证书 = 发布章，pkgFlags 无 DEBUGGABLE），default IME = sofatype（三条目俱在，升级沿未夺回）。
- GitHub 通道：`.github/workflows/` 两 workflow——push/PR 到 main 跑 CI（runner 工具链 + Zulu 17，非 flake 通道）；push `v*` tag 直发 Release（门禁 tag=versionName、正文抽 CHANGELOG、unsigned 附件）；发版流程见 `DEVELOP.md`「GitHub CI 与发布」节。应用内「检查更新」默认直连 Releases Atom（T103，无 API 限额、代理可达），设置页「gh-proxy.com 加速」开关默认开，下载地址按 T100 资产命名构造。
- 遗留观察（挂账，不影响功能）：
  - tap 通道双击激活键盘切换存在焦点竞态（激活时点与布局重建窗口竞态，焦点被新布局同坐标键抢走 2 次复现；键码通道零偏差；2026-11-22 T97 review-qa 模拟器实测，与 T97 改动无关）：验收口径不受影响，是否立项评估待户主拍板。
  - 组合态活跃时切入符号键盘再返回，组合串终结为直出文本、候选栏消失（2026-11-18 T83 review-qa 模拟器实测；上层既有行为非 T83 引入，如需打磨另立 issue）。
  - 平台夺回链（坑 5 / 9 同族：自家 Activity 切走沿 / 屏保沿触发平台 force-stop 本 IME 包 → 重选系统默认搜狗）为设备长期事实；应用侧治理 = 设置页检测横幅 + 一键选回恢复通道（T82 closed 2026-11-18，决策 66，明细见 `docs/issues/closed/T82.md`）。
  - 行 4 键帽顶缘 +2px（容差内，坑清单词库与数据 2）。
  - H5 矮视口垂直溢出。
  - 键盘 hide→重弹短间隔视图可能不重建，会话内语言 / 大小写 / 全半角状态延续（FR-A13 P2 记忆边界族，含 UPPER 态收起重弹后首键 OK 输出大写 A；T65 走查复核确认既有边界、非 T65 引入；T66 走查同族确认 keyboardMode 重显残留 SYMBOLS，非缺陷）。
  - WS 配对成功后已连接 UI 切换有秒级延迟（首帧约 3.5s 未切、约 6s 帧已切；renderRemoteUi 未被 T65 触碰，T65 走查发现，如需查证另立 issue）。
  - 换网段子分支与安卓 Chrome 走查户主拍板不测（issue T19）。
  - TestTypingActivity exported=true（沿 T2 走查先例，第三方可显式拉起调试页；2026-11-13 review-qa 建议挂账，当时依托 debug 门控、风险低——决策 65 / T79 起测试打字页 release 同样可达，暴露面随之放开；待走查通道收敛时拍板是否收紧，issue T63 审查记录 + closed/T79）。
  - 远程重显双 show 沿焦点竞争边界（2026-11-16 T79 review-qa 模拟器实测）：`am start` 同应用 Activity 触发双 `onStartInputView`（间隔约 1ms）时，第二沿按 `RemoteReentryFocusPolicy` 设计语义回归退出键焦点，决策 64「首发 OK 不误杀」护栏在该场景失效（拆会话一次、自动重建）；干净单沿场景（T78 口径）PASS；触发条件窄、T79 改动零触碰焦点链，非 T79 回归——如需修复另立 issue 评估。
  - 设置页 BACK finish 退出后 27ms 出现一次新实例即时重建（2026-11-14 T67 真机批次，此后语义全正确；疑似坑 8 家族注入病理 artifact，下次真机批次复测，明细见 closed/T67）。

## 关键决策速查（决策 1~78 全文见基线 PRD `docs/PRD_20261104.md` 第 12 章，已冻结；新条目键 = issue 号，详情入对应 issue）

| 决策 | 一句话 |
| --- | --- |
| 23 | 纯 Kotlin 工程 APK 允许无 `lib/` 目录，ABI 核查视为通过 |
| 24 | Gradle/wrapper 版本以 nix package 为准，文档不写死版本号 |
| 26 | 已完成任务经真机验证可回溯标「真机已验证」 |
| 27 | 符号键盘键位微调排入全部 30 个全角符号、不含 `.com`/`@`、`designs/` 不改 |
| 28 | 词库换源 AOSP 谷歌拼音词库（CC-CEDICT 选型作废） |
| 29 | 词库源文件入库 + sha256 锁定 + 构建零网络（取代 28 的「源文件不入库」条款） |
| 30 | 候选栏无常亮高亮，高亮仅表达遥控器焦点态（FR-A7 首候选高亮条款废止） |
| 31 | TV 远程大字区自动折行（FR-B5 TV 端横滚取末尾废止），超出高度纵向滚动保持末行 + 光标 |
| 32 | 跨屏副卡整卡面切换（引导卡 / 配对卡；已连接形态见 35），等待态状态行落主卡（FR-B9 × 决策 4 冲突裁定） |
| 34 | hello.deviceName 会话内存驻留用于状态行展示（仅内存、停服即清、不持久化、不入日志） |
| 35 | 已连接副卡 = 二维码卡保留 + 网址行原位换绿点状态行「已连接 · 设备名」（部分推翻 32 的独立已连接卡）；token 滚动签发（逐 token 一次性不变），新设备配对自动顶替旧连接（replaced + 4002，FR-B11 提前）；已配对连接断开回等待扫码卡 |
| 36 | 检查更新走 UI 渠道（系统安装器），返回设置页按版本号变化判定安装结果；会话通道不作本机更新主链路 |
| 37 | T39 评估：默认输入法回退 = 平台强杀 × AOSP 6 force-stop 原生重置（真实主场景不回退）；挂账观察，不立项拆进程 / 自动写回 |
| 38 | 首版收口口径：所有 closed 任务均已通过真机验证或验收无需真机（T20/T24 不再追加真机义务） |
| 39 | FR-D4 安装确认去重：下载完成直转系统安装器，应用内确认框废止（修订 36 确认框口径）；失败可重试与 versionCode 判定链不变 |
| 40 | 设置页版本行只显示 v<versionName>，versionCode 不对用户展示（仅内部判定链用） |
| 55 | 候选翻页落点分向：下翻落当页首、上翻落当页尾（修订决策 53 落点条款） |
| 56 | 字母/符号两键盘最右列（col12）全部按键按[右]直达「远程输入」（修订 FR-A11 右缘表缘不动口径） |
| 57 | 设置页 BACK 二次退出：首击只弹 Toast 提示、2 秒内再击退出、超窗重计 |
| 59 | 远程输入上屏保活：上屏成功不停服可连续上屏（修订 FR-B6/R-4）；新增已连接无活动 10 分钟自动退出（走 FR-B7 通知链） |
| 60 | 调试日志：设置页「日志」子项（开关默认关 / 1-10MB 档位超限轮转 / 查看页浏览·刷新·清空）；Timber 双树（户主指令例外），ImeKeyTrace 门控放宽「debug 或 开关开启」 |
| 62 | 远程模式 BACK 分连接态：已连接只收起键盘保会话（切输入框零扫码），未连接维持 FR-B7 完整退出；显式退出收窄「退出远程」按钮（修订 FR-B7 / 决策 59 退出通道） |
| 63 | 远程服务端口持久复用：首次随机、持久化、使用期复用（修订决策 16 端口随机）——服务 URL origin 跨退出重开稳定，决策 61 保号链真实路径生效 |
| T89 | APK 版本升至 0.2.0(2)：按决策 19 随发布批次递增，工程不再锚定 0.1.0(1)；mock 源 v0.2.0 锚定口径随之失效，刷新另立 issue |
| T90 | 检查更新 mock 源占位符参数化：版本值由 serve_mock.py 启动参数注入（JSON 零硬编码，决策 17 同构）；递增包口径随基线改指 0.3.0(3)，基线包 = 工程当前版本 |
| T91 | 测试体系拆两 issue 立项：集成测试 T91、性能回归 T92；真机操作一律先询问户主；测试域第三方测试库放开（test / androidTest / 插件作用域，不进 APK）——instrumented 层（UiAutomator）+ 黄金图逐像素对比（按设备分目录）+ Paparazzi 视觉回归（2026-11-20 户主拍板转正）；依赖可重现机制（版本目录 + 依赖锁 + SHA-256）2026-11-20 户主拍板整套废止，依赖声明内联坐标；s10 手机端模拟浏览器可换、本地检测优先（chrome > chromium > brave），模拟器 slirp 隧道与浏览器式页面加载不兼容（实测毒化）走 python3 WS 直连，浏览器路径保留真机 |
| T92 | 性能回归 = 方案 A「应用内 debug 门控 PerfTrace 埋点 + 设备侧计时」+ JMH 引擎地板（宿主侧）；判定 = 预算绝对值 + 较基线中位数劣化 ≤20%，断言在设备端 instrument 内；基线入库与重定须拍板；模拟器数据不作性能结论；依赖声明内联坐标（同 T91 废止口径） |
| T93 | 测试工具去 T 编号自描述化命名（`tools/integration/`、`tools/perf/`、Kotlin 类与参数键 / settings marker 同步）；集成 / 性能报告迁仓库根 `reports/`（gitignore 不入库），`screenshots/` 语义不变；根 README 收敛产品页、开发内容迁 `DEVELOP.md`；测试工具 adb home / 构建缓存全走标准环境变量（`ANDROID_USER_HOME` / `ANDROID_AVD_HOME` / `GRADLE_USER_HOME` / `XDG_CACHE_HOME`）纯透传零注入，不发明专用变量；构建产物名带 `sofatype-` 前缀；obscura 出全仓与 flake，H5 调试改通用 CDP 无头浏览器（phone_driver 自动检测 chrome / chromium / brave）（2026-11-20 多轮户主拍板） |
| T94 | 词包插件机制（词库外热词/新词）：词包 = SPD1 数据包 + manifest，设置页勾选、手动更新（自动更新不做）；分发 URL 构建期固定 GitHub Release——GitHub（Release + Actions）第三方服务例外入册（ZXing/Timber 先例同款）；下载匿名 GET 不带设备标识与输入内容，输入处理仍全本地；候选装载仍仅由组合态触发（决策 42 不变）。**2026-11-22 户主拍板 DROP，被 T96 替代后关闭** |
| T95 | 词包流水线自动化：scel（自带拼音免注音）/ 百度热搜端点自动筛词（pypinyin 注音、查主词库去重；2026-11-22 拍板废止人工筛词）→ SPD1 + manifest → GitHub Release 发布（workflow 现仅手动触发，定时周期待拍板）；scel 版权条款限个人使用，户主拍板私人家用接受、产物不对外分发；转换确定性（重跑字节稳定）。**发布链路部分 2026-11-22 随 T96 废止；转换器资产留作 T96 复用评估** |
| T96 | 热词内置离线化（2026-11-22 拍板）：DROP T94/T95 词包下载与 GitHub 发布路线；搜狗「网络流行新词」周更库 + 百度热搜词构建期内置 APK（不含天文词），随 app 更新，无设置挑选、用户无感知、零外部词库地址依赖；词源入库 + sha256 门禁 + 构建零网络沿决策 28/29。同日追加拍板：①热词目标为历年累积库（app 年更）；②新建 `docs/DICTS.md` 词库档案；③网络公开长尾热词资源一并整合、逐源评估取舍；④gradle 构建期逐词库开关，默认全内置。合并形态评估结论：主词库去重词 64 406 逼近 SPD1 词 id uint16 上限（65 535），热词必须走独立第二数据包（运行时 DictHotMerge 加权 ×10 并入，沿 T94 实测系数）。**2026-11-22 Round 1 实施并 review-qa 审查 PASS（模拟器已验证），户主验收归档；2026-11-23 真机已验证（含批次修复 putIfAbsent 崩溃）** |
| T97 | 键盘交互三口径（2026-11-22 拍板）：①组合串非字母段退格逐段删净（新增分支：光标前为空且光标后有余文时删光标后 1 字符；组合态仍逐字母删）；②行 4 ←/→ 维持光标移动语义、键面/行为/朗读三者一致，不改键位；③`[123_!]` ↔ `[返回]` 布局切换焦点双向互指，切换保留组合串上屏（内容不丢）。**2026-11-22 Round 1 实施并 review-qa 审查 PASS（模拟器已验证），户主验收归档；2026-11-23 真机已验证** |
| T98 | 键面字号定稿（2026-11-22 拍板 A 方案，仅放大不加粗）：字母/数字/符号键 30、功能键 24（中英 / 123_! / 全半 标签 20 拉齐边距）、空格 24、完成 24、键内图标 30；完成键格位 left:1282/宽 96、符号板空格键 left:1176 按分词列栅格对齐。设计稿已全量回写 `designs/20261114`（键盘板 1/2/3/4/10/11/12/13，对比板 A/B/C 已删）。**2026-11-23 Round 1 实施并 review-qa 审查 PASS（模拟器已验证），户主验收归档；2026-11-23 真机三态抽查已验证** |
| T99 | 词库质量治理（2026-11-23 拍板）：简拼命中顺序目标 = 常用词 → 短热词（2~3 字）→ 长尾词（4 字以上）；百度实时热搜榜（baidu-realtime）停止并入（新闻标题片段非词、时效差）；热词不再「原始频次 ×10」，按词长分档重写绝对频次档位。实证：热词 ×10 后中位频次 42 720 压过主词库 99%+ 词条、简拼 top20 热词占 86%、4~6 字长尾频次反而高于短热词（探针 `reports/dict-quality-probe/`，不入库）。**2026-11-23 Round 1 实施并 review-qa 审查 PASS（模拟器已验证 + 真机已验证），户主验收归档** |
| T100 | GitHub CI/CD（2026-11-24 拍板）：仓库推 GitHub 公开仓库；CI 走方案 B（ubuntu runner 预装工具链 + Zulu 17，CI 不装 nix，flake 不动），任务面 assembleDebug + 双模块单测 + assembleRelease，不含视觉回归与模拟器测试；Release = push `v*` tag 触发，门禁 tag=versionName，正文抽 CHANGELOG 版本节，unsigned 直发（无草稿），版本仍人工维护（决策 19 不修订）；本地 act 模拟实跑证实不可达（amd64 模拟层挂载卷 syscall 缺口 / aapt2 仅 x86_64-linux）后二次拍板废止，workflow 无本地模拟分支，验证依赖真实推送；GitHub（Release + Actions）第三方服务例外重新入册（T94 先例同款）。**2026-11-24 CI 与 Release 双流水线 GitHub 侧已验证（CI 7m40s 绿；v0.2.1 直发 Release 4m29s 绿），户主授权发版后归档** |
| T101 | 热词源合规化（2026-11-24 拍板，公开仓库前置）：删搜狗 scel（官方条款限个人使用，公开再分发冲突）与百度沸点 / 实时榜（无单独许可灰源），热词开放源换 THUOCL 清华开放中文词库（MIT，许可原件已核验）——上游 10 域 DF 前 12000 派生 `thuocl-open.txt` 入库（确定性派生，重跑字节一致）；语监 / 咬文嚼字事实性榜单保留；运行时零改动；选型对照 Rime 生态（开放源 + 逐源登记许可，商用词库数据不随发行物分发）；NOTICE 补热词源登记欠账。**2026-11-24 构建 + 单测 + 模拟器已验证，户主预授权归档；jieba/腾讯加源评估后户主拍板不做（KB 级约束）** |
| T102 | 检查更新接真实 GitHub Releases latest（2026-11-24 拍板）：默认 endpoint 填入 api.github.com latest、解析器顶层兼容单对象形状、debug 注入通道扩展。**随 T103 架构调整被取代关闭（API latest 依赖移除），产出的数组兼容、单测与注入通道扩展保留** |
| T103 | 检查更新切 Atom + 构造下载 + 代理前缀（2026-11-24 拍板，面向 GitHub 加速代理场景）：检查源默认 releases.atom（首个 entry = 最新发布，无 API 限额，gh 代理实测可达）；下载地址按 T100 资产命名口径构造并可叠加代理前缀；设置页「gh-proxy.com 加速」复选框默认开（SharedPreferences 持久化）；debug 注入扩展 EXTRA_ATOM、serve_mock 支持 .xml Atom 形状（仅供检查/发现新版/UI 呈现段走查）；api.github.com 依赖移除（T102 取代关闭）。**验证：单测 + 链路集成 + 模拟器 mock Atom 全链（NEWER 态 UI 与失败态 UX 截图留证）；真实源真网直连验证沿下一真机批次（本机代理出口受 GitHub 网页侧限制）** |
| T104 | 代理顺序回退链 + 超时加大 + 状态行与 Toast（2026-11-24 拍板）：代理开 = 顺序尝试 gh-proxy.com → v6.gh-proxy.org → 直连，关 = 仅直连；连接/读超时 10s/15s → 30s/30s；更新状态回归检查更新行行尾（dot + 文字），检查三态与失败改 Toast 弹提示；设置页代理行改「[启用代理] + 域名小字 + 行末开/关」。**真机真网验证：candidates=3 → gh-proxy.com 前缀请求 1.5s UP_TO_DATE（0.2.1 装机）** |
| T105 | Release 资产改签名直发（2026-11-24 拍板，修订 T100「unsigned 直发」）：新建发布专用 keystore（本地保管不入库），CI 经 GitHub Secrets 签名、缺 Secrets 发布必失败，资产名 `sofatype-<版本>.apk`；下载地址构造同步去 `-unsigned`；版本递增 0.2.3(5)；真机卸载 debug 章包一次性迁章后应用内更新链可用。背景：unsigned 资产致应用内更新必装失败（-103 NO_CERTIFICATES，2026-11-24 真机实锤） |
| T106 | 静态检查门禁（2026-12-03 拍板，构建期工具链不受运行时零依赖红线约束·户主约定）：`:app:lintDebug` 进 CI，error 拦截、warnings 报告不拦；TV uses-feature 两处 manifest 修复；NewApi 报点精确抑制（T86 LinkageError 兜底 = 预期误报，禁全局关检查）；detekt 1.23.8 + detekt-formatting 双模块（app + :pinyin）baseline 只拦新增（2.0 需 AGP ≥8.8.2 不用）；lintRelease 不进 CI；warnings 存量清理另拍板。**2026-12-03 Round 1 review-qa PASS，CI run #22 全绿（lintDebug / detekt / lint 报告 artifact 三步实证），户主验收归档** |
| T107 | 静态检查存量治理（2026-12-03 拍板立项「处理存量」）：lint warnings 60 条 + detekt 存量 601 条三分类治理——A 类修复清零（含格式类 autoCorrect 自动修）、B 类抑制留痕（逐处注明依据）、C 类保持现状渐进收缩；总口径已定，分诊拍板点 6 项（MagicNumber 处置 / RTL / 复杂度类 / StaticFieldLeak / SetWorldReadable / GradleDependency）开工前须户主定。**2026-12-03 Round 1 review-qa PASS + 户主追加拍板行长手工折行（25 清 23，PairingSessionTest JSON 原始串 2 条技术性留存），lint 终态 7 条、detekt baseline 151 → 133，CI run #26 全绿，户主验收归档** |
| T108 | lint 终态余量治理（2026-12-03 拍板立项）：StaticFieldLeak 2 条修复（首选 RemoteInputServerManager 静态态去 Context 化改存 ConnectivityManager，受阻回退 @Suppress 留痕；经核 applicationContext + 生命周期管理到位，非真实泄漏）+ GradleDependency 5 条处置拍板点（a 本 issue 升级测试依赖 / b 维持随 T91）；远程服务主链模拟器回归为验收必做。**2026-12-03 Round 1 review-qa PASS（回退受阻事实独立实证 + uiautomator 红向复现），户主追加拍板 GradleDependency 本 issue 升级 4 依赖 + uiautomator 残留 lint.xml 留痕，lint 终态 warnings = 0，CI run #27 全绿，户主验收归档** |
| T109 | Kotlin 工具链升级（2026-12-03 拍板「建 issue 然后执行」）：根 build.gradle.kts 双行 1.9.24 → 2.x（锚定 = 支持 AGP 8.2.2 的最新稳定，AGP 升级不在范围）+ uiautomator 2.4.1 解锁 + lint.xml GradleDependency 留痕收紧（T108 追加拍板的回头条款）；插件兼容（Paparazzi 有 Kotlin 2.0 前科）允许小版本升级、detekt 预期不动；模拟器轻抽一轮为验收必做。**2026-12-03 锚定 Kotlin/KGP 2.3.21（KGP 矩阵双独立复核），Round 1 review-qa PASS（RemoteInputServer K2 真 NewApi 修复等价核定），K2 告警 18 处只记录未清理，lint 终态 0、detekt baseline 零变化，CI 全绿，户主验收归档；AGP 连带观察承接立项 T110** |
| T110 | AGP 8.2.2 升级（2026-12-03 拍板立项，承接 T109 连带观察）：消除 AGP 内嵌 lint/D8（Kotlin 1.9 代）对 Kotlin 2.3 元数据的降级告警（lintVital fatal 检查能力降级期 + release 日志噪音）；锚定规则 = 与 Gradle 8.14.4（不升，受阻另拍板）/ KGP 2.3.21 / JDK 17 / compileSdk 34 同时兼容的最高稳定版；验收硬指标 = lintVitalAnalyzeRelease metadata `e:` 级告警归零；非目标 = detekt 2.0 / compileSdk 升级 / Gradle 升级；lint 报出集合前后对比留证 + 模拟器轻抽。**2026-12-03 锚定 AGP 8.13.2（8.x 末版，双独立复核；实施中拍板 flake build-tools 直接替换 35.0.0 解锁——AGP 9.0 内嵌 R8 低于 Kotlin 2.3 支持线，升 9.0 反不达标），Round 1 review-qa PASS（metadata `e:` 8→0、D8 警告 246/242→0，816 测试 / lintDebug 0 / detekt baseline 零变化双独立复跑，模拟器轻抽过、持久化端口 53206 跨升级保留，lint 新增 2 条版本货币性报出按 T108 先例路径限定抑制），CI run 47137871295 全绿，户主验收归档（截图证据经户主拍板删除）；detekt 2.0 前置（AGP ≥8.8.2）已满足、升级另拍板** |
| T111 | 静态检查存量治理（2026-12-04 拍板立项「建issue来处理这些存量问题」，范围户主选定 = detekt 133 + K2 19）：detekt baseline 133 条（app 114 + pinyin 19）三分类分诊（A 修复清零 / B 抑制留痕 / C 保持现状，T107 先例），baseline 只减不增、只拦新增维持；K2 编译告警 19 处清理以归零为目标、设计必需项 @Suppress 留痕依据入 issue；分诊拍板点 5 项（ReturnCount 簇处置 / 泛型捕获 / 吞异常 / 解析器簇 / 测试代码基准）开工前须户主定；非目标 = lint 豁免复核、detekt 2.0、compileSdk / targetSdk / Gradle 升级；SofatypeImeService 热点拆小步，模拟器轻抽必做。**2026-12-04 五点拍板（ReturnCount 阈值 2→4 / 泛捕获整类抑制 / 吞异常逐条分流 / 解析器提取函数级 / 测试代码表达类清复杂度类留）后双轮评审：Round 1 review-qa REJECT（K2 androidTest 源集盲区 `PerfBudgetTest.kt:59` `!!` 残留 + issue 回填缺失）→ Round 2 PASS，终态 = baseline 133 → 51（A47/B35/C51，报出与条目一一对应）、K2 19 → 0（全源集 grep 实证）、lint 0 不回退、816 单测 0f/0e/0s、模拟器 dev + review-qa 双独立轮 14 件证据，CI run 47243870534 全绿，户主验收归档** |
| T112 | 静态检查余量收敛（2026-12-04 拍板立项「继续收敛静态检查余量」）：T111 终态 baseline C 类 51 条逐条再分诊，处置路线 = A 修复清零 / B 抑制留痕 / C 维持现状 / D 阈值校准（新增路线，逐簇拍板、仅限轻微超限簇、更差值仍拦）；分诊拍板点 5 项（IME 主链结构 9 条 / WS+拼音算法红线簇 / 阈值校准总开关 / LongParameterList 5 条 / 零散簇含测试 9 条沿 T111 拍板 e）开工前须户主定；非目标 = lint 豁免复核、compileSdk / targetSdk / Gradle 升级、detekt 2.0。**2026-12-04 五点拍板（IME 主链拆小步重构 / WS+拼音算法提取函数级 / 阈值一律不放宽 / LongParameterList 维持 / 测试复杂度 9 条重开）后双轮评审：Round 1 REJECT（F1 分诊簿记 ×3 + F2 回填缺失，均留痕面；技术面与门禁面独立复跑全绿）→ Round 2 PASS，终态 = baseline 51 → 23（清零 28 / 受阻 6 / 维持 17；IME 主链 9 条中 4 清 6 受阻——dispatchKeyDown / execute 被源码契约测试钉死 + LargeClass 拆类边界，归因经 review-qa 逐条实证），K2 全源集 0、lint 0、816 单测 0f/0e/0s、模拟器 dev + review-qa 双独立轮 13 件证据，CI run 47252393075 全绿，户主验收归档；剩余 23 条收敛需契约口径调整或拆类设计变更，均属独立议题；compileSdk / targetSdk 钉 34 经户主拍板为确定不变长期基线** |
| T113 | SofatypeImeService 主链重构（2026-12-04 拍板立项「建issue来重构这里的问题」）：重开源码契约（T59 / T65 / T66 / T80 / T97 触达断言）——每条等价迁移为可执行执法（行为级测试或最小化锚点），源码扫描断言迁移后移除，迁移对照表入 issue、review-qa 逐条复核；拆类重构清受阻 6 条 + SofatypeImeService TMF（baseline 23 → 预期 16），行为零变化、焦点链 / WS 协议 / 端口持久化红线不动；**注释白名单条款修订（户主拍板入 AGENTS.md）**：IME 主链重构区允许 `// NOTE:` 流程注释，三纪律 = 以代码为准不依赖注释 / 改前充分理解代码 / 改码同步更新 NOTE。**2026-12-04 拍板点 a/b/c（a 全拆职责组件化 / b 仅模拟器双轮 / c 契约重写按口径 2）后双轮评审：Round 1 REJECT（F1 契约断言读错文件 substringAfter 失配空转 + F2 测试区注释违规 24 行）→ Round 2 PASS，终态 = baseline 23 → 16（受阻 6 + SofatypeImeService TMF 清零，恰删 7 条、零新增报出）、服务壳 1689 → 205 行 + 19 组件、契约逐断言等价迁移（行为级 KeyRoutingHarness + 锚点迁移）对照表入 issue 复核通过、816 单测 0f/0e/0s、K2 全源集 0 / lintDebug 0、模拟器 dev + review-qa 双独立轮 25 件证据（户主拍板保留），户主验收归档；CI run 47278886010 全步骤绿（2026-12-04）** |
| T114 | 静态检查余量终局收敛（2026-12-04 拍板立项「建 issue 来处理」，承接 T113 终态余量）：detekt 维持项 16 条（app 12 + pinyin 4）三簇分诊——LongParameterList ×5 / TooManyFunctions ×8（模型层红线 2 + WS 区 2 + Activity 2 + 边界型 2）/ pinyin Loop ×3；处置路线候选 = 拆参数对象 / 组件化拆分 / 提取函数级 / D 路线阈值校准（沿 T112：逐簇拍板、仅限轻微超限簇）/ 维持；簇 3 若动须核 JMH 性能基线无回退。**2026-12-04 五点拍板（a 拆参数对象 / b 八条全组件化，含模型层与 WS 区、红线区逐文件等价性论证 / c 提取函数级 + JMH 核对，回退即维持 / d 争取全清 16 → 0 / e 仅模拟器双轮），待户主开工指令**；非目标 = detekt 2.0 / lint.xml 豁免复核 / compileSdk / targetSdk / Gradle 升级、行为变更与性能重构。**2026-12-04 五点拍板（a~e）后一轮评审 Round 1 PASS（零打回）：终态 = baseline 16 → 0 全清（簇 1 拆参数对象 ×3 + D 路线校准 ×2，LongParameterList function 6→7 / constructor 7→8 更差值仍拦；簇 2 八文件全组件化拆 17 组件，红线区逐文件等价性论证；簇 3 提取函数级 + JMH 四指标无回退 + PerfBudgetTest 3/3 过）、816 单测 0f/0e/0s、K2 全源集 0 / lintDebug 0、模拟器 dev + review-qa 双独立轮 33 件证据（`screenshots/T114/`），户主 2026-12-04 授权模拟器验证 + CI 绿后直接归档，CI run 47335858719 全步骤绿** |
| T115 | 影视热词外部源（2026-12-28 拍板立项）：豆瓣 Rexxar 7 合集运行时每日拉取并入热词候选——全量翻页爬取（start 步进直至 total 用尽，空页 / 短页 / 页数上限三重停机保护，单页失败合集整跳）+ 拟人化频率控制（整轮串行、翻页间与合集间随机延迟、延迟通道可注入）；默认 12 小时、间隔走构建配置（BuildConfig，`-PsofatypeHotwordIntervalHours` 覆盖）；标题仅保留中文段（<2 汉字与纯拉丁丢弃）+ 跨轮累积池（上限 5000，超限按首次入池顺序淘汰，户主拍板确认）；运行时三层注音（主库词级最长匹配 / 单字回落 / 影视多音字覆盖表）；影视档位 4000（压静态热词 2500/300、主库高频前排实测不倒）；无设置开关沿 T96 无感知口径；基线修订 = PRD 1.4「输入处理全本地/局域网」新压旧（匿名只读拉取、失败静默、无输入上行，决策 29 构建零网络不变）；复用 `rebuild()` 原子换装与既有候选链（决策 42 不变），异步全链不落主线程。**Round 1 REJECT（装配漏接线 hotRuntimeData）→ Round 2 review-qa PASS（单测独立复跑全绿 + 模拟器端到端已验证——真实拉取落池 620 词、entryCount 73361、组合态出池内词、覆盖构建过）+ instrumented 双轮补跑功能面 22/22 PASS（2026-12-28）；户主拍板归档，真机批次未执行（如需真机走查另立新 issue）** |
| T116 | 黄金图重录 + 录制时池态固定（2026-12-28 拍板立项「另立但不立即执行」）：模拟器黄金图 emulator-api34 自 2026-11-19（T91）未重录，期间 T98 键面字号 / T103+T104 设置页 / 版本推进改变像素，s01/s04/s11 比对必不一致（T115 instrumented 补跑实证 3 FAIL，功能断言 22/22 PASS）；T115 起运行时热词池使候选栏随豆瓣榜单漂移且池跨 install -r 保留——重录须先固定池态（pm clear + 预置已知池 + lastSuccess 时间戳防真实拉取）；重录 = 以现行 UI 为正确基线，录制前逐张目测确认无缺陷；闭环 = 双轮 11 场景全 PASS + 候选像素跨轮一致；真机黄金图（mitv4-api23）不在范围。**已归档 closed（2026-12-29，dev-review Round 1 PASS，模拟器已验证即闭环口径，真机黄金图批次不在范围，归档见 `docs/issues/closed/T116.md`）** |
| T117 | 引擎候选排序完整度语义·方案 B 标准惩罚式（2026-12-28 拍板立项，**解冻 T112 拼音算法红线区（排序核语义变更授权，入册）**）：统一打分 score = log 频次 − λ × 未完成量（完整命中组置顶为硬规则；跨路径统一分空间，现行「全拼段 → 简拼独有段 → 混合段」段序废止——T99 段序语义修订新压旧）；影视档位一刀切 4000 保留、不分档（T115 口径 9 排序目标由统一排序承担，新压旧）；λ 唯一旋钮实施期探针（判据：s04 动因场景长片名沉底 / T99 简拼常用词前排不倒 / 短片名合理）；性能门禁 = JMH 四指标无回退 + PerfBudgetTest + 候选刷新 ≤200 ms；候选链 / 拉取链 / MovieHotwordTier 零改动；执行顺序 T117 → T116。λ=2.5 探针定值落地；**已归档 closed（2026-12-29，dev-review Round 1 PASS，模拟器已验证，归档见 `docs/issues/closed/T117.md`）** |
| T118 | flake tv-emulator 参数透传 + 本机 headless 启动支持（2026-12-28 拍板立项，方案 A 单入口 `"$@"` 透传、替代另建固定 headless 包装）：`nix run .#tv-emulator -- <参数>` 原样到达 emulator，无参行为不变；headless 口径 `-no-window -no-snapshot -no-metrics`；AVD 现为 hw.gpu.enabled=no 软件渲染，headless 不改渲染路径、黄金图像素不变；透传后命令模板 `-no-snapshot` 真实生效（快照恢复 → 冷启，修正非回归）。**2026-12-28 Round 1 实施并 review-qa 黑盒审查 PASS（验收 3 条独立复跑 3/3；证据 `screenshots/T118/` dev 17 + qa 16 件，归档时随户主拍板清理），户主验收归档（构建脚本变更，无真机环节）** |
| T119 | CI 接入模拟器 instrumented 测试试点（2026-12-28 拍板立项）：ubuntu-latest + KVM + android-tv / API 34 / arch x86（API 34 无 x86_64，官方索引实证）/ tv_1080p / 硬键盘关；只做逻辑回归、不做像素黄金图、不替代真机；T100「CI 不装 nix」不变；与 T118 独立。落地 = 冒烟 6 场景独立 workflow（固定池前置零豆瓣外联）+ harness 金图开关与容差比对 + s12 豆瓣定向场景 + 独立 douban-hotword.yml（tags v* 触发、失败显红、三重留痕）+ tools/ci 三脚本 + 编排工具表补 s12。**2026-12-29 四轮推送迭代终验全绿（CI 真实运行 6/6 PASS、job 4m58s、分段留痕、主门禁四轮连续绿）；dev-review Round 1 REJECT → Round 2~6 PASS（推送修复链 = 时钟重试环 → 脚本体外置适配逐行 sh -c 模型 → ime enable 前置；终验后追加轮 = S1 编排表补 s12、s01 初态归一化直修 S2、豆瓣失败显红、金图容差口径修订 T116「逐像素一致」→ 500px/maxΔ16 容差内一致）。户主拍板：暂不归档、冒烟不转 PR 门禁（维持 push / 手动触发）；douban 首验已落（v0.3.0 run 52472927279 success，s12 真实拉取 PASS 新增 653 词）；细节见 `docs/issues/open/T119.md`** |
| T120 | flake tv-emulator-headless 场景入口（2026-12-28 拍板立项，户主提「常用场景固定为脚本表达」，只固化 headless 一个场景）：`tv-emulator-headless` = 固定 `-no-window -no-snapshot -no-metrics` 基线 + `"$@"` 叠加，与 `tv-emulator -- <同参数>` 等价；既有 `tv-emulator` 零改动（T118 口径 1 单入口条款由本 issue 新压旧，T118 不重开）；复合编排仍归 tools/integration 编排器；DEVELOP.md 与本地指南模板随行。**2026-12-28 立项即实施，编排方自测 4/4 过 + review-qa 独立复验 PASS（验收 4 条独立实跑，证据 `screenshots/T120/`），户主验收归档（构建脚本变更，无真机环节）** |
| T121 | Pages 官网版本门禁（2026-12-29 拍板）：v0.3.0 发版后官网下载直链仍指 `sofatype-0.2.6.apk`（404）且首屏 hero eyebrow 仍 `v0.2.6`——`site/data/home/zh.yaml` 的直链资产名与 eyebrow 版本号须随发版手工同步（`site/hugo.yml` 注释写明两处），无校验漏改；修复 `e4f0588` 直链 → 0.3.0、补修 eyebrow → v0.3.0。门禁加在 `pages.yml`（不依赖 release.yml、release.yml 零改动）：checkout 后校验 zh.yaml 同时含 `releases/latest/download/sofatype-<版本>.apk` 与 `eyebrow: v<版本>`（tag 取 tag 版本 / dispatch 取 `versionName`），任一不一致 `::error::` + exit 1 显红、deploy 不执行；hugo 构建后校验 `public/index.html` 含期望直链与首屏版本串。**2026-12-29 本地验证（门禁五路径含 eyebrow/直链各自负路径 + Hugo 产物校验）通过；Pages dispatch run 52489158419 全绿（首版门禁）；eyebrow 补修与门禁扩展后重部署 run 52490716159 全绿，线上首屏 v0.3.0、直链 sofatype-0.3.0.apk、旧 v0.2.6 零残留，验收 1~3 全过** |

## 坑清单（按主题合并；细节见对应 issue）

### 构建与环境

1. 沙箱构建四件套重定向（HOME / GRADLE_USER_HOME / XDG_CACHE_HOME / `JAVA_TOOL_OPTIONS=-Duser.home`）；JAVA_TOOL_OPTIONS 必须单独一条 export、写在 HOME 之后——同一 export 语句内展开先于赋值生效（T1/T3）。
2. Gradle wrapper 官方域名超时：腾讯镜像 + `distributionSha256Sum` 钉官方校验和；版本以 nix 包为准（决策 24）（T1）。
3. flake 三坑：SDK 许可走 nixpkgs config `android_sdk.accept_license`；unfree 组件需 `allowUnfree = true`；`nix run` 的 app 脚本 PATH 自带 `${sdk}/bin` 且要 `set -euo pipefail`（否则失败还打印成功文案）。
4. 组合 SDK 镜像目录是符号链接，`find -type d` 看不见，用 `ls -la`；镜像路径带 `android-` 前缀。
5. 自研二进制字段位宽按数据规模上限先算：SPD1 音节 id 用 uint8，≥256 被 `writeByte` 静默截断（T9）。
6. `processResources` 与 `convertDict` 同轮无依赖边则顺序不定，测试可能复制旧产物；JavaExec classpath 用 `compileClasspath + classesDirs`（`runtimeClasspath` 成环）（T9）。
7. JUnit4 `Assert.fail` 返回 void 非 `Nothing`，`?: fail(...)` 的 elvis 推断失效；同包双 top-level `main` 裸调歧义——校验逻辑抽命名函数（T30）。
8. 词库转换确定性 + sha256 门禁：`verifyDict` 无输出声明每次必跑，防 up-to-date 跳过校验（T30）。
9. 两模块同图构建：`mergeDebugAssets` / `mergeReleaseAssets` 均须显式 `dependsOn(":pinyin:buildDict")`（T10/T32）；`pinyin/assets` 双源目录致词库产物双份入包，待 resources 排除（T10 遗留非阻塞建议）。
10. 分页模型区间坐标系（T11）：`CandidateMoreRow.paginate` 区间为相对坐标系的旧坑已随 T66 重构消除——paginate 与「更多⌄」体系整体删除，`CandidatePager.kt` 页区间即候选全局下标；新代码勿再引入相对/全局两套坐标系。
11. 单测取证防旧结果：`--rerun` 在本工具链实测静默失效（up-to-date 跳过、假绿），口径统一 `--rerun-tasks` 强制实跑，核对任务全 executed + test-results XML 时间戳（T32/T45）。
12. merge/package 类任务输入未变则 UP-TO-DATE：「实跑取证」须删 `app/build/intermediates/assets/<variant>/` 后复跑；release 产物名 `sofatype-release-unsigned.apk`（无 signingConfig；T32 口径，产物名前缀随 archivesName 改为 sofatype-）。
13. `testDebugUnitTest` 只覆盖 Android 模块（:app），纯 JVM 模块 `:pinyin` 单独 `:pinyin:test` 补跑（T15）。
14. debug 构建 StrictMode 查主线程网络 IO（death penalty）：WS 回发等任何 socket 写不得落主线程——帧写统一下沉专用线程（ConnectionWriter 模式），时序依赖用「同步等待写完」保住（T16，细节见 issue T16 坑 1）。
15. 新建 drawable 与消费点同轮核对引用：grep 资源名可检出「创建未挂载」资源，视觉走查对底/描边缺失类缺陷不敏感（T17，R1 评审抽实发现）。
16. API 24+ 集合方法（`putIfAbsent` / `compute*` 等）在 minSdk 23 真机运行时必抛 NoSuchMethodError，模拟器 API 34 与 JVM 单测均不可暴露：新代码禁用，热词合并链路已中招已修（T96 真机批次实证）。
17. `git mv` 只更新索引条目路径、不重读工作区内容：文件带未暂存改动时先 `git add` 再 `git mv`（或 mv 后补 `git add`），否则 commit 带旧内容、正文改动滞留工作区（T106 归档实证，9808329 带旧内容、802d1fe 补全）。
18. JMH 基线 `docs/perf/baseline-pinyin-jmh-host-macos-arm64.json`（2026-11-20 采样）与本机现状不可比：同环境跑改动前 HEAD 实测 segmentation 2.1 vs 基线 1.44（+46%），漂移源为工具链/环境而非代码（T117 Round 1 review-qa worktree 对照实证）——性能回退判定用「同环境改动前后对照」，基线文件维持不重定（2026-12-29 户主拍板）。

### 模拟器走查

1. 模拟器只做逻辑回归：API 34 ≠ 验收机 API 23；不覆盖性能预算、微信内核、真实遥控器。
2. `uiautomator dump` 不含 IME 窗口，键位坐标截图目测；dump XML 属性顺序 text 在 resource-id/class 之前（T3）。
3. 键帽 `focusableInTouchMode` 首击聚焦不点击：用 `input keyevent` 或双击 tap（T7/T8）。
4. 注入通道偶发丢事件：`ImeKeyTrace` 无记录 = 注入层丢失，重启模拟器实例恢复（T6/T7/T8）。
5. 收起-唤起时序竞争已由 T38 双抑制窗加固：收起后显示抑制窗 veto 迟到 show 请求、唤起首确认键吞一次即解除（真机 veto/吞键 trace 实证；原「120ms 延迟防覆盖」口径作废，真机竞争窗口实测 >120ms）；BACK 在宿主文本选择手柄激活时首下被宿主消费（T6/T7）。
6. 勿 `force-stop` IME 包（会把默认输入法打回 Gboard）：恢复 `ime set` + BACK + 重 tap 输入框（T29）。
7. 新增键盘布局必须同 `columnRhythmMatchesArtboard` 口径加列节奏 x 原点断言：格网列号断言拦不住视觉错位（T28/T29）。
8. 未挂载的测量先设 `LayoutParams` 再 `setText`，否则 NPE（系统自动重启 IME 恢复，不阻塞宿主）（T10）。
9. 候选行进入口径：仅行 1 键 UP 直接进候选行；行 2/3/4 先按格网回行 1 再进（T10）。
10. 候选区焦点回归只能单点触发，收起路径不自行回归，统一由调用方判定（T11）。
11. 新装应用 stopped 态不收隐式广播（静默跳过）：先 `am start` 一次，再 `-n` 显式组件定向广播（T13）。
12. 服务监听条目在 `/proc/net/tcp6` 呈 IPv4 映射形态（`::ffff:<ipv4>`），纯 `/proc/net/tcp` 表无条目（T13）。
13. `adb emu redir` 并发连接约半数轮次单连接 reset（slirp 缺陷）：探针串行或模拟器内部直连（T13）。
14. debug 广播显式组件包段一律用 applicationId（`com.sofatype.ime`）：写成源集路径（`com.sofatype.ime.debug/...`）则 `am broadcast` 静默不派发（result=0 无报错），极易误判（T15）。
15. 冷启 `ime set` 后立即 tap 唤不起键盘（`mInputShown=false`）：tap 后核对 `dumpsys input_method` 再取证（T15）。
16. 无头浏览器残留报错页 tab 会在 redir 就绪后自动重载，抢先消费一次性 token：换 token 前 `/json/close` 清尽残留 tab；redir 端口随服务重启逐轮重加（T15）。
17. 走查脚本 HOME 重定向后 `$HOME` 不再指向真实用户目录：外部程序（无头浏览器等）路径一律绝对路径，否则 exit 127 静默失败（T33）。
18. 注入通道两坑：硬件键码 62 在组合态下是向组合串插空格（R-2 绑定空格键面，非键码）；键码 67 在 <1.5s 注入节奏下 IC 更新会丢，≥2s 节奏或每键穿插 dump 同步则 20/20 可靠——采样循环用候选提交复位（T36）。
19. 模拟器 tap 触摸通道收起键盘不生效（组合落定正常、requestHideSelf 未生效；键码通道同路径正常，既有问题非回归）：走查收起一律键码通道；隐藏态判定不单凭 `dumpsys` 的 `mInputShown`（宿主无输入会话时不可靠），以截图 + ImeKeyTrace 为准（T59 review-qa 复验发现，见 closed/T59 走查发现）。
20. 模拟器窗口帧可能滞留旧键面（渲染层，逻辑层无恙）：T64「行步进后全/半切换」场景实证——视图树/状态/输出全部正确（诊断 trace + 焦点探针 + 输出值均新键位），窗口帧滞留旧页键面，`invalidate()` 亦不恢复，offset=0 场景与步进本身的 rebuild 不复现；真机已定性（2026-11-13 MiTV4 复验：同路径双向切换零滞留——API 34 模拟器渲染管线 gfxstream 缺陷，非应用缺陷，模拟器口径规避即可，T64 坑 1）。截图判读键面字符时，先用 ImeKeyTrace 焦点探针核对逻辑焦点键位，勿单凭截图断言状态错乱（T64 Round 1）。
21. 模拟器 slirp 隧道与浏览器式页面加载不兼容：浏览器页面单次主文档导航即触发连接级毒化且不可恢复（redir 同端口重建、换端口、关页均救不回，python3 WS 随后同样被 reset；T91 隔离实测，浏览器隔离下页面 WS 本身 2 秒直连正常）。测试用 H5 驱动在模拟器一律走 python3 WS 直连等价通路，浏览器优先路径保留真机 LAN 直连（T91，通道与降级态每轮入报告）。

### 真机走查（前置检查；细节以设备档案为准）

1. 弹键盘前核对 `default_input_method`：`ime set` 后搜狗崩溃反馈会切回搜狗（T4）。
2. 电视空闲自动进屏保，tap 全落空：走查须连贯执行（T4）。
3. 根 Activity BACK 直接退应用；DPAD 唤起后 BACK 只收 IME（T4）。
4. 几何偏移定性前先排除自身工具口径因素（T4 评审纪律）。
5. 平台安装授权判定读 global 位（UI 开关写 secure，两处不一致，户主拍板 global=1 长期保持）；注入病理窗口（幻影键/迟到副本/事件沉浮层）会污染直落/双写类走查观测——细节见设备档案坑 15 与坑 8 补充（T27）。
6. 系统安装器包确认界面只吃 tap 不吃键码（遥控/adb 键码全死），双钮两段式交互（首 tap 移焦、再 tap 激活；初始带焦点钮首 tap 即激活），小米形态含「未经过安全审核」红色警告——安装器走查按户主意图 tap 代操作并报备（T46/T47/T51 真机段，设备档案坑 16）。
7. `adb install` 传输完成后电视端弹安装许可：agent 先远程 `input tap` 代点「确定 / 继续安装」（键码无效、双钮两段式，设备档案坑 16/17），代点无效再通知户主手动确认；安装段时长取决于确认速度，等待期不盲试重试（T50 复验 + 2026-11-11 户主修订流程，设备档案坑 17）。
8. `/proc` 端口表读数偶发假阴性（监听在报 0 条）：同参数重读即恢复，「无监听」类结论必须双读 + 双表（tcp6/tcp）交叉验证；设备占端口通道 = `/system/xbin/busybox` nc 且占用与走查序列须同一条 adb shell 会话内执行（2026-11-16 T74/T75 真机批次，设备档案坑 12 补充）。

### 词库与数据

1. AOSP 源词库每行第 3 列标志字段语义无官方文档确认，转换忽略（不影响词/频次/拼音三要素）（T9）。
2. 行 4 键帽顶缘 +2px 偏移（容差内、机制未查明）：真机与模拟器跨 API 数据已在 T4 采集，遗留观察项（T28）。

## 给下一个 agent · 代码接入速查

- 键位事件处理全部在 `SofatypeImeService.dispatchKeyDown` / `onKeyUp`：方向键 → FocusNavigator，OK/回车显示态 → performClick + T38 两窗；隐藏态确认键 = `confirmWakeSessionActive()` 门控（会话活跃才唤起，T86 分层兜底；无会话透传宿主 DOWN/UP 对称，T88 · 决策 69）；BACK/方向/打字键码隐藏态透传宿主（T59）。新增键面行为改 `execute(action)` 分支（T6/T7）。
- 布局切换入口：`SofatypeImeService.switchKeyboardMode` / `rebuildKeys`；新布局须提供 rows + overlayCells（跨行键格位）+ initialCell，12 列 × 4 行与既有布局同构（数字列 col1-3、功能区 col11/12）（T8）。
- 大小写变换入口在模型层：`displayLabel` / `outputValue` / `shiftContentDescription`（T7）；键面两态渲染（英文小写/大写键面）同在 `KeyboardLayout` 模型层（T66）。
- 候选栏翻页模型在 `CandidatePager.kt`：页区间 = 候选全局下标，箭头装饰不进焦点链（T66；「更多⌄」展开体系已删除，FR-A15 废止）。
- IME 服务 `onEvaluateFullscreenMode` 恒 false（防 TV 横屏全屏提取盖住宿主），勿动（T3）。
- 拼音引擎接口见 `:pinyin` 模块（issue T9）；跨屏服务接口见 `remote/` 包（issue T13/T14/T15）。
- 集成测试接入点：instrument 场景集在 `app/src/androidTest/java/com/sofatype/ime/test/`（harness `IntegrationTestHarness.kt` + 场景套件 `InstrumentedScenarioSuite.kt`，黄金图按设备目录 `assets/goldens/<device-api>/`），宿主 wrapper `tools/integration/`（README 含分步纪律与 `--scenario` 定向通道）；视觉回归 `KeyboardVisualRegressionTest`（Paparazzi，已转正）（T91）。
- 开工顺序：`AGENTS.md` → `docs/issues/README.md`（规范与模板）→ 基线 `docs/PRD_20261104.md`（按需查阅，先核对第 12 章修订链）→ `docs/devices/` → `designs/`。
