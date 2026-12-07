#!/bin/sh
# DB를 덤프해 BACKUP_REMOTE로 올리고 보관 기간이 지난 덤프를 지운다.
set -eu

name="routinefit-$(date +%Y%m%dT%H%M%S).dump"
file="/tmp/$name"
trap 'rm -f "$file"' EXIT

pg_dump -Fc -f "$file"
rclone copyto "$file" "$BACKUP_REMOTE/$name"
rclone delete --min-age "${BACKUP_RETENTION:-14d}" --include 'routinefit-*.dump' "$BACKUP_REMOTE"
echo "백업 완료: $name"
