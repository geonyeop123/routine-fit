#!/usr/bin/env bash
# check-health.sh가 UP이면 0, DOWN이나 연결 불가면 1을 내는지 로컬 HTTP 서버로 검증한다.
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
tmp="$(mktemp -d)"
server_pid=""
cleanup() {
  [ -z "$server_pid" ] || kill "$server_pid" >/dev/null 2>&1 || true
  rm -rf "$tmp"
}
trap cleanup EXIT

fail() { echo "실패: $1"; exit 1; }

free_port() {
  python3 -c 'import socket; s=socket.socket(); s.bind(("127.0.0.1",0)); print(s.getsockname()[1]); s.close()'
}

mkdir "$tmp/www"
printf '{"status":"UP"}' > "$tmp/www/up"
printf '{"status":"DOWN"}' > "$tmp/www/down"
port="$(free_port)"
python3 -m http.server "$port" --bind 127.0.0.1 --directory "$tmp/www" >/dev/null 2>&1 &
server_pid=$!
for _ in $(seq 1 50); do
  curl -fs "http://127.0.0.1:$port/up" >/dev/null 2>&1 && break
  sleep 0.1
done

check() { HEALTH_ATTEMPTS=2 HEALTH_INTERVAL=0 bash "$root/deploy/check-health.sh" "$1" >/dev/null 2>&1; }

check "http://127.0.0.1:$port/up" || fail "UP 응답이면 exit 0이어야 한다"
if check "http://127.0.0.1:$port/down"; then fail "DOWN 응답이면 exit 1이어야 한다"; fi
closed="$(free_port)"
if check "http://127.0.0.1:$closed/up"; then fail "닫힌 포트면 exit 1이어야 한다"; fi

echo "check-health 테스트 통과"
