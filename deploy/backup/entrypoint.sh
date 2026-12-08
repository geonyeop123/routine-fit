#!/bin/sh
# busybox crond는 컨테이너 환경을 작업에 넘기지 않아 환경을 파일로 남긴 뒤 crond를 띄운다.
set -eu
export -p > /etc/backup.env
exec crond -f -l 2
