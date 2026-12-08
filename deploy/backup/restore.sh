#!/bin/sh
# 사용법: restore.sh <파일명|latest>. BACKUP_REMOTE의 덤프를 DB에 복원한다.
set -eu

if [ "$#" -ne 1 ]; then
  echo "사용법: restore.sh <파일명|latest>" >&2
  exit 1
fi

name="$1"
if [ "$name" = "latest" ]; then
  name="$(rclone lsf --include 'routinefit-*.dump' "$BACKUP_REMOTE" | sort | tail -n 1)"
  if [ -z "$name" ]; then
    echo "복원할 백업이 없다: $BACKUP_REMOTE" >&2
    exit 1
  fi
fi

file="/tmp/$name"
trap 'rm -f "$file"' EXIT

rclone copyto "$BACKUP_REMOTE/$name" "$file"
# DB를 지우고 다시 만든다. 연결된 세션이 있으면 DROP DATABASE가 거부되니 app을 먼저 멈춘다.
pg_restore --clean --if-exists --create --exit-on-error --no-owner -d postgres "$file"
echo "복원 완료: $name"
