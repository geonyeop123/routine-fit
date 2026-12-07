#!/usr/bin/env bash
# deploy.sh의 .env 갱신, GHCR 로그인·로그아웃 순서, 배포 전 백업, Caddy reload, 이미지 정리, 실패 전파를 docker stub으로 검증한다.
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
unset GHCR_USER

fail() { echo "실패: $1"; exit 1; }

mkdir "$tmp/bin" "$tmp/deploy"
cp "$root/deploy/deploy.sh" "$tmp/deploy/deploy.sh"
chmod +x "$tmp/deploy/deploy.sh"
log="$tmp/docker.log"

cat > "$tmp/bin/docker" <<'STUB'
#!/usr/bin/env bash
echo "docker $*" >> "$STUB_LOG"
if [ "$1" = "login" ]; then echo "stdin=$(cat)" >> "$STUB_LOG"; fi
if [ "$1" = "compose" ]; then
  case "${2:-}" in
    up) [ "${STUB_FAIL_UP:-}" = "1" ] && exit 1 ;;
    pull) [ "${STUB_FAIL_PULL:-}" = "1" ] && exit 1 ;;
    ps) [ "${STUB_BACKUP_RUNNING:-}" = "1" ] && echo "abc123" ;;
    exec)
      case "$*" in
        *backup.sh*) [ "${STUB_FAIL_BACKUP:-}" = "1" ] && exit 1 ;;
        *caddy*) [ "${STUB_FAIL_RELOAD:-}" = "1" ] && exit 1 ;;
      esac ;;
  esac
fi
if [ "$1" = "image" ] && [ "${2:-}" = "ls" ] && [ -n "${STUB_IMAGES:-}" ]; then printf '%b\n' "$STUB_IMAGES"; fi
exit 0
STUB
chmod +x "$tmp/bin/docker"

# run <stdin 문자열> <인자...> — 환경변수는 호출 쪽에서 지정한다
run() {
  local input="$1"; shift
  (cd "$tmp" && printf '%s' "$input" | PATH="$tmp/bin:$PATH" STUB_LOG="$log" "$tmp/deploy/deploy.sh" "$@")
}
reset_env() {
  : > "$log"
  printf '%s\n' 'DOMAIN=example.test' 'SERVER_IMAGE=old:1' 'POSTGRES_PASSWORD=a=b"c$d' 'JAVA_TOOL_OPTIONS=-XX:X=1' > "$tmp/deploy/.env"
  chmod 600 "$tmp/deploy/.env"
}
perm() { stat -c '%a' "$1" 2>/dev/null || stat -f '%Lp' "$1"; }
inode() { ls -i "$1" | cut -d' ' -f1; }

# (1) 성공: SERVER_IMAGE만 바뀌고 권한·inode 유지, GHCR_USER가 없으면 login·logout 없음
reset_env
inode_before="$(inode "$tmp/deploy/.env")"
run "" ghcr.io/o/r:sha-1 >/dev/null 2>&1 || fail "성공 경로가 non-zero"
expected="$(printf '%s\n' 'DOMAIN=example.test' 'SERVER_IMAGE=ghcr.io/o/r:sha-1' 'POSTGRES_PASSWORD=a=b"c$d' 'JAVA_TOOL_OPTIONS=-XX:X=1')"
[ "$(cat "$tmp/deploy/.env")" = "$expected" ] || fail "SERVER_IMAGE 줄만 바뀌어야 한다"
[ "$(perm "$tmp/deploy/.env")" = "600" ] || fail ".env 권한이 600이어야 한다"
[ "$(inode "$tmp/deploy/.env")" = "$inode_before" ] || fail ".env inode가 바뀌었다"
if grep -qE 'login|logout' "$log"; then fail "GHCR_USER가 없으면 login·logout을 부르지 않아야 한다"; fi
grep -q 'compose pull app' "$log" || fail "compose pull app 호출이 없다"

# SERVER_IMAGE가 없으면 추가
printf '%s\n' 'DOMAIN=example.test' > "$tmp/deploy/.env"
run "" ghcr.io/o/r:sha-2 >/dev/null 2>&1 || fail "SERVER_IMAGE 없는 .env에서 실패"
grep -qx 'SERVER_IMAGE=ghcr.io/o/r:sha-2' "$tmp/deploy/.env" || fail "SERVER_IMAGE 줄이 추가되어야 한다"

# (2) GHCR_USER + stdin 토큰: login(토큰) → pull → up → logout
reset_env
GHCR_USER=bot run "tok-123" ghcr.io/o/r:sha-3 >/dev/null 2>&1 || fail "로그인 경로가 non-zero"
want="$(printf '%s\n' 'docker login ghcr.io -u bot --password-stdin' 'stdin=tok-123' 'docker compose pull app' \
  'docker compose ps --status running -q backup' \
  'docker compose up -d --build --remove-orphans --wait --wait-timeout 180' \
  'docker compose exec -T caddy caddy reload --config /etc/caddy/Caddyfile' \
  "docker image ls --format {{.Repository}}:{{.Tag}} ghcr.io/o/r" 'docker image prune -f' 'docker logout ghcr.io')"
