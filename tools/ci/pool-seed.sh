#!/usr/bin/env bash
# pool-seed 等效步骤（T116 口径）：install → pm clear → 预置固定池 + guest 时钟时间戳 + 历史类完成标记 → 回读核对。
# 供 tools/ci/smoke-runner.sh 的模拟器冒烟流程使用，避免重复维护。
# 用法：bash tools/ci/pool-seed.sh <回读留档目录>（相对仓库根；产物 pool-back.txt / state-back.txt 落该目录）。
# guest 时钟读取带 5 次重试：CI 镜像冷启后 adbd 有一段不稳定窗口（run 52451490868 日志实证
# boot 后连续十余次 adb: device offline），单次读取不可靠；|| true 吸收 adb 非 0 退出防 set -e 中断。
set -euo pipefail

BACKUP_DIR="${1:?用法：pool-seed.sh <回读留档目录>}"
mkdir -p "$BACKUP_DIR"

adb install -r -t app/build/outputs/apk/debug/sofatype-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/debug/sofatype-debug-androidTest.apk
adb shell pm clear com.sofatype.ime
adb push app/src/androidTest/assets/pool-seed/hotword-movie-pool.txt /data/local/tmp/t119-pool-seed.txt
adb shell run-as com.sofatype.ime mkdir -p files
adb shell run-as com.sofatype.ime cp /data/local/tmp/t119-pool-seed.txt files/hotword-movie-pool.txt

GUEST_EPOCH=""
for ATTEMPT in 1 2 3 4 5; do
  GUEST_EPOCH=$(adb shell date +%s | tr -d '[:space:]' || true)
  case "$GUEST_EPOCH" in
    ''|*[!0-9]*) GUEST_EPOCH="" ;;
    *) break ;;
  esac
  if [ "$ATTEMPT" -lt 5 ]; then
    echo "guest 时钟读取第 ${ATTEMPT} 次无效（adbd 不稳定窗口），3 秒后重试" >&2
    sleep 3
  fi
done
case "$GUEST_EPOCH" in ''|*[!0-9]*) echo "::error::guest 时钟读取失败（5 次尝试均无效）" >&2; exit 1;; esac

printf 'lastSuccessMs=%s\nlastAttemptMs=%s\n' "$((GUEST_EPOCH * 1000))" "$((GUEST_EPOCH * 1000))" > /tmp/t119-state-seed.txt
adb push /tmp/t119-state-seed.txt /data/local/tmp/t119-state-seed.txt
adb shell run-as com.sofatype.ime cp /data/local/tmp/t119-state-seed.txt files/hotword-movie-state.txt
printf 'movie_top250=1\nmovie_classic=1\nmovie_high_score=1\ntv_high_score=1\n' > /tmp/t119-history-state-seed.txt
adb push /tmp/t119-history-state-seed.txt /data/local/tmp/t119-history-state-seed.txt
adb shell run-as com.sofatype.ime cp /data/local/tmp/t119-history-state-seed.txt files/hotword-movie-history-state.txt
adb shell rm -f /data/local/tmp/t119-pool-seed.txt /data/local/tmp/t119-state-seed.txt /data/local/tmp/t119-history-state-seed.txt
adb exec-out run-as com.sofatype.ime cat files/hotword-movie-pool.txt > "$BACKUP_DIR/pool-back.txt"
cmp "$BACKUP_DIR/pool-back.txt" app/src/androidTest/assets/pool-seed/hotword-movie-pool.txt
adb exec-out run-as com.sofatype.ime cat files/hotword-movie-state.txt > "$BACKUP_DIR/state-back.txt"
cat "$BACKUP_DIR/state-back.txt"
adb exec-out run-as com.sofatype.ime cat files/hotword-movie-history-state.txt > "$BACKUP_DIR/history-state-back.txt"
cmp "$BACKUP_DIR/history-state-back.txt" /tmp/t119-history-state-seed.txt
rm -f /tmp/t119-state-seed.txt /tmp/t119-history-state-seed.txt
