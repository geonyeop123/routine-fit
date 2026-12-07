#!/usr/bin/env bash
# 헬스 URL이 "status":"UP"을 돌려줄 때까지 재시도한다. 사용법: check-health.sh <url>
set -euo pipefail

url="${1:-}"
if [ -z "$url" ]; then
  echo "사용법: check-health.sh <url>" >&2
  exit 1
fi
attempts="${HEALTH_ATTEMPTS:-24}"
interval="${HEALTH_INTERVAL:-5}"

for i in $(seq 1 "$attempts"); do
  body="$(curl -fsS --max-time 5 "$url" 2>/dev/null || true)"
  case "$body" in
    *'"status":"UP"'*) echo "헬스 체크 통과 ($i/$attempts)"; exit 0 ;;
  esac
  echo "대기 중 ($i/$attempts)"
  [ "$i" -lt "$attempts" ] && sleep "$interval"
done
echo "헬스 체크 실패: $url" >&2
exit 1