[ "$(cat "$log")" = "$want" ] || fail "호출 순서가 다르다: $(cat "$log")"

# (3) up 실패: non-zero이고 logout은 호출
reset_env
if GHCR_USER=bot STUB_FAIL_UP=1 run "tok" ghcr.io/o/r:sha-4 >/dev/null 2>&1; then fail "up 실패가 전파되어야 한다"; fi
grep -q 'docker logout ghcr.io' "$log" || fail "up이 실패해도 logout을 불러야 한다"

# (3-1) 배포 전 백업: 실행 중이면 pull 뒤 up 전에 backup.sh, 미실행이면 건너뜀
reset_env
STUB_BACKUP_RUNNING=1 run "" ghcr.io/o/r:sha-6 >/dev/null 2>&1 || fail "백업 실행 중 경로가 non-zero"
pull_line="$(grep -n 'compose pull app' "$log" | cut -d: -f1)"
bak_line="$(grep -n 'exec -T backup backup.sh' "$log" | cut -d: -f1)"
up_line="$(grep -n 'compose up' "$log" | cut -d: -f1)"
[ -n "$bak_line" ] || fail "backup이 실행 중이면 backup.sh를 불러야 한다"
[ "$pull_line" -lt "$bak_line" ] && [ "$bak_line" -lt "$up_line" ] || fail "순서는 pull → backup.sh → up이어야 한다"
reset_env
run "" ghcr.io/o/r:sha-6 >/dev/null 2>&1 || fail "백업 미실행 경로가 non-zero"
if grep -q 'backup.sh' "$log"; then fail "backup이 없으면 backup.sh를 부르지 않아야 한다"; fi

# 백업 실패: 배포 중단, up 없음, .env 불변
reset_env
before="$(cat "$tmp/deploy/.env")"
if STUB_BACKUP_RUNNING=1 STUB_FAIL_BACKUP=1 run "" ghcr.io/o/r:sha-7 >/dev/null 2>&1; then fail "백업 실패는 배포를 멈춰야 한다"; fi
if grep -q 'compose up' "$log"; then fail "백업이 실패하면 up을 부르지 않아야 한다"; fi
[ "$(cat "$tmp/deploy/.env")" = "$before" ] || fail "백업 실패 시 .env가 바뀌면 안 된다"

# (3-2) pull 실패: non-zero, .env 불변, up 없음
reset_env
before="$(cat "$tmp/deploy/.env")"
if STUB_FAIL_PULL=1 run "" ghcr.io/o/r:sha-8 >/dev/null 2>&1; then fail "pull 실패가 전파되어야 한다"; fi
[ "$(cat "$tmp/deploy/.env")" = "$before" ] || fail "pull 실패 시 .env가 바뀌면 안 된다"
if grep -q 'compose up' "$log"; then fail "pull이 실패하면 up을 부르지 않아야 한다"; fi

# (3-3) Caddy reload 실패는 전파된다
reset_env
if STUB_FAIL_RELOAD=1 run "" ghcr.io/o/r:sha-9 >/dev/null 2>&1; then fail "caddy reload 실패가 전파되어야 한다"; fi

# (3-4) 이미지 정리: 새 이미지·직전 이미지는 남기고 나머지만 지운다
reset_env
printf '%s\n' 'SERVER_IMAGE=ghcr.io/o/r:sha-prev' > "$tmp/deploy/.env"
STUB_IMAGES='ghcr.io/o/r:sha-new\nghcr.io/o/r:sha-prev\nghcr.io/o/r:sha-old1\nghcr.io/o/r:sha-old2' \
  run "" ghcr.io/o/r:sha-new >/dev/null 2>&1 || fail "정리 경로가 non-zero"
grep -qx 'docker image rm ghcr.io/o/r:sha-old1' "$log" || fail "오래된 이미지 old1을 지워야 한다"
grep -qx 'docker image rm ghcr.io/o/r:sha-old2' "$log" || fail "오래된 이미지 old2를 지워야 한다"
if grep -qE 'image rm ghcr.io/o/r:sha-(new|prev)$' "$log"; then fail "새 이미지·직전 이미지는 지우면 안 된다"; fi
grep -qx 'docker image prune -f' "$log" || fail "image prune을 불러야 한다"
# up이 실패하면 정리하지 않는다
reset_env
STUB_FAIL_UP=1 STUB_IMAGES='x:1' run "" ghcr.io/o/r:sha-10 >/dev/null 2>&1 || true
if grep -q 'image' "$log"; then fail "up이 실패하면 이미지를 정리하지 않아야 한다"; fi

# (4) .env 없음
rm -f "$tmp/deploy/.env"
: > "$log"
if run "" ghcr.io/o/r:sha-5 >/dev/null 2>&1; then fail ".env가 없으면 non-zero여야 한다"; fi
[ ! -s "$log" ] || fail ".env가 없으면 docker를 부르지 않아야 한다"

# (5) 빈 이미지 인자
reset_env
if run "" "" >/dev/null 2>&1; then fail "빈 이미지는 거부해야 한다"; fi
if run "" >/dev/null 2>&1; then fail "인자 없음은 거부해야 한다"; fi

echo "deploy-script 테스트 통과"
