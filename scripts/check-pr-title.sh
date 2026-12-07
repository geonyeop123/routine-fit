#!/usr/bin/env bash
# PR 제목이 "{type}: {제목}" 규칙을 따르는지 검사한다.
# exit 0: 통과, 1: 규칙 위반, 2: 인자 개수 오류
set -euo pipefail

if [ "$#" -ne 1 ]; then
  echo "사용법: bash scripts/check-pr-title.sh \"<PR 제목>\"" >&2
  exit 2
fi

if [[ "$1" =~ ^(feat|fix|refactor|test|docs|chore|ci):\ [^()]+$ ]]; then
  exit 0
fi

{
  echo "PR 제목 규칙 위반: $1"
  echo "규칙: {type}: {한글 제목} (type: feat|fix|refactor|test|docs|chore|ci, 괄호 사용 불가)"
  echo "예시: feat: 기록 화면"
  echo "예시: chore: 0.1.0 출시"
} >&2
exit 1
