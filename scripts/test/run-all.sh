#!/usr/bin/env bash
# scripts/test/*.test.sh를 모두 실행하고 결과를 한 줄씩 출력한다. 하나라도 실패하면 exit 1.
set -euo pipefail

dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
failed=0
for t in "$dir"/*.test.sh; do
  name="$(basename "$t")"
  if out="$(bash "$t" 2>&1)"; then
    echo "통과: $name"
  else
    echo "실패: $name"
    printf '%s\n' "$out" | sed 's/^/    /'
    failed=1
  fi
done

exit "$failed"
