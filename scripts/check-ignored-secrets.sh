#!/usr/bin/env bash
# 비밀값 표본 경로가 .gitignore에 의해 무시되는지 검사한다.
# 무시되지 않는 경로를 한 줄씩 출력하고, 하나라도 있으면 고치는 방법을 stderr에 적고 exit 1.
set -euo pipefail

# 첫 인자로 저장소 경로를 받는다. 없으면 현재 저장소의 최상위 경로를 쓴다.
if [ "$#" -ge 1 ]; then
  cd "$1"
else
  cd "$(git rev-parse --show-toplevel)"
fi

samples=(
  ".env"
  "deploy/.env"
  "server/.env.prod"
  "prod.env"
  "server/jwt.pem"
  "app/private.key"
  "app/release.jks"
  "keystore.properties"
  "AuthKey_X.p8"
  "x.p12"
  "x.mobileprovision"
  "google-services.json"
  "GoogleService-Info.plist"
  "app/iosApp/Configuration/Config.local.xcconfig"
  "planning/"
)

missing=0
for path in "${samples[@]}"; do
  if ! git check-ignore -q --no-index -- "$path"; then
    echo "$path"
    missing=1
  fi
done

if [ "$missing" -ne 0 ]; then
  cat >&2 <<'GUIDE'

위 경로가 .gitignore에 무시되지 않는다. 비밀값 파일이 커밋될 수 있다.
고치는 방법: .gitignore에 해당 패턴(예: .env, *.pem, *.jks)을 다시 넣는다. 표본 목록과 보관 위치는 CONTRIBUTING.md 비밀값 관리 절에 있다.
GUIDE
fi

exit "$missing"
