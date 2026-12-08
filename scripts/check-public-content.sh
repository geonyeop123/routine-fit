#!/usr/bin/env bash
# 공개 저장소에 들어가면 안 되는 내용 중 기계로 판정되는 것을 검사한다.
#   1. 비공개 기획 저장소(routine-fit-planning)로 가는 링크
#   2. docs/work/ 아래의 작업 기록 파일
#   3. 공용 IPv4 주소(사설·루프백·링크 로컬 대역과 0.0.0.0은 허용)
# 위반을 "파일:줄: 이유"로 한 줄씩 출력하고, 하나라도 있으면 고치는 방법을 stderr에 적고 exit 1.
set -euo pipefail

# 첫 인자로 저장소 경로를 받는다. 없으면 현재 저장소의 최상위 경로를 쓴다.
if [ "$#" -ge 1 ]; then
  cd "$1"
else
  cd "$(git rev-parse --show-toplevel)"
fi

violations=0
report() {
  echo "$1"
  violations=1
}

# 1. 기획 저장소 링크
while IFS= read -r hit; do
  report "$hit: 비공개 기획 저장소 링크"
done < <(git grep -nIE 'github\.com/[^/[:space:]]+/routine-fit-planning' -- . 2>/dev/null | cut -d: -f1,2 || true)

# 2. 작업 기록 디렉터리
while IFS= read -r path; do
  report "$path: 작업 기록 파일(docs/work/)"
done < <(git ls-files -- 'docs/work/*')

# 3. 공용 IPv4 주소
is_private_ipv4() {
  local a b c d
  IFS=. read -r a b c d <<<"$1"
  for n in "$a" "$b" "$c" "$d"; do
    [ "$n" -le 255 ] || return 0 # 255를 넘는 수는 IP가 아니다(버전 번호 등). 걸지 않는다.
  done
  [ "$a" -eq 0 ] && return 0
  [ "$a" -eq 10 ] && return 0
  [ "$a" -eq 127 ] && return 0
  [ "$a" -eq 169 ] && [ "$b" -eq 254 ] && return 0
  [ "$a" -eq 172 ] && [ "$b" -ge 16 ] && [ "$b" -le 31 ] && return 0
  [ "$a" -eq 192 ] && [ "$b" -eq 168 ] && return 0
  [ "$a" -ge 224 ] && return 0 # 멀티캐스트·예약 대역
  return 1
}

while IFS= read -r hit; do
  loc="${hit%%:*}"
  rest="${hit#*:}"
  line="${rest%%:*}"
  ip="${rest#*:}"
  if ! is_private_ipv4 "$ip"; then
    report "$loc:$line: 공용 IP 주소 $ip"
  fi
done < <(git grep -nIoE '\b([0-9]{1,3}\.){3}[0-9]{1,3}\b' -- . 2>/dev/null || true)

if [ "$violations" -ne 0 ]; then
  cat >&2 <<'EOF'

고치는 방법 (CONTRIBUTING.md "5. 공개 저장소"):
- 기획 저장소 문서는 이름으로만 가리킨다. 예: "기획 저장소 #23", "호스팅 문서(비공개)". 링크를 지운다.
- 작업별 설계·계획·이해문서는 기획 저장소 work/{slug}/에 두고, 이 저장소에는 PR 본문에 왜·무엇·테스트만 쓴다.
- 서버 주소는 GitHub Actions secrets(DEPLOY_HOST)나 서버의 deploy/.env에 둔다. 문서·예시에는 example.com이나 사설 주소를 쓴다.
EOF
fi

exit "$violations"
