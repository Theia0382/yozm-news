# platform 모듈 Spec

공통 구조와 쓰는 규칙은 [specs/README.md](README.md)에 있다.

## 1. 책임과 범위

`platform` 은 여러 모듈에 걸친 것을 맡는다.

- **이벤트 발행 재처리** — 모듈 사이 이벤트의 리스너가 실패한 발행을 주기적으로 다시 처리하고, 상한을 넘긴 발행을 알린다
- **남겨진 발행의 운영자 처리** — 재처리가 더 이상 다루지 않는 발행을 운영자가 보고 다시 처리하거나 폐기하는 공개 운영 API
- **화면용 API 명세 설정** — 백엔드 코드가 만드는 화면용 API 명세의 고정 값과 속성 규칙, 운영자 경로 · 세션 경로 연산의 거부 응답, 스키마 이름 · 연산 ID 의 겹침 검사(platform-R6). 구현은 이 모듈의 `OpenApiConfiguration` · `SchemaNameCheck` · `OpenApiPathsConfiguration` 과 `springdoc` 설정이다. 세션 사용자 인자를 명세에서 빼는 설정은 그 인자를 채우는 `account` 가 둔다([account Spec](account.md#화면용-api-의-공개와-세션-사용자) account-R6). 명세가 정본이라는 규약은 [overview.md §6](../overview.md#6-횡단-규약) "화면용 API 계약"에 있다
- **API 계약 확인 엔드포인트** — 명세에서 프론트엔드 생성 타입까지의 파이프라인을 확인하는 엔드포인트(platform-R7)
- **역할** — 앱 역할 profile(`web` · `worker`)과 구성요소의 역할 표시, 역할이 하나도 켜지지 않았을 때의 기동 검사, 작업 역할의 스케줄링(platform-R8 · R9)
- **DB 확장 요건** — DB 에 pgvector 확장을 설치하는 마이그레이션과, 설치된 확장이 최소 버전 이상인지 기동 때 확인하는 검사(platform-R19)
- **로컬 개발 표시** — 로컬 대체물의 결선을 개발용 profile `local` 에서만 등록하는 표시(`@LocalDevelopment`)와 그 규칙(platform-R18)
- **화면용 API 경로 규약 · 공개 처리기 표시** — 화면용 API 경로(`/api/**`)와 운영자 경로(`/api/admin/**`)의 상수(`ApiPaths`), 처리기 표시 셋과 그 판정(`PublicApis`)(platform-R21). 이 표시를 읽어 요청을 인증하는 보안 구성은 `account` 의 것이다([account Spec](account.md#1-책임과-범위)). 표시 셋은 아래다
  - `@PublicApi` — 세션 없이 여는 처리기
  - `@AllowedBeforePasswordChange` — 비밀번호를 바꿔야 하는 세션 사용자에게도 여는 처리기
  - `@AllowedWithoutLlmKey` — LLM 키가 없는 세션 사용자에게도 여는 처리기
- **요청 방어 표시** — 요청 제한을 거는 처리기의 표시(`@RequestLimited`)와 봇 차단을 거는 처리기의 표시(`@HumanChecked`), 표시가 가리키는 지키는 동작(`GuardedAction`), 표시의 판정(`HandlerGuards`)(platform-R25). 표시를 읽어 요청을 세고 사람 확인 토큰을 확인하는 장치는 `account` 의 것이다([account Spec](account.md#요청-방어))
- **오류 응답 형식** — 화면용 API 의 오류 본문(`ApiProblem`)과 그것을 만드는 정본(`ProblemResponses`), 컨트롤러 오류 · 보안 거부의 문제 응답(platform-R12)
- **YAML 원문 읽기** — YAML 원문을 이벤트 API 로 읽어 트리로 옮기고, 문서 종류와 무관한 공통 거부를 하는 공개 타입(platform-R17). 수집 프로필(`source`)과 기본 태그 체계(`tag`)가 쓴다
- **LLM 출력 읽기** — LLM 출력의 구조를 적는 서술 마디(`OutputShape`), 서술을 따라 출력 원문을 읽는 공개 타입(`StructuredOutputReader`), 서술을 JSON Schema 문서로 그리는 공개 타입(`StructuredOutputSchema`)(platform-R31 · R32). 읽은 값은 `OutputValue`, 읽기 결과는 `StructuredRead` 다. 다이제스트(`digest`)와 변화 리포트(`report`)가 자기 출력 서술로 쓴다
- **코드 포인트 자르기** — 텍스트를 앞 몇 코드 포인트로 자르는 공개 타입(`CodePoints`). 피드 요약문(`source`) · 판정 입력(`evaluation`) · 기사 표현 텍스트(`event`) · 첫 운영자의 표시 이름(`account`)의 길이 상한이 쓴다
- **확률 범위** — 확률이 0 이상 1 이하의 유한값인지 판정하는 공개 타입(`ProbabilityRange`). 평가기 판정의 값 · 판정 원본 · 응답 읽기(`evaluation`), 띠 안 판정의 물은 결과(`storyline`), 확률 칸 고르기(`tag`)가 쓴다
- **날짜 범위 변환** — 날짜 범위를 시간대의 자정으로 시각 범위에 옮기고, 시간대 전환 여유를 더한 시각 길이 상한을 내는 공개 타입(`DayRange`). 집계 기간(`tag` 의 `EvaluationPeriod`) · 판정 원본 조회 기간(`evaluation` 의 `JudgementPeriod`) · 사건 조회 기간(`event` 의 `EventPeriod`)이 쓴다
- **운영 설정의 행위자 종류** — 운영 설정을 정한 주체의 종류(`ChangeActor`). 시스템과 운영자 둘이다. `tag` 의 태그 체계 설정(태그 기준 · 저장 기준 · 태그 체계 버전), `storyline` 의 큰 판정 기준, `account` 의 가입 정책이 이력에 쓴다
- **HTTP 응답 본문 상한** — JDK `HttpClient` 의 응답 본문을 상한까지만 받는 공개 타입(`CappedBody`). 외부 API 를 부르는 어댑터(`evaluation` 의 Jev · 외부 임베딩, `llm` 의 공급자 전송, `account` 의 Turnstile 검증)가 쓴다
- **외부 API 클라이언트 구성** — 외부 API 를 부르는 JDK `HttpClient` 의 공용 구성(`ExternalHttpClients`)(platform-R135). 같은 네 어댑터가 클라이언트를 이 구성으로 만든다
- **사용자 식별자** — 사용자를 가리키는 값 타입(`UserId`). 사용자 데이터를 가진 모듈이 주인을 가리키고, 화면용 API 처리기가 세션 사용자를 받는 인자 타입이다(platform-R24). 세션 사용자로 인자를 채우는 일은 `account` 의 것이다
- **비밀 값** — 비밀 값 평문의 래퍼(`SecretValue`)와 요청 헤더에 실을 값의 꼴(`HeaderValueShape`)(platform-R22 · R23). 래퍼는 문자열 표현이 값을 숨기고 직렬화하면 실패한다. 래퍼는 사용자 LLM 키를 다루는 모듈(`llm` · `credential`)이, 꼴은 API 키를 헤더에 싣는 모듈(`evaluation` 의 Jev 키 · 임베딩 키, `llm` 의 키 검증)이 쓴다
- **벡터의 pgvector 텍스트 표현** — 벡터를 pgvector 의 텍스트 표현으로 쓰고 되읽는 공개 타입(`VectorText`). 기사 표현 · 사건 중심(`event`)과 스토리라인 중심(`storyline`)의 저장소가 쓴다
- **앱 시계** — 앱의 지금을 내는 시계와 그 둘레. 아래를 갖는다
  - 시계 정본 `AppClock` bean 하나(platform-R26)
  - 측정용 시계와 그 상태 표. 측정용 시계는 profile `measurement` 와 DB 의 시계 행이 함께 있을 때만 뜨고 운영자가 앞으로 넘긴다(platform-R27 · R29)
  - 시계가 넘긴 시간을 뺀 경과 판정(platform-R28)
  - 측정용 시계 운영 API(`MeasurementClockAdministration`). 처리기는 `admin` 의 것이다
  - 실제 시간이 아니면 거부하는 표시(`RealTimeRequiredException`)(platform-R30)
- **반복 회차** — 반복 작업의 회차가 뭉치를 끝 조건까지 되풀이하게 하는 실행기(`RoundRunner`)와 끝 조건의 판정, 회차마다 남기는 회차 기록과 그 최근 합의 조회(`RoundActivity`), 기록 지우기(platform-R130 ~ R134). `event` · `storyline` · `tag` 의 회차가 쓰고, 그 모듈의 처리 현황 조회가 회차 기록을 붙인다

하지 않는 것:

- 다른 모듈의 도메인 규칙을 갖지 않는다. 이벤트를 다시 처리할 뿐, 이벤트를 받아 처리하는 일은 각 리스너 모듈의 것이다
- 화면용 API 명세 파일(`api/openapi.json`)을 소유하지 않는다. 명세는 각 모듈의 컨트롤러에서 만들어진다
- YAML 문서의 형식(키 목록) · 값 규칙 · 길이 상한 값을 갖지 않는다. 문서를 가진 모듈의 `domain` 이 정본이고, 이 모듈은 공통 거부만 한다(platform-R17)
- LLM 출력의 서술(칸 구성 · 속성 이름 · 상한 값)과 읽은 값의 뜻을 갖지 않는다. 출력을 쓰는 과제 모듈의 `domain` 이 정본이고, 이 모듈은 서술을 따라 읽고 그리는 방법만 갖는다(platform-R31 · R32)
- 각 모듈 구성요소의 역할을 정하지 않는다. 역할 애너테이션은 각 모듈이 자기 구성요소에 단다. 이 모듈은 그 표시와 소속 규칙(platform-R9)을 갖는다
- 로컬 대체물을 갖지 않는다. 각 모듈이 자기 대체물의 결선에 `@LocalDevelopment` 를 단다(platform-R18)
- 확장을 쓰는 테이블 · 검색은 갖지 않는다. 그것은 쓰는 모듈의 것이고, 이 모듈은 확장이 있고 최소 버전 이상인지만 본다(platform-R19)
- 길이 상한 값을 갖지 않는다. 상한은 쓰는 모듈의 정본이고, 이 모듈은 자르는 방법만 갖는다
- 비밀 값을 저장하거나 암호화하지 않는다. 평문을 감싸는 타입과 헤더 값의 꼴만 갖는다
- 진행 중 작업의 기한 · 임대 값과 그것을 무엇에 쓰는지는 갖지 않는다. 그것은 각 모듈의 정본이고, 이 모듈은 넘긴 시간을 뺀 경과의 산식만 갖는다(platform-R28)
- 회차의 이름 · 뭉치 크기 · 점유 기간 · 대기 수를 갖지 않는다. 그것은 회차를 가진 모듈의 정본이고, 이 모듈은 뭉치를 되풀이하는 규칙과 회차 기록만 갖는다(platform-R130)

다른 모듈과의 의존은 [§4 다른 모듈](#다른-모듈)에, 모듈 사이 층 규칙은 [overview.md §5](../overview.md#5-모듈-지도)에 있다.

## 2. 용어

| 용어 | 뜻 |
|---|---|
| 이벤트 발행 | Spring Modulith 이벤트 발행 레지스트리의 한 행. 이벤트 하나를 리스너 하나에 전달하는 기록이다 |
| 처리 시도 | 한 발행의 리스너 실행 횟수. 최초 처리와 재제출을 센다(platform-R34) |
| 멈춘 발행 | 발행하고 멈춤 기준 시간이 지나도 끝나지 않은 발행. 처리 도중 프로세스가 죽은 경우 등이다(platform-R36) |
| 상한에 이른 발행 | 실패했고 처리 시도가 상한에 이른 발행. 재처리 작업이 다시 처리하지 않는다(platform-R33) |
| 읽을 수 없는 발행 | 이벤트를 읽을 수 없는 미완료 발행. 이벤트 클래스를 로드할 수 없거나 본문을 그 클래스로 읽을 수 없다(platform-R53). 두 경우가 재처리에서 드러나는 모습은 §4 "발행 상태와 재처리"에 있다 |
| 남겨진 발행 | 재처리가 더 이상 다루지 않아 운영자가 처리할 발행. 상한에 이른 발행과 읽을 수 없는 발행이다(platform-R52) |
| 폐기 | 남겨진 발행을 레지스트리에서 지우는 것. 되돌릴 수 없다(platform-R48) |
| 공개 처리기 | `@PublicApi` 를 단 화면용 API 처리기. 세션 없이 연다(platform-R95) |
| 변경 전 허용 처리기 | `@AllowedBeforePasswordChange` 를 단 화면용 API 처리기. 비밀번호를 바꿔야 하는 세션 사용자에게도 연다(platform-R96) |
| 키 없이 허용 처리기 | `@AllowedWithoutLlmKey` 를 단 화면용 API 처리기. LLM 키가 없는 세션 사용자에게도 연다(platform-R97) |
| 지키는 동작 | 요청 제한 · 봇 차단이 지키는 동작의 이름(`GuardedAction`). 요청 제한의 한도와 봇 차단 위젯의 동작 이름이 이것으로 갈린다(platform-R99) |
| 문제 응답 | 화면용 API 의 오류 응답. RFC 9457 의 필드 이름을 따르는 `application/problem+json` 본문이다(platform-R103) |
| 공통 거부 | 문서 종류와 무관하게 이 모듈이 거부하는 YAML 문제. 종류는 `YamlProblemKind` 다(platform-R112 ~ R114) |
| 역할 | 한 프로세스가 맡는 일의 종류. 화면 역할(profile `web`, 화면용 API)과 작업 역할(profile `worker`, 백그라운드 작업)이 있다. 같은 이미지가 켜진 profile 로 역할을 정한다(platform-R56) |
| 앱의 지금 | 앱이 읽는 현재 시각. `AppClock` bean 하나가 낸다(platform-R70). 운영 인스턴스에서는 실제 시간이다 |
| 측정용 시계 | 지정한 출발 시각에서 실제 속도로 흐르고 운영자가 앞으로 넘기는 앱 시계. 지난 데이터로 여러 날의 동작을 확인하는 일회용 인스턴스에서 쓴다(platform-R27) |
| 시계 행 | 측정용 시계의 출발 시각과 그에 대응하는 실제 시각을 담은 DB 행(`measurement_clock`). 운영자가 측정 DB 에 넣는다 |
| 넘긴 기록 | 측정용 시계가 넘긴 구간(넘기기 전 시각 → 넘긴 뒤 시각)의 목록(`measurement_clock_jumps`) |
| 경과 | 두 시각 사이의 길이에서 넘긴 구간과 겹친 길이를 뺀 것. 넘긴 기록이 없으면 단순한 차다(platform-R78) |
| 회차 | 반복 작업이 한 번 돌 때 하는 일(`*Round`). 뭉치를 끝 조건까지 되풀이한다(platform-R130) |
| 뭉치 | 회차가 한 번 점유해 처리하는 단위(`RoundBatch`). 크기의 상한 · 점유 기간은 회차를 가진 모듈이 정한다 |
| 시간 예산 | 회차를 시작한 뒤 새 뭉치를 가져올 수 있는 경과(`RoundRules.LENGTH`, 5분)(platform-R131) |
| 끝난 까닭 | 회차가 끝난 까닭(`RoundEnd`) — 가져올 대기 없음 · 시간 예산 · 일시 실패 · 멈춤 · 오류(platform-R131 · R132) |
| 회차 기록 | 끝난 회차 하나의 시작 · 끝 · 뭉치 수 · 처리 수 · 끝난 까닭(`round_runs`)(platform-R132) |

## 3. 공개 인터페이스

모듈 최상위 패키지 `net.yozmnews.platform` 의 공개 타입은 아래다.

| 무리 | 타입 |
|---|---|
| 역할 · 로컬 개발 표시 | `WebRole` · `WorkerRole` · `LocalDevelopment` |
| 화면용 API 경로 규약 | `ApiPaths` |
| 처리기 표시와 그 판정 | `PublicApi` · `AllowedBeforePasswordChange` · `AllowedWithoutLlmKey` · `PublicApis` |
| 요청 방어 표시와 그 판정 | `GuardedAction` · `RequestLimited` · `HumanChecked` · `HandlerGuards` |
| 사용자 식별자 | `UserId` |
| 문제 응답 | `ApiProblem` · `ProblemResponses` |
| 이벤트 발행 운영 API | `EventPublicationAdministration` 과 결과 타입. 파일 9개이고 중첩 레코드를 더하면 타입 11개다 |
| YAML 원문 읽기 | 파일 8개(아래 하위 절) |
| LLM 출력 읽기 | `OutputShape` · `OutputValue` · `StructuredOutputReader` · `StructuredOutputSchema` · `StructuredRead` |
| 코드 포인트 자르기 | `CodePoints` |
| 확률 범위 | `ProbabilityRange` |
| 날짜 범위 변환 | `DayRange` |
| HTTP 응답 본문 수신자 | `CappedBody`. 중첩 타입을 더하면 넷이다 |
| 외부 API 클라이언트 구성 | `ExternalHttpClients` |
| 벡터의 pgvector 텍스트 표현 | `VectorText` |
| 운영 설정의 행위자 종류 | `ChangeActor` |
| 비밀 값 | `SecretValue` · `HeaderValueShape`. `HeaderValueShape` 는 중첩 enum 을 더하면 둘이다 |
| 앱 시계 | `AppClock` · `RealTimeRequiredException` |
| 측정용 시계 운영 API | `MeasurementClockAdministration` 과 결과 타입. 파일 5개이고 중첩 레코드를 더하면 타입 10개다 |
| 반복 회차 | `RoundRunner` · `RoundActivity` · `RoundBatch` · `BatchEnd` · `RoundEnd` · `RoundSummary` · `RoundQueue`. 중첩 레코드(`RoundSummary.LastRound`)를 더하면 여덟이다 |

애너테이션의 형태와 용도:

| 타입 | 형태 | 용도 |
|---|---|---|
| `WebRole` | `@Target(TYPE)` · `@Retention(RUNTIME)` · `@Documented` · `@Profile(WebRole.PROFILE)` 애너테이션, 상수 `String PROFILE = "web"` | 화면 역할에서만 켜는 구성요소에 단다(platform-R58) |
| `WorkerRole` | 같은 형태, 상수 `String PROFILE = "worker"` | 작업 역할에서만 켜는 구성요소에 단다(platform-R59) |
| `LocalDevelopment` | 같은 형태(`@Profile(LocalDevelopment.PROFILE)`), 상수 `String PROFILE = "local"` | 로컬 대체물의 결선에 단다. profile `local` 에서만 등록된다(platform-R83) |
| `PublicApi` | `@Target({TYPE, METHOD})` · `@Retention(RUNTIME)` · `@Documented` 애너테이션, 속성 `String reason()` | 세션 없이 여는 화면용 API 처리기에 단다(platform-R95) |
| `AllowedBeforePasswordChange` | 같은 형태, 속성 `String reason()` | 비밀번호를 바꿔야 하는 세션 사용자에게도 여는 처리기에 단다(platform-R96) |
| `AllowedWithoutLlmKey` | 같은 형태, 속성 `String reason()` | LLM 키가 없는 세션 사용자에게도 여는 처리기에 단다(platform-R97) |
| `RequestLimited` | `@Target(METHOD)` · `@Retention(RUNTIME)` · `@Documented` 애너테이션, 속성 `GuardedAction value()` | 요청 제한을 거는 화면용 API 처리기 메서드에 단다(platform-R99) |
| `HumanChecked` | 같은 형태, 속성 `GuardedAction value()` | 봇 차단을 거는 화면용 API 처리기 메서드에 단다(platform-R99 · R100) |

profile 이름의 코드 쪽 정본은 세 상수다. 측정 profile `measurement` 의 정본은 모듈 내부 애너테이션 `MeasurementOnly` 의 상수 `PROFILE` 이다. 이 애너테이션은 측정용 시계의 결선에만 단다(§4).

### ApiPaths

화면용 API 경로 규약. 경로 패턴 상수의 코드 쪽 정본이다(platform-R94).

```java
public final class ApiPaths {
	public static final String API = "/api/**";
	public static final String ADMIN = "/api/admin/**";
}
```

| 상수 | 뜻 |
|---|---|
| `API` | 화면용 API 경로. 명세가 담는 경로(platform-R92)이고 `account` 의 세션 체인이 맡는 경로다 |
| `ADMIN` | 운영자 경로. `account` 의 운영자 체인이 맡고([account Spec](account.md#운영자-접근-통제) account-R1), 명세 설정이 거부 응답을 단다(platform-R88) |

관련 규칙: platform-R92 · platform-R94.

### PublicApis

처리기 표시의 판정 정본이다. 판정과 이 판정을 쓰는 곳은 platform-R98 이다.

```java
public final class PublicApis {
	public static boolean isPublic(HandlerMethod handler);
	public static boolean allowedBeforePasswordChange(HandlerMethod handler);
	public static boolean allowedWithoutLlmKey(HandlerMethod handler);
}
```

관련 규칙: platform-R98.

### GuardedAction

요청 제한 · 봇 차단이 지키는 동작. 요청 방어 표시가 가리키는 이름이다(platform-R99). 동작마다의 한도는 표시를 읽는 `account` 가 정한다([account Spec](account.md#요청-방어) account-R30).

```java
public enum GuardedAction {
	SIGN_IN("sign-in"),
	ACCOUNT_RECOVERY("account-recovery"),
	INVITATION_CHECK("invitation-check"),
	INVITATION_ACCEPTANCE("invitation-acceptance"),
	SIGN_UP("sign-up"),
	LLM_KEY_CHECK("llm-key-check"),
	FEEDBACK("feedback");

	public String actionName();
}
```

| 값 | 지키는 것 |
|---|---|
| `SIGN_IN` | 로그인 |
| `ACCOUNT_RECOVERY` | 복구 코드로 비밀번호 재설정 |
| `INVITATION_CHECK` | 초대 링크 확인 |
| `INVITATION_ACCEPTANCE` | 초대 가입 |
| `SIGN_UP` | 공개 가입 |
| `LLM_KEY_CHECK` | LLM 키 등록 · 다시 검증. 둘이 한도를 함께 쓴다 |
| `FEEDBACK` | 좋아요 / 싫어요 누르기 · 되돌리기 |

`actionName()` 은 봇 차단 위젯의 동작 이름이고 화면과의 계약이다. 영문 소문자 · 숫자 · `-` 로 32자 이하다.

관련 규칙: platform-R99 ~ R102.

### HandlerGuards

처리기의 요청 방어 표시 판정 정본이다. 처리기 메서드의 `RequestLimited` · `HumanChecked` 를 읽는다. 표시는 메서드에만 달린다(platform-R99). 이 판정을 쓰는 곳은 platform-R102 이다.

```java
public final class HandlerGuards {
	public static Optional<GuardedAction> requestLimited(HandlerMethod handler);
	public static Optional<GuardedAction> humanChecked(HandlerMethod handler);
}
```

관련 규칙: platform-R102.

### ApiProblem

화면용 API 의 오류 본문. RFC 9457 Problem Details 의 필드 이름을 따른다.

```java
public record ApiProblem(URI type, String title, int status, String detail, String instance) {}
```

| 필드 | 뜻 | 제약 |
|---|---|---|
| `type` | 문제 유형(platform-R103) | null 이 아니다 |
| `title` | 유형의 요약(platform-R103) | null 이 아니다 |
| `status` | HTTP 상태 코드 | — |
| `detail` | 이 요청에 대한 설명 | null 이 아니다 |
| `instance` | 요청 경로(질의 문자열 제외) | null 이 아니다 |

관련 규칙: platform-R103 · [account Spec](account.md#운영자-접근-통제) account-R3(문제 유형).

### ProblemResponses

문제 응답을 만드는 정본이고 빈(`@Component`)이다. 보안 진입점과 컨트롤러 조언(이 모듈 · 다른 모듈)이 쓴다.

```java
public class ProblemResponses {
    public static final URI BLANK;   // about:blank
    public ProblemResponses(JsonMapper jsonMapper);
    public ResponseEntity<ApiProblem> entity(HttpStatusCode status, String detail, HttpServletRequest request);
    public ResponseEntity<ApiProblem> entity(ApiProblem problem);
    public ApiProblem problem(URI type, String title, HttpStatusCode status, String detail, HttpServletRequest request);
    public void write(HttpServletResponse response, ApiProblem problem) throws IOException;
    public static String standardTitle(HttpStatusCode status);
}
```

| 멤버 | 뜻 |
|---|---|
| `entity(status, detail, request)` | `about:blank` 문제 응답. 제목은 상태 코드의 표준 문구다 |
| `entity(problem)` | 문제 응답. 미디어 타입 · 헤더는 platform-R103 이다 |
| `problem(…)` | 문제. 사례(`instance`)는 요청 경로다 |
| `write(response, problem)` | 컨트롤러 밖(보안 필터)에서 문제 응답을 쓴다. 미디어 타입 · 헤더는 `entity` 와 같다 |
| `standardTitle(status)` | 상태 코드의 표준 문구 |

관련 규칙: platform-R103.

### YamlTextReader · YamlRead · YamlTree · YamlPath · TextLocation · YamlProblem · YamlProblemKind · StrictYamlBinding

YAML 원문 읽기와 공통 거부(platform-R17). 문서를 가진 모듈이 자기 형식의 바인더 · 검증기에서 쓴다.

```java
public final class YamlTextReader {
    public YamlTextReader(int maxChars);
    public YamlRead read(String text);
}

public sealed interface YamlRead {
    record Read(YamlTree.MapNode root) implements YamlRead {}
    record Unreadable(YamlProblem problem) implements YamlRead {}
}

public sealed interface YamlTree {
    TextLocation location();
    @Nullable String anchor();
    @Nullable String tag();
    record MapNode(List<Entry> entries, TextLocation location, @Nullable String anchor, @Nullable String tag) implements YamlTree {}
    record Entry(YamlTree key, YamlTree value) {}
    record ListNode(List<YamlTree> items, TextLocation location, @Nullable String anchor, @Nullable String tag) implements YamlTree {}
    record ScalarNode(ScalarKind kind, String text, TextLocation location, @Nullable String anchor, @Nullable String tag) implements YamlTree {}
    record AliasNode(String anchorName, TextLocation location) implements YamlTree {}
    enum ScalarKind { STRING, INTEGER, DECIMAL, BOOLEAN, NULL }
}

public record YamlPath(List<Segment> segments) {
    public static final YamlPath ROOT;
    public static YamlPath of(String... keys);
    public YamlPath child(String key);
    public YamlPath index(int index);
    public sealed interface Segment {
        record Key(String name) implements Segment {}
        record Index(int value) implements Segment {}
    }
}

public record TextLocation(int line, int column) {
    public static final TextLocation UNKNOWN;
    public @Nullable Integer knownLine();
    public @Nullable Integer knownColumn();
}

public record YamlProblem(YamlPath path, YamlProblemKind kind, String message, TextLocation location) {}

public enum YamlProblemKind {
    TOO_LARGE, SYNTAX_ERROR, NOT_A_MAPPING, MULTIPLE_DOCUMENTS,
    UNKNOWN_KEY, DUPLICATE_KEY, ALIAS_NOT_ALLOWED, ANCHOR_NOT_ALLOWED, TAG_NOT_ALLOWED,
    NULL_NOT_ALLOWED, WRONG_TYPE
}

public final class StrictYamlBinding {
    public StrictYamlBinding(Consumer<YamlProblem> problems);
    public Map<String, YamlTree> entries(YamlTree.MapNode map, YamlPath path, Predicate<String> known);
    public Map<String, YamlTree> entries(YamlTree.MapNode map, YamlPath path, Predicate<String> known, UnknownKey onUnknown);
    public @Nullable YamlTree.MapNode map(@Nullable YamlTree node, YamlPath path);
    public @Nullable YamlTree.ListNode list(@Nullable YamlTree node, YamlPath path);
    public @Nullable Located<String> string(@Nullable YamlTree node, YamlPath path);
    public @Nullable Located<List<Located<String>>> strings(@Nullable YamlTree node, YamlPath path);
    public @Nullable Located<Integer> integer(@Nullable YamlTree node, YamlPath path);
    public @Nullable Located<BigDecimal> decimal(@Nullable YamlTree node, YamlPath path);
    public @Nullable Located<Boolean> bool(@Nullable YamlTree node, YamlPath path);

    @FunctionalInterface
    public interface UnknownKey { void report(YamlPath keyPath, String key, TextLocation location); }

    public record Located<T>(T value, YamlPath path, TextLocation location) {}
}
```

| 타입 · 멤버 | 뜻 | 제약 |
|---|---|---|
| `YamlTextReader` | 원문을 트리로 옮긴다. 키와 값의 앵커 · 태그 · 위치를 그대로 받는다. 스레드 안전하다 | 상한(문자 수)은 1 이상이다. 문서를 가진 모듈이 자기 규칙의 값을 넘긴다(platform-R112) |
| `YamlRead.Read` | 최상위가 매핑인 문서 하나를 읽었다(platform-R113) | — |
| `YamlRead.Unreadable` | 트리로 옮길 수 없다. 상한 초과 · 문법 오류 · 최상위가 매핑이 아님 · 여러 문서다 | — |
| `YamlTree` | 원문을 받은 그대로 옮긴 트리. 같은 매핑 안 중복 키 · 별칭 · 앵커 · 명시 태그도 남긴다. 스칼라 종류는 YAML 1.2 JSON 스키마로 정한다(platform-R111) | — |
| `YamlPath` | 문서 안의 위치. 표시는 `source.name` · `feeds[0].url` 꼴이고 최상위는 빈 문자열이다 | — |
| `TextLocation` | 줄 · 열(1부터). 모르면 `UNKNOWN`(0, 0)이다 | — |
| `knownLine` · `knownColumn` | 공개 보기에 옮길 줄 · 열. `UNKNOWN` 이면 null, 그 밖에는 값 그대로다 | — |
| `YamlProblem` | 공통 문제 하나. 경로 · 종류 · 사람이 읽을 문구 · 위치를 갖는다 | — |
| `StrictYamlBinding` | 트리를 엄격하게 읽는 도구이고 문서 하나에 하나다. 공통 문제를 찾은 순서대로 생성자의 소비자에게 넘기고, 쓸 수 없는 값은 null 로 돌려준다 | — |
| `entries` | 매핑의 항목을 키 → 값으로 모은다. 키가 문자열 스칼라가 아니거나 앞의 키와 같거나 알 수 없는 키면 문제로 알리고 뺀다. `UnknownKey` 를 넘기면 알 수 없는 키를 호출자가 자기 종류로 알린다 | — |
| `string` · `integer` · `decimal` · `bool` | 스칼라 값 읽기. 받는 스칼라는 아래 표이고, 아니면 형 오류다 | — |

| 스칼라 값 읽기 | 받는 스칼라 |
|---|---|
| `string` | 문자열 · 수 · 불리언 스칼라의 원문 |
| `integer` | 32비트 정수 스칼라 |
| `decimal` | 정수 · 소수 스칼라. 수로 옮길 수 없는 `.inf` · `.nan` · 범위 밖 지수는 형 오류다 |
| `bool` | 불리언 스칼라 |

- 계약
  - 문제 문구는 문서 종류를 모른다. 문서를 가진 모듈은 공통 종류를 자기 문제 코드로 옮길 뿐 문구를 바꾸지 않는다
  - 모듈의 문제 코드가 공통 종류와 같은 이름을 담으면 그 변환은 `default` 없는 망라 `switch` 로 쓴다. 공통 종류가 늘면 컴파일이 깨진다([ADR-0056](../adr/0056-platform-reads-yaml-text-and-applies-common-rejection.md))

관련 규칙: platform-R17.

### OutputShape · OutputValue · StructuredRead · StructuredOutputReader · StructuredOutputSchema

LLM 출력 읽기(platform-R31 · R32). 출력을 쓰는 과제 모듈이 요청마다 자기 서술을 만들어 읽기와 JSON Schema 문서에 함께 넘긴다. 이 타입들은 빈이 아닌 값 · 정적 함수다.

```java
public sealed interface OutputShape {
    record Obj(List<Property> properties) implements OutputShape {}
    record Arr(OutputShape item) implements OutputShape {}
    record Keyed(List<String> keys, OutputShape value) implements OutputShape {}   // 키가 없거나 겹치면 IllegalArgumentException
    record Str(int maxCodePoints, OnBlank onBlank, OverLimit onOverLimit) implements OutputShape {}   // 상한이 1 보다 작으면 IllegalArgumentException
    record Property(String name, OutputShape shape, boolean required, boolean nullable) {}
    enum OnBlank { UNREADABLE, ABSENT, KEEP }
    enum OverLimit { UNREADABLE, DROP_ITEM, DROP_VALUE, TRUNCATE }
}

public sealed interface OutputValue {
    record Obj(Map<String, OutputValue> values) implements OutputValue {
        public String string(String name);
        public Optional<String> optionalString(String name);
        public Obj obj(String name);
        public Arr arr(String name);
    }
    record Arr(List<OutputValue> items) implements OutputValue {}
    record Str(String value) implements OutputValue {}
}

public sealed interface StructuredRead {
    record Read(OutputValue.Obj root, int overLimit) implements StructuredRead {}   // overLimit 이 음수면 IllegalArgumentException
    record Unreadable(String reason) implements StructuredRead {}
}

public final class StructuredOutputReader {
    public static StructuredRead read(String text, OutputShape.Obj root);
}

public final class StructuredOutputSchema {
    public static String json(OutputShape.Obj root);
}
```

| 타입 · 멤버 | 뜻 |
|---|---|
| `OutputShape.Obj` | 객체. 서술한 속성만 읽는다(platform-R119) |
| `OutputShape.Arr` | 배열. 원소마다 같은 꼴이고 개수 상한은 두지 않는다 |
| `OutputShape.Keyed` | 키마다 같은 꼴의 값을 갖는 객체. 키는 요청마다 정한다(예: 항목 · 섹션 종류). 서술한 키는 모두 필수로 그리고(platform-R32), 읽을 때는 없는 키 · `null` 인 키를 뺀다(platform-R119) |
| `OutputShape.Str` | 문자열(platform-R120) |
| `OutputShape.Property` | 객체의 속성 하나. 필수 여부와 null 을 받는지를 갖는다(platform-R119) |
| `OnBlank` | 문자열이 비었을 때의 처분. 아래 표 |
| `OverLimit` | 문자열이 상한을 넘을 때의 처분. 아래 표 |
| `OutputValue` | 서술대로 확인한 뒤의 값. 객체 · 배열 · 문자열이다. 객체는 서술 순서로 값을 갖고, 값이 없는 칸은 키가 없다(없는 선택 속성 · null · 없음으로 받은 빈 문자열 · 지운 값). 키 꼴은 남은 키만 갖는다 |
| `OutputValue.Obj` 의 접근자 | 그 이름의 값이 없거나 꼴이 다르면 `IllegalStateException` 이다. 서술대로 읽은 값에서는 생기지 않는다 |
| `StructuredRead.Read.overLimit` | 상한을 넘어 버리거나 지우거나 자른 값의 수(platform-R122) |
| `StructuredRead.Unreadable.reason` | 짧은 진단(platform-R123) |
| `StructuredOutputSchema.json` | 서술을 그린 JSON Schema(draft 2020-12) 문서(platform-R32) |

| `OnBlank` | 문자열이 비었을 때 |
|---|---|
| `UNREADABLE` | 출력 전체를 읽지 못한 것이다 |
| `ABSENT` | 없음으로 받는다. 선택 속성에만 쓴다 |
| `KEEP` | 빈 문자열 그대로 둔다. 뒤의 대조가 처분한다 |

| `OverLimit` | 문자열이 상한을 넘을 때 |
|---|---|
| `UNREADABLE` | 출력 전체를 읽지 못한 것이다 |
| `DROP_ITEM` | 그 문자열을 가진 가장 가까운 키 꼴의 값 또는 배열 원소를 버린다(platform-R120) |
| `DROP_VALUE` | 그 값만 지운다. 선택 속성에만 쓴다 |
| `TRUNCATE` | 상한까지의 앞부분만 남긴다(platform-R120) |

- 계약
  - 서술은 부르는 쪽의 것이다. 이 모듈은 칸 구성 · 이름 · 상한 값을 갖지 않는다
  - 같은 서술이면 같은 문서 · 같은 읽기다
  - 원문 · 진단을 로그에 남기지 않는다

관련 규칙: platform-R31 · R32. 판단의 이유는 [ADR-0276](../adr/0276-platform-describes-reads-and-draws-llm-output-and-task-modules-keep-their-own-shape-and-value-mapping.md)에 있다.

### CodePoints

텍스트를 앞 몇 코드 포인트로 자른다. 빈이 아닌 정적 함수다.

```java
public final class CodePoints {
    public static String prefix(String text, int max);
}
```

- 계약
  - 텍스트가 `max` 코드 포인트 이하면 그 텍스트를 그대로 돌려준다(같은 인스턴스)
  - 넘으면 앞 `max` 코드 포인트를 돌려준다. 코드 포인트 단위라 서로게이트 쌍을 가르지 않고, 공백을 걷지 않는다
  - `max` 가 음수면 `IllegalArgumentException`, 텍스트가 null 이면 `NullPointerException`

관련 규칙: 없음. 상한 값은 쓰는 모듈이 갖는다.

### ProbabilityRange

확률이 0 이상 1 이하의 유한값인지 판정한다. 빈이 아닌 정적 함수다.

```java
public final class ProbabilityRange {
    public static boolean contains(double value);
    public static double require(double value, String name);
}
```

- 계약
  - `contains` 는 값이 0 이상 1 이하이고 유한할 때 참이다. 경계 0 · 1 은 든다. NaN · 무한대는 들지 않는다
  - `require` 는 범위 안의 값을 그대로 돌려준다. 범위 밖이면 `IllegalArgumentException` 이고 문구는 "확률은 0 ~ 1 의 유한값이다 — {name}: {value}" 다
  - `name` 은 값의 이름이다. 레코드 칸이면 `타입.칸`(중첩 레코드는 바깥 타입부터), 함수 인자면 인자 이름이다. null 이면 `NullPointerException`, 공백뿐이면 `IllegalArgumentException`
  - 응답을 읽다 범위 밖 값을 만나 "읽을 수 없음"으로 바꾸는 쪽은 `contains` 를 부르고 자기 실패를 낸다

관련 규칙: 없음. 운영 기준(임계값)의 범위는 기준마다 정하는 정책이라 이 판정을 쓰지 않는다.

### CappedBody

JDK `HttpClient` 의 응답 본문을 상한까지만 모으는 수신자다. 빈이 아니고, 요청마다 `sendAsync` 가 새로 만든다(생성자는 공개하지 않는다).

```java
public final class CappedBody implements HttpResponse.BodySubscriber<CappedBody.Result> {
    // 요청을 보내고 본문을 상한까지 받는다 — 돌려주는 미래는 client 의 것 그대로다
    public static CompletableFuture<HttpResponse<Result>> sendAsync(HttpClient client, HttpRequest request, int max);
    public sealed interface Result {
        record Complete(String text) implements Result {}
        record Overflow() implements Result {}
    }
}
```

- 계약
  - 받은 바이트가 상한 이하로 끝나면 `Complete` 다. 값은 본문을 UTF-8 로 읽은 문자열이다
  - 다음 조각을 더하면 상한을 넘을 때 `Overflow` 로 넘기고, 응답이 넘겨진 뒤 받기를 멈춘다(구독 취소). 넘김을 입출력 오류와 섞지 않는다
  - 부르는 쪽이 돌려받은 미래를 취소하면 요청이 끊긴다
  - 본문 받기가 오류로 끝나면 그 오류로 실패한다
  - 상한이 1 미만이면 `IllegalArgumentException`
- 본문을 끝까지 받아야 완료되므로, 부르는 쪽이 완료를 마감으로 기다리면 마감이 본문 읽기까지 덮는다

관련 규칙: 없음. 상한 값은 쓰는 어댑터가 갖는다.

### ExternalHttpClients

외부 API 를 부르는 JDK `HttpClient` 의 공용 구성이다. 빈이 아니고, 생성자를 공개하지 않는다.

```java
public final class ExternalHttpClients {
    // 공용 구성을 담은 새 빌더 — 부르는 쪽은 build() 만 한다
    public static HttpClient.Builder builder(Duration connectTimeout);
}
```

- 계약
  - 빌더는 HTTP/1.1 · 리다이렉트를 따르지 않음 · 시스템 프록시를 읽지 않음 · 받은 연결 마감을 담는다
  - `connectTimeout` 이 null 이면 `NullPointerException`
  - 요청 마감 · 응답 본문 상한은 쓰는 어댑터가 갖는다(본문은 `CappedBody`)

관련 규칙: platform-R135.

### DayRange

날짜 범위를 시각 범위로 옮긴다. 날짜 범위 변환과 시간대 전환 여유의 정본이다. 날짜 수의 상한은 부르는 기간 타입이 갖는다.

```java
public record DayRange(Instant from, Instant to) {
    public static Optional<DayRange> of(LocalDate first, LocalDate last, ZoneId zone, int maxDays);
    public static Duration maxLength(int maxDays);
}
```

| 멤버 | 뜻 |
|---|---|
| 생성자 | `from < to` 가 아니면 `IllegalArgumentException` |
| `of` | `[first 의 그 시간대 자정, last 다음 날의 그 시간대 자정)`. 자정이 없는 날은 그날의 첫 유효 시각이다(`LocalDate#atStartOfDay(ZoneId)`). 날짜 수(`last − first + 1`)가 1 ~ `maxDays` 가 아니거나, `last` 가 `LocalDate.MAX` 이거나, 만든 시각 범위가 `from < to` 가 아니면(하루가 통째로 없는 날) 빈 값. 시간대는 결과에 남지 않는다 |
| `maxLength` | 날짜 `maxDays` 일 범위가 가질 수 있는 시각 길이의 상한. `maxDays` + 1일이고 하루는 시간대 전환 여유다. `maxDays` 가 1 미만이면 `IllegalArgumentException` |

관련 규칙: 없음. 날짜 수의 상한과 기간 규칙은 쓰는 모듈이 갖는다(tag-R28 · evaluation-R39 · event-R20).

### ChangeActor

운영 설정을 정한 행위자의 종류. 운영 설정의 이력이 남긴다.

```java
public enum ChangeActor { SYSTEM, OPERATOR }
```

| 값 | 뜻 |
|---|---|
| `SYSTEM` | 첫 기동 적재 |
| `OPERATOR` | 공개 운영 API 를 거친 운영자 |

- 계약
  - 사용자를 가리키지 않는다. 운영자 계정 세션과 운영자 토큰을 가리지 않고 `OPERATOR` 하나로 남긴다
  - 저장 값은 상수 이름(`SYSTEM` · `OPERATOR`)이다. 쓰는 모듈의 이력 테이블이 이 이름으로 저장한다([tag-R13](tag.md#태그-기준--저장-기준) · [storyline-R20](storyline.md#큰-판정) · [account-R25](account.md#가입-정책))

관련 규칙: 없음. 이력 규칙은 쓰는 모듈이 갖는다.

### VectorText

벡터의 pgvector 텍스트 표현. 빈이 아닌 정적 함수다. SQL 이 이 텍스트를 `vector` · `halfvec` 로 바꾸고, `::text` 로 되읽은 값을 `parse` 가 읽는다.

```java
public final class VectorText {
    public static String of(float[] values);
    public static float[] parse(String text);
}
```

- 계약
  - `of` 는 `[v1,v2,…]` 이고 값은 `Float.toString` 이다. 지수 표기(`1.0E-5`)는 pgvector 의 입력 파서가 받는다. 빈 배열이거나 NaN · 무한이 있으면 `IllegalArgumentException`
  - `parse` 는 `[ … ]` 꼴의 쉼표로 나눈 값을 읽는다. 그 꼴이 아니거나 값이 비었으면 `IllegalArgumentException`
  - 벡터 값의 의미(차원 · 정규화)는 갖지 않는다. 쓰는 모듈이 갖는다

관련 규칙: 없음. 벡터를 쓰는 테이블 · 검색은 쓰는 모듈의 것이다(platform-R19).

### UserId

사용자 식별자. `account` 의 `users.id` 이고 빈이 아닌 값이다.

```java
public record UserId(long value) { }
```

| 필드 | 뜻 | 제약 |
|---|---|---|
| `value` | `users.id` | 1 이상이다. 아니면 생성자가 `IllegalArgumentException` 을 던진다 |

- 계약
  - 사용자 데이터를 가진 모듈이 이 타입으로 주인을 가리킨다(platform-R24)
  - 화면용 API 처리기는 이 타입의 인자로 세션 사용자를 받는다(platform-R24). 채우는 것은 `account` 다([account Spec](account.md#화면용-api-의-공개와-세션-사용자) account-R6)

관련 규칙: platform-R24

### SecretValue

비밀 값 평문의 래퍼. 빈이 아닌 값이다.

```java
public final class SecretValue {
    public static SecretValue of(String value);
    public String reveal();
    public int length();
    @Override public String toString();
}
```

- 계약
  - `of` 는 `null` · 빈 문자열에 `IllegalArgumentException` 이고, 그 문구에 값이 없다. 그 밖의 꼴은 보지 않는다
  - `reveal` 은 평문이다. 외부 호출에 싣는 자리에서만 부른다(platform-R125)
  - `length` 는 평문의 길이(문자 수)다
  - `toString` 은 `SecretValue[숨김]` 이다. 문자열 연결 · 로그 · 이 값을 담은 레코드의 문자열 표현에 평문이 나오지 않는다(platform-R125)
  - `equals` · `hashCode` 를 재정의하지 않아 같은 객체일 때만 같다(platform-R125)
  - 직렬화하면 실패한다(platform-R126)

관련 규칙: platform-R22

### HeaderValueShape

요청 헤더에 실을 값의 꼴. 빈이 아닌 정적 함수다.

```java
public final class HeaderValueShape {
    public static final int MAX_LENGTH = 512;
    public enum Violation { LENGTH, CHARACTER }
    public static Optional<Violation> violation(String value);
}
```

| 값 | 뜻 |
|---|---|
| `LENGTH` | 비었거나 `MAX_LENGTH` 자를 넘는다 |
| `CHARACTER` | 출력 가능한 ASCII 밖의 문자가 있다 |

- 계약
  - 꼴에 맞으면 빈 값이다. 길이를 먼저 보므로 둘 다 어기면 `LENGTH` 다
  - 값이 무엇인지(어느 서비스의 키인지 · 맞는 키인지)는 보지 않는다. 어긴 것을 어떤 문구 · 결과로 낼지는 쓰는 쪽이 정한다

관련 규칙: platform-R23

### EventPublicationAdministration

남겨진 발행의 목록 · 다시 처리 · 폐기. `admin` 의 운영자 API 가 부른다. 구현은 `application` 의 `EventPublicationAdministrationService` 다.

```java
public interface EventPublicationAdministration {
    int MAX_BATCH = 500;
    StrandedPublications strandedPublications();
    BatchResult<ResubmissionResult> resubmit(Set<UUID> ids);
    BatchResult<DiscardResult> discard(Set<UUID> ids);
}

public record StrandedPublications(List<StrandedPublication> publications, int total) {}
public record StrandedPublication(UUID id, StrandedReason reason, String eventType, String listenerId,
        Instant publishedAt, int completionAttempts, @Nullable Instant lastResubmittedAt) {}
public enum StrandedReason { EXHAUSTED, UNREADABLE }

public sealed interface BatchResult<T> {
    record Processed<T>(List<T> results) implements BatchResult<T> {}
    record OverLimit<T>(int limit) implements BatchResult<T> {}
}
public record ResubmissionResult(UUID id, ResubmissionOutcome outcome) {}
public enum ResubmissionOutcome { RESUBMITTED, NOT_EXHAUSTED, UNREADABLE, NOT_FOUND }
public record DiscardResult(UUID id, DiscardOutcome outcome) {}
public enum DiscardOutcome { DISCARDED, NOT_STRANDED, CHANGED, NOT_FOUND }
```

| 멤버 · 타입 | 뜻 |
|---|---|
| `MAX_BATCH` | 다시 처리 · 폐기 한 번에 받는 발행 수의 상한이자 목록에 싣는 발행 수의 상한(platform-R44 · R50) |
| `strandedPublications()` | 남겨진 발행의 목록과 전체 건수(`total`)(platform-R44) |
| `resubmit(ids)` | 고른 발행 가운데 상한에 이르고 이벤트를 읽을 수 있는 것을 지금 재제출한다(platform-R45) |
| `discard(ids)` | 고른 발행 가운데 남겨진 발행을 읽은 그대로일 때 지운다(platform-R48) |
| `StrandedPublication` | 남겨진 발행 하나. 칸은 아래 표 |
| `StrandedReason` | 남겨진 까닭. 아래 표 |
| `BatchResult.Processed` | 요청 ID 마다 결과 하나. 요청 ID 의 UUID 순(Java `UUID.compareTo`)이다 |
| `BatchResult.OverLimit` | 요청이 `MAX_BATCH` 를 넘어 아무것도 하지 않았다(platform-R50) |
| `ResubmissionOutcome` | 다시 처리의 결과. 아래 표 |
| `DiscardOutcome` | 폐기의 결과. 아래 표 |

| `StrandedPublication` 의 칸 | 뜻 |
|---|---|
| `id` | 발행 ID |
| `reason` | 남겨진 까닭 |
| `eventType` | 이벤트 클래스 이름 |
| `listenerId` | 리스너 ID |
| `publishedAt` | 발행 시각 |
| `completionAttempts` | 처리 시도 |
| `lastResubmittedAt` | 마지막 재제출 시각. 저장 때 발행 시각으로 채워지므로 재제출된 적 없으면 발행 시각과 같다 |

| 결과 값 | 뜻 |
|---|---|
| `StrandedReason.EXHAUSTED` | 상한에 이른 발행. 다시 처리 · 폐기할 수 있다 |
| `StrandedReason.UNREADABLE` | 읽을 수 없는 발행. 클래스가 없거나 본문이 그 클래스로 읽히지 않는다. 폐기만 할 수 있다 |
| `ResubmissionOutcome.RESUBMITTED` | 재제출했다. 동시 요청이 먼저 재제출한 경우를 포함한다 |
| `ResubmissionOutcome.NOT_EXHAUSTED` | 상한에 이른 발행이 아니다. 상한 미만이거나 처리 중이거나 그사이 바뀌었다 |
| `ResubmissionOutcome.UNREADABLE` | 이벤트를 읽을 수 없어 재제출할 수 없다 |
| `ResubmissionOutcome.NOT_FOUND` | 레지스트리에 없다 |
| `DiscardOutcome.DISCARDED` | 지웠다 |
| `DiscardOutcome.NOT_STRANDED` | 남겨진 발행이 아니다 |
| `DiscardOutcome.CHANGED` | 읽은 뒤 바뀌어 지우지 않았다 |
| `DiscardOutcome.NOT_FOUND` | 레지스트리에 없다 |

결과 타입은 HTTP 모양을 갖지 않는다. 응답 모양은 `admin` 이 정한다([ADR-0045](../adr/0045-admin-module-serves-operator-api-over-module-public-operation-apis.md)). 관련 규칙: platform-R14 ~ platform-R16.

### AppClock

앱의 지금. 앱 전체가 함께 쓰는 시계 정본이다. bean 이 하나인 것과 받는 타입은 platform-R70 ~ R72 다. 구현은 `application` 의 `SystemClock`(실제 시간)과 `MeasurementClock`(측정용 시계) 가운데 하나다(platform-R73 · R74).

```java
public interface AppClock extends InstantSource {
    boolean realTime();
    Duration elapsed(Instant from, Instant to);
    Instant before(Instant at, Duration elapsed);
    Instant after(Instant from, Duration elapsed);
    default Duration elapsedSince(Instant from);
    default Instant before(Duration elapsed);
    default Instant expiredBy(Duration term);
    default void requireRealTime();
}
```

| 멤버 | 뜻 |
|---|---|
| `realTime()` | 앱의 지금이 실제 시간인가. 측정용 시계면 거짓이다 |
| `elapsed(from, to)` | `from` 부터 `to` 까지 넘긴 시간을 뺀 경과(platform-R78) |
| `before(at, elapsed)` | `at` 까지의 경과가 `elapsed` 이상인 가장 늦은 시각(platform-R79) |
| `after(from, elapsed)` | `from` 부터의 경과가 `elapsed` 가 되는 가장 이른 시각(platform-R79) |
| `elapsedSince(from)` · `before(elapsed)` | 지금을 기준으로 한 두 판정 |
| `expiredBy(term)` | 길이 `term` 의 임대가 지났는지 가르는 만료 시각의 상한(platform-R79) |
| `requireRealTime()` | 실제 시간이 아니면 `RealTimeRequiredException` 을 던진다(platform-R30) |

관련 규칙: platform-R26 · platform-R28 · platform-R30.

### RealTimeRequiredException

앱의 시각이 실제 시간이 아니라 실제 시간의 외부 요청을 하지 않을 때의 예외이고 `RuntimeException` 이다. 메시지는 상수 `MESSAGE` 이고 문구는 "측정용 시계에서는 실제 피드를 요청하지 않는다 — 이 인스턴스의 시계는 실제 시간이 아니다"다. 화면용 API 에서 나오면 이 문구가 409 문제 응답의 설명이 된다(platform-R30).

### MeasurementClockAdministration

측정용 시계의 상태 · 앞으로 넘기기. `admin` 의 운영자 API 가 부른다([admin Spec](admin.md#3-공개-인터페이스)). 구현은 `application` 의 `MeasurementClockAdministrationService` 다. 언제나 쓸 수 있고, 앱의 시계가 측정용 시계가 아니면 두 연산 모두 `Off` 다(platform-R82).

```java
public interface MeasurementClockAdministration {
    MeasurementClockStatus status();
    ClockAdvanceResult advance(@Nullable Duration by, @Nullable Instant to);
}

public sealed interface MeasurementClockStatus {
    record Off() implements MeasurementClockStatus {}
    record On(Instant now, Instant startedAt, List<ClockJumpView> jumps) implements MeasurementClockStatus {}
}
public record ClockJumpView(Instant from, Instant to) {}

public sealed interface ClockAdvanceResult {
    record Off() implements ClockAdvanceResult {}
    record Rejected(AdvanceRefusal reason) implements ClockAdvanceResult {}
    record Advanced(MeasurementClockStatus.On status) implements ClockAdvanceResult {}
}
public enum AdvanceRefusal { BOTH_GIVEN, NONE_GIVEN, NOT_POSITIVE, NOT_AHEAD }
```

| 멤버 · 타입 | 뜻 |
|---|---|
| `status()` | 측정용 시계면 지금의 측정 시각 · 출발 시각 · 넘긴 기록(시간 순), 아니면 `Off` |
| `advance(by, to)` | 넘길 길이 `by` 와 도착 시각 `to` 가운데 정확히 하나로 앞으로 넘긴다(platform-R81) |
| `AdvanceRefusal` | 넘기기를 거절한 까닭. 아래 표 |

| `AdvanceRefusal` | 까닭 |
|---|---|
| `BOTH_GIVEN` | 길이와 도착 시각을 둘 다 받았다 |
| `NONE_GIVEN` | 둘 다 없다 |
| `NOT_POSITIVE` | 길이가 0 이하다 |
| `NOT_AHEAD` | 도착 시각이 지금보다 뒤가 아니다 |

관련 규칙: platform-R29.

HTTP 엔드포인트:

| 메서드 · 경로 | 용도 |
|---|---|
| `GET /api/ping` | API 계약 파이프라인(명세에서 프론트엔드 생성 타입까지) 확인(platform-R7) |

요청 · 응답 형식의 정본은 [`api/openapi.json`](../../api/openapi.json)이다([ADR-0020](../adr/0020-screen-api-contract-from-committed-openapi-spec.md)).

### RoundRunner · RoundActivity · RoundBatch · BatchEnd · RoundEnd · RoundSummary · RoundQueue

반복 회차의 실행과 회차 기록 조회. 구현은 `application` 의 `RoundRunService` 하나다(두 역할 공통 — 회차는 작업 역할, 처리 현황 조회는 화면 역할이 쓴다).

```java
public interface RoundRunner {
    void run(String round, Supplier<RoundBatch> batch);
}

public interface RoundActivity {
    RoundSummary recent(String round);
}

public record RoundBatch(int handled, BatchEnd end) {
    public static RoundBatch finished(int handled, int limit);
    public static RoundBatch backedOff(int handled);
    public static RoundBatch stopped(int handled);
}

public enum BatchEnd { FULL, DRAINED, BACKED_OFF, STOPPED }

public enum RoundEnd { DRAINED, BUDGET, BACKED_OFF, STOPPED, FAILED }

public record RoundSummary(long handled, int runs, @Nullable LastRound last) {
    public static final RoundSummary NONE;
    public record LastRound(Instant startedAt, Instant endedAt, int batches, int handled, RoundEnd end) {}
}

public record RoundQueue(String round, long waiting, long deferred, RoundSummary recent) {}
```

| 멤버 | 뜻 |
|---|---|
| `RoundRunner.run(round, batch)` | 회차 하나를 돈다 — 뭉치를 부르고 끝 조건(platform-R131)이 끝내라 할 때까지 되풀이한 뒤 회차 기록을 남긴다(platform-R130 · R132). 트랜잭션을 열지 않는다. 회차 이름의 꼴이 틀리면 뭉치를 부르기 전에 `IllegalArgumentException`(platform-R134). 뭉치가 예외를 던지면 `FAILED` 로 기록하고 그 예외를 다시 던진다 |
| `RoundActivity.recent(round)` | 최근 1시간(`RoundRules.RECENT`) 안에 끝난 회차의 처리 수 합 · 회차 수와 마지막으로 끝난 회차(창 밖이어도, 기록이 있으면) |
| `RoundBatch.finished(handled, limit)` | 멈춤 · 일시 실패 없이 마친 뭉치 — 처리 수가 상한 이상이면 `FULL`, 아니면 `DRAINED`. 상한이 1 미만이면 `IllegalArgumentException` |
| `RoundBatch.backedOff` · `stopped` | 일시 실패가 하나라도 난 뭉치(`BACKED_OFF`) · 회차를 멈추는 경우로 끝난 뭉치(`STOPPED`). 멈추는 경우는 뭉치가 정한다 |
| `RoundQueue` | 회차 하나의 대기 현황 — 남은 수(점유 중 · 미룬 것 포함) · 미룬 수(다시 볼 시각이 아직 오지 않은 것)와 회차 기록의 최근 합. 각 모듈의 처리 현황 조회가 낸다. 음수이거나 미룬 수가 남은 수보다 많으면 `IllegalArgumentException` |

관련 규칙: platform-R130 ~ R134. 판단의 이유는 [ADR-0347](../adr/0347-a-recurring-round-takes-another-batch-of-the-same-size-within-a-time-budget-while-its-queue-has-more.md) · [ADR-0348](../adr/0348-each-round-leaves-a-round-record-in-platform-and-the-operator-screen-shows-backlog-and-recent-throughput-per-round.md)에 있다.

## 4. 내부 구조

### 개관

패키지와 책임:

- (최상위) — §3 의 공개 타입
- `adapter/in/job` — 이벤트 발행 재처리 반복 작업, 회차 기록 지우기 반복 작업
- `adapter/in/web` — API 계약 확인 엔드포인트, 화면용 API 명세 설정, 컨트롤러 오류의 문제 응답
- `adapter/out/persistence` — `domain` 저장 인터페이스의 JDBC 구현. 이벤트 발행 레지스트리 행, 설치된 DB 확장, 측정용 시계의 표, 회차 기록을 읽고 쓴다
- `application` — 아래 주제별 유스케이스와 결선
  - 이벤트 발행: 재처리 유스케이스, 남겨진 발행의 운영 유스케이스, 재처리 설정과 정책 결선
  - 기동 검사와 역할: 역할 검사 결선, DB 확장 요건 검사 결선, 작업 역할의 스케줄링
  - 화면용 API 명세가 담는 경로
  - 앱 시계: 결선과 두 구현(실제 시간 · 측정용 시계), 측정 profile 표시, 측정용 시계의 운영 유스케이스
  - 반복 회차: 회차 실행 · 회차 기록 조회, 회차 기록 지우기
- `domain` — 아래 주제별 판단의 정본과 저장 인터페이스
  - 이벤트 발행: 재처리 대상 · 남겨진 발행 판정과 그 설정 조건, 이벤트를 읽을 수 있는지의 판정, 레지스트리 행 저장 인터페이스
  - 기동 검사: 역할 판정, pgvector 확장 판정과 설치된 확장 저장 인터페이스
  - 앱 시계: 넘긴 기록과 경과 산식, 앱 시계의 기동 판정, 측정용 시계의 상태와 저장 인터페이스
  - 반복 회차: 끝 조건 · 시간 예산 · 창 · 보존 기간 · 회차 이름 꼴의 정본, 회차 기록과 그 저장 인터페이스

협력은 아래와 같다. 그림이 있는 과정의 호출 순서는 그림에 있다.

- **이벤트 발행 재처리** — 작업 역할의 반복 작업 `EventResubmissionJob` 이 `EventResubmissionService` 를 부른다. 서비스는 미완료 발행 가운데 `EventResubmissionPolicy` 가 고른 실패 발행을 재제출하고, 상한에 이른 실패 발행과 읽을 수 없는 실패 발행을 알린다(platform-R1 · R4, 그림 "이벤트 발행 재처리")
- **남겨진 발행의 운영자 처리** — `admin` 의 운영자 API 가 `EventPublicationAdministrationService` 를 부른다. 서비스는 `RegistryRows` 로 레지스트리 행을 읽어 같은 정책으로 남겨진 발행을 가르고, 다시 처리는 Spring Modulith 의 재제출 경로로, 폐기는 `RegistryRows` 의 조건부 삭제로 한다(platform-R14 ~ R16, 그림 "남겨진 발행의 다시 처리" · "남겨진 발행의 폐기")
- **재처리 설정** — `EventResubmissionConfiguration` 이 설정 값(`EventResubmissionProperties`)으로 정책을 만든다. 조건을 어기면 기동이 실패한다(platform-R3)
- **역할 검사** — `RoleConfiguration` 이 켜진 profile 로 `ActiveRoles` 를 만든다. 역할이 하나도 없으면 기동하지 않는다(platform-R8)
- **DB 확장 요건 검사** — `VectorExtensionConfiguration` 이 `DatabaseExtensions` 로 설치된 pgvector 확장의 버전을 읽어 `VectorExtension` 으로 판정한다. 어기면 기동하지 않는다(platform-R19)
- **문제 응답** — `account` 의 보안 진입점과 이 모듈의 `ProblemResponseAdvice` 는 `ProblemResponses` 로 문제 응답을 쓴다(platform-R12)
- **앱 시계의 기동** — `ClockConfiguration` 이 profile 과 `MeasurementClockRows` 의 시계 행을 `ClockStart` 로 판정해 `SystemClock` 이나 `MeasurementClock` 하나를 `AppClock` bean 으로 만든다. 두 구현의 경과 판정은 `ClockJumps` 에 맡긴다(platform-R26 · R27, 그림 "앱 시계의 기동")
- **반복 회차** — 각 모듈의 회차(`run()`)가 `RoundRunner` 에 회차 이름과 뭉치 하나(지금까지의 회차 본문)를 넘긴다. `RoundRunService` 가 뭉치를 부르고 `RoundRules.endAfter` 가 끝내라 할 때까지 되풀이한 뒤 `RoundRunRepository` 에 회차 기록 한 행을 쓴다. 작업 역할의 반복 작업 `ForgetRoundRunsJob` 이 `RoundRunCleanup` 으로 보존 기간이 지난 기록을 지운다(platform-R130 ~ R133)
- **측정용 시계의 넘기기** — `admin` 의 운영자 API 가 `MeasurementClockAdministrationService` 를 부른다. 서비스는 측정용 시계 bean 이 있을 때만 그 시계로 상태를 내고 넘긴다. 넘긴 구간은 시계가 `MeasurementClockRows` 에 먼저 쓴다(platform-R29, 그림 "측정용 시계의 넘기기")
- **실제 시간 요구** — 실제 시간의 외부 요청을 하는 길이 `AppClock.requireRealTime()` 을 부른다. 화면용 API 에서 나온 `RealTimeRequiredException` 은 `ProblemResponseAdvice` 가 409 로 낸다(platform-R30)
- **협력하지 않는 타입** — YAML 원문 읽기 · `CodePoints` · `ProbabilityRange` · `DayRange` 는 다른 구성 요소와 협력하지 않는다. 다른 모듈이 `YamlTextReader` 로 읽은 트리를 `StrictYamlBinding` 으로 바인딩한다

구성 요소의 역할(platform-R9):

| 역할 | 구성 요소 |
|---|---|
| 작업 역할 | `EventResubmissionJob` · `WorkerSchedulingConfiguration` · `ForgetRoundRunsJob` |
| 화면 역할 | `PingController` · `OpenApiConfiguration`(그 bean 인 `SchemaNameCheck` 포함) · `ProblemResponseAdvice` |
| 두 역할 공통 | 나머지. `EventPublicationAdministrationService` · `JdbcRegistryRows` · `VectorExtensionConfiguration` · `JdbcDatabaseExtensions` · `ClockConfiguration` · `MeasurementClockAdministrationService` · `JdbcMeasurementClockRows` · `RoundRunService` · `RoundRunCleanup` · `JdbcRoundRunRepository` 를 포함한다 |

YAML 원문 읽기 타입은 빈이 아니다.

그림 "이벤트 발행 재처리":

```mermaid
sequenceDiagram
    participant J as EventResubmissionJob
    participant S as EventResubmissionService
    participant M as IncompleteEventPublications
    participant P as EventResubmissionPolicy
    participant L as 리스너
    J->>S: resubmit() — 재제출 주기마다, 재시도 없음
    S->>M: resubmitIncompletePublications(필터)
    loop 미완료 발행 전체에서 하나씩 (platform-R38)
        M->>S: 필터에 발행을 넘긴다
        S->>P: decide(상태, 처리 시도, 읽기)
        Note over S,P: 실패 발행만 EventReading 으로 이벤트를 읽어 본다 (platform-R39)
        alt RESUBMIT — 실패 · 읽을 수 있음 · 처리 시도 상한 미만 (platform-R33)
            S-->>M: 통과
            M->>M: 조건부 상태 갱신, 처리 시도 +1 — 다른 인스턴스가 먼저 갱신했으면 건너뜀 (platform-R34 · R40)
            M-)L: 재제출 — 처리 끝을 기다리지 않는다 (platform-R41)
        else EXHAUSTED · UNREADABLE
            S->>S: 발행 ID 를 종류별로 모은다 (platform-R33)
            S-->>M: 거름
        else SKIP — 실패 발행이 아니다
            S-->>M: 거름
        end
    end
    opt 모은 ID 가 있다
        S->>S: 두 종류를 따로 세어 경고 로그 한 줄 (platform-R35)
    end
```

그림 "남겨진 발행의 다시 처리" — 트랜잭션을 열지 않는다(platform-R51):

```mermaid
sequenceDiagram
    participant A as admin 운영자 API
    participant S as EventPublicationAdministrationService
    participant R as RegistryRows
    participant M as IncompleteEventPublications
    participant P as EventResubmissionPolicy
    participant L as 리스너
    A->>S: resubmit(ids)
    alt ids 가 MAX_BATCH 를 넘는다
        S-->>A: OverLimit — 아무것도 하지 않는다 (platform-R50)
    else 그 밖
        S->>R: findByIds(ids) — 결과의 까닭을 가르는 데만 쓴다
        S->>M: resubmitIncompletePublications(필터)
        loop 미완료 발행 전체에서 하나씩
            M->>S: 필터에 발행을 넘긴다
            opt 고른 ID 다
                S->>P: decide(상태, 처리 시도, 읽기)
            end
            opt 판정이 EXHAUSTED 다 (platform-R45)
                S-->>M: 통과
                M->>M: 조건부 상태 갱신, 처리 시도 +1 (platform-R40 · R45)
                M-)L: 재제출 — 처리 끝을 기다리지 않는다 (platform-R41)
            end
        end
        S-->>A: Processed — UUID 순으로 ID 마다 ResubmissionOutcome (platform-R45)
    end
```

그림 "남겨진 발행의 폐기" — 트랜잭션을 열지 않는다(platform-R51):

```mermaid
sequenceDiagram
    participant A as admin 운영자 API
    participant S as EventPublicationAdministrationService
    participant R as RegistryRows
    participant P as EventResubmissionPolicy
    A->>S: discard(ids)
    alt ids 가 MAX_BATCH 를 넘는다
        S-->>A: OverLimit — 아무것도 하지 않는다 (platform-R50)
    else 그 밖
        S->>R: findByIds(ids)
        loop 고른 ID 마다, UUID 순
            alt 행이 없다
                S->>S: NOT_FOUND
            else 행이 있다
                S->>P: stranded(상태, 처리 시도, 읽기) — 상태가 빈 행은 묻지 않는다 (platform-R55)
                alt 남겨진 발행이 아니다
                    S->>S: NOT_STRANDED
                else 남겨진 발행이다 (platform-R52)
                    S->>R: deleteIfUnchanged — 상태 · 처리 시도 · 이벤트 종류가 그대로일 때만 지운다 (platform-R48)
                    alt 지웠다
                        S->>S: 경고 로그 한 줄, DISCARDED (platform-R49)
                    else 읽은 뒤 바뀌었다
                        S->>S: CHANGED (platform-R48)
                    end
                end
            end
        end
        S-->>A: Processed — ID 마다 DiscardOutcome
    end
```

그림 "앱 시계의 기동" — 기동 때, 마이그레이션 뒤에 bean 메서드 하나만 등록된다(platform-R70):

```mermaid
sequenceDiagram
    participant G as ClockConfiguration
    participant R as MeasurementClockRows
    participant T as ClockStart
    alt 측정 profile 이 아니다
        G->>R: exists()
        G->>T: requireNoMeasurementRow
        alt 시계 행이 있다
            T-->>G: IllegalStateException — 기동하지 않는다 (platform-R73)
        else 없다
            G->>G: SystemClock — 실제 시간 (platform-R73)
        end
    else 측정 profile 이다
        G->>R: load()
        G->>T: measurement(역할, 상태)
        alt 두 역할이 아니거나 시계 행이 없다
            T-->>G: IllegalStateException — 할 일을 알리며 기동하지 않는다 (platform-R74)
        else 통과
            opt 대응 실제 시각이 비었다
                G->>R: anchor(실제 지금) — 비었을 때만 채운다 (platform-R75)
                G->>R: load()
                G->>T: measurement(역할, 상태) — 다시 판정
            end
            G->>G: MeasurementClock, WARN 로그 한 줄 (platform-R74)
        end
    end
```

그림 "측정용 시계의 넘기기":

```mermaid
sequenceDiagram
    participant A as admin 운영자 API
    participant S as MeasurementClockAdministrationService
    participant C as MeasurementClock
    participant R as MeasurementClockRows
    A->>S: advance(by, to)
    alt 측정용 시계 bean 이 없다
        S-->>A: Off (platform-R82)
    else 둘 다 받았거나 둘 다 없다
        S-->>A: Rejected BOTH_GIVEN · NONE_GIVEN (platform-R81)
    else 하나만 받았다
        S->>C: advanceBy(by) 또는 advanceTo(to)
        Note over C: synchronized — 넘기기는 한 번에 하나 (platform-R127)
        C->>C: 길이 > 0, 도착 시각 > 넘기는 순간의 지금 (platform-R81)
        alt 어긴다
            C-->>S: Rejected NOT_POSITIVE · NOT_AHEAD (platform-R81)
        else 통과
            C->>R: addJump(넘기기 전 → 넘긴 뒤) — DB 에 먼저 쓴다 (platform-R76)
            Note over C,R: 쓰기가 실패하면 예외이고 메모리의 넘긴 기록은 그대로다 (platform-R76)
            C->>C: 메모리의 넘긴 기록을 바꾼다 (platform-R76)
            C-->>S: Advanced(지금의 상태)
        end
        S-->>A: 결과
    end
```

#### 발행 상태와 재처리

이벤트 발행의 상태와 그 전이는 Spring Modulith 가 갖는다. 이 모듈의 규칙이 정하는 전이에 식별자를 달았다.

```mermaid
stateDiagram-v2
    [*] --> PUBLISHED: 발행 — 처리 시도 1 (platform-R34)
    PUBLISHED --> PROCESSING: 리스너 처리 시작
    PROCESSING --> COMPLETED: 처리 성공
    PROCESSING --> FAILED: 리스너 실패
    FAILED --> RESUBMITTED: 재제출 — 이벤트를 읽을 수 있고 처리 시도 6 미만, 시도 +1 (platform-R33 · R34 · R39)
    RESUBMITTED --> PROCESSING: 리스너 다시 처리
    PUBLISHED --> FAILED: 멈춤 기준 30분 (platform-R36)
    PROCESSING --> FAILED: 멈춤 기준 30분 (platform-R36)
    RESUBMITTED --> FAILED: 멈춤 기준 30분 (platform-R36)
    FAILED --> FAILED: 처리 시도 6 이상이거나 이벤트를 읽을 수 없음 — 재처리 작업은 다시 처리하지 않고 경고 로그 (platform-R33 · R35)
    FAILED --> RESUBMITTED: 운영자 다시 처리 — 상한에 이르고 이벤트를 읽을 수 있는 발행, 시도 +1 (platform-R45)
    FAILED --> [*]: 운영자 폐기 — 남겨진 발행 (platform-R48)
    COMPLETED --> [*]: 바로 지운다 (platform-R5)
```

읽을 수 없는 발행(platform-R53)의 두 경우는 재처리에서 다르게 드러난다.

- 이벤트 클래스가 없는 발행은 Spring Modulith 가 미완료 발행을 읽을 때 버린다. 재처리 작업 · 멈춤 감시에 나타나지 않고, 행을 읽을 때마다 알 수 없는 종류의 경고만 남는다
- 본문을 읽을 수 없는 발행은 멈춤 감시를 받는다. 실패 상태면 재처리 작업이 읽어 보고 건너뛰며 그 경고 줄(platform-R35)에 나온다

두 경우 모두 운영자의 목록에는 레지스트리 행을 직접 읽어 나온다(platform-R44).

### 들어오는 쪽

| 진입점 | 구성 요소 | 계기 | 내용 |
|---|---|---|---|
| 이벤트 발행 재처리, 반복 작업 ID `event-publication-resubmission` | `EventResubmissionJob` | 재제출 주기(§7, 기본 5분)마다 | 미완료 발행에서 다시 처리할 것을 재제출하고, 상한에 이른 것과 이벤트를 읽을 수 없는 것을 알린다(platform-R1 · R4). 여러 인스턴스가 함께 돌아도 같은 발행은 한 곳에서만 재제출된다(platform-R40). 재시도하지 않는다. 실패하면 다음 회차가 재시도다 |
| 남겨진 발행의 운영 기능 | `EventPublicationAdministrationService` | 공개 운영 API 호출(`admin` 의 운영자 요청, 화면 역할) | 목록 · 다시 처리 · 폐기(platform-R14 ~ R16). 트랜잭션을 열지 않는다(platform-R51) |
| 재처리 설정 검사 | `EventResubmissionConfiguration` | 기동 | 재제출 주기와 멈춤 기준의 조건을 확인한다(platform-R3) |
| 역할 검사 | `RoleConfiguration` | 기동 | 켜진 profile 로 역할을 정하고, 하나도 없으면 기동하지 않는다(platform-R8) |
| DB 확장 요건 검사 | `VectorExtensionConfiguration` | 기동(마이그레이션 뒤) | 설치된 pgvector 확장의 버전을 읽어, 요건을 어기면 기동하지 않는다(platform-R19) |
| 앱 시계 | `ClockConfiguration` | 기동(마이그레이션 뒤) | profile 과 시계 행으로 앱 시계 하나를 만든다(platform-R26 · R27, 그림 "앱 시계의 기동") |
| 측정용 시계의 운영 기능 | `MeasurementClockAdministrationService` | 공개 운영 API 호출(`admin` 의 운영자 요청, 화면 역할) | 상태 · 앞으로 넘기기(platform-R29). 측정용 시계가 아니면 `Off` 다. 넘기기는 하나씩 한다(platform-R127) |
| 반복 회차 | `RoundRunService` | 각 모듈 회차의 `run()`(작업 역할), 처리 현황 조회(화면 역할) | 뭉치를 끝 조건까지 되풀이하고 회차 기록을 남긴다 · 최근 합을 낸다(platform-R130 ~ R132) |
| 회차 기록 지우기, 반복 작업 ID `forget-round-runs` | `ForgetRoundRunsJob` | 하루마다 | `RoundRunCleanup` 으로 끝난 지 2일이 지난 회차 기록을 지운다(platform-R133). 재시도하지 않는다 |
| 작업 역할의 스케줄링 | `WorkerSchedulingConfiguration` | 기동(작업 역할) | Spring 스케줄링을 켠다. Spring Modulith 의 멈춤 감시(platform-R36)가 이것으로 돈다(platform-R9) |
| API 계약 확인 | `PingController` | `GET /api/ping` | platform-R7 |
| 화면용 API 명세 | `OpenApiConfiguration` | 명세 생성 | 명세의 고정 값과 속성 규칙, 운영자 경로 연산과 세션 경로 연산의 401 · 403 · 429 문제 응답, 연산 ID 의 겹침 검사(platform-R6 · R129) |
| 스키마 이름 겹침 검사 | `SchemaNameCheck` | 명세 생성(생성기의 변환기 사슬) | 생성 한 번 동안 스키마 정의의 이름과 타입을 기록하고, 생성 끝에서 겹침 · 보지 못한 스키마를 대조한다(platform-R128). 기록은 생성 시작부터 끝까지 그 스레드에 둔다 |
| 컨트롤러 오류 | `ProblemResponseAdvice` | 컨트롤러 예외 | 컨트롤러 예외를 문제 응답으로 쓴다(platform-R12). 다른 모듈의 조언이 먼저 받는다(platform-R107) |

### `application`

- `EventResubmissionService` — 재처리 유스케이스. 미완료 발행을 정책으로 골라 재제출하고, 상한에 이른 · 읽을 수 없는 실패 발행을 알린다. 트랜잭션을 열지 않고, 발행의 상태 갱신은 Spring Modulith 가 한다(platform-R1 · R4)
- `EventPublicationAdministrationService` — 공개 운영 API `EventPublicationAdministration` 의 구현. 목록 · 다시 처리 · 폐기를 한다(platform-R14 ~ R16)
- `EventResubmissionConfiguration` — 설정 값으로 정책을 만든다. 설정 조합이 조건을 어기면 기동이 실패한다(platform-R3)
- `EventResubmissionProperties` — 재처리 설정 키(`yozmnews.events`, §7)
- `RoleConfiguration` — 켜진 profile 로 `ActiveRoles` 를 만든다(platform-R8)
- `VectorExtensionConfiguration` — 설치된 pgvector 확장을 판정하는 결선. 빈을 만들 때 판정한다(platform-R19)
- `WorkerSchedulingConfiguration` — 작업 역할에서 Spring 스케줄링을 켠다. 스케줄링을 켜는 곳은 이것 하나다(platform-R9)
- `OpenApiPathsConfiguration` — 화면용 API 명세가 담는 경로를 `ApiPaths.API` 로 springdoc 설정에 넣는다. 두 역할 공통이라 작업 역할만 켠 프로세스의 명세도 같은 경로만 담는다(platform-R6 · platform-R21)
- `ClockConfiguration` — 앱 시계의 결선. main 소스에서 실제 시간의 원천(`InstantSource.system()`)을 만드는 유일한 곳이다. bean 메서드 둘이 profile 로 갈려 언제나 하나만 등록된다. `@Profile("!measurement")` 의 `SystemClock` 과 `@MeasurementOnly` 의 `MeasurementClock` 이다(platform-R26 · R27, 그림 "앱 시계의 기동")
- `SystemClock` — 실제 시간의 `AppClock`. 경과 판정은 넘긴 기록 없는 `ClockJumps.NONE` 에 맡긴다(platform-R26)
- `MeasurementClock` — 측정용 시계의 `AppClock`. 지금의 산식과 넘기기를 갖는다(platform-R27 · R29, 그림 "측정용 시계의 넘기기")
- `MeasurementOnly` — 측정 profile 에서만 켜는 구성요소의 메타 애너테이션(`@Profile`). 상수 `PROFILE = "measurement"` 가 profile 이름의 정본이다. 다른 `@Profile` 이 달린 구성요소에는 달지 않는다(platform-R27)
- `RoundRunService` — `RoundRunner` · `RoundActivity` 의 구현. 트랜잭션 · 역할 애너테이션이 없다. 기록은 한 문장 쓰기라 따로 트랜잭션을 열지 않고, 기록을 만들거나 쓰지 못하면 오류 로그를 남기고 삼킨다(platform-R130 ~ R132)
- `RoundRunCleanup` — 회차 기록 지우기 유스케이스(platform-R133)
- `MeasurementClockAdministrationService` — 공개 운영 API `MeasurementClockAdministration` 의 구현. 측정용 시계 bean 이 없으면 `Off` 이고, 인자 개수(정확히 하나)를 보고 나머지는 측정용 시계에 맡긴다(platform-R29)

### `domain`

- `EventResubmissionPolicy` — 재처리 대상과 남겨진 발행 판정의 정본. 상태 · 처리 시도 · 이벤트를 읽을 수 있는지로 재처리 판정(`EventResubmissionPolicy.Decision`)과 남겨진 까닭을 정한다. 만들 때 재제출 주기와 멈춤 기준의 조건을 확인한다(platform-R1 · platform-R3 · platform-R16). Spring Modulith 의 `EventPublication` 상태를 `default` 없는 망라 `switch` 로 분기한다. `domain` 이 교체하지 않는 프레임워크의 타입을 쓰는 근거는 [ADR-0037](../adr/0037-domain-may-use-non-replaceable-framework-types.md)이다
- `ActiveRoles` — 이 프로세스가 맡는 역할. 역할 판정의 정본이다(platform-R8)
- `VectorExtension` — 설치된 pgvector 확장. 확장 이름 · 최소 버전 상수와 버전 비교 규칙을 갖는 판정의 정본이다(platform-R19)
- `DatabaseExtensions` — 설치된 DB 확장의 버전을 읽는 저장 인터페이스(platform-R19)
- `EventReading` — 이벤트를 읽을 수 있는지의 판정 정본(platform-R16)
- `RegistryRows` — 이벤트 발행 레지스트리의 행을 읽고, 읽은 그대로일 때만 지우는 저장 인터페이스(platform-R15 · platform-R16)
- `ClockJumps` — 넘긴 기록과 경과 산식의 정본. 넘긴 구간(`Jump`)은 시간 순이고 겹치지 않는다(platform-R28)
- `ClockStart` — 앱 시계의 기동 판정 정본. profile 이름은 인자로 받는다(platform-R27)
- `MeasurementClockState` — 측정용 시계의 저장된 상태(출발 시각 · 대응 실제 시각 · 넘긴 기록)
- `MeasurementClockRows` — 시계 행과 넘긴 기록을 읽고 쓰는 저장 인터페이스(§6)
- `RoundRules` — 반복 회차의 정본. 시간 예산(`LENGTH`) · 처리량 창(`RECENT`) · 회차 기록 보존 기간(`KEEP`) · 회차 이름 꼴(`NAME`)과 끝난 뭉치 뒤 회차를 끝낼 까닭의 판정(`endAfter` — `BatchEnd` 를 default 없는 망라 `switch` 로 분기)(platform-R131 · R134)
- `RoundRun` — 끝난 회차 하나의 기록
- `RoundRunRepository` — 회차 기록을 쓰고 · 최근 합을 읽고 · 지우는 저장 인터페이스(§6)
- 그 밖의 값: `EventResubmissionPolicy.Decision` · `RegistryRows.RegistryRow` · `ClockJumps.Jump`
- 저장 단위: 측정용 시계의 시계 행과 넘긴 기록, 회차 기록(§6). 그 밖의 자기 테이블은 없다

### 나가는 쪽

포트가 없다. 이벤트 발행 레지스트리(Spring Modulith)와 반복 작업(JobRunr)은 프레임워크다. 아래 저장 인터페이스의 구현이 `adapter/out/persistence` 에서 표(§6)를 직접 읽고 쓴다.

| 저장 인터페이스 | 구현 | 읽고 쓰는 것 |
|---|---|---|
| `RegistryRows` | `JdbcRegistryRows` | 이벤트 발행 레지스트리 행 |
| `DatabaseExtensions` | `JdbcDatabaseExtensions` | 시스템 카탈로그의 설치된 확장 |
| `MeasurementClockRows` | `JdbcMeasurementClockRows` | 측정용 시계의 표 |
| `RoundRunRepository` | `JdbcRoundRunRepository` | 회차 기록. 최근 합과 마지막 회차를 한 문장으로 읽는다 |

신뢰할 수 없는 입력과 그 방어 규칙:

| 입력 | 규칙 |
|---|---|
| 레지스트리 행의 이벤트 본문 | platform-R53 · R54 |
| 운영자가 고른 발행 ID | platform-R50 |
| 운영자의 넘기기 입력 | platform-R81 |
| YAML 원문 | platform-R17 |
| LLM 출력 원문 | platform-R31 |
| 외부 API 의 응답 본문 | §3 `CappedBody` |

#### 다른 모듈

다른 모듈에 의존하지 않는다. 역할 애너테이션처럼 여러 모듈의 진입점이 쓰는 것은 이 모듈의 공개 타입이다([ADR-0042](../adr/0042-app-roles-as-web-worker-profiles-marked-by-platform-annotations.md)).

## 5. 규칙과 불변식

### 이벤트 발행 재처리

모듈 사이 이벤트는 Spring Modulith 이벤트 발행 레지스트리(JDBC)에 기록된다. 판단의 이유는 [ADR-0023](../adr/0023-jobrunr-oss-framework-schema-and-event-resubmission.md)에 있다.

- **platform-R1** — 재처리 작업이 다시 처리하는 발행, 처리 시도의 상한, 남은 실패 발행의 알림을 덮는다.
  - platform-R33 — 다시 처리하는 발행
  - platform-R34 — 처리 시도의 상한
  - platform-R35 — 남은 실패 발행의 경고 로그
- **platform-R2** — 처리 도중 멈춘 발행을 덮는다.
  - platform-R36 — 멈춘 발행을 실패로 바꾸기
  - platform-R37 — 세 상태의 멈춤 기준
- **platform-R3** — 재제출 주기와 멈춤 기준은 0 보다 길고, (처리 시도 상한 − 1) × 재제출 주기가 멈춤 기준보다 짧아야 한다. 기동 때 확인하고 어기면 기동하지 않는다
- **platform-R4** — 재처리 작업이 발행을 고르고 재제출하는 방법을 덮는다.
  - platform-R38 — 미완료 발행 전체에서 고르기
  - platform-R39 — 재제출 전에 이벤트를 읽어 보기
  - platform-R40 — 한 곳에서만 재제출
  - platform-R41 — 리스너의 처리 끝을 기다리지 않음
- **platform-R5** — 완료된 발행은 바로 지운다. 실패한 발행은 운영자가 폐기할 때까지(platform-R48) 남는다. 이 보존 기간은 [data-model.md "보존 정책"](../data-model.md#보존-정책)의 이벤트 발행 기록 행이다
- **platform-R20** — 리스너 · 반복 작업을 다른 패키지로 옮기는 변경이 같은 변경에 두는 Flyway 마이그레이션을 덮는다.
  - platform-R42 — 미완료 발행의 리스너 ID
  - platform-R43 — 옮긴 반복 작업의 남은 작업 행
- **platform-R33** — 재처리 작업이 다시 처리하는 것은 리스너가 실패한(`FAILED`) 발행 가운데 이벤트를 읽을 수 있고(platform-R53) 처리 시도가 상한(platform-R34)에 이르지 않은 것뿐이다.
  - 처리 시도가 상한에 이른 실패 발행은 다시 처리하지 않고 실패로 남긴다
  - 이벤트를 읽을 수 없는 실패 발행은 처리 시도와 상관없이 다시 처리하지 않는다
  - 남은 두 종류는 운영자가 처리한다(platform-R45 · R48)
- **platform-R34** — 한 발행의 총 처리 시도 상한은 6회(`EventResubmissionPolicy.MAX_ATTEMPTS`)이고, 최초 처리 1회와 재제출 5회다. 발행의 처리 시도 수는 저장 때 1 이고 재제출마다 1 씩 는다
- **platform-R35** — 상한에 이른 실패 발행이나 이벤트를 읽을 수 없는 실패 발행이 남아 있는 동안, 재처리 작업은 돌 때마다 두 종류의 발행 ID 를 따로 세어 경고 로그 한 줄로 알린다
- **platform-R36** — 처리 도중 멈춘 발행은 Spring Modulith 의 멈춤 감시가 실패로 바꾸고, 그 뒤 재처리 작업이 다시 처리한다(platform-R33).
  - 멈춤은 발행 시각에서 멈춤 기준 시간(30분)이 지났는지로 판정한다
  - 감시는 작업 역할에서만 돈다(platform-R59)
- **platform-R37** — 멈춤 기준은 발행 · 처리 중 · 재제출 세 상태에 같은 값이다
- **platform-R38** — 재처리 작업은 미완료 발행 전체를 읽어 고른다. 상한에 이른 실패 발행이 쌓여도 새 실패 발행이 밀리지 않는다
- **platform-R39** — 고르는 필터는 조건부 갱신 전에 실패 발행의 이벤트를 읽어 본다. 읽지 못한 발행은 갱신 · 재제출하지 않는다.
  - 그 발행의 처리 시도는 늘지 않는다
  - 본문을 읽을 수 없는 발행이 재제출 도중 예외로 그 회차의 나머지를 끊지 않는다
- **platform-R40** — 같은 발행은 여러 인스턴스가 동시에 재처리해도 한 곳에서만 재제출된다. Spring Modulith 의 조건부 상태 갱신이 막는다
- **platform-R41** — 재제출은 리스너의 처리 끝을 기다리지 않는다
- **platform-R42** — 리스너를 다른 패키지로 옮기는 변경은 같은 변경에 Flyway 마이그레이션을 두어, 완료되지 않은 발행의 리스너 ID 를 옛 ID 에서 새 ID 로 바꾼다. 리스너 ID 는 Spring 의 기본 ID(클래스 전체 이름 · 메서드 · 인자 타입)다. 판단의 이유는 [ADR-0113](../adr/0113-moving-listeners-or-jobs-between-modules-migrates-pending-publication-listener-ids-and-drops-pending-jobs-of-the-old-class.md)에 있다
  - 리스너 하나가 둘로 나뉘면 남은 행을 새 리스너마다 하나씩 되도록 복제한다
- **platform-R43** — 반복 작업을 다른 패키지로 옮기는 변경은 같은 변경의 Flyway 마이그레이션으로 옮긴 반복 작업의 남은 예약 · 대기 작업 행을 지운다

### 남겨진 발행의 운영자 처리

판단의 이유는 [ADR-0050](../adr/0050-operator-resubmits-once-or-discards-stranded-event-publications-read-from-registry.md)에 있다.

- **platform-R14** — 남겨진 발행의 목록과 다시 처리를 덮는다.
  - platform-R44 — 목록
  - platform-R45 — 다시 처리
  - platform-R46 — 처리 시도를 되돌리지 않음
  - platform-R47 — 재제출 직후의 멈춤 판정
- **platform-R15** — 남겨진 발행의 폐기와, 다시 처리 · 폐기가 한 번에 받는 크기와 트랜잭션을 덮는다.
  - platform-R48 — 폐기
  - platform-R49 — 폐기의 기록
  - platform-R50 — 한 번에 받는 발행 수
  - platform-R51 — 트랜잭션
- **platform-R16** — 남겨진 발행의 판정과 레지스트리 행을 읽는 방법을 덮는다.
  - platform-R52 — 남겨진 발행
  - platform-R53 — 읽을 수 없는 발행
  - platform-R54 — 이벤트 내용의 쓰임
  - platform-R55 — 빈 칸이 있는 행
- **platform-R44** — 운영자는 남겨진 발행을 발행 시각 오름차순(같으면 ID 순)으로 앞쪽 최대 500건(`EventPublicationAdministration.MAX_BATCH`)과 전체 건수로 본다. 발행마다 `StrandedPublication` 의 칸(§3)을 내고, 이벤트 내용은 내지 않는다
- **platform-R45** — 다시 처리는 고른 발행 가운데 상한에 이르고 이벤트를 읽을 수 있는 것을 지금 한 번 재제출한다.
  - 재처리 작업과 같은 재제출 경로 · 조건부 갱신(platform-R40)을 거치고 처리 시도는 1 늘어난다
  - 재제출은 리스너의 처리 끝을 기다리지 않는다(platform-R41)
  - 결과는 고른 발행마다 `RESUBMITTED` · `NOT_EXHAUSTED` · `UNREADABLE` · `NOT_FOUND` 다(§3 `ResubmissionOutcome`)
- **platform-R46** — 다시 처리는 처리 시도를 되돌리지 않는다. 다시 실패한 발행은 곧바로 상한에 이른 발행으로 남고, 재처리 작업은 다루지 않는다
- **platform-R47** — 재제출 직후의 다시 처리를 막지 않는다. 멈춤 감시는 발행 시각으로 판정하므로(platform-R36) 운영자가 재제출한 발행은 처리 중이어도 다음 감시 회차에 실패로 바뀔 수 있다. 같은 발행이 동시에 처리되면 리스너 멱등이 결과를 지킨다
- **platform-R48** — 폐기는 고른 발행 가운데 남겨진 발행을, 읽은 상태 · 처리 시도 · 이벤트 종류가 그대로일 때만 레지스트리에서 지운다. 폐기는 되돌릴 수 없다. 결과는 고른 발행마다 `DISCARDED` · `NOT_STRANDED` · `CHANGED` · `NOT_FOUND` 다(§3 `DiscardOutcome`)
- **platform-R49** — 폐기 기록은 따로 두지 않는다. 지운 발행마다 경고 로그 한 줄을 남기고, 이벤트 내용은 남기지 않는다. 로그에 싣는 칸은 `StrandedPublication`(§3)의 `id` · `reason` · `eventType` · `listenerId` · `publishedAt` · `completionAttempts` 다
- **platform-R50** — 다시 처리 · 폐기는 한 번에 500건(`EventPublicationAdministration.MAX_BATCH`)까지 받는다. 넘으면 아무것도 하지 않는다
- **platform-R51** — 다시 처리 · 폐기는 트랜잭션을 열지 않는다. 재제출의 상태 갱신은 Spring Modulith 가 하고, 폐기는 행마다 문장 하나다
- **platform-R52** — 남겨진 발행은 상한에 이른 발행(platform-R33 의 판정)과 읽을 수 없는 발행(platform-R53)이다. 판정의 정본은 `EventResubmissionPolicy` 다
- **platform-R53** — 읽을 수 없는 발행은 완료되지 않았고 아래 가운데 하나인 발행이다. 상태 · 처리 시도와 상관없다. 읽기 결과로 판정하는 정본은 `EventReading` 이다
  - 이벤트 클래스를 Spring Modulith 와 같은 클래스 로더로 로드할 수 없다
  - 본문을 그 클래스로 Spring Modulith 와 같은 직렬화기(`EventSerializer`)로 읽을 수 없다. 예외가 나거나 값이 없는 경우다
- **platform-R54** — 레지스트리 행의 이벤트 내용은 읽을 수 있는지의 판정에만 읽고 응답 · 로그에 싣지 않는다
- **platform-R55** — 레지스트리 행의 처리 시도가 비었으면 0 으로 읽는다. 상태가 빈 행은 남겨진 발행이 아니다

### 역할

판단의 이유는 [ADR-0042](../adr/0042-app-roles-as-web-worker-profiles-marked-by-platform-annotations.md)에 있다.

- **platform-R8** — 앱 역할과 그것을 켜는 profile 을 덮는다.
  - platform-R56 — 역할과 profile
  - platform-R57 — 역할이 하나도 없을 때
- **platform-R9** — 구성요소의 역할 소속과 역할에 따른 설정 · 주기 실행을 덮는다.
  - platform-R58 — 화면 역할
  - platform-R59 — 작업 역할
  - platform-R60 — 두 역할 공통
  - platform-R61 — 이벤트 리스너
  - platform-R62 — 한 구성요소에 역할 하나
  - platform-R63 — 역할이 켜는 설정
  - platform-R64 — 주기 실행
- **platform-R56** — 앱 역할은 Spring profile `web`(화면 역할) · `worker`(작업 역할) 둘이다.
  - 두 profile 을 함께 켜면 한 프로세스가 두 역할을 다 한다
  - 역할 profile 을 하나도 켜지 않으면(활성 profile 이 없으면) 기본 profile 로 두 역할을 함께 한다
- **platform-R57** — 다른 profile 만 켜 역할이 하나도 켜지지 않으면 기동하지 않고, 켜는 방법(예: `--spring.profiles.active=local,web,worker`)을 알린다. 판정의 정본은 `ActiveRoles` 다
- **platform-R58** — 화면 역할에는 각 모듈 `adapter/in/web` 의 구성요소(화면용 API 컨트롤러 · 명세 설정)가 속한다. 구성요소에 `@WebRole` 을 단다
- **platform-R59** — 작업 역할에는 아래가 속한다. 구성요소에는 `@WorkerRole` 을 단다
  - 각 모듈 `adapter/in/job` 의 구성요소. 작업 진입점이고 반복 작업 등록을 포함한다
  - JobRunr 작업 서버
  - 프리셋 기동 대조
  - 평가기 키 기동 검사 · 임베더 기동 검사
  - 운영 임베더(`evaluation` 의 로컬 모델 · 외부 구현의 결선)
  - Spring 스케줄링과 멈춤 감시
- **platform-R60** — 아래는 두 역할 공통이다
  - 애플리케이션 서비스 · 도메인 · 저장소
  - 작업 등록(`JobScheduler`)
  - 피드 요청 관문과 같은 언론사 요청 예약
  - 이벤트 리스너(platform-R61)
  - 기본 태그 체계의 기동 검증 · 첫 기동 적재
  - Flyway 마이그레이션
  - 관리 엔드포인트(health)
  - 역할 검사, DB 확장 요건 검사
  - 보안 구성([account Spec](account.md#보안-구성) account-R4)
- **platform-R61** — 이벤트 리스너에는 역할을 달지 않는다. 리스너는 발행한 프로세스에서 돈다. 재제출한 발행의 리스너는 재제출한 프로세스에서 돈다. 재처리 작업이 재제출하면 작업 역할, 운영자가 다시 처리하면 화면 역할이다
- **platform-R62** — 한 구성요소가 두 역할을 함께 달지 않는다
- **platform-R63** — 역할이 켜는 설정은 작업 역할 설정 파일(§7)에만 두고, 기본은 꺼진 값이다. 역할끼리 같은 키를 다르게 쓰지 않는다
- **platform-R64** — 주기 실행은 JobRunr 반복 작업으로 둔다. Spring 스케줄링은 작업 역할에서만 켜지므로, 공통 구성요소의 `@Scheduled` 는 화면 역할만 켠 프로세스에서 돌지 않는다

### DB 확장

- **platform-R19** — pgvector 확장의 요건과 그 확인 · 설치를 덮는다.
  - platform-R65 — 요건
  - platform-R66 — 버전 비교
  - platform-R67 — 요건을 어길 때
  - platform-R68 — 확인하는 때
  - platform-R69 — 설치
- **platform-R65** — 앱은 DB 에 pgvector 확장(`vector`)이 설치되어 있고 설치 버전이 0.8(`VectorExtension.MINIMUM_VERSION`) 이상이어야 기동한다. 최소 버전의 근거는 [ADR-0027](../adr/0027-pgvector-for-vector-storage.md)이다
- **platform-R66** — 버전은 점으로 나눈 숫자 성분을 앞에서부터 견주고, 짧은 쪽의 없는 성분은 0 이다(`0.8` = `0.8.0` < `0.10.0`)
- **platform-R67** — 확장이 없거나, 버전을 숫자 성분으로 읽을 수 없거나, 0.8 보다 낮으면 기동하지 않고 할 일을 알린다. 할 일은 확장을 설치하거나 최소 버전 이상으로 올리는 것이다
- **platform-R68** — 확인은 마이그레이션 뒤에, 두 역할 모두에서 한다. 통과하면 설치 버전을 INFO 로그 한 줄로 남긴다
- **platform-R69** — 설치는 마이그레이션이 한다. 확장이 이미 있으면 건너뛰고, 버전 · 스키마를 정하지 않는다. 앱 계정이 superuser 가 아니면 DBA 가 먼저 설치해 둔다([배포와 운영 "서비스"](../operations/deployment.md#서비스))

### 앱 시계

판단의 이유는 [ADR-0250](../adr/0250-the-apps-now-comes-from-one-appclock-bean-that-is-not-a-java-time-clock.md) · [ADR-0251](../adr/0251-the-measurement-clock-starts-only-with-the-measurement-profile-and-a-clock-row-and-moves-forward-through-the-operator-api.md) · [ADR-0252](../adr/0252-the-stall-and-duration-of-work-in-progress-are-measured-as-elapsed-time-without-the-jumps-of-the-clock.md) · [ADR-0253](../adr/0253-the-measurement-clock-does-not-collect-feeds.md)에 있다.

- **platform-R26** — 앱의 지금을 읽는 자리와 시계 bean 의 꼴을 덮는다.
  - platform-R70 — 실제 시간의 원천
  - platform-R71 — 시계를 받는 타입
  - platform-R72 — 시계 bean 의 꼴
- **platform-R27** — 측정용 시계가 뜨는 조건과 그 시계의 지금 · 상태 · 범위를 덮는다.
  - platform-R73 — 실제 시간의 시계가 뜨는 조건
  - platform-R74 — 측정용 시계가 뜨는 조건
  - platform-R75 — 측정용 시계의 지금
  - platform-R76 — 측정용 시계의 상태 저장
  - platform-R77 — 앱 밖의 시간
- **platform-R28** — 넘긴 시간을 뺀 경과와 그것으로 재는 자리를 덮는다.
  - platform-R78 — 경과
  - platform-R79 — 경과에서 시각 구하기
  - platform-R80 — 진행 중 작업의 경과
- **platform-R29** — 측정용 시계를 앞으로 넘기는 운영을 덮는다.
  - platform-R81 — 넘기기
  - platform-R82 — 측정용 시계가 아닐 때
  - platform-R127 — 넘기기가 겹치지 않음
- **platform-R30** — 실제 시간의 외부 요청을 하는 길은 요청 전에 `AppClock.requireRealTime()` 을 부른다. 앱의 시각이 실제 시간이 아니면 `RealTimeRequiredException` 이고, 화면용 API 에서는 `ProblemResponseAdvice` 가 409 문제 응답(`about:blank`, detail = `RealTimeRequiredException.MESSAGE`)으로 낸다
- **platform-R70** — 앱의 지금은 `AppClock` bean 하나에서 읽는다. main 소스에서 실제 시간의 원천을 만드는 곳은 `ClockConfiguration` 하나다(ArchUnit `ClockSourceTests`).
  - 그 밖의 main 클래스가 부르거나 메서드 참조로 쓰지 않는 것은 `InstantSource.system()` · `Clock.systemUTC()` · `Clock.systemDefaultZone()` · `Clock.system(ZoneId)`, 인자 없는 또는 시간대만 받는 `now()`(`Instant` · `LocalDate` · `LocalDateTime` · `LocalTime` · `ZonedDateTime` · `OffsetDateTime` · `OffsetTime` · `Year` · `YearMonth` · `MonthDay`), `System.currentTimeMillis()`, 인자 없는 `java.util.Date` 생성자다
  - 실제 경과를 재는 단조 시계(`System.nanoTime`)는 지금을 읽는 곳이 아니라 이 규칙 밖이다
- **platform-R71** — 지금만 읽는 곳은 시계 bean 을 `InstantSource` 로, 진행 중 작업의 멈춤이나 걸린 시간을 재는 곳은 `AppClock` 으로 받는다
- **platform-R72** — 시계 bean 은 `java.time.Clock` 이 아니다. Spring Modulith 의 이벤트 발행 레지스트리는 자기 기본 시계(실제 시간)를 쓴다
- **platform-R73** — 측정 profile 이 아니면 실제 시간의 시계(`SystemClock`)다. DB 에 시계 행이 있으면 기동하지 않는다. 판정의 정본은 `ClockStart` 다
- **platform-R74** — 측정용 시계는 profile `measurement`(`MeasurementOnly.PROFILE`)와 DB 의 시계 행(`measurement_clock`)이 함께 있을 때만 뜬다. 판정의 정본은 `ClockStart` 다.
  - 측정 profile 이면 한 프로세스가 두 역할(`web` · `worker`)을 함께 해야 하고, 시계 행이 있어야 한다. 어기면 기동하지 않고 할 일(두 역할 켜기 · 출발 시각을 넣는 SQL)을 알린다
  - 측정용 시계를 켜는 설정 키 · 환경 변수는 없다. 시계 행은 운영자가 측정 DB 에 SQL 로 넣는다
  - 뜰 때 지금 · 출발 시각 · 넘긴 기록 수를 WARN 로그 한 줄로 남긴다
- **platform-R75** — 측정용 시계의 지금 = 출발 시각 + (실제 지금 − 출발에 대응하는 실제 시각) + 넘긴 길이의 합이다.
  - 대응 실제 시각이 비었으면 처음 뜰 때 그때의 실제 시각을 쓴다
  - 내려 있던 동안의 실제 시간도 흐른 것으로 친다
  - 출발 시각은 막지 않는다. 지난 데이터보다 앞선 시각에서도 출발한다
- **platform-R76** — 측정용 시계의 상태는 기동 때 DB 에서 읽는다. 넘길 때는 넘긴 구간을 DB 에 먼저 쓴 뒤 메모리를 바꾼다. 쓰기가 실패하면 메모리는 그대로다
- **platform-R77** — 앱 밖의 시간은 실제 시간 그대로다. JobRunr 의 반복 간격 · 재시도, Spring Session 만료, 이벤트 발행 레지스트리, 외부 공급자가 그렇다
- **platform-R78** — 경과(t1, t2)는 (t2 − t1) 에서 넘긴 구간들과 [t1, t2] 가 겹친 길이를 뺀 것이다. t2 가 t1 보다 앞서거나 같으면 0 이다. 산식의 정본은 `ClockJumps` 이고, 실제 시간의 시계는 넘긴 기록이 없어 단순한 차다.
  - 넘긴 구간 안의 시각에는 앱이 아무것도 기록하지 않는다. 그래서 경과는 기록된 시각 위에서 연속이고, 끝 시각이 같으면 시작 시각이 늦을수록 작다
- **platform-R79** — 경과에서 시각을 구하는 셋은 아래다
  - `before(at, d)` 는 at 까지의 경과가 d 이상인 가장 늦은 시각이다. 넘긴 기록이 없으면 `at − d` 다
  - `after(from, d)` 는 from 부터의 경과가 d 가 되는 가장 이른 시각이다. 지금까지의 넘긴 기록으로 계산한다
  - `expiredBy(term)` 은 `before(term) + term` 이다. 길이 `term` 의 임대가 지났는지 가르는 만료 시각의 상한이고, 점유 시각 c 에 쓴 만료 c + `term` 이 이 값 이하면 지났다. 넘긴 기록이 없으면 지금이다
- **platform-R80** — 진행 중 작업의 멈춤과 걸린 시간을 재는 모듈은 이 경과로 잰다. 그 규칙은 각 모듈 Spec 에 있다(digest-R32 · event-R6 · event-R16 · storyline-R3 · storyline-R31 · tag-R19 · tag-R31 · tag-R32 · llm-R19, 수집은 source-R58)
- **platform-R81** — 측정용 시계는 운영자가 앞으로만 넘긴다(`MeasurementClockAdministration.advance`).
  - 넘길 길이와 도착 시각 가운데 정확히 하나를 받는다. 둘 다 받거나 둘 다 없으면 거부한다
  - 길이는 0 보다 길고 도착 시각은 지금보다 뒤여야 한다. 이 판정은 넘기는 순간의 지금으로 한다
  - 넘기는 폭은 제한하지 않는다. 넘기기 사이에는 실제 속도로 흐른다
- **platform-R82** — 앱의 시계가 측정용 시계가 아니면 상태 · 넘기기 모두 `Off` 다. 운영자 처리기는 409 를 낸다([admin Spec](admin.md#3-공개-인터페이스))
- **platform-R127** — 측정용 시계의 넘기기는 한 번에 하나씩 한다. 넘기는 순간의 지금으로 하는 판정(platform-R81)부터 메모리를 바꾸기(platform-R76)까지 다른 넘기기와 겹치지 않는다

### 로컬 개발

판단의 이유는 [ADR-0057](../adr/0057-local-substitutes-registered-only-in-local-profile-without-operator-switch.md)에 있다.

- **platform-R18** — 로컬 대체물의 등록 조건과 켜는 길을 덮는다.
  - platform-R83 — 등록 조건
  - platform-R84 — 켜는 운영 설정이 없음
  - platform-R85 — 시험의 대체물
- **platform-R83** — 로컬 대체물(외부 의존 포트의 개발용 구현)의 결선은 `@LocalDevelopment` 를 달아 profile `local` 에서만 등록한다. 등록 조건이 운영에서 대체물을 막는 장치이고, 따로 기동 검사를 두지 않는다
- **platform-R84** — 로컬 대체물을 켜는 운영 설정(설정 키 · 환경 변수)은 두지 않는다
- **platform-R85** — 시험은 대체물을 직접 만들어 시험 구성에 넣는다

### 화면용 API 명세

판단의 이유는 [ADR-0020](../adr/0020-screen-api-contract-from-committed-openapi-spec.md)에 있다.

- **platform-R6** — 백엔드가 만드는 화면용 API 명세의 내용과 출력을 덮는다. 명세가 정본이라는 규약과 프론트엔드 타입 생성은 [overview.md §6](../overview.md#6-횡단-규약) "화면용 API 계약"이 정한다.
  - platform-R86 — 고정 값
  - platform-R87 — 속성의 필수와 null
  - platform-R88 — 운영자 경로 연산의 거부 응답
  - platform-R89 — 그 밖의 연산의 거부 응답
  - platform-R90 — 거부 응답을 다는 자리
  - platform-R91 — 세션 사용자 인자
  - platform-R92 — 담는 경로와 출력
  - platform-R93 — 명세 엔드포인트
  - platform-R128 — 스키마 이름의 겹침
  - platform-R129 — 연산 ID 의 겹침
- **platform-R7** — `GET /api/ping` 은 `{"message": "pong"}` 을 돌려준다. 화면에는 쓰지 않고 사용자 데이터를 담지 않는다. 세션 없이 여는 공개 처리기다(`@PublicApi`, platform-R95)
- **platform-R86** — 명세는 실행 환경과 무관하게 같다. `info` 는 제목 `요즘뉴스 화면용 API` · 버전 `0` 이고, `servers` 는 `/`(SPA 와 같은 오리진)다
- **platform-R87** — 객체 스키마의 속성은 모두 필수로 낸다(이름 순). 응답은 null 인 속성도 키째 쓰고, null 가능성은 JSpecify `@Nullable` 이 타입으로 남긴다
- **platform-R88** — 운영자 경로(platform-R94)의 모든 연산은 아래 문제 응답(`ApiProblem`)을 담는다([account Spec](account.md#운영자-접근-통제) account-R1)
  - 401 — 세션이 없거나 운영자 토큰이 틀렸다
  - 403 — 변경 메서드면 CSRF, 비밀번호를 바꿔야 한다, 운영자 권한이 없다
- **platform-R89** — 운영자 경로 밖 화면용 API 연산은 처리기와 그 표시에 따라 아래 문제 응답을 담는다. 403 은 연산마다 하나라, 까닭이 겹치는 연산은 설명 하나에 까닭들을 ` · ` 로 이어 적는다

  | 조건 | 응답 | 까닭 |
  |---|---|---|
  | 처리기에 `@PublicApi` 가 없다 | 401 | 세션 없음([account Spec](account.md#화면용-api-의-공개와-세션-사용자) account-R5) |
  | 변경 메서드(`POST` · `PUT` · `PATCH` · `DELETE`)다. 공개 처리기여도 그렇다 | 403 | CSRF(account-R10) |
  | 공개 처리기도 변경 전 허용 처리기도 아니다 | 403 | 비밀번호를 바꿔야 한다(account-R22) |
  | 공개 처리기도 키 없이 허용 처리기도 아니다 | 403 | LLM 키를 등록해야 한다(account-R5) |
  | `@HumanChecked` 가 있다 | 403 | 사람 확인 실패(account-R33) |
  | `@RequestLimited` 가 있다 | 429 | 요청이 너무 많다(account-R32) |

- **platform-R90** — 거부 응답은 명세 설정 하나가 처리기의 표시를 읽어 단다. 연산이 거부 응답을 따로 적었으면 명세 생성이 실패한다
- **platform-R91** — 세션에서 채우는 사용자 인자(`UserId`)는 요청 인자로 담지 않는다. 그 설정은 `account` 가 둔다(account-R6)
- **platform-R92** — 명세는 `/api/**`(`ApiPaths.API`) 경로만 담는다. 출력은 키 순 · 들여쓰기로 고정해 커밋된 명세와 바이트로 비교한다
- **platform-R93** — 실행 중인 앱의 명세 엔드포인트는 기본으로 닫혀 있다
- **platform-R128** — 스키마 이름은 생성기가 정한 이름이다 — 타입의 단순 클래스 이름이고, 제네릭 타입은 타입 인자의 이름을 이어 붙인다. 서로 다른 타입이 같은 스키마 이름을 받으면 명세 생성이 실패하고, 메시지에 그 이름과 두 타입의 전체 이름을 낸다. 같은 타입을 여러 처리기에서 쓰는 것은 겹침이 아니다. 생성기가 정의한 스키마를 검사가 보지 못했어도 생성이 실패한다([ADR-0345](../adr/0345-screen-api-schema-names-stay-simple-and-a-name-shared-by-two-types-fails-spec-generation.md))
- **platform-R129** — 연산 ID 는 처리기 메서드 이름이고 화면용 API 전체에서 겹치지 않는다. 겹치면 접미사를 붙이지 않고 명세 생성이 실패하며, 메시지에 그 ID 와 겹친 연산들의 HTTP 메서드 · 경로를 낸다. 한 처리기를 경로나 HTTP 메서드 둘 이상에 매핑하면 연산이 같은 ID 를 받으므로 그런 처리기는 매핑마다 메서드를 나눈다([ADR-0346](../adr/0346-screen-api-operation-ids-are-handler-method-names-and-a-duplicate-fails-spec-generation-instead-of-a-suffix.md))

### 화면용 API 경로와 공개 처리기

판단의 이유는 [ADR-0124](../adr/0124-security-configuration-lives-in-the-user-module-and-platform-keeps-only-the-screen-api-path-convention.md) · [ADR-0125](../adr/0125-screen-api-handlers-need-a-session-unless-marked-public-and-take-the-user-only-as-a-session-filled-argument.md)에 있다.

- **platform-R21** — 화면용 API 경로의 상수와 처리기 표시 셋, 그 판정을 덮는다.
  - platform-R94 — 경로 상수
  - platform-R95 — 공개 처리기 표시
  - platform-R96 — 변경 전 허용 표시
  - platform-R97 — 키 없이 허용 표시
  - platform-R98 — 표시의 판정과 읽는 쪽
- **platform-R94** — 화면용 API 경로는 `/api/**`(`ApiPaths.API`), 운영자 경로는 `/api/admin/**`(`ApiPaths.ADMIN`)다. 코드 쪽 정본은 이 두 상수이고 보안 구성 · 명세 설정 · 시험이 읽는다
- **platform-R95** — `@PublicApi` 는 화면용 API 처리기(클래스나 메서드)에 달아 세션 없이 연다는 표시다. 공개인 이유(`reason`)를 비울 수 없다
- **platform-R96** — `@AllowedBeforePasswordChange` 는 세션을 요구하는 처리기에 달아 비밀번호를 바꿔야 하는 세션 사용자에게도 연다는 표시다. 이유(`reason`)를 비울 수 없고, 공개 처리기에는 달지 않는다
- **platform-R97** — `@AllowedWithoutLlmKey` 는 세션을 요구하는 처리기에 달아 LLM 키가 없는 세션 사용자에게도 연다는 표시다. 이유(`reason`)를 비울 수 없고, 공개 처리기에는 달지 않는다
- **platform-R98** — 세 표시의 판정 정본은 `PublicApis` 다. 메서드나 그 클래스에 표시가 있으면 그 처리기는 그 표시를 가진 것이다. 판정을 읽는 쪽은 `account` 의 세션 체인 인가([account Spec](account.md#화면용-api-의-공개와-세션-사용자) account-R5) · 명세 설정(platform-R89) · 사용자 격리 등록 가드(account-R6)다

### 요청 방어 표시

판단의 이유는 [ADR-0169](../adr/0169-request-limits-and-bot-checks-are-platform-marks-applied-by-the-user-session-chain-before-the-handler.md)에 있다.

- **platform-R25** — 요청 방어 표시의 자리 · 짝 · 판정을 덮는다.
  - platform-R99 — 표시의 자리와 값
  - platform-R100 — 봇 차단 표시의 짝
  - platform-R101 — 사용자로 세는 동작의 표시
  - platform-R102 — 표시의 판정과 읽는 쪽
- **platform-R99** — `@RequestLimited` 는 요청 제한을 거는 화면용 API 처리기 메서드에, `@HumanChecked` 는 봇 차단을 거는 메서드에 단다. 둘 다 메서드에만 달리고(`@Target(METHOD)`) 같은 클래스의 다른 처리기에 번지지 않는다. 값은 지키는 동작(`GuardedAction`)이다
- **platform-R100** — `@HumanChecked` 는 같은 메서드에 같은 동작의 `@RequestLimited` 와 함께 단다. 봇 차단 검증(외부 요청)은 요청 제한 뒤에 돈다
- **platform-R101** — 사용자로 세는 동작(지금 `LLM_KEY_CHECK` · `FEEDBACK`)의 표시는 세션을 요구하는 처리기에만 단다
- **platform-R102** — 판정 정본은 `HandlerGuards` 다. 판정을 읽는 쪽은 `account` 의 요청 방어([account Spec](account.md#요청-방어) account-R32 · R33) · 명세 설정(platform-R89) · 등록 가드다. 동작마다의 한도 · 세는 축은 `account` 가 정한다(account-R30)

### 오류 응답 형식

판단의 이유는 [ADR-0044](../adr/0044-screen-api-results-as-flat-discriminated-200-and-rfc9457-problems.md)에 있다.

- **platform-R12** — 화면용 API 오류 응답의 꼴과 컨트롤러 오류의 문제 응답을 덮는다.
  - platform-R103 — 문제 응답의 꼴
  - platform-R104 — 컨트롤러 예외의 상태
  - platform-R105 — 본문을 읽지 못한 400 의 설명
  - platform-R106 — 처리하지 못한 예외
  - platform-R107 — 조언의 차례
  - platform-R108 — 판정 결과
  - platform-R109 — 정수 칸의 소수
- **platform-R103** — 화면용 API 의 오류 응답은 `application/problem+json` 의 `ApiProblem`(§3)이고 `Cache-Control: no-store` 다.
  - 다섯 속성 모두 값을 갖는다. `instance` 는 요청 경로(질의 문자열 제외)이고, `detail` 은 언제나 채운다
  - 따로 정하지 않은 문제는 `type` 이 `about:blank` 이고 `title` 은 상태 코드의 표준 문구다
- **platform-R104** — 컨트롤러 오류는 화면 역할에서 문제 응답으로 낸다.
  - 프레임워크 예외(본문 · 경로 값 형식 400, 없는 경로 404, `ResponseStatusException` 의 상태와 이유 등)는 그 상태와 설명으로 낸다
  - 동시 수정(`OptimisticLockingFailureException`)은 409 로 낸다. 실제 시간 요구(`RealTimeRequiredException`)의 응답은 platform-R30 이 정한다
  - 처리하지 못한 예외는 500 으로 낸다(platform-R106)
- **platform-R105** — 요청 본문을 읽지 못한 400(깨진 JSON · 빈 본문 · 칸과 다른 종류의 값)은 설명이 `요청 본문의 형식이 틀렸다` 다
- **platform-R106** — 500 은 예외 문구를 싣지 않고 ERROR 로그를 남긴다
- **platform-R107** — 다른 모듈의 컨트롤러 조언이 이 모듈의 `ProblemResponseAdvice` 보다 먼저 받는다
- **platform-R108** — 판정 결과는 오류가 아니라 200 응답이다
- **platform-R109** — 요청 본문의 정수 칸에 온 소수(`3.5`, `3.0` 포함)는 버림해 받지 않고 본문 형식 400 이다. 앱의 JSON 역직렬화 설정(§7 `spring.jackson.deserialization.accept-float-as-int`)이 앱 전체에 건다

### YAML 원문 읽기

판단의 이유는 [ADR-0056](../adr/0056-platform-reads-yaml-text-and-applies-common-rejection.md)에 있다.

- **platform-R17** — YAML 원문을 읽는 방법과 공통 거부를 덮는다.
  - platform-R110 — 읽는 API
  - platform-R111 — 해석 규칙
  - platform-R112 — 원문 길이 상한
  - platform-R113 — 문서 하나와 최상위 매핑
  - platform-R114 — 공통 거부
  - platform-R115 — 별칭 · 앵커 · 태그가 붙은 값
  - platform-R116 — 문제를 넘기는 방법
- **platform-R110** — YAML 원문은 snakeyaml-engine 의 이벤트 API 로만 읽는다. 태그로 객체를 만드는 단계가 없다
- **platform-R111** — 해석은 YAML 1.2 JSON 스키마 규칙이다. 불리언은 소문자 `true` · `false` 뿐이고, `no` · `015` · `~` 와 따옴표 친 값은 문자열이다
- **platform-R112** — 원문 길이 상한(문자 수)은 문서를 가진 모듈이 정해 넘긴다. 넘으면 읽지 않는다
- **platform-R113** — 문서는 하나이고 최상위는 매핑이다. 빈 원문 · 내용 없는 문서는 빈 매핑이다
- **platform-R114** — 공통 거부에는 아래가 든다. 원문 길이 상한(platform-R112)과 문서 하나 · 최상위 매핑(platform-R113)을 어긴 것도 공통 거부다
  - 앵커 · 별칭 · 명시 태그
  - 같은 매핑 안 중복 키
  - 문자열이 아닌 키
  - 알 수 없는 키. 무엇이 알려진 키인지는 문서를 가진 모듈이 정한다
  - 빈 값(`null` · 값을 적지 않음)
  - 형 오류
- **platform-R115** — 별칭은 값을 쓸 수 없다. 앵커 · 태그가 붙은 값은 알린 뒤에도 계속 읽어 다른 문제를 함께 모은다
- **platform-R116** — 문제는 경로 · 줄:열과 함께 찾은 순서대로 한 번에 모두 넘긴다. 문서를 가진 모듈이 자기 문제와 같은 목록에 넣어 원문 순서를 지킨다

### LLM 출력 읽기

판단의 이유는 [ADR-0276](../adr/0276-platform-describes-reads-and-draws-llm-output-and-task-modules-keep-their-own-shape-and-value-mapping.md)에 있다.

- **platform-R31** — 출력 원문을 읽는 방법(`StructuredOutputReader.read`)을 덮는다.
  - platform-R117 — 코드 펜스
  - platform-R118 — JSON 객체 하나
  - platform-R119 — 서술을 따라 걷기
  - platform-R120 — 문자열의 처분
  - platform-R121 — 읽지 못할 속성과 버릴 속성
  - platform-R122 — 센 수
  - platform-R123 — 진단
- **platform-R32** — 생성에 넘기는 JSON Schema(draft 2020-12) 문서(`StructuredOutputSchema.json`)는 같은 서술을 그린 것이다. 그리는 규칙은 아래다
  - 객체는 서술의 속성만 허용하고(`additionalProperties: false`) 필수 속성을 적는다
  - 키 꼴은 서술한 키를 모두 속성 · 필수 키로 적고 모르는 키를 허용하지 않는다
  - 배열은 `type array` 와 원소 서술(`items`)이고 개수 제약은 없다
  - 비었을 때 없음으로 받지 않는 문자열은 `minLength` 1 이다
  - 문자열은 `maxLength` 를 적는다
  - null 을 받는 속성은 타입에 `null` 을 더한다

  이 문서는 읽기보다 엄격하다(모르는 속성 · 빠진 키 꼴의 키). 구조화 출력이면 공급자가 서술한 칸을 모두 강제한다
- **platform-R117** — 앞뒤 공백을 지운 원문이 ```` ``` ```` 또는 ```` ```json ```` 로 시작하는 첫 줄과 ```` ``` ```` 로 끝나는 코드 펜스로 감싸여 있으면 한 겹만 벗긴다
- **platform-R118** — 원문은 JSON 객체 하나여야 한다. 객체 뒤에 다른 내용이 있거나 한 객체 안에 같은 키가 두 번 있으면 읽지 못한 것이다
- **platform-R119** — 원문은 서술을 따라 걷는다.
  - 객체는 서술한 속성만 읽고 모르는 속성은 무시한다
  - 필수 속성이 없으면 읽지 못한 것이고, 선택 속성이 없으면 없음이다
  - `null` 은 null 을 받는 속성에서만 없음이고, 그 밖에서는 읽지 못한 것이다
  - 타입이 다르면 읽지 못한 것이다. 숫자를 문자열로 바꾸지 않는다
  - 키 꼴은 서술한 키만 보고 없는 키 · `null` 인 키를 빼며, 서술하지 않은 키는 무시한다
  - 배열의 `null` 원소는 읽지 못한 것이다
- **platform-R120** — 문자열은 앞뒤 공백을 지운 값이고 코드 포인트로 잰다. 비었을 때 · 상한을 넘을 때는 서술의 처분(`OnBlank` · `OverLimit`, §3)을 따른다.
  - `DROP_ITEM` 은 그 문자열을 가진 가장 가까운 키 꼴의 값 또는 배열 원소를 버리고, 그 사이의 객체도 함께 버린다. 최상위 객체는 버릴 수 없어 읽지 못한 것이다
  - `TRUNCATE` 는 상한까지의 코드 포인트만 남기고 끝의 공백을 지운다. 값은 남고 읽기는 이어진다
- **platform-R121** — 한 객체 안에서 읽지 못할 속성과 버릴 속성이 함께 있으면 읽지 못한 것이다. 속성의 순서와 무관하다
- **platform-R122** — 버린 키 꼴의 값 · 배열 원소와 지운 값, 자른 값의 수를 센다. 버린 값 안에서 센 수는 버린 것 하나로 센다
- **platform-R123** — 읽지 못하면 짧은 진단(어느 속성이 왜)을 낸다. 출력 원문을 싣지 않는다

### 사용자 식별자

판단의 이유는 [ADR-0156](../adr/0156-user-id-is-a-platform-public-type.md)에 있다.

- **platform-R24** — 사용자를 가리키는 값은 `UserId` 하나다. `account` 의 `users.id` 이고 1 이상이다.
  - 사용자 데이터를 가진 모듈은 주인을 이 타입으로 가리킨다
  - 화면용 API 처리기는 세션 사용자를 이 타입의 인자로만 받는다(account-R6)
  - 이 모듈은 타입만 갖는다. 세션 사용자로 인자를 채우는 일과 격리 규칙은 `account` 의 것이다

### 비밀 값

판단의 이유는 [ADR-0152](../adr/0152-secret-value-is-a-platform-public-type-that-fails-on-serialization.md)에 있다.

- **platform-R22** — 비밀 값 평문을 감싸는 자리와 래퍼 `SecretValue` 가 평문을 지키는 방법을 덮는다.
  - platform-R124 — 감싸는 자리
  - platform-R125 — 평문이 나오는 길
  - platform-R126 — 직렬화
- **platform-R23** — 요청 헤더에 실을 비밀 값(API 키)의 꼴은 `HeaderValueShape` 하나가 정한다. 1 ~ 512자(`MAX_LENGTH`)이고 출력 가능한 ASCII(U+0021 ~ U+007E)뿐이다.
  - 공백 · 제어 문자(줄바꿈 포함) · ASCII 밖의 문자를 받지 않아 값이 헤더를 깨지 못한다
  - 키를 헤더에 싣는 모듈은 자기 검사를 두지 않고 이 판정을 읽는다
- **platform-R124** — 비밀 값의 평문을 모듈 사이로 넘길 때는 `SecretValue` 로 감싼다. 요청 본문에서 값을 받는 쪽은 문자열로 받아 `of` 로 감싸고, 역직렬화로 만들지 않는다
- **platform-R125** — 평문은 `reveal` 로만 나온다. 문자열 표현은 값을 숨기고(`SecretValue[숨김]`), 값 비교 · 해시를 내놓지 않는다
- **platform-R126** — 직렬화하면 실패한다. Java 직렬화를 구현하지 않고, JSON 으로 쓰려 하면(Jackson 2 · 3) 예외가 나며 그 문구에 값이 없다. 속성을 조용히 빼지 않는다

### 반복 회차

판단의 이유는 [ADR-0347](../adr/0347-a-recurring-round-takes-another-batch-of-the-same-size-within-a-time-budget-while-its-queue-has-more.md) · [ADR-0348](../adr/0348-each-round-leaves-a-round-record-in-platform-and-the-operator-screen-shows-backlog-and-recent-throughput-per-round.md)에 있다.

- **platform-R130** — 회차는 뭉치를 마친 뒤 가져올 대기가 남았으면 같은 크기의 뭉치를 다시 가져온다. 상한만큼 가져와 멈춤 · 일시 실패 없이 마친 뭉치(`FULL`) 뒤에만 이어 가고, 끝 조건(platform-R131)이 끝내라 하면 끝낸다. 뭉치 크기 · 점유 기간 · 대기 수는 회차를 가진 모듈의 것이다 — 점유는 뭉치마다 그 뭉치의 지금으로 쓴다. 실행기는 트랜잭션을 열지 않는다
- **platform-R131** — 끝 조건은 아래다. 경과는 회차를 시작한 뒤의 앱 시계의 경과다(platform-R28 — 측정용 시계가 넘긴 시간을 뺀다)

  | 끝난 뭉치 | 회차 |
  |---|---|
  | `FULL` 이고 경과가 시간 예산(5분) 미만 | 다음 뭉치를 가져온다 |
  | `FULL` 이고 경과가 시간 예산 이상 | 끝낸다 — `BUDGET` |
  | `DRAINED`(상한보다 적게 가져왔다) | 끝낸다 — `DRAINED` |
  | `BACKED_OFF`(일시 실패가 하나라도 났다) | 끝낸다 — `BACKED_OFF`. 외부 호출 한도에 거듭 부딪히지 않게 한다 |
  | `STOPPED`(회차를 멈추는 경우) | 끝낸다 — `STOPPED` |

- **platform-R132** — 회차가 끝나면 회차 기록 한 행을 남긴다 — 회차 이름 · 시작 · 끝 · 부른 뭉치 수 · 처리 수 · 끝난 까닭. 처리할 것이 없던 회차도 남긴다. 뭉치가 예외를 던지면 `FAILED` 로 남기고 그 예외를 다시 던진다(첫 뭉치가 던지면 뭉치 수 0). 기록을 만들거나 쓰지 못하면 오류 로그 `회차 기록을 남기지 못했다 — {이름} {까닭}, 뭉치 {n}개 · 처리 {n}건` 을 남기고 삼킨다 — 뭉치의 쓰기는 이미 커밋됐다. `FAILED` 의 기록을 쓰지 못한 까닭은 다시 던지는 예외에 덧붙인다. 최근 합은 지금에서 1시간 앞(포함)부터 끝난 회차를 합한다
- **platform-R133** — 끝난 지 2일이 지난 회차 기록은 하루 한 번 반복 작업이 지운다(지금 − 2일보다 앞선 끝 시각)
- **platform-R134** — 회차 이름은 소문자 낱말을 `-` 로 잇는다(`[a-z]+(-[a-z]+)*`). 코드의 정본은 `RoundRules.NAME` 이고 표의 CHECK 가 같은 꼴로 저장을 거부한다. 이름은 회차를 가진 모듈이 정해 넘기고, 이 모듈은 이름의 뜻을 모른다

### 외부 API 클라이언트

판단의 이유는 [ADR-0352](../adr/0352-external-api-http-clients-come-from-one-platform-configuration-pinned-to-http-1-1-so-a-connection-past-its-deadline-is-dropped.md)에 있다.

- **platform-R135** — 외부 API 를 부르는 JDK `HttpClient` 는 `ExternalHttpClients.builder` 로만 만들고, 부르는 쪽은 그 빌더에서 프로토콜 버전을 다시 정하지 않는다. 구성은 HTTP/1.1 이다 — 마감에 걸려 취소된 요청이 그 연결을 닫아, 네트워크 경로가 바뀌어 상대의 신호 없이 죽은 연결도 다음 요청부터 새 연결로 간다. 봉인 시험 `ExternalHttpClientSourceTests` 가 main 에서 클라이언트를 만들거나 버전을 정하는 곳을 이 구성 하나로 묶는다

### 폐지한 규칙

- **platform-R10** — (폐지 — 운영자 접근 통제는 [account Spec](account.md#운영자-접근-통제) account-R1 · account-R4 가 정한다)
- **platform-R11** — (폐지 — 운영자 토큰은 [account Spec](account.md#운영자-접근-통제) account-R2 가 정한다)
- **platform-R13** — (폐지 — 보안 거부의 문제 유형 URI 는 [account Spec](account.md#운영자-접근-통제) account-R3 이 정한다)

## 6. 데이터

이 모듈의 테이블은 측정용 시계의 상태 둘(마이그레이션 `V66`)과 회차 기록(`V91`)이다. 측정용 시계의 표는 운영 인스턴스에서는 비어 있고, 행이 있으면 측정 profile 없이 기동하지 않는다(platform-R73). 이벤트 발행 레지스트리와 작업 테이블은 프레임워크 테이블이라 [data-model.md](../data-model.md)에 있다.

| 테이블 | 주요 컬럼 | 뜻 · 제약 |
|---|---|---|
| `measurement_clock` | `id` · `started_at` · `anchored_at` | 시계 행 하나(`id = 1` 만). `started_at` 은 측정 시각의 출발점이고 운영자가 넣는다. `anchored_at` 은 그에 대응하는 실제 시각이고 처음 뜰 때 앱이 채운다. 비어 있을 수 있다(platform-R75) |
| `measurement_clock_jumps` | `id` · `clock_id` · `from_at` · `to_at` | 넘긴 구간 하나(넘기기 전 · 넘긴 뒤 측정 시각, `to_at > from_at`). 시계 행을 가리킨다. 넘길 때마다 한 행을 더하고 지우지 않는다 |
| `round_runs` | `id` · `round` · `started_at` · `ended_at` · `batches` · `handled` · `ended_by` | 끝난 회차 하나(platform-R132). `round` 는 이름 꼴 CHECK(platform-R134), `ended_at ≥ started_at`, `batches` · `handled` ≥ 0, `ended_by` 는 `DRAINED` · `BUDGET` · `BACKED_OFF` · `STOPPED` · `FAILED`. 인덱스 `(round, ended_at)`. 2일 보존(platform-R133). 사용자를 모른다 |

남겨진 발행의 운영자 처리는 레지스트리 테이블 `event_publication` 을 직접 읽고 지운다(platform-R14 ~ R16). 쓰는 열은 `id` · `event_type` · `listener_id` · `publication_date` · `status` · `completion_attempts` · `last_resubmission_date` · `serialized_event` 다. 이벤트 내용(`serialized_event`)은 읽을 수 있는지의 판정에만 쓰고 응답 · 로그에 싣지 않는다(platform-R54). 행을 바꾸는 것은 조건부 삭제뿐이고, 상태 갱신은 Spring Modulith 가 한다.

마이그레이션 `V14` 가 pgvector 확장(`vector`)을 설치한다(platform-R69). 확장은 DB 의 것이고 테이블이 아니다. 벡터 컬럼은 그것을 쓰는 모듈의 테이블에 있다. DB 확장 요건 검사는 시스템 카탈로그 `pg_extension` 의 `extname` · `extversion` 을 읽기만 한다.

## 7. 설정

| 설정 키 | 바꾸는 규칙 |
|---|---|
| `yozmnews.events.stale-after` | 멈춤 기준 시간(기본 30분, platform-R36 · R3). 작업 역할 설정 파일의 멈춤 감시(`spring.modulith.events.staleness.*` 세 상태)가 같은 키를 읽는다(platform-R37). 필수 |
| `yozmnews.events.resubmission-interval` | 재제출 주기(기본 5분, platform-R3). 반복 작업이 같은 키를 읽는다(§4). 필수 |
| `spring.modulith.events.completion-mode` | `delete`. 완료된 발행을 바로 지운다(platform-R5) |
| `spring.profiles.default` | `web,worker`. 역할 profile 을 켜지 않으면 두 역할이다(platform-R56) |
| `spring.jackson.deserialization.accept-float-as-int` | `false`. 요청 본문의 정수 칸에 온 소수를 본문 형식 400 으로 거부한다(platform-R109). 앱의 JSON 매퍼(요청 본문 · 이벤트 발행 기록 · 문제 응답) 전체에 걸린다 |
| `application-worker.yaml` 의 `jobrunr.background-job-server.enabled` · `spring.modulith.events.staleness.*` | 작업 역할에서만 작업 서버와 멈춤 감시를 켠다. 기본 파일은 작업 서버 `false` · 감시 기간 없음이다(platform-R59 · R63) |
| `spring.modulith.moments.enabled` | `false`. Spring Modulith 의 시간 이벤트를 쓰지 않는다. 스케줄링은 작업 역할이 켠다(platform-R64) |
| `springdoc.api-docs.enabled` · `springdoc.writer-with-*` · `springdoc.model-converters.java-nullable-property-customizer.enabled` | 명세 엔드포인트 기본 꺼짐(platform-R93), 출력 고정(platform-R92), `@Nullable` 속성을 null 허용 타입으로(platform-R87). 아래 목록이 이 설정의 범위다 |

`springdoc` 설정의 범위:

- 명세가 담는 경로(`ApiPaths.API`)는 설정 파일이 아니라 `OpenApiPathsConfiguration` 이 springdoc 설정에 넣는다(platform-R92)
- 이 설정은 역할에 묶지 않는다. 작업 역할만 켠 `local` 실행에서는 경로 없는 명세가 열린다

## 8. 결정

| ADR | 한 줄 |
|---|---|
| [0013](../adr/0013-architecture-patterns.md) | 아키텍처 패턴: 모듈러 모놀리스 + 실용적 헥사고날 |
| [0020](../adr/0020-screen-api-contract-from-committed-openapi-spec.md) | 화면용 API 계약은 커밋된 OpenAPI 명세가 정본이고, 프론트엔드 타입은 그 명세에서 생성한다 |
| [0023](../adr/0023-jobrunr-oss-framework-schema-and-event-resubmission.md) | 백그라운드 작업은 JobRunr OSS 로 돌리고, 프레임워크 스키마는 라이브러리 원문을 Flyway 에 담으며, 실패한 이벤트는 반복 작업이 상한까지 다시 처리한다 |
| [0027](../adr/0027-pgvector-for-vector-storage.md) | 벡터 저장은 PostgreSQL pgvector 확장으로 한다 |
| [0037](../adr/0037-domain-may-use-non-replaceable-framework-types.md) | `domain` 은 교체하지 않는 프레임워크의 타입을 쓸 수 있고, 그 단위 테스트는 스프링 컨텍스트 없이 돈다 |
| [0042](../adr/0042-app-roles-as-web-worker-profiles-marked-by-platform-annotations.md) | 앱 역할은 Spring profile `web` · `worker` 로 나누고, 소속은 `platform` 역할 애너테이션으로 표시하며, 역할이 없으면 기동하지 않는다 |
| [0044](../adr/0044-screen-api-results-as-flat-discriminated-200-and-rfc9457-problems.md) | 화면 API 는 판정 결과를 판별자 하나의 평평한 200 응답으로, 요청의 문제만 RFC 9457 형식의 자체 오류 레코드로 앱 전체에서 낸다 |
| [0045](../adr/0045-admin-module-serves-operator-api-over-module-public-operation-apis.md) | 운영자 API 는 `admin` 모듈이 내고, 각 모듈은 운영 기능과 결과 타입을 최상위 공개 API 로 낸다 |
| [0050](../adr/0050-operator-resubmits-once-or-discards-stranded-event-publications-read-from-registry.md) | 이벤트를 읽을 수 없는 발행은 재제출 전에 거르고, 상한에 이른 · 읽을 수 없는 발행은 운영자가 즉시 1회 재제출하거나 기록 없이 폐기하며, 목록 · 폐기는 `platform` 이 레지스트리 테이블을 직접 다룬다 |
| [0056](../adr/0056-platform-reads-yaml-text-and-applies-common-rejection.md) | YAML 원문 읽기와 공통 거부는 `platform` 이 맡고, 문서별 형식 · 검증은 각 모듈의 `domain` 이 한다 |
| [0057](../adr/0057-local-substitutes-registered-only-in-local-profile-without-operator-switch.md) | 로컬 대체물은 `local` profile 에서만 등록하고, 운영 설정으로 켜는 스위치를 두지 않는다 |
| [0113](../adr/0113-moving-listeners-or-jobs-between-modules-migrates-pending-publication-listener-ids-and-drops-pending-jobs-of-the-old-class.md) | 모듈 사이로 리스너 · 반복 작업을 옮기면 미완료 발행의 리스너 ID 를 마이그레이션으로 옮기고, 옛 클래스의 남은 예약 작업을 지운다 |
| [0124](../adr/0124-security-configuration-lives-in-the-user-module-and-platform-keeps-only-the-screen-api-path-convention.md) | 인증 · 보안 구성은 운영자 토큰 체인까지 `user` 모듈이 갖고, `platform` 은 화면용 API 경로 규약만 갖는다(보안 구성의 모듈은 ADR-0308 이 부분 대체) |
| [0125](../adr/0125-screen-api-handlers-need-a-session-unless-marked-public-and-take-the-user-only-as-a-session-filled-argument.md) | 화면용 API 처리기는 공개 표시가 없으면 세션을 요구하고, 사용자는 세션에서 채운 인자로만 받으며, 등록 가드가 공개 표시나 격리 시험 등록을 강제한다 |
| [0152](../adr/0152-secret-value-is-a-platform-public-type-that-fails-on-serialization.md) | 비밀 값 평문의 래퍼 `SecretValue` 는 `platform` 의 공개 타입이고, 직렬화하면 실패한다 |
| [0156](../adr/0156-user-id-is-a-platform-public-type.md) | 사용자 식별자 `UserId` 는 `platform` 의 공개 타입이다 |
| [0158](../adr/0158-requests-of-session-users-without-a-key-are-closed-by-default-and-handlers-open-without-a-key-carry-a-platform-annotation.md) | 키 없는 세션 사용자의 요청은 닫힘이 기본이고, 키 없이도 여는 처리기에 `platform` 의 표시를 단다 |
| [0169](../adr/0169-request-limits-and-bot-checks-are-platform-marks-applied-by-the-user-session-chain-before-the-handler.md) | 요청 제한 · 봇 차단은 `platform` 의 처리기 표시를 `user` 세션 체인이 처리기 앞에서 요청 제한 → 봇 차단 순으로 걸고, 거부는 429 `rate-limited` · 403 `human-check-failed` 다(세션 체인의 모듈은 ADR-0308 이 부분 대체) |
| [0250](../adr/0250-the-apps-now-comes-from-one-appclock-bean-that-is-not-a-java-time-clock.md) | 앱의 지금은 `platform` 의 `AppClock` bean 하나에서 읽고, 그 bean 은 `java.time.Clock` 이 아니다 |
| [0251](../adr/0251-the-measurement-clock-starts-only-with-the-measurement-profile-and-a-clock-row-and-moves-forward-through-the-operator-api.md) | 측정용 시계는 profile `measurement` 와 운영자가 넣는 DB 시계 행이 함께 있을 때만 뜨고, 운영자 API 로 앞으로만 넘긴다 |
| [0252](../adr/0252-the-stall-and-duration-of-work-in-progress-are-measured-as-elapsed-time-without-the-jumps-of-the-clock.md) | 진행 중 작업의 멈춤과 걸린 시간은 시계가 넘긴 시간을 뺀 경과로 잰다 |
| [0253](../adr/0253-the-measurement-clock-does-not-collect-feeds.md) | 측정용 시계에서는 수집하지 않는다 |
| [0276](../adr/0276-platform-describes-reads-and-draws-llm-output-and-task-modules-keep-their-own-shape-and-value-mapping.md) | LLM 출력의 서술 · 읽기 · JSON Schema 그리기는 `platform` 이 맡고, 과제 모듈은 자기 서술과 값 옮기기만 한다 |
| [0347](../adr/0347-a-recurring-round-takes-another-batch-of-the-same-size-within-a-time-budget-while-its-queue-has-more.md) | 반복 회차는 뭉치를 마친 뒤 가져올 대기가 남았으면 시간 예산 안에서 같은 크기의 뭉치를 다시 가져온다 |
| [0348](../adr/0348-each-round-leaves-a-round-record-in-platform-and-the-operator-screen-shows-backlog-and-recent-throughput-per-round.md) | 회차마다 회차 기록을 남기고, 운영자 화면 처리 현황이 회차마다 밀린 수와 최근 1시간 처리량을 보인다 |
| [0352](../adr/0352-external-api-http-clients-come-from-one-platform-configuration-pinned-to-http-1-1-so-a-connection-past-its-deadline-is-dropped.md) | 외부 API 를 부르는 JDK 클라이언트는 platform 공용 구성 하나로 만들고 HTTP/1.1 로 고정한다 — 마감에 걸린 연결을 버린다 |
