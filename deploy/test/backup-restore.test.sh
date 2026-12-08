#!/usr/bin/env bash
# 백업 컨테이너의 백업·복원·보관 기간·스케줄을 실제 Postgres로 검증한다.
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
tmp="$(mktemp -d)"
project="rf-backup-$$"
dc=(docker compose -p "$project" --env-file "$tmp/.env" -f "$root/deploy/compose.yaml" -f "$tmp/override.yaml")

cleanup() {
  "${dc[@]}" exec -T backup sh -c 'rm -rf /backups/*' >/dev/null 2>&1 || true
  "${dc[@]}" down -v --remove-orphans >/dev/null 2>&1 || true
  rm -rf "$tmp"
}
trap cleanup EXIT

fail() { echo "실패: $1"; "${dc[@]}" logs --tail 100 >&2 || true; exit 1; }

mkdir "$tmp/backups"
cat > "$tmp/.env" <<ENV
DOMAIN=localhost
SERVER_IMAGE=routinefit-server:unused
POSTGRES_PASSWORD=test-password
JWT_SECRET=0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef
BACKUP_REMOTE=/backups
ENV
cat > "$tmp/override.yaml" <<YAML
services:
  backup:
    volumes:
      - $tmp/backups:/backups
YAML

"${dc[@]}" up -d --build --wait postgres backup >/dev/null 2>&1 || fail "postgres·backup 기동 실패"

psql_q() { "${dc[@]}" exec -T postgres psql -U routinefit -d routinefit -tAc "$1"; }
count_dumps() { "${dc[@]}" exec -T backup sh -c 'ls /backups | grep -c "^routinefit-.*\.dump$" || true'; }

# 백업
psql_q "create table t(id int); insert into t values (1),(2),(3)" >/dev/null
"${dc[@]}" exec -T backup /usr/local/bin/backup.sh >/dev/null 2>&1 || fail "backup.sh 실패"
[ "$(count_dumps)" = "1" ] || fail "/backups에 dump가 1개여야 한다"

# 복원
psql_q "delete from t" >/dev/null
psql_q "create table t_after_backup(id int)" >/dev/null
[ "$(psql_q 'select count(*) from t')" = "0" ] || fail "행 삭제 준비 실패"
"${dc[@]}" exec -T backup /usr/local/bin/restore.sh latest >/dev/null 2>&1 || fail "restore.sh 실패"
[ "$(psql_q 'select count(*) from t')" = "3" ] || fail "복원 뒤 행이 3개여야 한다"
[ "$(psql_q "select to_regclass('t_after_backup') is null")" = "t" ] || fail "백업 뒤 만든 테이블이 복원 뒤에도 남아 있다"

# 보관 기간: 15일 지난 파일만 지운다
old="$(date -d '15 days ago' '+%Y-%m-%d %H:%M:%S')"
recent="$(date -d '1 day ago' '+%Y-%m-%d %H:%M:%S')"
"${dc[@]}" exec -T backup sh -c "
  touch /backups/routinefit-old.dump && touch -d '$old' /backups/routinefit-old.dump
  touch /backups/routinefit-recent.dump && touch -d '$recent' /backups/routinefit-recent.dump"
sleep 1
"${dc[@]}" exec -T backup /usr/local/bin/backup.sh >/dev/null 2>&1 || fail "보관 검증용 backup.sh 실패"
if "${dc[@]}" exec -T backup test -e /backups/routinefit-old.dump; then fail "15일 지난 파일이 남아 있다"; fi
"${dc[@]}" exec -T backup test -e /backups/routinefit-recent.dump || fail "1일 지난 파일이 지워졌다"

# 스케줄
"${dc[@]}" exec -T backup cat /etc/crontabs/root | grep -q '^30 4 \* \* \*' || fail "crontab에 30 4 * * * 가 없다"
[ "$("${dc[@]}" exec -T backup date +%Z | tr -d '\r')" = "KST" ] || fail "백업 컨테이너 시간대가 KST가 아니다"

echo "통과: backup-restore"
