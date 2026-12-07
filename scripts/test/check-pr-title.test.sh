#!/usr/bin/env bash
# check-pr-title.sh의 통과/거부 표본과 인자 개수 처리를 검증한다.
set -euo pipefail

script="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)/check-pr-title.sh"
fail=0

pass_samples=(
  "feat: 기록 화면"
  "chore: 0.1.0 출시"
)
reject_samples=(
  "feat: 기록 화면 (#3)"
  "기록 화면"
  "Feat: x"
  "feat:x"
)

for s in "${pass_samples[@]}"; do
  if ! bash "$script" "$s" >/dev/null 2>&1; then
    echo "통과해야 하는데 거부됨: $s"
    fail=1
  fi
done

for s in "${reject_samples[@]}"; do
  rc=0
  bash "$script" "$s" >/dev/null 2>&1 || rc=$?
  if [ "$rc" -ne 1 ]; then
    echo "exit 1이어야 하는데 $rc: $s"
    fail=1
  fi
done

rc=0
bash "$script" >/dev/null 2>&1 || rc=$?
if [ "$rc" -ne 2 ]; then echo "인자 없음: exit 2여야 하는데 $rc"; fail=1; fi
rc=0
bash "$script" "feat: a" "b" >/dev/null 2>&1 || rc=$?
if [ "$rc" -ne 2 ]; then echo "인자 2개: exit 2여야 하는데 $rc"; fail=1; fi

exit "$fail"
