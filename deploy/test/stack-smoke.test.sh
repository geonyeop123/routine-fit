#!/usr/bin/env bash
# 서버 이미지를 빌드해 전체 스택을 띄우고 헬스·포트 비공개·비루트 실행을 검증한다.
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
tmp="$(mktemp -d)"
project="rf-smoke-$$"
dc=(docker compose -p "$project" --env-file "$tmp/.env" -f "$root/deploy/compose.yaml")

cleanup() {
  "${dc[@]}" down -v --remove-orphans >/dev/null 2>&1 || true
  rm -rf "$tmp"
}
trap cleanup EXIT

fail() { echo "실패: $1"; "${dc[@]}" logs --tail 100 >&2 || true; exit 1; }

free_port() { python3 -c "import socket; s=socket.socket(); s.bind(('',0)); print(s.getsockname()[1])"; }
http_port="$(free_port)"
https_port="$(free_port)"

docker build -q -t routinefit-server:smoke "$root/server" >/dev/null || fail "서버 이미지 빌드 실패"

cat > "$tmp/.env" <<ENV
DOMAIN=localhost
SERVER_IMAGE=routinefit-server:smoke
POSTGRES_PASSWORD=test-password
JWT_SECRET=0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef
HTTP_PORT=$http_port
HTTPS_PORT=$https_port
BACKUP_REMOTE=/tmp/none
ENV

"${dc[@]}" up -d --build --wait >/dev/null 2>&1 || fail "스택 기동 실패"

body=""
for _ in $(seq 1 30); do
  if body="$(curl -ksS --max-time 5 "https://localhost:$https_port/actuator/health" 2>/dev/null)" \
    && [[ "$body" == *'"status":"UP"'* ]]; then
    break
  fi
  sleep 2
done
[[ "$body" == *'"status":"UP"'* ]] || fail "HTTPS 헬스가 UP이 아니다: $body"
[[ "$body" == *'"db":{"status":"UP"'* ]] || fail "DB 헬스가 UP이 아니다: $body"

cfg="$("${dc[@]}" config --format json)"
for svc in app postgres; do
  [ "$(jq -r --arg s "$svc" '.services[$s].ports // [] | length' <<<"$cfg")" = "0" ] || fail "$svc가 호스트 포트를 공개한다"
done

uid="$("${dc[@]}" exec -T app id -u | tr -d '\r')"
[ "$uid" != "0" ] || fail "app이 root로 실행된다"

echo "통과: stack-smoke"
