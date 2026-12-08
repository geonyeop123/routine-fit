# 에이전트 지침

루틴핏 저장소에서 일하는 에이전트를 위한 지침이다. 자세한 규칙은 `CONTRIBUTING.md`와 `docs/05-architecture.md`에 있다.

## 검사

작업을 끝내기 전에 세 명령이 통과해야 한다.

```bash
./server/gradlew -p server lint
./app/gradlew -p app lint
bash scripts/test/run-all.sh
```

앱 `lint`는 Android Lint(AGP 기본 lint 태스크)도 함께 돌린다.

## 판정 경계

- 판정(스트릭 최종값, 놓친 날, 간소화 제안, 황금티켓, 추천)은 서버가 한다.
- 앱은 `@Realtime(reason, confirmedBy)`의 이유 세 가지(`WIDGET`, `NOTIFICATION`, `CHECK_FEEDBACK`)가 있는 값만 계산한다. 앱 규칙은 `com.routinefit.rule`에만 둔다.
- 현재 시각은 인자로 받는다. `Clock.System`은 `com.routinefit.root`에서만, 서버는 `config` 밖에서 시스템 시간을 쓰지 않는다(`Clock` 주입).
- `app/architecture/realtime-rules.txt`는 `@Realtime` 목록과 같아야 한다.

## 서버 계층

`web → application → domain ← persistence`. 저장소 인터페이스는 `domain`에 둔다. `domain`은 Spring·JDBC·Jackson·JPA에 의존하지 않는다. 다른 기능은 `application`으로만 부른다. 필드 주입과 stdout·stderr 출력은 쓰지 않는다.

## 이 저장소는 공개다

- 일정(날짜), 사업·수익 정보, 회사·개인 정보를 쓰지 않는다.
- 비공개 문서는 이름으로만 가리키고 링크하지 않는다.
- 작업별 설계·계획 같은 기록 문서를 이 저장소에 만들지 않는다. PR 본문에 쓴다.
- 호스트 업체, 서버 주소·계정, 운영비 같은 서버 운영 정보를 쓰지 않는다. 기획 저장소의 호스팅 문서(비공개)에 둔다. 코드에 필요한 것(이미지 아키텍처, 배포 절차, secret 이름)만 쓴다.

## 규칙 바꾸기

- 규칙은 문서로 먼저 더해도 된다. 검사를 만들기 어렵다고 규칙을 미루거나 PR 본문·메모에만 두지 않는다.
- 이미 검사가 있는 규칙을 바꿀 때는 검사 코드도 같은 PR에서 고친다.
- 규칙을 바꾸는 PR 본문에 왜 바꾸는지 적는다. 검사를 끄거나 억제해서 규칙을 피하지 않는다.
- 자세한 기준은 `CONTRIBUTING.md` 코드 규칙 절에 있다.
