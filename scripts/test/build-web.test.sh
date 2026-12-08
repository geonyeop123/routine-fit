#!/usr/bin/env bash
# web/build.sh가 자리표시자를 환경 변수 값으로 채우는지, 빠진 값·틀린 값·모르는 자리표시자를 막는지 검증한다.
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
script="$root/web/build.sh"

tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT

fail=0
bad() {
  echo "$1"
  fail=1
}

# 표본 값은 실제 정보가 아니다. 날짜도 일정이 아닌 형식 표본이다.
valid_env() {
  export LEGAL_OPERATOR_NAME='A&B <x>"'
  export LEGAL_CONTACT_EMAIL='contact@example.com'
  export LEGAL_EFFECTIVE_DATE='2000-01-01'
  export LEGAL_HOSTING_PROVIDER='Example Host'
}

# 표본 소스: 자리표시자 네 개가 든 a.html, b.css, 복사되면 안 되는 build.sh·README.md·하위 폴더.
src="$tmp/src"
mkdir -p "$src/sub"
cat > "$src/a.html" <<'EOF'
<p>{{LEGAL_OPERATOR_NAME}} / {{LEGAL_CONTACT_EMAIL}} / {{LEGAL_EFFECTIVE_DATE}} / {{LEGAL_HOSTING_PROVIDER}}</p>
EOF
echo 'body { color: black; }' > "$src/b.css"
echo 'echo decoy' > "$src/build.sh"
echo '# decoy' > "$src/README.md"
echo '<p>sub</p>' > "$src/sub/c.html"

# 정상: 네 값이 모두 있으면 html·css만 복사하고 값을 HTML 이스케이프해 넣는다.
out="$tmp/out-ok"
rc=0
err="$(valid_env; WEB_SRC="$src" bash "$script" "$out" 2>&1 >/dev/null)" || rc=$?
if [ "$rc" -ne 0 ]; then
  bad "정상: exit 0이어야 하는데 $rc, stderr: $err"
else
  [ -f "$out/a.html" ] || bad "정상: a.html이 복사되지 않음"
  [ -f "$out/b.css" ] || bad "정상: b.css가 복사되지 않음"
  [ ! -e "$out/build.sh" ] || bad "정상: build.sh가 복사됨(html·css만 복사해야 함)"
  [ ! -e "$out/README.md" ] || bad "정상: README.md가 복사됨(html·css만 복사해야 함)"
  [ ! -e "$out/sub" ] || bad "정상: 하위 폴더가 복사됨(html·css만 복사해야 함)"
  if [ -f "$out/a.html" ]; then
    grep -qF 'A&amp;B &lt;x&gt;&quot;' "$out/a.html" || bad "정상: 운영자 이름이 이스케이프되지 않음: $(cat "$out/a.html")"
    grep -qF 'contact@example.com' "$out/a.html" || bad "정상: 연락처가 채워지지 않음: $(cat "$out/a.html")"
    grep -qF '2000-01-01' "$out/a.html" || bad "정상: 시행일이 채워지지 않음: $(cat "$out/a.html")"
    grep -qF 'Example Host' "$out/a.html" || bad "정상: 호스팅 업체가 채워지지 않음: $(cat "$out/a.html")"
  fi
  if grep -rsqF '{{' "$out"; then
    bad "정상: 결과물에 {{ 가 남음: $(grep -rnF '{{' "$out")"
  fi
fi

# 필수 값이 하나라도 비면 exit 1, stderr에 그 이름이 나온다.
for var in LEGAL_OPERATOR_NAME LEGAL_CONTACT_EMAIL LEGAL_EFFECTIVE_DATE LEGAL_HOSTING_PROVIDER; do
  rc=0
  err="$(valid_env; export "$var="; WEB_SRC="$src" bash "$script" "$tmp/out-$var" 2>&1 >/dev/null)" || rc=$?
  [ "$rc" -eq 1 ] || bad "$var 비움: exit 1이어야 하는데 $rc"
  printf '%s\n' "$err" | grep -qF "$var" || bad "$var 비움: stderr에 $var 이 없음: $err"
done

