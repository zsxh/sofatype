#!/usr/bin/env bash
# T119 豆瓣热词拉取验证 runner（android-emulator-runner 的 script: 体外置，背景同 smoke-runner.sh：
# 该 action 对 script: 逐行 /usr/bin/sh -c 执行，多行构造无效，workflow 单行调用本文件）。
# 定向 s12_douban_hotword_fetch：场景内自置过期时间戳触发真实拉取，一轮可达数分钟；
# 结果 PASS / FAIL_ALLOWED 均为有效验证（FAIL_ALLOWED = 豆瓣对数据中心 IP 风控属预期，
# 由 workflow 的 continue-on-error 吸收，不判红）。
# 本地直跑（无 Actions 环境）：GITHUB_ENV 未设时跳过对应写入，不报错。
set -euo pipefail

RESULTS_DIR=t119-douban
REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$REPO_ROOT"

bash tools/ci/pool-seed.sh "$RESULTS_DIR"

adb shell ime enable com.sofatype.ime/.SofatypeImeService
adb shell ime set com.sofatype.ime/.SofatypeImeService
adb shell settings get secure default_input_method

adb shell am instrument -w \
  -e class com.sofatype.ime.test.InstrumentedScenarioSuite \
  -e integrationScenarios s12_douban_hotword_fetch \
  com.sofatype.ime.test/androidx.test.runner.AndroidJUnitRunner | tee "$RESULTS_DIR/instrument.log"

# 拉取 results.tsv 与截图；logcat 摘要（豆瓣拉取链路留证）
adb pull /sdcard/Android/data/com.sofatype.ime/files/integration "$RESULTS_DIR/" \
  || echo "adb pull 外置目录失败，改走 run-as 兜底" >&2
if [ ! -f "$RESULTS_DIR/integration/results.tsv" ]; then
  mkdir -p "$RESULTS_DIR/integration/screens"
  adb exec-out run-as com.sofatype.ime cat files/integration/results.tsv > "$RESULTS_DIR/integration/results.tsv"
  for f in $(adb shell run-as com.sofatype.ime ls files/integration/screens); do
    adb exec-out run-as com.sofatype.ime cat "files/integration/screens/$f" > "$RESULTS_DIR/integration/screens/$f"
  done
fi
adb logcat -d | grep -iE 'douban|hotword|IntegrationScenario|ImeKeyTrace' | tail -n 400 > "$RESULTS_DIR/logcat-summary.txt" || true

# s12 结果判读：PASS 通过；FAIL_ALLOWED = 真实拉取失败（豆瓣对数据中心 IP 风控属预期），
# 记录照旧（workflow 后续 summary/artifact step 为 if: always()，照常留痕），但 ::error:: 显红 exit 1
LINE=$(awk -F '\t' '$1 == "s12_douban_hotword_fetch"' "$RESULTS_DIR/integration/results.tsv" | tail -n 1)
STATUS=$(printf '%s' "$LINE" | cut -f2)
case "$STATUS" in
  PASS) echo "s12 判读：PASS（真实拉取成功，命中条数见 results.tsv 说明列）" ;;
  *) echo "::error::s12 判读：${STATUS:-缺行}——真实拉取失败，已显红留证" >&2; exit 1 ;;
esac
