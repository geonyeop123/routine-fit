#!/usr/bin/env bash
# web/의 정적 페이지(*.html, *.css)를 <out_dir>로 복사하고, html의 {{LEGAL_*}} 자리표시자를 같은 이름의 환경 변수 값으로 채운다.
# 운영자 이름·연락처·시행일·호스팅 업체는 공개 저장소에 두지 않고 배포 때 환경 변수로만 받는다.
# 소스 폴더는 WEB_SRC가 있으면 그것, 없으면 이 스크립트가 있는 폴더다.
# exit 0: 성공, 1: 값 누락·형식 오류·모르는 자리표시자, 2: 인자 개수 오류
set -euo pipefail

usage() {
  echo "사용법: bash web/build.sh <out_dir>" >&2
  echo "필수 환경 변수: ${required[*]}" >&2
}

required=(LEGAL_OPERATOR_NAME LEGAL_CONTACT_EMAIL LEGAL_EFFECTIVE_DATE LEGAL_HOSTING_PROVIDER)
where_to_set="고치는 방법: GitHub 저장소 Settings > Environments > github-pages 의 환경 변수(Variables)에 값을 넣는다(web/README.md 참고). 로컬에서는 LEGAL_CONTACT_EMAIL=... 처럼 환경 변수로 넘겨 실행한다."

if [ "$#" -ne 1 ]; then
  usage
  exit 2
fi
out="$1"
src="${WEB_SRC:-$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)}"

missing=()
for v in "${required[@]}"; do
  [ -n "${!v:-}" ] || missing+=("$v")
done
if [ "${#missing[@]}" -gt 0 ]; then
  {
    echo "필수 환경 변수가 비어 있다: ${missing[*]}"
    echo "$where_to_set"
  } >&2
  exit 1
fi

if [[ ! "$LEGAL_EFFECTIVE_DATE" =~ ^[0-9]{4}-[0-9]{2}-[0-9]{2}$ ]]; then
  {
    echo "LEGAL_EFFECTIVE_DATE 형식 오류: $LEGAL_EFFECTIVE_DATE"
    echo "고치는 방법: YYYY-MM-DD 형식으로 넣는다(예: 2000-01-01). $where_to_set"
  } >&2
  exit 1
fi

shopt -s nullglob
html=("$src"/*.html)
css=("$src"/*.css)
if [ "${#html[@]}" -eq 0 ]; then
  {
    echo "소스 폴더에 html이 없다: $src"
    echo "고치는 방법: WEB_SRC를 페이지가 있는 폴더로 지정하거나, 지우고 web/에서 빌드한다."
  } >&2
  exit 1
fi

# 필수 목록에 없는 자리표시자는 채울 값이 없으므로 복사 전에 막는다.
unknown=()
while IFS= read -r name; do
  [ -n "$name" ] || continue
  known=false
  for v in "${required[@]}"; do
    [ "$name" = "$v" ] && known=true
  done
  "$known" || unknown+=("$name")
done < <(grep -ohE '\{\{LEGAL_[A-Z_]+\}\}' "${html[@]}" | tr -d '{}' | sort -u || true)
if [ "${#unknown[@]}" -gt 0 ]; then
  {
    echo "모르는 자리표시자: ${unknown[*]}"
    echo "고치는 방법: 오타라면 html을 고친다(허용 목록: ${required[*]}). 새 값이 필요하면 web/build.sh의 required와 web/README.md, github-pages 환경 변수에 함께 추가한다."
  } >&2
  exit 1
fi

mkdir -p "$out"
cp "${html[@]}" "${css[@]}" "$out"/

# 값은 HTML 이스케이프해 넣는다. bash의 ${var//...}는 bash 5.2 patsub_replacement 때문에 &를 망가뜨리므로 perl로 %ENV에서 읽는다.
for f in "${html[@]}"; do
  perl -i -pe '
    BEGIN {
      sub esc { my $s = shift; $s =~ s/&/&amp;/g; $s =~ s/</&lt;/g; $s =~ s/>/&gt;/g; $s =~ s/"/&quot;/g; return $s }
    }
    s/\{\{(LEGAL_[A-Z_]+)\}\}/esc($ENV{$1})/ge;
  ' "$out/$(basename "$f")"
done

if left="$(grep -rnF '{{' "$out")"; then
  {
    echo "치환 뒤에도 {{ 가 남았다:"
    printf '%s\n' "$left"
    echo "고치는 방법: 자리표시자는 {{LEGAL_대문자_이름}} 형식만 쓴다. 그 밖의 {{ 는 html에서 지운다."
  } >&2
  exit 1
fi
