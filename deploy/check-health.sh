#!/usr/bin/env bash
# 헬스 URL의 최상위 status가 UP이 될 때까지 재시도한다. 사용법: check-health.sh <url>
set -euo pipefail

url="${1:-}"
if [ -z "$url" ]; then
  echo "사용법: check-health.sh <url>" >&2
  exit 1
fi
if ! command -v jq >/dev/null 2>&1; then
  echo "jq가 필요하다. 설치 후 다시 실행한다." >&2
  exit 1
fi
attempts="${HEALTH_ATTEMPTS:-24}"
interval="${HEALTH_INTERVAL:-5}"

for i in $(seq 1 "$attempts"); do
  body="$(curl -fsS --max-time 5 "$url" 2>/dev/null || true)"
  if printf '%s' "$body" | jq -e '.status == "UP"' >/dev/null 2>&1; then
    echo "헬스 체크 통과 ($i/$attempts)"
    exit 0
  fi
  echo "대기 중 ($i/$attempts)"
  [ "$i" -lt "$attempts" ] && sleep "$interval"
done
echo "헬스 체크 실패: $url" >&2
exit 1
