# Handoff · 开发交接文档

给 agent 和人看的开发注意事项：关键决策、踩过的坑、当前状态与待办。

细节出处：变更记录与决策全文见 `docs/issues/`（closed 归档）；基线决策 1~78 见 `docs/PRD_20261104.md` 第 12 章（已冻结）；实机参数与坑见 `docs/devices/`；原则与红线见 `AGENTS.md`；简版差异见 `CHANGELOG.md`。

维护约定：issue 是单次变更的唯一记录（规范见 `docs/issues/README.md`）；本文只留关键决策、坑、当前状态与待办，不记录过程与已归档结果，细节用指针；`CHANGELOG.md` 发版时按版本汇总；任务制已废止（2026-11-19 起 issue 制）。

## 当前快照（截至 2026-12-29）

- 工程基线：Kotlin 2.3.21 / AGP 8.13.2；minSdk 23 / compileSdk 34 / targetSdk 34（钉 34 为长期基线）；versionName 0.3.1(10)。构建一律在 `nix develop` 内 `./gradlew`。
- 工具链：纯 Kotlin、无第三方 SDK（例外：ZXing core、Timber 决策 60、测试域第三方库仅限 test / androidTest 不进 APK）；一切 CLI 工具由 `flake.nix` 声明，`flake.lock` 随批提交；不装 NDK/CMake；H5 调试用支持 CDP 的无头浏览器。
- 词库：AOSP 谷歌拼音词库（源文件入库 + sha256 + 构建零网络，决策 28/29）；热词内置离线（T96/T101：THUOCL + 语监中心/咬文嚼字，构建期转 SPD1 写入 `assets/dict/hotwords.bin`，按词长分档频次）；词库档案见 `docs/DICTS.md`。
- 评审口径：双 agent 盲审（dev 实现 / review-qa 审查，经 lead 中转），同一 issue 上限 3 轮，户主验收后归档；「已验证」必附证据，条件式分支未触发须如实标注（T33）。
- 变更状态：closed T1~T123 全部归档（`docs/issues/closed/`；T123 于 2026-12-29 按 review-qa Round 1 PASS 验收关闭，户主追认实施期补充范围：boot 增加 `sys.boot_completed` 等待、s11 版本夹具与 4 张金图同步；T122 于 2026-12-29 按 review-qa Round 1 PASS 验收关闭，户主决定真机验证不做、真机项记为未验证；含 T115 短页修正与 s12 下线）；open 无。真机装机记录 0.2.4(6) release（2026-11-24），default IME = sofatype。
- GitHub 通道：`.github/workflows/` 五个 workflow——ci.yml 与 instrumented-smoke.yml 在 push/PR main 触发（纯文档与 Pages 路径走 paths-ignore）；douban-hotword.yml 与 release.yml 由 push `v*` tag 触发（release 签名直发，资产 `sofatype-<版本>.apk`）；pages.yml 在 Release 成功后自动部署官网（也可手动 dispatch，版本门禁校验站点直链与首屏版本）。发版流程见 `DEVELOP.md`。应用内检查更新直连 Releases Atom，gh-proxy 开关默认开（T103/T104）。
- 遗留观察（挂账）：
  - tap 通道双击激活键盘切换存在焦点竞态（T97 模拟器实测，键码通道零偏差），是否立项待拍板。
  - 平台夺回链（force-stop 清空默认 IME 回搜狗）为设备长期事实，见设备档案；应用侧治理见决策 66 / closed T82。
  - TestTypingActivity exported=true（release 可达），待走查通道收敛时拍板是否收紧（closed/T79）。
  - 其它低优边界：组合态切符号键盘返回后候选栏消失（T83）、H5 矮视口垂直溢出、键盘 hide→重弹短间隔状态延续（FR-A13 P2 族）、WS 已连接 UI 切换秒级延迟、设置页 BACK 退出后 27ms 实例重建（T67 待复测）。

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
| 37 | 默认输入法回退 = 平台强杀 × AOSP 6 force-stop 原生重置（真实主场景不回退）；挂账观察，不立项拆进程 / 自动写回 |
| 38 | 首版收口口径：所有 closed 任务均已通过真机验证或验收无需真机（T20/T24 不再追加真机义务） |
| 39 | 安装确认去重：下载完成直转系统安装器，应用内确认框废止（修订 36 确认框口径）；失败可重试与 versionCode 判定链不变 |
| 40 | 设置页版本行只显示 v<versionName>，versionCode 不对用户展示（仅内部判定链用） |
| 55 | 候选翻页落点分向：下翻落当页首、上翻落当页尾（修订决策 53 落点条款） |
| 56 | 字母/符号两键盘最右列（col12）全部按键按[右]直达「远程输入」（修订 FR-A11 右缘表缘不动口径） |
| 57 | 设置页 BACK 二次退出：首击只弹 Toast 提示、2 秒内再击退出、超窗重计 |
| 59 | 远程输入上屏保活：上屏成功不停服可连续上屏（修订 FR-B6/R-4）；新增已连接无活动 10 分钟自动退出（走 FR-B7 通知链） |
| 60 | 调试日志：设置页「日志」子项（开关默认关 / 1-10MB 档位超限轮转 / 查看页浏览·刷新·清空）；Timber 双树（户主指令例外），ImeKeyTrace 门控放宽「debug 或 开关开启」 |
| 62 | 远程模式 BACK 分连接态：已连接只收起键盘保会话（切输入框零扫码），未连接维持 FR-B7 完整退出；显式退出收窄「退出远程」按钮（修订 FR-B7 / 决策 59 退出通道） |
| 63 | 远程服务端口持久复用：首次随机、持久化、使用期复用（修订决策 16 端口随机）——服务 URL origin 跨退出重开稳定，决策 61 保号链真实路径生效 |
| T91 | 测试体系 = 集成测试 + 性能回归（T92）；测试域第三方库放开（不进 APK）；黄金图按设备分目录 + Paparazzi 转正；依赖声明内联坐标；模拟器内 H5 走 python3 WS 直连 |
| T92 | 性能回归 = debug 门控 PerfTrace + 设备侧计时 + JMH 引擎地板；判据 = 预算绝对值 + 较基线中位数劣化 ≤20%；模拟器数据不作性能结论 |
| T93 | 测试工具去 T 编号命名（`tools/integration/`、`tools/perf/`）；报告迁 `reports/`（不入库）；构建产物带 `sofatype-` 前缀；adb home / 构建缓存纯透传标准环境变量 |
| T99 | 简拼命中顺序：常用词 → 短热词（2~3 字）→ 长尾词（≥4 字）；百度实时热搜榜停止并入；热词按词长分档绝对频次（2~3 字 2500 / ≥4 字 300） |
| T103 | 检查更新默认读 Releases Atom（无 API 限额）；下载地址按资产命名构造并可加代理前缀；设置页 gh-proxy.com 开关默认开；移除 api.github.com 依赖 |
| T104 | 更新代理回退链：代理开 = gh-proxy.com → v6.gh-proxy.org → 直连，代理关 = 仅直连；超时 30s/30s；检查状态回更新行，失败 Toast |
| T105 | Release 资产改签名直发（修订 T100 unsigned）：发布 keystore 经 GitHub Secrets 注入，缺 Secrets 必失败；资产名 `sofatype-<版本>.apk` |
| T106 | 静态检查门禁：`:app:lintDebug` error 拦截、warnings 不拦；detekt（app + pinyin）baseline 只拦新增；`:pinyin:test`、`assembleRelease` 进 CI；lintRelease 不进 |
| T113 | SofatypeImeService 主链拆职责组件；IME 主链重构区允许 `// NOTE:` 流程注释（三纪律：以代码为准、改前理解代码、改码同步 NOTE） |
| T115 | 影视热词外部源：豆瓣 Rexxar 7 合集运行时每日拉取并入热词候选（匿名只读、失败静默、无输入上行；允许基线 PRD 1.4 新压旧）；标题仅中文段、跨轮累积池上限 5000；影视档位 4000 |
| T116 | 黄金图重录 + 录制时固定热词池态；金图判据容差 500px / maxΔ16（T119 追加修订）；真机黄金图不在范围 |
| T117 | 候选排序统一打分 score = log 频次 − λ×未完成量（λ=2.5，完整命中组置顶）；统一分空间，原「全拼段 → 简拼独有段 → 混合段」段序废止；影视档位 4000 不分档 |
| T119 | CI 接入模拟器 instrumented 冒烟：独立 workflow（ubuntu + KVM、android-tv API 34 x86、tv_1080p、硬键盘关），6 场景固定池前置零豆瓣外联；冒烟不转 PR 门禁；豆瓣验证独立 workflow（`v*` tag 触发、失败显红） |
| T121 | Pages 官网版本门禁：校验 `site/data/home/zh.yaml` 下载直链与首屏 eyebrow 版本一致、构建产物复核，不一致显红不部署；Pages 由 release.yml 成功完成后 `workflow_run` 触发（也可手动 dispatch），并发 cancel-in-progress，检出默认分支最新站点内容；release.yml 零改动 |
| T122 | 豆瓣历年高分影视热词一次性采集：电影 `movie_top250` / `movie_classic` / `movie_high_score` + 电视剧评分查询共 4 类各取 Top500（`movie_top250` 实取 250）；按后端实际条数完成（有效空页=结束、短页不终止）；每类成功后持久化完成标记、存在即不再采集；历史池独立持久化、不占 5000 累积池；真实豆瓣测试独立为纯宿主 JVM suite `:app:doubanRealTest`（默认排除、任何错误失败），旧 s12 / 模拟器豆瓣 workflow 下线；修正 T115 日常短页误判（修订 T115 口径 1/2/11） |
| T123 | integration_runner 模拟器启动改走 `tv-emulator-headless`（`-no-window -no-snapshot -no-metrics`），移除 `default_boot` 快照删除与死代码；不新增窗口/headless 切换参数；模块 docstring 与 `tools/integration/README.md` 同步；flake / CI / 应用代码不动；实施期户主追认补充：boot 增加 `sys.boot_completed=1` 等待、s11 版本夹具随版本同步（现 `0.3.1/0.4.0`）、4 张 emulator-api34 金图按 T116 重录 |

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
12. merge/package 类任务输入未变则 UP-TO-DATE：「实跑取证」须删 `app/build/intermediates/assets/<variant>/` 后复跑（T32）。
13. `testDebugUnitTest` 只覆盖 Android 模块（:app），纯 JVM 模块 `:pinyin` 单独 `:pinyin:test` 补跑（T15）。
14. debug 构建 StrictMode 查主线程网络 IO（death penalty）：WS 回发等任何 socket 写不得落主线程——帧写统一下沉专用线程（ConnectionWriter 模式），时序依赖用「同步等待写完」保住（T16）。
15. 新建 drawable 与消费点同轮核对引用：grep 资源名可检出「创建未挂载」资源，视觉走查对底/描边缺失类缺陷不敏感（T17）。
16. API 24+ 集合方法（`putIfAbsent` / `compute*` 等）在 minSdk 23 真机运行时必抛 NoSuchMethodError，模拟器 API 34 与 JVM 单测均不可暴露：新代码禁用（T96 真机批次实证）。
17. `git mv` 只更新索引条目路径、不重读工作区内容：文件带未暂存改动时先 `git add` 再 `git mv`（或 mv 后补 `git add`），否则 commit 带旧内容、正文改动滞留工作区（T106 归档实证）。
18. JMH 基线 `docs/perf/baseline-pinyin-jmh-host-macos-arm64.json` 与本机现状不可比（工具链/环境漂移）：性能回退判定用「同环境改动前后对照」，基线文件维持不重定（2026-12-29 户主拍板）。

