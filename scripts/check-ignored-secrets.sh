#!/usr/bin/env bash
# 비밀값 표본 경로가 .gitignore에 의해 무시되는지 검사한다.
# 무시되지 않는 경로를 한 줄씩 출력하고, 하나라도 있으면 exit 1.
set -euo pipefail

cd "$(git rev-parse --show-toplevel)"

samples=(
  ".env"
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

exit "$missing"
