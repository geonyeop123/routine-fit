# web

개인정보처리방침과 이용약관 정적 페이지다. 두 스토어에 등록할 공개 URL로 쓴다. GitHub Pages로 배포한다.

| 파일 | 내용 |
| --- | --- |
| `index.html` | 첫 페이지. 방침·약관·계정 삭제 방법 링크 |
| `privacy.html` | 개인정보처리방침. `#delete`는 계정과 데이터 삭제 안내(Google Play 계정 삭제 URL로 쓴다) |
| `terms.html` | 이용약관. MBTI 비제휴 고지 포함 |
| `style.css` | 공통 스타일 |
| `build.sh` | 자리표시자를 채워 배포 폴더를 만든다 |

## 자리표시자

운영자 이름·연락처·시행일·호스팅 업체는 공개 저장소에 쓰지 않는다. html에는 `{{LEGAL_*}}`만 두고, 배포 때 `build.sh`가 같은 이름의 환경 변수로 채운다. 값이 비었거나 형식이 틀리면 빌드가 실패한다.

| 변수 | 들어가는 곳 | 예 |
| --- | --- | --- |
| `LEGAL_OPERATOR_NAME` | 운영자, 개인정보 보호책임자 이름 | `홍길동` |
| `LEGAL_CONTACT_EMAIL` | 문의·삭제 요청 이메일 | `contact@example.com` |
| `LEGAL_EFFECTIVE_DATE` | 방침·약관 시행일(`YYYY-MM-DD`) | `2000-01-01` |
| `LEGAL_HOSTING_PROVIDER` | 방침의 처리 위탁 표에서 서버를 맡은 곳. 서버 위치도 함께 적는다 | `OO 클라우드(서버 위치: 대한민국)` |

서버가 국외에 있으면 위탁 표의 이름만으로는 부족하다. 개인정보 보호법 28조의8에 따라 `privacy.html` 7절(국외 이전)에 그 업체의 이전 국가·시기·방법·연락처를 더하고 배포한다.

로컬에서 확인할 때:

```bash
LEGAL_OPERATOR_NAME=홍길동 LEGAL_CONTACT_EMAIL=contact@example.com \
LEGAL_EFFECTIVE_DATE=2000-01-01 LEGAL_HOSTING_PROVIDER='OO 클라우드' \
bash web/build.sh /tmp/site
```

## 배포

`.github/workflows/web.yml`이 `main`에 `web/`이 바뀌어 들어오면 배포한다. 수동 실행(`workflow_dispatch`)도 된다.

처음 한 번 사람이 설정한다.

1. Settings > Pages > Build and deployment > Source를 **GitHub Actions**로 둔다. 이때 `github-pages` 환경이 생긴다.
2. Settings > Environments > `github-pages` > Deployment branches and tags에 `main`을 허용한다. 기본값은 기본 브랜치(`dev`)만 허용한다.
3. 같은 환경의 Environment variables에 위 네 변수를 넣는다.
4. Actions > web > Run workflow에서 브랜치 `main`을 골라 실행한다. 끝나면 워크플로 요약에 페이지 주소가 나온다.

방침의 시행일이나 내용을 바꾸면 `LEGAL_EFFECTIVE_DATE`를 새 시행일로 바꾼 뒤 배포한다.

## 방침을 고쳐야 할 때

앱·서버가 수집하거나 저장하는 항목(이벤트, 테이블 열, 외부 서비스)을 바꾸면 같은 PR에서 `privacy.html`을 고친다(`CONTRIBUTING.md` 5장).
