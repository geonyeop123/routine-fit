#!/usr/bin/env bash
# 작업을 끝내기 전에 돌리는 검사 묶음이다. CI의 server·app·scripts 작업과 같은 검사를 로컬에서 돌린다.
# 모든 단계를 돌린 뒤 결과를 요약하고, 하나라도 실패하면 exit 1.
# 배포 스크립트·스택 시험(deploy/test, Docker 필요)은 여기 넣지 않는다. CONTRIBUTING.md 코드 규칙 절을 본다.
set -uo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$root"

# 앱 빌드는 Android SDK 위치가 필요하다. 환경 변수와 app/local.properties가 모두 없으면 흔한 설치 경로를 찾는다.
if [ -z "${ANDROID_HOME:-}" ] && [ -z "${ANDROID_SDK_ROOT:-}" ] && ! grep -qs '^sdk.dir=' app/local.properties; then
  for candidate in "$HOME/Android/Sdk" "$HOME/Library/Android/sdk"; do
    if [ -d "$candidate" ]; then
      export ANDROID_HOME="$candidate"
      break
    fi
  done
fi

steps=(
  "서버 lint|./server/gradlew -p server lint"
  "앱 lint|./app/gradlew -p app lint"
  "스크립트 자체 테스트|bash scripts/test/run-all.sh"
  "비밀값 무시 규칙|bash scripts/check-ignored-secrets.sh"
  "공개 저장소 내용|bash scripts/check-public-content.sh"
)

failed=()
for step in "${steps[@]}"; do
  name="${step%%|*}"
  cmd="${step#*|}"
  echo "== $name: $cmd"
  if ! bash -c "$cmd"; then
    failed+=("$name")
  fi
done

echo
if [ "${#failed[@]}" -eq 0 ]; then
  echo "모든 검사 통과"
  exit 0
fi

echo "실패한 검사: ${failed[*]}"
if [ -z "${ANDROID_HOME:-}${ANDROID_SDK_ROOT:-}" ] && ! grep -qs '^sdk.dir=' app/local.properties; then
  echo "앱 lint가 SDK를 못 찾았다면 ANDROID_HOME을 지정하거나 app/local.properties에 sdk.dir을 적는다."
fi
exit 1
