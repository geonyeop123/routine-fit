# 서버 배포 운영 가이드

루틴핏 서버를 한 대의 호스트에 Docker Compose로 올리고 운영하는 방법이다. 설계 배경은 `docs/05-architecture.md` 9장에 있다.

## 구성

- `compose.yaml`: `caddy`(HTTPS 종단, 80·443), `app`(Spring Boot, 외부에 열지 않음), `postgres`(외부에 열지 않음), `backup`(DB 백업·복원).
- `Caddyfile`: `$DOMAIN`에 자동 인증서를 받아 `app:8080`으로 넘긴다.
- `.env.example`: 서버 `.env`의 템플릿이다. 실제 `.env`는 git이 무시한다.
- `deploy.sh`: `.env`의 `SERVER_IMAGE`를 바꾸고 이미지를 받아 `docker compose up --wait`로 교체한다.
- `check-health.sh`: 공개 주소 헬스 체크를 재시도한다. 최상위 `status`가 `UP`이어야 통과한다.
- `backup/`: 백업 컨테이너 이미지(`backup.sh`, `restore.sh`, `crontab`).
- `test/`: 로컬·CI 시험 스크립트.

## 호스트 준비

한 번만 한다.

1. Docker Engine과 compose 플러그인을 설치한다.
2. 배포용 SSH 사용자를 만들고 `docker` 그룹에 넣는다.
3. 방화벽에서 80, 443(tcp), 443(udp)을 연다. 5432와 8080은 열지 않는다.
4. 도메인의 DNS A 레코드를 호스트 주소로 건다.
5. 서버의 `$DEPLOY_PATH`(기본 `routinefit`, 사용자 홈 기준)에 `.env`를 만든다. 저장소로는 `deploy/.env`에 해당한다. `.env.example`을 복사해 값을 채우고 권한을 600으로 둔다. `DOMAIN`, `POSTGRES_PASSWORD`, `BACKUP_REMOTE`, `RCLONE_CONFIG_R2_*`를 채운다. `SERVER_IMAGE`는 배포할 때마다 `deploy.sh`가 고쳐 쓴다.
6. Cloudflare R2에서 버킷과 API 토큰을 만든다. 토큰의 액세스 키·시크릿 키·엔드포인트를 `.env`의 `RCLONE_CONFIG_R2_*`에 넣고, `BACKUP_REMOTE`는 `r2:<버킷>/<경로>`로 쓴다. `rclone`이 S3 호환 설정을 환경 변수로 읽는다.
7. 로컬에서 `ssh-keyscan -p <포트> <호스트>`로 호스트 키를 얻어 둔다. `DEPLOY_KNOWN_HOSTS`에 넣는다.

GHCR 패키지가 비공개여도 서버에 토큰을 두지 않는다. 배포 때마다 워크플로의 토큰으로 `ghcr.io`에 로그인했다가 끝나면 로그아웃한다.

## GitHub 설정

저장소 Settings에서 `production` 환경을 만들고 아래 값을 넣는다. 하나라도 비면 배포 job이 시작 단계에서 실패한다(`DEPLOY_PATH`, `DEPLOY_SSH_PORT`는 비어 있으면 기본값을 쓴다).

| 이름 | 종류 | 내용 |
|---|---|---|
| `DEPLOY_HOST` | secret | 호스트 주소 |
| `DEPLOY_USER` | secret | SSH 사용자 |
| `DEPLOY_SSH_KEY` | secret | 배포 전용 SSH 개인 키 |
| `DEPLOY_KNOWN_HOSTS` | secret | `ssh-keyscan` 결과 |
| `DEPLOY_DOMAIN` | var | 서비스 도메인(헬스 체크 주소에 쓴다) |
| `DEPLOY_PATH` | var | 서버의 배포 폴더. 기본 `routinefit` |
| `DEPLOY_SSH_PORT` | var | SSH 포트. 기본 22 |

## 배포

- `main`에 머지되면 `.github/workflows/deploy.yml`이 자동으로 돈다.
- Actions 탭에서 수동 실행(`workflow_dispatch`)도 된다. 브랜치를 골라 돌릴 수 있어 급한 수정은 `dev`로 배포할 수 있다.
- 순서는 이미지 빌드(amd64·arm64)와 GHCR 푸시(`sha-<커밋>` 태그), `deploy/` 파일 동기화, 서버에서 `deploy.sh`, 공개 주소 헬스 체크다.
- `docker compose up --wait`나 헬스 체크(약 2분 재시도)가 실패하면 워크플로가 실패한다.
- 자동 롤백은 없다. 되돌릴 때는 이전 커밋으로 워크플로를 다시 돌린다. 서버에서 직접 하려면 `deploy.sh ghcr.io/<소유자>/routine-fit-server:sha-<이전 커밋>`을 실행한다(GHCR이 비공개면 먼저 로그인한다).

## 백업과 복구

- `backup` 컨테이너의 crond가 매일 04:30(Asia/Seoul)에 `pg_dump -Fc`로 덤프를 만들어 `rclone`으로 `BACKUP_REMOTE`에 올린다. 14일(`BACKUP_RETENTION`)이 지난 덤프는 지운다.
- 지금 바로 백업하려면 서버의 배포 폴더에서 `docker compose exec backup backup.sh`를 실행한다.
- 복구는 `docker compose exec backup restore.sh <파일명|latest>`다. 기존 객체를 지우고 덤프로 덮어쓰므로 복구 전에 `app`을 멈춘다(`docker compose stop app`). 끝나면 `docker compose start app`.
- 백업·복원 왕복은 CI(`deploy/test/backup-restore.test.sh`)에서 시험한다. 호스트를 준비한 뒤 실제 서버에서 복구 연습을 한 번 하고, 이후 정기적으로 한다. 이 연습은 사람이 한다.

## 로컬 시험

Docker가 필요하다.

```bash
bash deploy/test/deploy-script.test.sh   # deploy.sh
bash deploy/test/check-health.test.sh    # check-health.sh (jq 필요)
bash deploy/test/backup-restore.test.sh  # 백업·복원 왕복
bash deploy/test/stack-smoke.test.sh     # 서버 이미지를 빌드해 전체 스택 기동
```

CI의 `deploy` job이 같은 스크립트를 돌린다.
