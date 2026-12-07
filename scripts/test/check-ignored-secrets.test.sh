#!/usr/bin/env bash
# check-ignored-secrets.sh가 .env 누락을 잡아내는지, 실제 저장소는 통과하는지 검증한다.
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
script="$root/scripts/check-ignored-secrets.sh"

tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT

# .env를 무시하는 줄(.env, *.env)만 뺀 .gitignore를 임시 저장소에 둔다.
git init -q "$tmp"
grep -vxE '\.env|\*\.env' "$root/.gitignore" > "$tmp/.gitignore"

rc=0
out="$(bash "$script" "$tmp" 2>&1)" || rc=$?
if [ "$rc" -ne 1 ]; then
  echo ".env 누락 저장소: exit 1이어야 하는데 $rc"
  exit 1
fi
if ! printf '%s\n' "$out" | grep -qxF '.env'; then
  echo "출력에 .env가 없음: $out"
  exit 1
fi

rc=0
bash "$script" "$root" >/dev/null 2>&1 || rc=$?
if [ "$rc" -ne 0 ]; then
  echo "실제 저장소: exit 0이어야 하는데 $rc"
  exit 1
fi
