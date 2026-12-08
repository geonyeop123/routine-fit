#!/usr/bin/env bash
# web/의 약관 페이지에 빠지면 안 되는 절과 페이지 사이 링크가 있는지 검사한다.
# 방침의 절 목록은 개인정보보호법 30조 기재 사항과 Google Play의 계정 삭제 안내에서 뽑았다.
# 실제 web/을 검사한 뒤, 절 하나를 지운 복사본이 실패하는지도 확인한다(검사기가 살아 있는지).
set -euo pipefail

web="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)/web"

privacy_ids=(purpose items retention destruction provision outsourcing transfer rights delete security auto children officer remedy changes)
terms_ids=(mbti)

# check_pages <폴더>: 빠진 것을 한 줄씩 출력하고, 하나라도 있으면 1을 돌려준다.
check_pages() {
  local dir="$1" missing=0 id page target
  for page in index.html privacy.html terms.html; do
    if [ ! -f "$dir/$page" ]; then
      echo "$page 파일이 없다"
      missing=1
    fi
  done
  [ "$missing" -eq 0 ] || return 1

  for id in "${privacy_ids[@]}"; do
    if ! grep -q "id=\"$id\"" "$dir/privacy.html"; then
      echo "privacy.html에 id=\"$id\" 절이 없다"
      missing=1
    fi
  done
  for id in "${terms_ids[@]}"; do
    if ! grep -q "id=\"$id\"" "$dir/terms.html"; then
      echo "terms.html에 id=\"$id\" 절이 없다"
      missing=1
    fi
  done

  for page in index.html privacy.html terms.html; do
    for target in index.html privacy.html terms.html; do
      [ "$page" = "$target" ] && continue
      if ! grep -q "href=\"$target" "$dir/$page"; then
        echo "$page에서 $target로 가는 링크가 없다"
        missing=1
      fi
    done
  done
  return "$missing"
}

fail=0

if ! out="$(check_pages "$web")"; then
  printf '%s\n' "$out"
  echo "고치는 방법: web/의 페이지에 위 절(id)과 링크를 되살린다. 절을 일부러 없앴다면 이 시험의 목록을 같은 PR에서 고치고 이유를 PR 본문에 적는다."
  fail=1
fi

# 검사기 자체 확인: delete 절을 지운 복사본은 실패해야 한다.
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
cp "$web"/*.html "$tmp"/ 2>/dev/null || true
if [ -f "$tmp/privacy.html" ]; then
  # macOS(BSD) sed에서도 돌도록 -i 대신 다른 파일로 쓴 뒤 옮긴다.
  sed 's/id="delete"/id="removed"/' "$tmp/privacy.html" > "$tmp/privacy.edited"
  mv "$tmp/privacy.edited" "$tmp/privacy.html"
  if check_pages "$tmp" >/dev/null; then
    echo "id=\"delete\"를 지운 복사본을 통과시켰다. 검사기가 절을 보지 않는다"
    fail=1
  fi
fi

exit "$fail"
