#!/usr/bin/env bash
# T119 instrumented 冒烟 runner（android-emulator-runner 的 script: 体外置）。
# 背景：该 action 对 script: 逐行 /usr/bin/sh -c 执行——多行 shell 构造（for/case/if/反斜杠续行）
# 全部无效、变量不跨行存活（CI run 52451490868 / 52453017151 两轮日志实证）。
# 故 workflow 的 script: 必须单行调用本文件，复杂逻辑一律写在这里（bash 单进程整文件执行）。
# 口径（T119）：冒烟 6 场景 + integrationSkipGolden true（模拟器只做逻辑回归，金图截图留存不比对）；
# pool-seed 固定池前置（install → pool-seed → ime set），冒烟全程零豆瓣外联。
# 本地直跑（无 Actions 环境）：GITHUB_ENV 未设时跳过对应写入，不报错；期望退出 0 且 6 场景全 PASS。
set -euo pipefail

RESULTS_DIR=t119-results
REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$REPO_ROOT"

bash tools/ci/pool-seed.sh "$RESULTS_DIR"

adb shell ime enable com.sofatype.ime/.SofatypeImeService
adb shell ime set com.sofatype.ime/.SofatypeImeService
adb shell settings get secure default_input_method

TEST_START=$(date +%s)
adb shell am instrument -w \
  -e class com.sofatype.ime.test.InstrumentedScenarioSuite \
  -e integrationScenarios s02_hide_keycode_back,s03_tap_hide_whitelisted,s04_composition_candidates,s05_language_case_switch,s08_back_exit_gate,s09_hidden_key_passthrough \
  -e integrationSkipGolden true \
  com.sofatype.ime.test/androidx.test.runner.AndroidJUnitRunner | tee "$RESULTS_DIR/instrument.log"
TEST_SEC=$(( $(date +%s) - TEST_START ))

if [ -n "${GITHUB_ENV:-}" ]; then
  echo "SMOKE_TEST_SEC=$TEST_SEC" >> "$GITHUB_ENV"
fi

# 拉取 results.tsv 与截图（harness 落在 app 外置 files/integration）
adb pull /sdcard/Android/data/com.sofatype.ime/files/integration "$RESULTS_DIR/" \
  || echo "adb pull 外置目录失败，改走 run-as 兜底" >&2
if [ ! -f "$RESULTS_DIR/integration/results.tsv" ]; then
  mkdir -p "$RESULTS_DIR/integration/screens"
  adb exec-out run-as com.sofatype.ime cat files/integration/results.tsv > "$RESULTS_DIR/integration/results.tsv"
  for f in $(adb shell run-as com.sofatype.ime ls files/integration/screens); do
    adb exec-out run-as com.sofatype.ime cat "files/integration/screens/$f" > "$RESULTS_DIR/integration/screens/$f"
  done
fi
test -f "$RESULTS_DIR/integration/results.tsv" || { echo "::error::results.tsv 拉取失败" >&2; exit 1; }

# 判绿：6 场景逐行核对，状态以 PASS 开头（PASS / PASS_WHITELISTED[...]）判绿，任一非 PASS 判失败
FAILURES=""
for s in s02_hide_keycode_back s03_tap_hide_whitelisted s04_composition_candidates \
         s05_language_case_switch s08_back_exit_gate s09_hidden_key_passthrough; do
  LINE=$(awk -F '\t' -v id="$s" '$1 == id' "$RESULTS_DIR/integration/results.tsv" | tail -n 1)
  STATUS=$(printf '%s' "$LINE" | cut -f2)
  case "$STATUS" in
    PASS*) : ;;
    *) FAILURES="$FAILURES $s=${STATUS:-缺行}" ;;
  esac
done
if [ -n "$FAILURES" ]; then
  echo "::error::冒烟未全 PASS：$FAILURES" >&2
  exit 1
fi
if [ -n "${GITHUB_ENV:-}" ]; then
  echo "SMOKE_ALL_PASS=true" >> "$GITHUB_ENV"
fi