### 模拟器走查

1. 模拟器只做逻辑回归：API 34 ≠ 验收机 API 23；不覆盖性能预算、微信内核、真实遥控器。
2. `uiautomator dump` 不含 IME 窗口，键位坐标截图目测；dump XML 属性顺序 text 在 resource-id/class 之前（T3）。
3. 键帽 `focusableInTouchMode` 首击聚焦不点击：用 `input keyevent` 或双击 tap（T7/T8）。
4. 注入通道偶发丢事件：`ImeKeyTrace` 无记录 = 注入层丢失，重启模拟器实例恢复（T6/T7/T8）。
5. 收起-唤起时序竞争已由 T38 双抑制窗加固（原「120ms 延迟防覆盖」口径作废）；BACK 在宿主文本选择手柄激活时首下被宿主消费（T6/T7）。
6. 勿 `force-stop` IME 包（会把默认输入法打回 Gboard）：恢复 `ime set` + BACK + 重 tap 输入框（T29）。
7. 新增键盘布局必须同 `columnRhythmMatchesArtboard` 口径加列节奏 x 原点断言：格网列号断言拦不住视觉错位（T28/T29）。
8. 未挂载的测量先设 `LayoutParams` 再 `setText`，否则 NPE（系统自动重启 IME 恢复，不阻塞宿主）（T10）。
9. 候选行进入口径：仅行 1 键 UP 直接进候选行；行 2/3/4 先按格网回行 1 再进（T10）。
10. 候选区焦点回归只能单点触发，收起路径不自行回归，统一由调用方判定（T11）。
11. 新装应用 stopped 态不收隐式广播（静默跳过）：先 `am start` 一次，再 `-n` 显式组件定向广播（T13）。
12. 服务监听条目在 `/proc/net/tcp6` 呈 IPv4 映射形态（`::ffff:<ipv4>`），纯 `/proc/net/tcp` 表无条目（T13）。
13. `adb emu redir` 并发连接约半数轮次单连接 reset（slirp 缺陷）：探针串行或模拟器内部直连（T13）。
14. debug 广播显式组件包段一律用 applicationId（`com.sofatype.ime`）：写成源集路径则 `am broadcast` 静默不派发（result=0 无报错），极易误判（T15）。
15. 冷启 `ime set` 后立即 tap 唤不起键盘（`mInputShown=false`）：tap 后核对 `dumpsys input_method` 再取证（T15）。
16. 无头浏览器残留报错页 tab 会在 redir 就绪后自动重载，抢先消费一次性 token：换 token 前 `/json/close` 清尽残留 tab；redir 端口随服务重启逐轮重加（T15）。
17. 走查脚本 HOME 重定向后 `$HOME` 不再指向真实用户目录：外部程序（无头浏览器等）路径一律绝对路径，否则 exit 127 静默失败（T33）。
18. 注入通道两坑：硬件键码 62 在组合态下是向组合串插空格；键码 67 在 <1.5s 注入节奏下 IC 更新会丢，≥2s 节奏或每键穿插 dump 同步则可靠——采样循环用候选提交复位（T36）。
19. 模拟器 tap 触摸通道收起键盘不生效（键码通道正常，既有问题非回归）：走查收起一律键码通道；隐藏态判定不单凭 `dumpsys` 的 `mInputShown`，以截图 + ImeKeyTrace 为准（T59）。
20. 模拟器窗口帧可能滞留旧键面（渲染层，逻辑层无恙；API 34 gfxstream 缺陷，真机已定性）：截图判读键面字符时先用 ImeKeyTrace 焦点探针核对逻辑焦点键位（T64）。
21. 模拟器 slirp 隧道与浏览器式页面加载不兼容（T91 隔离实测）：测试用 H5 驱动在模拟器一律走 python3 WS 直连等价通路，浏览器优先路径保留真机 LAN 直连。

### 真机走查

细节以设备档案 `docs/devices/` 为准（安装授权、force-stop 夺回、安装器确认、端口表假阴性等坑）。通用纪律：弹键盘前核对 `default_input_method`；电视空闲进屏保后 tap 全落空，走查须连贯；系统安装器确认界面只吃 tap 不吃键码；`/proc` 端口表读数须双读 + 双表交叉验证。

### 词库与数据

1. AOSP 源词库每行第 3 列标志字段语义无官方文档确认，转换忽略（不影响词/频次/拼音三要素）（T9）。
2. 行 4 键帽顶缘 +2px 偏移（容差内、机制未查明）：真机与模拟器跨 API 数据已在 T4 采集，遗留观察项（T28）。
