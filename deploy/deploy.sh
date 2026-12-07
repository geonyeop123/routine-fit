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

# SERVER_IMAGE 줄만 바꾼다. 같은 파일에 덮어써서 권한과 inode를 유지한다.
tmp_env="$(mktemp)"
trap 'rm -f "$tmp_env"' EXIT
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

if [ -n "${GHCR_USER:-}" ]; then
  docker login ghcr.io -u "$GHCR_USER" --password-stdin
  trap 'rc=$?; docker logout ghcr.io >/dev/null 2>&1 || true; rm -f "$tmp_env"; exit $rc' EXIT
fi

docker compose pull app
docker compose up -d --build --remove-orphans --wait --wait-timeout "${DEPLOY_WAIT_TIMEOUT:-180}"