# 필수 값이 없으면(unset) 빠진 이름을 모두 알려 준다.
rc=0
err="$(unset LEGAL_OPERATOR_NAME LEGAL_CONTACT_EMAIL LEGAL_EFFECTIVE_DATE LEGAL_HOSTING_PROVIDER
  WEB_SRC="$src" bash "$script" "$tmp/out-unset" 2>&1 >/dev/null)" || rc=$?
[ "$rc" -eq 1 ] || bad "모두 없음: exit 1이어야 하는데 $rc"
for var in LEGAL_OPERATOR_NAME LEGAL_CONTACT_EMAIL LEGAL_EFFECTIVE_DATE LEGAL_HOSTING_PROVIDER; do
  printf '%s\n' "$err" | grep -qF "$var" || bad "모두 없음: stderr에 $var 이 없음: $err"
done
printf '%s\n' "$err" | grep -qF "github-pages" || bad "모두 없음: stderr에 설정할 곳(github-pages 환경)이 없음: $err"

# 시행일 형식이 YYYY-MM-DD가 아니면 exit 1.
rc=0
err="$(valid_env; export LEGAL_EFFECTIVE_DATE='2000/1/1'; WEB_SRC="$src" bash "$script" "$tmp/out-date" 2>&1 >/dev/null)" || rc=$?
[ "$rc" -eq 1 ] || bad "시행일 형식 틀림: exit 1이어야 하는데 $rc"
printf '%s\n' "$err" | grep -qF "LEGAL_EFFECTIVE_DATE" || bad "시행일 형식 틀림: stderr에 LEGAL_EFFECTIVE_DATE가 없음: $err"

# 필수 목록에 없는 자리표시자는 exit 1, stderr에 그 이름이 나온다.
unknown="$tmp/src-unknown"
mkdir -p "$unknown"
echo '<p>{{LEGAL_UNKNOWN}}</p>' > "$unknown/x.html"
rc=0
err="$(valid_env; WEB_SRC="$unknown" bash "$script" "$tmp/out-unknown" 2>&1 >/dev/null)" || rc=$?
[ "$rc" -eq 1 ] || bad "모르는 자리표시자: exit 1이어야 하는데 $rc"
printf '%s\n' "$err" | grep -qF "LEGAL_UNKNOWN" || bad "모르는 자리표시자: stderr에 LEGAL_UNKNOWN이 없음: $err"

# 치환 뒤에도 {{ 가 남으면(LEGAL_ 형식이 아닌 자리표시자) exit 1.
leftover="$tmp/src-leftover"
mkdir -p "$leftover"
echo '<p>{{ other }}</p>' > "$leftover/y.html"
rc=0
err="$(valid_env; WEB_SRC="$leftover" bash "$script" "$tmp/out-leftover" 2>&1 >/dev/null)" || rc=$?
[ "$rc" -eq 1 ] || bad "남은 {{: exit 1이어야 하는데 $rc"

# 인자 개수가 틀리면 exit 2.
rc=0
(valid_env; bash "$script" >/dev/null 2>&1) || rc=$?
[ "$rc" -eq 2 ] || bad "인자 없음: exit 2여야 하는데 $rc"
rc=0
(valid_env; bash "$script" "$tmp/a" "$tmp/b" >/dev/null 2>&1) || rc=$?
[ "$rc" -eq 2 ] || bad "인자 2개: exit 2여야 하는데 $rc"

# 실제 web/ 페이지가 있으면 유효한 값으로 빌드되고 {{ 가 남지 않아야 한다.
if compgen -G "$root/web/*.html" >/dev/null; then
  out="$tmp/out-real"
  rc=0
  err="$(valid_env; unset WEB_SRC; bash "$script" "$out" 2>&1 >/dev/null)" || rc=$?
  if [ "$rc" -ne 0 ]; then
    bad "실제 web/: exit 0이어야 하는데 $rc, stderr: $err"
  elif ! compgen -G "$out/*.html" >/dev/null; then
    bad "실제 web/: 결과물에 html이 없음"
  elif grep -rqF '{{' "$out"; then
    bad "실제 web/: 결과물에 {{ 가 남음: $(grep -rnF '{{' "$out")"
  fi
fi

exit "$fail"
