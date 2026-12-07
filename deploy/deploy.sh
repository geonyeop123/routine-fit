#!/usr/bin/env bash
# 서버에서 app 이미지를 교체 배포한다. 사용법: deploy.sh <이미지 ref>
# GHCR_USER가 있으면 표준 입력의 토큰으로 ghcr.io에 로그인했다가 끝나면 로그아웃한다.
set -euo pipefail

image="${1:-}"
if [ -z "$image" ]; then
  echo "사용법: deploy.sh <이미지 ref>" >&2
  exit 1
fi

cd "$(dirname "${BASH_SOURCE[0]}")"
if [ ! -f .env ]; then
  echo ".env가 없다. .env.example을 복사해 채운다." >&2
  exit 1
fi

prev_image="$(sed -n 's/^SERVER_IMAGE=//p' .env | tail -n 1)"

tmp_env="$(mktemp)"
trap 'rm -f "$tmp_env"' EXIT
if [ -n "${GHCR_USER:-}" ]; then
  docker login ghcr.io -u "$GHCR_USER" --password-stdin
  trap 'rc=$?; docker logout ghcr.io >/dev/null 2>&1 || true; rm -f "$tmp_env"; exit $rc' EXIT
fi

# 셸 환경이 .env보다 우선하므로 .env를 고치기 전에 새 이미지를 받는다. 실패하면 .env는 그대로다.
SERVER_IMAGE="$image" docker compose pull app

# 이미 돌고 있는 backup이 있으면 교체 직전에 백업을 한 번 뜬다. 실패하면 배포하지 않는다.
if [ -n "$(docker compose ps --status running -q backup)" ]; then
  docker compose exec -T backup backup.sh
fi

# SERVER_IMAGE 줄만 바꾼다. 같은 파일에 덮어써서 권한과 inode를 유지한다.
found=0
while IFS= read -r line || [ -n "$line" ]; do
  case "$line" in
    SERVER_IMAGE=*) printf '%s\n' "SERVER_IMAGE=$image"; found=1 ;;
    *) printf '%s\n' "$line" ;;
  esac
done < .env > "$tmp_env"
if [ "$found" = 0 ]; then
  printf '%s\n' "SERVER_IMAGE=$image" >> "$tmp_env"
fi
cat "$tmp_env" > .env

docker compose up -d --build --remove-orphans --wait --wait-timeout "${DEPLOY_WAIT_TIMEOUT:-180}"

# Caddyfile 변경을 반영한다.
docker compose exec -T caddy caddy reload --config /etc/caddy/Caddyfile

# 같은 저장소의 오래된 이미지를 지운다. 새 이미지와 직전 이미지는 남겨 롤백에 쓴다. 정리 실패는 무시한다.
repo="${image%:*}"
while IFS= read -r old; do
  [ -n "$old" ] || continue
  [ "$old" = "$image" ] && continue
  [ "$old" = "$prev_image" ] && continue
  docker image rm "$old" >/dev/null 2>&1 || true
done < <(docker image ls --format '{{.Repository}}:{{.Tag}}' "$repo" 2>/dev/null || true)
docker image prune -f >/dev/null 2>&1 || true
