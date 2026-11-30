# 개발 인프라

개발용 Compose · 검사 환경 · 이미지 · CI 의 구성과, 그 구성이 지키는 불변식이다. 실행 명령은 [CONTRIBUTING.md §1](../../CONTRIBUTING.md#1-개발-환경)에 있다. 배포 구성을 띄우고 운영하는 일은 [operations/](../operations/README.md)에 있다.

## 구성 파일

| 파일 | 역할 | 정본인 것 |
|---|---|---|
| [compose.yaml](../../compose.yaml) | 개발용 의존 서비스(Compose 프로필 `dev`) | PostgreSQL 이미지(테스트 · 검사 이미지 · 배포 구성이 읽는다) |
| [.env.example](../../.env.example) | 개발용 Compose 가 읽는 값의 목록 | 바꿀 수 있는 호스트 포트 |
| [compose.check.yaml](../../compose.check.yaml) | 검사 정의(CI 와 로컬이 함께 쓴다) | 검사 서비스 목록 |
| [backend/Dockerfile](../../backend/Dockerfile) · [frontend/Dockerfile](../../frontend/Dockerfile) | 측별 이미지(검사 target 과 배포 target) | 빌드 환경(기반 이미지 · 버전 대조 · 의존성 설치) |
| [tools/docs-check/Dockerfile](../../tools/docs-check/Dockerfile) · [tools/Dockerfile](../../tools/Dockerfile) | 문서 검사 이미지 · 저장소 도구 이미지(검사 target · 군집 품질 도구 실행 target) | 검사 실행 환경(기반 이미지 · 검사 명령) |
| 각 Dockerfile 옆의 `Dockerfile.dockerignore` | 이미지에 들어가는 파일의 허용 목록 | 검사 · 빌드 입력 |
| [.github/workflows/ci.yml](../../.github/workflows/ci.yml) | CI | job · 계기 · 캐시 · 보고서 |
| [frontend/proxy/](../../frontend/proxy/) | 배포 proxy(Caddy) 설정 | 앱으로 넘기는 경로(`backend-paths.caddy`), 클라이언트 IP 의 신뢰 범위 · 앱으로 넘기는 헤더(`Caddyfile`) |
| [deploy/](../../deploy/) | 배포 구성과 스모크(띄우고 운영하는 방법은 [배포와 운영](../operations/deployment.md)) | 배포 서비스 정의 · 운영 값 목록 |

## 개발용 Compose

- 루트 `compose.yaml` 의 서비스는 PostgreSQL 이고, 모든 서비스가 프로필 `dev` 에 있다
- **(미구현)** 메일을 도입하면 발송 메일을 확인할 `mailpit` 이 더해진다([ADR-0012](../adr/0012-swappable-external-dependencies.md))
- 백엔드를 Spring profile `local` 로 실행하면 앱이 이 Compose 를 띄우고, 컨테이너에서 PostgreSQL 접속 정보를 읽는다([ADR-0018](../adr/0018-local-profile-compose-connection.md))
  - 이 연동은 이미지 이름으로 PostgreSQL 서비스를 알아본다. 이미지 이름이 `postgres` 가 아니므로 `postgres` 서비스에 서비스 연결 라벨(`org.springframework.boot.service-connection: postgres`)을 둔다
  - 이 연동이 켜져 있는 동안 DB 접속 환경 변수는 쓰이지 않는다
- `local` 의 나머지 값(명세 엔드포인트 열기 · 수집 연락처)은 `backend/src/main/resources/application-local.yaml` 에 있다
- `local` 은 Jev 키가 없으면 로컬 대체물(평가기 `FakeArticleEvaluator`)을 등록한다([evaluation Spec](../specs/evaluation.md#구현과-로컬-대체물), [platform Spec](../specs/platform.md#로컬-개발))
- `local` 은 역할 profile 이 아니므로 역할(`web` · `worker`)을 함께 켠다. `local` 만 켜면 역할 검사가 기동을 멈춘다([platform Spec](../specs/platform.md#역할))
- Compose 프로젝트 이름을 정하지 않으므로 checkout(작업 디렉터리) 이름이 프로젝트 이름이 된다. 그래서 checkout 마다 컨테이너 · 네트워크 · 개발 DB 볼륨이 따로 생긴다([ADR-0019](../adr/0019-dev-compose-per-checkout-and-test-image-source.md))
- 호스트 포트는 루프백에만 연다
- PostgreSQL 의 호스트 포트는 비워 두면 Docker 가 고르고, 앱은 공개된 포트를 읽어 접속한다

### PostgreSQL 이미지 정본

PostgreSQL 이미지는 `compose.yaml` 의 `postgres` 서비스 `image` 한 줄이 정한다([ADR-0019](../adr/0019-dev-compose-per-checkout-and-test-image-source.md)). 이미지는 pgvector 확장이 든 이미지(`pgvector/pgvector:pg{메이저}-{OS 계열}`)다([ADR-0027](../adr/0027-pgvector-for-vector-storage.md)). 같은 값을 세 곳이 읽는다.

- **테스트** — Gradle 이 그 파일의 경로를 시스템 속성으로 넘기고 테스트 입력으로 등록한다(`backend/build.gradle.kts`). 테스트 설정이 파일에서 이미지를 읽어 PostgreSQL 호환 이미지로 선언해 Testcontainers 에 넘긴다. 파일만 바뀌어도 테스트가 다시 돈다. 그 이미지로 띄우는 컨테이너와 데이터베이스의 구성은 [테스트 DB](#테스트-db)에 있다
- **백엔드 검사 이미지** — 검사 target 이 `compose.yaml` 을 이미지에 복사한다([아래 결선](#테스트가-저장소-파일을-읽는-결선))
- **배포 구성** — `deploy/compose.yaml` 의 `postgres` 가 `extends` 로 이 서비스를 물려받는다([ADR-0021](../adr/0021-separate-deploy-compose-with-single-app-service.md))

## 검사 환경

`compose.check.yaml` 이 검사 정의 하나이고, CI 와 로컬이 같은 정의를 부른다([ADR-0016](../adr/0016-containerized-checks.md) · [ADR-0035](../adr/0035-public-markdown-links-and-anchors-checked-by-separate-check-service.md)).

| 서비스 | 하는 일 |
|---|---|
| `backend` | 백엔드 검사 이미지(target `check`)에서 Gradle `build` 를 돌린다. 컴파일 · 전체 테스트 · 검사를 하고, 검사에 Javadoc 형식 검사가 든다 |
| `frontend` | 프론트엔드 검사 이미지(target `check`)에서 `build` · `lint` · `format:check` · `test` 를 모두 돌리고 하나라도 실패하면 실패 |
| `docs` | 문서 검사 이미지에서 저장소의 링크 검사를 돌린다 |
| `tools` | 저장소 도구 이미지(target `check`)에서 `tools/` 아래 도구마다 단위 테스트를 돌리고 하나라도 실패하면 실패 |
| `docker` | 백엔드 테스트의 Testcontainers 가 쓰는 Docker 엔진(DinD) |

- **소스는 이미지에 복사한다.** 작업 트리를 bind mount 하지 않는다
  - 빌드 컨텍스트는 저장소 루트이고, 각 Dockerfile 의 `Dockerfile.dockerignore` 가 이미지에 넣을 파일의 허용 목록이다
  - Dockerfile 하나가 검사 target 과 배포 target 을 함께 가지므로 허용 목록은 두 용도의 합집합이다([ADR-0022](../adr/0022-image-targets-per-side-dockerfile-without-run-in-runtime-stage.md))
- 허용 목록 안에서 저장소가 추적하지 않는 파일(`.gitignore` 의 대상)을 다시 빼는 줄은 `.gitignore` 를 손으로 옮긴 사본이다. 이 줄들은 CI 의 체크아웃과 같은 입력으로 검사하게 한다. `.gitignore` 를 바꾸면 이 줄들도 맞춘다
- **DinD** — Testcontainers 는 호스트 Docker 가 아니라 검사 정의 안의 엔진을 쓴다
  - 그래서 호스트 종류(rootful · rootless · Docker Desktop)와 무관하게 구성이 같다
  - 엔진은 privileged 로 돌고, 공개 포트 없이 검사 정의의 내부 네트워크에만 열린다
- 네 검사 이미지는 시간대 · 로캘을 같은 값으로 고정한다(각 Dockerfile 의 `ENV`)
- 도구 버전은 공식 이미지의 태그가 갖는다. JDK 태그는 Gradle toolchain 의(`backend/Dockerfile` 은 `backend/build.gradle.kts`, `tools/Dockerfile` 은 `tools/cluster-quality/build.gradle.kts`), Node 태그는 `frontend/.nvmrc` 의 사본이고, 어긋나면 이미지 빌드가 실패한다. pnpm 은 corepack 이 `frontend/package.json` 의 `packageManager` 를 읽어 받는다

### 테스트 DB

백엔드 테스트는 Testcontainers 로 띄운 PostgreSQL 에서 돈다. 컨테이너는 테스트 JVM 하나가 함께 쓰고, 스프링 컨텍스트마다 그 안에 빈 데이터베이스를 따로 갖는다([ADR-0122](../adr/0122-test-postgresql-container-shared-per-test-jvm-with-an-empty-database-per-context.md)).

- **컨테이너** — 테스트 JVM 에서 DB 를 쓰는 첫 컨텍스트가 뜰 때 한 번 띄우고, JVM 이 끝날 때 Testcontainers 가 치운다(`SharedPostgres`). 이미지는 [PostgreSQL 이미지 정본](#postgresql-이미지-정본)의 값이다
- **데이터베이스** — 컨텍스트가 만들어질 때마다 빈 데이터베이스를 새로 만들어 그 접속 정보를 컨텍스트에 준다(`TestcontainersConfiguration`). 컨텍스트는 그 데이터베이스에 마이그레이션을 처음부터 적용한다. 컨텍스트가 닫혀도 데이터베이스는 지우지 않는다
- **연결 수 한도** — 컨텍스트 캐시에 남은 컨텍스트마다 연결 풀이 하나씩 붙으므로 서버의 연결 수 한도를 올려 띄운다. 값은 스프링 컨텍스트 캐시의 기본 크기와 연결 풀의 기본 크기에서 계산한다(`SharedPostgres`). 캐시 크기나 풀 크기를 바꾸면 이 값도 맞춘다
- **한 서버를 함께 쓴다** — 서버 전체에 걸친 것(역할 · 서버 설정 · 다른 데이터베이스의 연결)을 만들거나 읽는 테스트는 자기 데이터베이스 · 자기 연결로 좁혀 읽는다
- 호스트에서 돌리는 테스트와 `bootTestRun` 도 같은 구성을 쓴다

### 테스트 JVM

백엔드 테스트는 Gradle 이 띄우는 테스트 JVM 하나에서 돈다. 설정은 `backend/build.gradle.kts` 의 시험 태스크에 있다.

- **힙 상한** — 2 GiB(`maxHeapSize`). Gradle 의 기본값은 512 MiB 다
  - 기준 — 상한은 잰 살아 있는 힙(강제 Full GC 뒤 크기) 최대의 두 배 이상이다. 근거와 잰 값은 [ADR-0349](../adr/0349-test-jvm-heap-cap-stays-at-least-twice-the-measured-live-heap.md)에 있다
  - 다시 재기 — 테스트 JVM 에 GC 로그와 20초마다 힙 검사를 일으키는 JFR(`jdk.ObjectCount`)을 붙여 컨테이너 검사로 전체 테스트를 돌린다. 장치는 저장소 파일을 바꾸지 않고 Gradle init 스크립트와 Compose 덧씌우기 파일로 붙인다
- **메모리가 모자라면 JVM 이 끝난다** — `-XX:+ExitOnOutOfMemoryError`. 어느 스레드에서 난 `OutOfMemoryError` 든 JVM 이 종료 코드 3 으로 끝나고 Gradle 이 시험 태스크를 실패시킨다. 결과 XML 은 그때까지 돈 시험 클래스만 남는다. 힙 덤프는 남기지 않는다([ADR-0350](../adr/0350-test-jvm-exits-on-out-of-memory-without-a-default-heap-dump.md))
- **컨텍스트 캐시** — 스프링 컨텍스트 캐시는 기본 크기(32)를 쓰고, 캐시에 남은 컨텍스트마다 힙을 든다. 서버의 연결 수 한도도 이 크기에서 계산한다([테스트 DB](#테스트-db))
- **웹이 아닌 시험 컨텍스트는 `GenericApplicationContext` 다** — 시험 클래스패스의 `META-INF/spring.factories` 가 등록한 `NonWebTestContextFactory` 가 웹이 아닌 종류(`@JdbcTest` · `@DataJdbcTest` · 시험이 직접 띄우는 웹이 아닌 앱)를 만들고, 웹 종류는 Spring Boot 의 공장이 만든다
  - 까닭 — [ADR-0351](../adr/0351-non-web-test-contexts-are-generic-application-contexts.md)에 있다
  - 지울 조건 — Spring Framework 의 `AnnotationConfigApplicationContext` 가 refresh 뒤 스캐너의 클래스 메타데이터를 놓게 되면 공장과 등록 줄을 지운다. Spring Framework 를 올릴 때 손으로 확인한다
  - `RANDOM_PORT` 시험의 서버 컨텍스트는 Spring Boot 의 서블릿 공장이 만들어 이 처분 밖이다
- **ArchUnit 분석 결과는 시험 클래스 수명 동안만 든다** — 시험이 ArchUnit 으로 읽은 클래스 집합(`JavaClasses`)은 static 필드에 두지 않는다. 인스턴스 필드에 두고 클래스당 인스턴스 하나(`@TestInstance(PER_CLASS)`)로 돌린다

### 테스트가 저장소 파일을 읽는 결선

백엔드 테스트는 저장소 파일 다섯을 읽는다.

- `compose.yaml` — PostgreSQL 이미지를 정한다
- `frontend/proxy/Caddyfile` — 배포 proxy 설정. 앱이 읽는 클라이언트 IP 헤더 · 신뢰 범위 결선을 대조한다
- `api/openapi.json` — 화면용 API 명세. 현재 코드의 명세와 비교한다([ADR-0020](../adr/0020-screen-api-contract-from-committed-openapi-spec.md))
- `docs/operations/sources.md` — 운영 안내서. 예시 프로필을 실제 검증기로 통과시킨다([소스 등록](../operations/sources.md#예시))
- `docs/operations/tag-sets.md` — 운영 안내서. 예시 원문을 기본 체계에 적용해 확인을 통과시킨다([태그 체계 바꾸기](../operations/tag-sets.md#예시))

파일마다 네 곳이 맞물린다.

1. `backend/build.gradle.kts` 가 파일 경로를 테스트에 시스템 속성으로 넘긴다
2. 같은 파일이 Gradle 테스트 태스크의 입력으로 등록되어, 파일이 바뀌면 테스트가 다시 돈다
3. 백엔드 검사 target 이 파일을 이미지에 복사한다(`backend/Dockerfile`)
4. 백엔드 허용 목록(`backend/Dockerfile.dockerignore`)이 파일을 빌드 컨텍스트에 넣는다

IDE 에서 테스트를 Gradle 에 맡기는 것은 1 때문이다([CONTRIBUTING.md §1](../../CONTRIBUTING.md#1-개발-환경)). 4 가 빠지면 복사할 파일이 빌드 컨텍스트에 없어 검사 이미지 빌드가 실패하고, 3 이 빠지면 이미지는 만들어지지만 그 안의 백엔드 검사가 파일이 없어 실패한다.

군집 품질 도구의 테스트는 저장소 파일 셋을 읽는다.

- `api/openapi.json` — 도구가 읽는 응답 필드와 대조한다
- `docs/operations/event-clustering-quality.md` · `docs/operations/storyline-quality.md` — 운영 안내. 도구의 라벨 기준 버전과 대조한다

도구의 Gradle 빌드(`tools/cluster-quality/build.gradle.kts`)가 파일 경로를 테스트에 시스템 속성으로 넘기고 테스트 입력으로 등록한다. 검사 이미지는 빌드 컨텍스트를 저장소 구조 그대로 복사한다. 그래서 맞물리는 곳은 그 빌드 파일과 저장소 도구 검사의 허용 목록(`tools/Dockerfile.dockerignore`) 둘이다. 허용 목록에서 빠지면 이미지는 만들어지지만 그 안의 테스트가 파일이 없어 실패한다.

빌드 자체도 저장소 파일 하나, 기본 로컬 임베딩 모델의 정보 `backend/embedding-model.properties` 를 읽는다.

- Gradle `fetchEmbeddingModel` 이 이 파일로 모델을 받아 생성 리소스(`build/generated/embedding-model/`)로 놓고, 시험과 `bootJar` 가 그 리소스를 쓴다
- 그래서 백엔드 허용 목록과 의존성 단계의 `COPY` 에 이 파일이 있어야 한다. 빠지면 검사 · 배포 이미지 빌드가 모두 실패한다
- 모델 파일은 Gradle 사용자 홈(`caches/yozmnews-embedding-model/`)에 해시로 캐시한다
- Gradle 의 시험 작업은 로컬 모델을 여는 시험을 위해 `ORT_DISABLE_TELEMETRY=1` 과 `--enable-native-access=ALL-UNNAMED` 를 넣는다

### 문서 링크 검사

`tools/docs-check` 는 공개 마크다운의 상대 링크와 앵커를 확인한다([ADR-0035](../adr/0035-public-markdown-links-and-anchors-checked-by-separate-check-service.md)).

- 검사기(`check_links.py`)는 표준 라이브러리만 쓰는 Python 이라 이미지에 설치 단계가 없다. 컨테이너는 저장소 검사만 돌리고, 검사기의 단위 테스트(`test_check_links.py`)는 [저장소 도구 검사](#저장소-도구-검사)가 돌린다
- 검사한 마크다운이 없거나 `docs/README.md` 가 대상에 없으면 실패한다 — 허용 목록이 문서를 빠뜨린 이미지가 링크 0개로 통과하지 않게 하는 하한이다
- 이미지에는 검사기 · 대상 문서 · 문서가 가리키는 문서 밖 경로만 들어간다(`tools/docs-check/Dockerfile.dockerignore`). 문서가 허용 목록에 없는 경로를 가리키면 "경로 없음"으로 실패한다. 경로를 더하는 절차는 [CONTRIBUTING.md §1](../../CONTRIBUTING.md#1-개발-환경), 검사가 읽는 링크 형식은 [docs/README.md §4](../README.md#4-작성-규칙)

### 저장소 도구 검사

`tools/` 아래 도구마다 단위 테스트를 돌린다([ADR-0100](../adr/0100-repository-tool-unit-tests-run-in-one-tools-check-service-and-docs-check-checks-links-only.md) · [ADR-0363](../adr/0363-repository-tool-check-image-carries-a-jdk-and-splits-tests-by-tool-kind-with-the-cluster-quality-run-target-in-the-same-dockerfile.md)).

- 컨테이너는 도구 디렉터리마다 테스트를 찾아 돌리고, 하나라도 실패하면(테스트가 없는 도구 포함) 실패한다. 새 도구는 `tools/` 에 디렉터리를 더하면 이 검사에 든다
- 도구 디렉터리의 종류로 명령을 가른다. Gradle 빌드(`build.gradle.kts`)가 있는 도구는 `check`(테스트 · Javadoc 형식)와 `installDist` 뒤 실행 스크립트의 `--help` 를 돌리고, 그 밖은 Python `unittest` 다
- 이미지는 `python:3-slim` 위에 JDK 를 공식 이미지에서 복사한다(패키지 설치 명령 없음). Gradle wrapper 는 백엔드 것(`backend/gradlew`)을 쓰고, Gradle 배포판과 의존성은 의존성 계층에서 미리 받는다 — 빌드 파일이 그대로면 그 계층을 다시 쓴다. Gradle 은 toolchain 을 내려받지 않는다
- 이미지에는 `tools/` 와 Gradle wrapper, 도구의 테스트가 읽는 저장소 파일만 들어간다(`tools/Dockerfile.dockerignore`, [위 결선](#테스트가-저장소-파일을-읽는-결선)). Java 도구의 빌드 산출물(`build/` · `.gradle/`)은 다시 뺀다. 실제 앱 · 실제 기사로 재는 측정은 검사에 없다
- 같은 Dockerfile 의 target `cluster-quality` 는 운영자가 돌리는 군집 품질 도구 이미지다(운영 안내 [사건 묶기 품질 재기](../operations/event-clustering-quality.md#준비)). 검사는 이 target 을 빌드하지 않고, 검사 target 의 `--help` 가 같은 설치 결과의 실행 경로를 확인한다
- 도구와 테스트
  - `tools/docs-check` — 문서 링크 검사기([문서 링크 검사](#문서-링크-검사)). 단위 테스트 `test_check_links.py`
  - `tools/cluster-quality` — 운영자가 사건 묶기 · 스토리라인 잇기를 라벨과 견주는 군집 품질 도구(Java, [사건 묶기 품질 재기](../operations/event-clustering-quality.md) · [흐름 품질 재기](../operations/storyline-quality.md) · [ADR-0095](../adr/0095-event-clustering-evaluated-by-an-operator-tool-comparing-admin-api-results-with-full-day-labels.md) · [ADR-0110](../adr/0110-storyline-evaluation-labels-system-events-of-a-fixed-dump-and-measures-overlapping-clusters-from-random-seed-events.md)). 테스트는 아래다
    - 가짜 운영자 API 서버로 도는 명령 테스트
    - 손 셈 리터럴로 스토리라인 지표 · 라벨 · 결과 파일과 덤프 인스턴스에서 내보낸 결과 파일 · 물은 쌍 파일을 검증하는 테스트(`storyline` 패키지)
    - CPython 의 난수 · 분위수 · 넷째 자리 반올림과 같은 값을 내는지 CPython 으로 뽑은 리터럴로 검증하는 테스트(`PythonRandomTest` · `NumbersTest`)
    - 도구가 읽는 응답 필드를 `api/openapi.json` 의 스키마와 대조하는 계약 테스트(`ContractTest`)
    - 두 도구 쪽(사건 묶기 · 스토리라인)의 라벨 기준 버전을 저마다의 운영 안내의 절 제목 "라벨 기준 N판"과 대조하는 테스트(`LabelRuleTest`)

## 이미지

- **측별 Dockerfile 하나** — `backend/Dockerfile` 은 target `check` · `app`, `frontend/Dockerfile` 은 target `check` · `proxy` 를 갖는다. 의존성 단계를 검사 target 과 배포 빌드가 함께 쓴다. 검사 전용 이미지는 문서 검사 `tools/docs-check/Dockerfile` 이고, 저장소 도구 `tools/Dockerfile` 은 target `check`(저장소 도구 검사) · `cluster-quality`(군집 품질 도구 실행)를 갖는다([ADR-0022](../adr/0022-image-targets-per-side-dockerfile-without-run-in-runtime-stage.md))
- **두 아키텍처** — 배포 이미지는 `linux/amd64` · `linux/arm64` 로 빌드한다([ADR-0006](../adr/0006-deployment-compose-cloudflare.md)). 빌드 단계는 빌더 플랫폼에서 돌고(jar · 정적 파일은 아키텍처와 무관하다), 실행 단계는 대상 플랫폼 이미지에 복사와 메타데이터만 둔다. 실행 단계에 명령(`RUN`)이 있으면 에뮬레이션이 없는 빌더에서 빌더와 다른 아키텍처의 빌드가 깨진다
- 두 아키텍처 빌드는 buildx bake 로 `deploy/` 에서 한다. bake 는 `extends` 대상과 빌드 컨텍스트를 작업 디렉터리 기준으로 읽는다([ADR-0021](../adr/0021-separate-deploy-compose-with-single-app-service.md))
  - 빌드 컨텍스트가 작업 디렉터리의 상위(저장소 루트)라, 파일 시스템 권한을 검사하는 buildx 는 `--allow=fs.read=..` 로 그 읽기를 허락해야 한다
  - 결과가 어디에 남는지는 빌더 드라이버에 따라 다르다. `docker` 드라이버에 containerd 이미지 저장소면 두 아키텍처 이미지가 로컬 이미지로 남고, `docker-container` 드라이버면 빌드 캐시에만 남는다
- **기본 로컬 임베딩 모델** — 백엔드 의존성 단계가 모델 정보의 정본 `backend/embedding-model.properties` 를 복사하고 Gradle `fetchEmbeddingModel` 로 고정 리비전의 모델 · 토크나이저를 받아 sha256 을 확인한다. 정보 파일이 그대로면 그 계층을 다시 쓴다([ADR-0091](../adr/0091-local-embedding-model-is-multilingual-e5-small-int8-fetched-at-build-into-the-image-with-onnx-telemetry-off.md))
  - 모델 파일은 jar 의 사용자 정의 계층 `embedding-model` 에 든다(`backend/build.gradle.kts` 의 `bootJar`). 계층 패턴은 jar 안 경로가 아니라 classpath 기준 경로(`embedding-model/**`)에 맞는다. build 단계가 계층을 푼 뒤 모델 파일이 그 계층에 있는지 확인하고, 없으면 빌드가 멈춘다
  - 실행 단계는 그 계층을 따로 복사한다 — 코드만 바뀌면 모델 계층(약 135 MB)은 그대로다. 앱은 풀린 파일을 읽고 기동 때 해시를 다시 확인한다
  - 실행 단계는 ONNX Runtime 의 사용 통계 전송을 끄는 `ENV ORT_DISABLE_TELEMETRY=1` 과, 네이티브 라이브러리를 올리는 JVM 인자 `--enable-native-access=ALL-UNNAMED`(`ENTRYPOINT`)를 갖는다. 변수가 없으면 앱이 로컬 모델을 열지 않는다. ONNX Runtime 의 네이티브는 실행 계정(root 아님)으로 `/tmp` 에 풀린다
- **실행 계정** — 우리가 만드는 배포 이미지(`app` · `proxy`)는 root 가 아닌 숫자 uid 로 돈다. 군집 품질 도구 이미지(`cluster-quality`)는 바인드 마운트한 표본 디렉터리에 파일을 쓰므로 기반 이미지의 root 로 돈다 — 숫자 uid 로 돌면 rootless Docker 에서 그 디렉터리에 쓰지 못한다. 계정을 만드는 명령 없이 `USER` 로 정한다(값은 각 Dockerfile). proxy 는 이 계정으로 돌 수 있게 관리 API 를 열지 않고 설정을 디스크에 저장하지 않는다(`frontend/proxy/Caddyfile`)

### 이미지 버전

- 모든 이미지는 메이저 태그로 받는다 — 검사 · 실행 기반 이미지(`FROM`)와 개발용 서비스 · DinD(`image:`). 변형이나 OS 계열을 붙인 태그(`-slim` · `-dind` · `-jdk`, `pg{메이저}-{OS 계열}` 형식)도 메이저 태그다([ADR-0038](../adr/0038-container-images-use-major-tags-and-revisit-pinning-at-publication.md))
- 다시 빌드하거나 받으면 그 메이저의 최신 패치가 들어온다. 그래서 CI 에서 검사한 이미지와 나중에 빌드한 이미지의 패치가 다를 수 있다
- JDK · Node 의 메이저는 버전 정본(Gradle toolchain · `frontend/.nvmrc`)과 함께 바꾼다. PostgreSQL 의 메이저를 바꾸면 배포 DB 를 먼저 옮겨야 한다([업데이트](../operations/deployment.md#업데이트))
- 메이저 태그가 게시되지 않는 이미지만 정확한 버전으로 두고, 그 줄에 사유를 적는다. 지금은 그런 이미지가 없다

## proxy 가 넘기는 경로

브라우저에는 단일 오리진으로 서비스한다 — proxy 가 SPA 정적 파일을 내려주고 백엔드 경로만 앱으로 넘긴다([ADR-0005](../adr/0005-frontend-react-spa.md)).

- 넘기는 경로의 정본은 `frontend/proxy/backend-paths.caddy` 한 줄이다. 배포 proxy(Caddy)는 이 파일을 `import` 하고, Vite 개발 서버는 `frontend/proxy/backendPaths.ts` 가 같은 파일을 읽어 proxy 항목을 만든다
- 두 쪽의 차이가 하나 있다 — Caddy 의 경로 일치는 대소문자를 구분하지 않고, Vite 쪽 정규식은 구분한다
- 넘기지 않는 경로는 SPA 가 답한다. 관리 · 명세 엔드포인트(`/actuator/**` · `/v3/api-docs`)도 넘기지 않는다
- 배포 proxy 는 넘길 때 클라이언트 IP 를 정해 `X-Real-IP` 에 덮어쓴다. 앱은 그 헤더만 읽는다([운영 설정 "공개"](../operations/configuration.md#공개) · [account Spec](../specs/account.md#요청-방어) account-R29)
  - 신뢰 범위(`YOZMNEWS_TRUSTED_PROXIES`, 기본 사설 대역)의 연결에서만 헤더(`YOZMNEWS_CLIENT_IP_HEADERS`, 기본 `X-Forwarded-For`)를 오른쪽부터 읽는다
  - 그 읽기는 `trusted_proxies_strict` 이고 Caddy v2.8 이상이 필요하다. 메이저 태그 `caddy:2` 가 충족한다
  - Vite 개발 서버는 이 헤더를 넣지 않아 개발 중 앱은 직접 주소(루프백)로 센다

## CI

`.github/workflows/ci.yml` 이 `main` 대상 PR 과 `main` push 에서 돈다. 같은 PR 에 새 push 가 오면 이전 실행을 취소하고, `main` push 끼리는 취소하지 않는다.

| job | 하는 일 |
|---|---|
| `backend` | 검사 정의의 `backend` · `docker` 로 백엔드 검사 |
| `frontend` | 검사 정의의 `frontend` |
| `docs` | 검사 정의의 `docs` |
| `tools` | 검사 정의의 `tools` |
| `deploy-amd64` · `deploy-arm64` | 같은 job 정의(`deploy`)를 아키텍처마다 그 아키텍처의 러너에서 돌린다. 하는 일은 표 아래 배포 검사 목록에 있다([ADR-0104](../adr/0104-arm64-run-checked-on-arm64-runners-with-a-symmetric-deploy-check-per-architecture.md)) |

배포 검사(`deploy-amd64` · `deploy-arm64`)는 아래를 차례로 한다.

1. 배포 이미지를 두 아키텍처로 빌드한다
2. 스모크 덧씌우기를 얹어 배포 구성을 자기 아키텍처로 띄우고 healthcheck 를 기다린다
3. `deploy/smoke.sh` 를 돌린다
4. 스크립트용 운영자 토큰을 넣어 `app` 을 다시 띄운다
5. K14 를 요구하는 표지와 함께 `deploy/smoke.sh` 를 한 번 더 돌린다

두 job 은 러너와 상대 아키텍처만 다르고, 한쪽의 실패가 다른 쪽을 취소하지 않는다.

- **필수 체크** — 여섯 체크(`backend` · `frontend` · `docs` · `tools` · `deploy-amd64` · `deploy-arm64`) 모두 `main` 의 필수 체크다. 필수 여부는 저장소 설정(branch protection)이 정한다
- **캐시** — 각 job 은 검사를 돌리기 전에 같은 정의로 이미지를 buildx bake 로 먼저 빌드해, GitHub Actions 캐시를 계층 캐시로 쓴다
  - 캐시 범위는 job 마다 따로다(`ci.yml`)
  - 캐시에 계층을 저장하는 것은 `main` 의 실행뿐이고 PR 의 실행은 캐시를 읽기만 한다. 그래서 이미지의 의존성 계층을 바꾼 PR 은 merge 될 때까지 실행마다 그 계층을 다시 만든다
- **실패 보고서** — `backend` 검사 단계가 실패했을 때만 검사 컨테이너에서 테스트 보고서(HTML · JUnit XML)를 꺼내 artifact 로 올린다
  - 이미지 빌드 실패처럼 보고서가 없는 실패에서는 꺼내지 않는다
  - 배포 검사가 실패하면 배포 구성의 로그를 출력한다
- **빌더 확인** — 배포 검사는 빌드 전에 빌더에 상대 아키텍처(`deploy-amd64` 는 arm64, `deploy-arm64` 는 amd64)의 에뮬레이션이 없음을 확인한다. 에뮬레이션이 있으면 실행 단계의 `RUN` 이 두 아키텍처 빌드에서 드러나지 않는다
- **스모크 덧씌우기** — `deploy/smoke/compose.yaml` 은 배포 구성에 얹는 덧씌우기다. 운영 인스턴스에는 얹지 않는다
  - 시험 피드 서버 `feeds` 와 고정 서브넷을 더한다. `feeds` 는 `deploy/smoke/feeds/` 의 합성 피드를 내는 정적 서버다
  - `app` 의 수집 허용 대역을 그 서브넷으로 둔다
  - Jev 주소를 닿지 않는 곳으로 둔다. CI 의 가짜 키를 Jev 로 보내지 않는다
  - LLM 키 암호화 키(KEK)로 스모크 전용 파일 `deploy/smoke/kek` 을 `app` 에 붙여 준다. 저장소에 든 일회성 값이고 비밀이 아니다. 배포 구성은 KEK 파일이 없으면 뜨지 않는다
  - 배포 검사는 기동 · `app` 재기동 · 로그 출력에 이 덧씌우기를 함께 주고, 스모크에도 `SMOKE_OVERLAY` 로 그 경로를 넘긴다
- **스모크 K14** — 시험 피드 서버가 떠 있고 운영자 토큰이 있으면, 스모크가 운영자 API 로 시험 소스(`deploy/smoke/smoke-profile.yaml`)를 등록 · 켜고 시험 기사 하나가 수집 · 표현까지 가기를 최대 5분 기다린다
  - 표현의 모델 버전이 `backend/embedding-model.properties` 의 `model-version` 과 같으면 통과다
  - 조건이 맞지 않으면 건너뛴다. `SMOKE_REQUIRE_K14=1` 이면 건너뛰지 않고 실패하고, CI 의 토큰 스모크가 이 표지를 준다
- 시간 제한 · 캐시 범위 이름 · 보고서 보관 기간 같은 값은 `ci.yml` 에 있다

## 불변식과 지키는 장치

지금 구성이 지키려는 불변식과 그것을 지키는 장치다. 장치 열의 "구조"는 사본을 두지 않아 어긋날 수 없게 만든 것이다. 새 구성을 더하는 변경은 그 불변식과 장치를 이 표에 더한다([docs/README.md §3](../README.md#3-갱신-트리거) "개발 인프라 변경").

| 불변식 | 지키는 장치 | 정의 위치 |
|---|---|---|
| 이미지의 JDK 메이저 = Gradle toolchain | 빌드 실패 — 이미지의 Gradle 이 JDK 를 내려받지 않아 다르면 실패 | `backend/Dockerfile` · `backend/build.gradle.kts` · `tools/Dockerfile` · `tools/cluster-quality/build.gradle.kts` |
| 이미지의 Node 메이저 = `frontend/.nvmrc` | 빌드 실패 — 의존성 단계의 버전 대조 | `frontend/Dockerfile` |
| 프론트엔드 의존성은 lockfile 그대로 설치한다 | 빌드 실패 — `--frozen-lockfile` | `frontend/Dockerfile` |
| 배포 target 의 실행 단계에 `RUN` 이 없다 | CI 단계 — `deploy-amd64` · `deploy-arm64` 의 두 아키텍처 빌드와 상대 아키텍처 에뮬레이션 확인 | `backend/Dockerfile` · `frontend/Dockerfile` · `ci.yml` |
| PostgreSQL 이미지는 `compose.yaml` 한 줄이 정하고 테스트가 그 값을 PostgreSQL 호환 이미지로 선언해 쓴다 | 구조 + 테스트 `DevComposeFileTests`(파일 · 서비스 · 이미지가 없거나 보간 · 시스템 속성 없음은 실패) | `compose.yaml` · `backend/build.gradle.kts` |
| 테스트의 스프링 컨텍스트마다 빈 데이터베이스를 따로 쓰고, 그 서버는 캐시에 남는 컨텍스트들의 연결 풀을 받는다 | 구조(컨텍스트의 접속 정보 빈이 데이터베이스를 새로 만든다) + 테스트 `SharedPostgresTests`(부를 때마다 같은 서버의 새 데이터베이스 · 새 데이터베이스는 비어 있고 서로 격리 · 서버의 연결 수 한도) | [테스트 DB](#테스트-db) |
| 테스트 JVM 은 메모리가 모자라면 끝나고 Gradle 이 시험 태스크를 실패시킨다 | 테스트 `TestJvmSettingsTests`(JVM 을 띄운 인자로 `ExitOnOutOfMemoryError` 가 켜졌다) | [테스트 JVM](#테스트-jvm) · `backend/build.gradle.kts` |
| 테스트 JVM 의 힙 상한이 잰 살아 있는 힙 최대의 두 배 이상이다 | 없음 — 다시 재는 것은 손으로 한다 | [테스트 JVM](#테스트-jvm) · `backend/build.gradle.kts` |
| 웹이 아닌 시험 컨텍스트는 `GenericApplicationContext` 다 | 테스트 `NonWebTestContextTests`(`@JdbcTest` 가 받은 컨텍스트의 종류 · 등록한 공장이 웹 종류에 답하지 않음) | [테스트 JVM](#테스트-jvm) · `backend/src/test/resources/META-INF/spring.factories` |
| 시험이 ArchUnit 분석 결과를 static 필드에 두지 않는다 | 테스트 `ImportedClassesLifetimeTests`. 부분 — 원시 타입이 `JavaClasses` 인 필드만 본다 | [테스트 JVM](#테스트-jvm) |
| 배포 구성의 PostgreSQL 이 같은 이미지를 쓴다 | 구조(`extends`) + 스모크 K9 | `deploy/compose.yaml` · `deploy/smoke.sh` |
| 배포 이미지가 두 아키텍처에서 기본 로컬 임베딩 모델로 추론하고, 표현의 모델 버전이 정보 파일과 같다 | 스모크 K14 — CI 의 두 배포 검사가 각 아키텍처의 러너에서 요구 표지와 함께 돈다. 부분 — 러너 CPU 에 없는 명령어 조합의 코어는 확인하지 않는다 | `deploy/smoke.sh` · `deploy/smoke/` · `backend/embedding-model.properties` |
| 운영 인스턴스에서 스모크를 돌려도 시험 소스를 등록하지 않는다 | 구조 — K14 는 시험 피드 서버(스모크 덧씌우기)가 떠 있을 때만 돈다 | `deploy/smoke.sh` |
| 배포 이미지가 저장소의 프리셋을 모두 적재한다 | 스모크 K12 — 앱의 적재 로그 줄의 수 = 저장소의 프리셋 파일 수(로그 문구는 [source-R12](../specs/source.md#수집-프로필)) | `backend/src/main/resources/source-presets/` · `deploy/smoke.sh` |
| 테스트가 읽는 저장소 파일이 검사 이미지에 있다 | 빌드 실패(허용 목록에 없으면 복사가 실패) · 검사 실패(복사하지 않으면 이미지 안에 파일이 없다). 저장소 도구 검사는 검사 실패만 — 빌드 컨텍스트를 통째로 복사한다 | [결선](#테스트가-저장소-파일을-읽는-결선) |
| 군집 품질 도구가 읽는 운영자 API 응답 필드가 커밋된 명세에 있고 필수다 | 테스트 `ContractTest`(도구의 필드 목록 `UsedFields.FIELDS` 를 명세의 스키마와 대조한다. 도구는 응답 필드를 이 목록을 거쳐서만 읽는다). 부분 — 요청의 경로 · 질의 이름 · 본문은 대조하지 않는다 | `tools/cluster-quality` 의 `UsedFields` · `api/openapi.json` |
| 사건 묶기 라벨 기준 버전 = 운영 안내의 라벨 기준 버전 | 테스트 `LabelRuleTest`(운영 안내의 절 제목 "라벨 기준 N판"은 한 번). 문면만 고치고 버전을 그대로 둔 것은 잡지 못한다 | `tools/cluster-quality` 의 `ArticleLabels.LABEL_RULE_VERSION` · [사건 묶기 품질 재기](../operations/event-clustering-quality.md) |
| 스토리라인 라벨 기준 버전 = 운영 안내의 라벨 기준 버전 | 테스트 `LabelRuleTest`(같은 정규식으로 읽고, 운영 안내의 절 제목 "라벨 기준 N판"은 한 번). 문면만 고치고 버전을 그대로 둔 것은 잡지 못한다 | `tools/cluster-quality` 의 `StorylineSample.LABEL_RULE_VERSION` · [흐름 품질 재기](../operations/storyline-quality.md) |
| 커밋된 화면용 API 명세 = 코드의 명세 | 테스트 `OpenApiSpecTests` | `api/openapi.json` · `backend/build.gradle.kts` |
| 운영 안내서의 예시 프로필이 지금의 검증기를 통과한다 | 테스트 `SourcesGuideExampleTests`(코드 블록은 `yaml` · `sh` 만, `yaml` 블록 1개 이상) | `docs/operations/sources.md` · `backend/build.gradle.kts` |
| 태그 체계 안내서의 예시 원문을 기본 체계에 적용하면 확인을 통과한다 | 테스트 `TagSetsGuideExampleTests`(코드 블록은 `yaml` · `sh` 만, 받은 원문의 같은 절을 `yaml` 블록으로 바꾸거나 끝에 더한 원문이 형식 검증과 기본 체계와의 대조를 통과하고 계보가 하나 이상) | `docs/operations/tag-sets.md` · `backend/build.gradle.kts` |
| main · 테스트 소스에 Javadoc 형식 오류(깨진 참조 · HTML · 태그)가 없다 | 빌드 실패(표 아래 Javadoc 목록) | `backend/build.gradle.kts` · `tools/cluster-quality/build.gradle.kts` |
| 넘기는 경로의 정본 하나를 Caddy · Vite 가 함께 읽는다 | 테스트 `backendPaths.test.ts` + 스모크 K5 · K6 · K10 | `frontend/proxy/` |
| 운영자 경로는 로그인하지 않은 요청에 열리지 않는다. 운영자 토큰을 설정했든 안 했든 세션 없는 요청은 401 `unauthenticated`, 틀린 운영자 토큰(Bearer)은 401 `admin-unauthorized` 다 | 스모크 K13 — CI 는 두 구성을 돌린다 | [운영 설정 — 운영자](../operations/configuration.md#운영자) |
| proxy 가 관리 · 명세 엔드포인트를 넘기지 않는다 | 스모크 K7 · K8 | `frontend/proxy/backend-paths.caddy` |
| proxy 가 덮어쓰는 클라이언트 IP 헤더 = 앱이 읽는 헤더, 신뢰 범위의 헤더는 오른쪽부터 읽는다 | 테스트 `ProxyClientAddressTests`(Caddyfile 원문 대조). 부분 — Caddy 가 그 설정을 어떻게 해석하는지는 재지 않는다 | `frontend/proxy/Caddyfile` · `ClientAddresses` |
| 배포 구성은 proxy 만 호스트에 공개하고 기본은 루프백이다 | 스모크 K2 | [공개](../operations/configuration.md#공개) |
| 배포 구성의 `app` 은 두 역할(`web` · `worker`)을 켠다 | 스모크 K11 | `deploy/compose.yaml` |
| 역할이 하나도 켜지지 않으면 기동하지 않는다 | 테스트 `ActiveRolesTests` · `RoleConfigurationTests` | [platform Spec](../specs/platform.md#역할) |
| DB 의 pgvector 확장이 없거나 최소 버전보다 낮으면 앱이 기동하지 않는다 | 테스트 `VectorExtensionTests` · `VectorExtensionConfigurationTests` · `JdbcDatabaseExtensionsTests` | [platform Spec](../specs/platform.md#db-확장) |
| `local` 의 Compose 연동이 PostgreSQL 서비스를 알아본다 | 없음 — 서비스 연결 라벨이 빠지면 `local` 기동이 DB 접속 정보 없이 실패한다 | `compose.yaml` |
| 로컬 대체물은 profile `local` 에서만 등록된다. 등록 조건은 표 아래 로컬 대체물 목록에 있다 | 테스트 `FakeArticleEvaluatorConfigurationTests` · `JevArticleEvaluatorConfigurationTests` · `FakeArticleEmbedderConfigurationTests` · `EmbeddingProviderWiringTests` · `LocalProviderClientsConfigurationTests` · `FakeDigestGeneratorConfigurationTests` · `FakeReportGeneratorConfigurationTests` · `FakeStorylineSummarizerTests` · `LocalHumanVerifierConfigurationTests` | [platform Spec](../specs/platform.md#로컬-개발) |
| LLM 공급자 클라이언트는 프로세스 환경 변수의 주소 · 키를 읽지 않고, SDK 의 요청 로그가 꺼져 있다 | 테스트 `OpenAiProviderClientTests` · `AnthropicProviderClientTests` · `OpenRouterProviderClientTests`(표 아래 공급자 클라이언트 미끼 목록) | `backend/build.gradle.kts` · [llm Spec](../specs/llm.md#공급자-클라이언트) |
| 생성 호출의 프롬프트가 Spring AI 채팅 모델의 경고 로그에 남지 않는다. 두 채팅 모델 클래스의 로그가 앱 설정에서 꺼져 있다 | 테스트 `ChatModelLogLevelTests` · `OpenAiGenerationTests` · `AnthropicGenerationTests`(표 아래 채팅 모델 로그 목록) | `backend/src/main/resources/application.yaml` · [llm Spec](../specs/llm.md#생성-호출) llm-R24 |
| 실제 공급자 확인 장치(`backend/src/liveCheck`)는 기본 빌드 · CI 에서 돌지 않고 컴파일만 된다 | 빌드 설정 — `check` 가 `liveCheckClasses` 에 기대고, 실행 태스크 `llmLiveCheck` 는 어느 태스크도 기대지 않는다 | `backend/build.gradle.kts` · [테스트 전략 §14](../qa/test-strategy.md#14-실제-외부-서비스-확인) |
| 작업 역할은 임베더 없이 뜨지 않고, 임베더는 작업 역할에서만 만든다 | 테스트 `EmbedderRequirementTests` · `EmbeddingProviderWiringTests` · `WorkerRoleTests` · `WebRoleTests` + 스모크 K1 · K11 | [ADR-0115](../adr/0115-embedding-api-in-both-roles-looks-up-the-embedder-on-call-and-a-worker-startup-check-requires-one.md) |
| 로컬 임베딩 모델 파일은 정보 파일의 고정 리비전 · sha256 과 같다 | 빌드 실패(`fetchEmbeddingModel` 의 해시 대조) + 기동 실패(앱의 해시 재확인) + 테스트 `EmbeddingModelTests` | `backend/embedding-model.properties` |
| 모델 파일은 이미지의 별도 계층에 든다 | 빌드 실패 — build 단계가 푼 계층에 모델 파일이 없으면 멈춘다 | `backend/build.gradle.kts` · `backend/Dockerfile` |
| ONNX Runtime 은 사용 통계 전송을 끄는 환경 변수 없이 열리지 않는다 | 테스트 `OnnxArticleEmbedderTests`(변수가 없거나 `1` 이 아니면 생성자가 거부) + 배포 이미지 · Gradle 시험 작업의 변수 | `OnnxArticleEmbedder` · `backend/Dockerfile` · `backend/build.gradle.kts` |
| 로컬 임베딩 모델이 독립 계산한 기준 벡터와 맞는다 | 테스트 `OnnxArticleEmbedderTests`(시험 리소스의 기준 벡터와 코사인 ≥ 0.99) | `backend/src/test/resources/net/yozmnews/evaluation/adapter/out/onnx/` |
| 역할 조합마다 켜지는 구성요소가 정해져 있다(구성요소는 표 아래 역할 조합 목록) | 테스트 `WebRoleTests` · `WorkerRoleTests` · `BothRolesTests` | `application.yaml` · `application-worker.yaml` |
| 웹 · 작업 패키지의 구성요소는 맞는 역할을 달고, 리스너는 역할을 달지 않는다 | 테스트 `RoleMembershipTests` | [platform Spec](../specs/platform.md#역할) |
| 배포 구성의 세 서비스가 순서대로 healthy 가 된다 | 구조(`depends_on` 의 healthy 조건) + `up --wait` + 스모크 K1 | [배포 구성 실행](../operations/deployment.md#배포-구성-실행) |
| 배포 필수 값이 없으면 멈춘다 | 구조(Compose 필수 보간) + 테스트 `RssArticleSourceConfigurationTests`(수집 연락처) · `JevKeyRequirementTests`(Jev 키) | [운영 설정](../operations/configuration.md) |
| HTTP 로는 `health` 만 노출하고 상세 · 구성요소를 담지 않는다 | 테스트 `HealthEndpointTests` | [헬스 체크와 관측](../operations/deployment.md#헬스-체크와-관측) |
| 명세 엔드포인트는 기본으로 닫혀 있다 | 테스트 `ApiDocsExposureTests` | [platform Spec §7](../specs/platform.md#7-설정) |
| JobRunr 대시보드는 꺼져 있고, 사용 통계를 보내지 않고, 라이브러리가 스키마를 만들지 않는다 | 테스트 `JobRunrConfigurationTests` | `application.yaml` |
| 작업 서버의 동시 실행 수는 호스트 코어 수가 아니라 설정값이다 | 테스트 `JobRunrConfigurationTests` | `application.yaml` |
| 문서 검사가 대상 문서를 빠뜨린 채 통과하지 않는다 | 부분 — 스캔 하한(`ScanFloorTest`)은 `docs/README.md` 하나만 본다. 허용 목록이 다른 대상 문서(루트 `*.md` · `.github/`)를 빠뜨리면 그 문서를 검사하지 않고 통과한다 | `tools/docs-check/` |
| CI 와 로컬이 같은 정의 · 같은 명령으로 검사한다 | 부분 — 정의는 구조(같은 `compose.check.yaml`). 명령 문자열은 `ci.yml` 과 CONTRIBUTING 에 따로 있고, CI 는 이미지를 먼저 빌드해 `--build` 를 빼고 부른다 | `ci.yml` · [CONTRIBUTING.md §1](../../CONTRIBUTING.md#1-개발-환경) |
| `app` · `proxy` 는 root 가 아닌 uid 로 돈다 | 없음 | `backend/Dockerfile` · `frontend/Dockerfile` |
| proxy 는 관리 API 를 열지 않고 설정을 디스크에 저장하지 않는다 | 없음 | `frontend/proxy/Caddyfile` |
| 검사 이미지에 저장소가 추적하지 않는 파일이 들어가지 않는다 | 없음 — 허용 목록의 무시 줄은 `.gitignore` 의 손 사본이다 | 각 `Dockerfile.dockerignore` |
| 작업 서버가 멈추면 `health` 가 `DOWN` 이 된다 | 없음 — 테스트는 집계에 DB 가 들어 있는지만 본다 | `application-worker.yaml` |
| DinD 엔진은 공개 포트 없이 검사 정의 안에만 열린다 | 없음 | `compose.check.yaml` |
| 검사 결과가 호스트의 시간대 · 로캘과 무관하다 | 없음 — 네 검사 이미지가 같은 `ENV` 를 각자 둔다 | 네 Dockerfile |
| 개발용 Compose 의 포트는 호스트 루프백에만 열린다 | 없음 | `compose.yaml` |
| PostgreSQL 메이저를 바꾸기 전에 배포 DB 를 옮긴다 | 없음 — 절차 | [업데이트](../operations/deployment.md#업데이트) |
| 작업 서버 동시 실행 수 변수를 빈 값 줄로 두지 않는다 | 없음 | [백그라운드 작업](../operations/configuration.md#백그라운드-작업) |
| 배포 구성의 Compose 프로젝트 이름이 고정이다 | 없음 — 정의 한 줄 | [Compose](../operations/configuration.md#compose) |

표 칸에 다 담지 않은 장치 · 조건은 아래다.

- **Javadoc** — 빌드 실패가 잡는 범위
  - 컴파일의 javac doclint 가 깨진 참조 · HTML 을 잡는다. 배포 빌드 `bootJar` 에도 걸린다
  - `check` 의 `javadoc` · `javadocTest` 가 그에 더해 알 수 없는 태그 · doclint 경고를 잡는다. `-Werror` 는 이 둘에만 건다
  - 문서화 누락은 검사하지 않는다([ADR-0039](../adr/0039-code-comments-point-to-owning-docs-and-javadoc-format-checked-by-javac-and-javadoc.md))
- **로컬 대체물** — profile `local` 에서 등록되는 조건
  - 평가기는 Jev 키가 없을 때만
  - 임베더는 임베딩 방식이 기본(`onnx`)일 때만
  - LLM 공급자 클라이언트는 언제나. 가짜 키만 받는다
  - 다이제스트 생성기 · 변화 리포트 생성기 · 사용자 스토리라인의 정리 생성기는 언제나
  - 봇 차단 검증기는 Turnstile 비밀 키가 없을 때만
- **공급자 클라이언트 미끼** — 세 공급자 클라이언트 테스트의 꼴
  - Gradle 시험 작업이 아래 환경 변수를 둔 채 돌리고, 시험이 그 변수가 있는지부터 본다
    - `OPENAI_BASE_URL` · `ANTHROPIC_BASE_URL` 은 닿지 않는 주소다
    - `OPENAI_API_KEY` · `ANTHROPIC_API_KEY` · `ANTHROPIC_AUTH_TOKEN` 은 쓰이면 안 되는 값이다
    - `OPENAI_LOG` · `ANTHROPIC_LOG` 는 `debug` 다
  - OpenRouter 도 OpenAI SDK 라 `OPENAI_*` 미끼가 덮는다
  - 시험은 요청이 시험의 대체 서버에 그 시험의 키로 가고, 출력에 키 · 응답 본문이 없음을 본다
  - 미끼 값의 정본은 빌드 설정의 `llmProviderEnvironmentDecoys` 하나다. 실제 공급자 확인 장치 `llmLiveCheck` 도 같은 값을 둔 채 돈다
- **채팅 모델 로그** — 세 테스트가 보는 것
  - `ChatModelLogLevelTests` 는 앱 설정을 읽어 기동한 컨텍스트에서 두 로거의 실효 수준이 `OFF` 임을 본다
  - `OpenAiGenerationTests` · `AnthropicGenerationTests` 는 로거를 켜면 내용 없는 응답에서 프롬프트가 출력에 남음을 대조로 보인다
- **역할 조합** — 역할 조합에 따라 켜지는 구성요소
  - 작업 서버
  - 작업 진입점
  - 기동 대조
  - 스케줄링
  - 화면용 API
