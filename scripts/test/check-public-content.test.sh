#!/usr/bin/env bash
# check-public-content.sh가 위반 표본을 잡아내는지, 허용 표본은 통과시키는지, 실제 저장소는 통과하는지 검증한다.
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
script="$root/scripts/check-public-content.sh"

tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT

fail() {
  echo "$1"
  exit 1
}

new_repo() {
  rm -rf "$tmp/repo"
  git init -q "$tmp/repo"
}

commit_all() {
  git -C "$tmp/repo" add -A
}

# 위반 표본은 실행할 때 조립한다. 이 파일 글자에 위반이 남으면 실제 저장소 검사에 걸리기 때문이다.
# 공용 IP 표본은 문서 예시용 대역(RFC 5737 TEST-NET-3)을 쓴다.
sample_ip="203.0.113.$((7))"
planning_url="https://github.com/someone/routine-fit-""planning/blob/dev/docs/03.md"

# 위반 표본: 세 종류를 모두 넣는다.
new_repo
mkdir -p "$tmp/repo/docs/work/issue-1"
echo "[계획]($planning_url)" > "$tmp/repo/README.md"
echo "# 계획" > "$tmp/repo/docs/work/issue-1/plan.md"
printf 'host: %s\n' "$sample_ip" > "$tmp/repo/deploy.yaml"
commit_all

rc=0
out="$(bash "$script" "$tmp/repo" 2>/dev/null)" || rc=$?
[ "$rc" -eq 1 ] || fail "위반 표본: exit 1이어야 하는데 $rc"
printf '%s\n' "$out" | grep -qxF "README.md:1: 비공개 기획 저장소 링크" || fail "기획 저장소 링크를 못 잡음: $out"
printf '%s\n' "$out" | grep -qxF "docs/work/issue-1/plan.md: 작업 기록 파일(docs/work/)" || fail "docs/work를 못 잡음: $out"
printf '%s\n' "$out" | grep -qxF "deploy.yaml:1: 공용 IP 주소 $sample_ip" || fail "공용 IP를 못 잡음: $out"

guide="$(bash "$script" "$tmp/repo" 2>&1 >/dev/null || true)"
printf '%s\n' "$guide" | grep -qF "고치는 방법" || fail "stderr에 고치는 방법이 없음: $guide"

# 허용 표본: 사설·루프백·링크 로컬 주소, 0.0.0.0, 255를 넘는 버전 같은 수, 이름으로만 가리킨 기획 저장소.
new_repo
cat > "$tmp/repo/README.md" <<'EOF'
에뮬레이터는 http://10.0.2.2:8080, 로컬은 127.0.0.1, 사설망 192.168.0.1 172.16.0.5 169.254.1.1.
보안 목록 소스는 0.0.0.0/0이다. 버전 1.2.300.4는 IP가 아니다.
일정은 기획 저장소 #23과 호스팅 문서(비공개)를 본다.
EOF
commit_all

rc=0
out="$(bash "$script" "$tmp/repo" 2>&1)" || rc=$?
[ "$rc" -eq 0 ] || fail "허용 표본: exit 0이어야 하는데 $rc, 출력: $out"

# 커밋되지 않은(추적하지 않는) 파일은 보지 않는다.
new_repo
echo "$sample_ip" > "$tmp/repo/notes.txt"
rc=0
bash "$script" "$tmp/repo" >/dev/null 2>&1 || rc=$?
[ "$rc" -eq 0 ] || fail "추적하지 않는 파일: exit 0이어야 하는데 $rc"

# 실제 저장소
rc=0
out="$(bash "$script" "$root" 2>&1)" || rc=$?
[ "$rc" -eq 0 ] || fail "실제 저장소: exit 0이어야 하는데 $rc, 출력: $out"
