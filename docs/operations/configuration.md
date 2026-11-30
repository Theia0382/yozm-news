# 운영 설정

배포 구성이 받는 설정 값이다. 값은 `deploy/.env` 에 적는다 — 받을 수 있는 변수 전부는 [deploy/.env.example](../../deploy/.env.example)에 있고, 각 변수가 바꾸는 것은 이 문서가 정한다. 이 문서에 없는 앱 설정은 배포 구성이 앱에 넘기지 않으므로 `deploy/.env` 에 적어도 효과가 없다.

변수는 그 값이 바꾸는 것의 자리별로 묶는다. 값이 바꾸는 규칙이 모듈에 속하면 그 규칙의 정의는 모듈 Spec 에 있다.

## DB 접속

| 변수 | 필수 | 쓰는 곳 | 값 예시 | 바꾸는 것 |
|---|---|---|---|---|
| `POSTGRES_PASSWORD` | 예 | `postgres` 의 DB 계정 비밀번호이자 `app` 의 접속 비밀번호 | 길고 무작위인 문자열 | DB 비밀번호 — [비밀 값](#비밀-값) |

- 앱은 DB 접속 정보를 Spring 표준 환경 변수 `SPRING_DATASOURCE_URL` · `SPRING_DATASOURCE_USERNAME` · `SPRING_DATASOURCE_PASSWORD` 로 받는다. `SPRING_DATASOURCE_URL` 이 없으면 앱이 뜨지 않는다([ADR-0017](../adr/0017-standard-datasource-env-vars.md))
- 배포 구성은 이 셋을 `postgres` 서비스에 맞춰 Compose 정의 안에서 만들어 넘긴다. DB 이름 · 계정도 정의에 고정돼 있다. 그래서 `deploy/.env` 로는 바꿀 수 없다. 외부 DB 를 쓰는 법은 [서비스](deployment.md#서비스)에 있다

## 피드 수집

| 변수 | 필수 | 쓰는 곳 | 값 예시 | 바꾸는 것 |
|---|---|---|---|---|
| `YOZMNEWS_COLLECTION_CONTACT` | 예 | `app` → `yozmnews.collection.contact` | `ops@example.org` · `https://example.org/contact` | 수집 요청의 `User-Agent` 에 밝히는 운영자 연락처 — [source Spec §7](../specs/source.md#7-설정) |
| `YOZMNEWS_COLLECTION_ALLOWED_NETWORKS` | 아니오 | `app` → `yozmnews.collection.allowed-networks` | `192.168.10.0/24,10.0.5.7/32` | 막힌 내부 대역 가운데 수집이 연결해도 되는 대역 — [source Spec §7](../specs/source.md#7-설정) |

연락처:

- 모든 피드 서버에 나가는 값이라 비밀 값을 넣지 않는다. 피드 운영자(언론사)가 요청 주체에 닿을 수 있는 주소를 적는다
- 이메일 주소나 `http` · `https` URL 이고 1 ~ 200자다. 공백 · 제어 문자 · ASCII 밖의 문자는 쓸 수 없고, 괄호 · 역슬래시 · 세미콜론도 쓸 수 없다. 없거나 형식이 틀리면 앱이 뜨지 않는다

내부 대역:

- 같은 망에 둔 RSS 생성기 같은 피드를 받을 때만 연다. 이 변수로만 열 수 있고, 운영자 화면에서는 열 수 없다
- 대역은 쉼표로 이어 적고, 빈 항목은 건너뛴다
- 판정은 실제로 연결하는 주소로 한다. 그래서 피드 URL 의 `localhost` 는 IPv6 루프백(`::1`)으로 풀려 `127.0.0.1/32` 밖이 될 수 있다. 주소로 적거나 두 대역을 함께 연다
- 대역은 주소 계열이 같은 주소에만 맞는다. IPv4 대역을 열어도 그 IPv4 를 품은 IPv6 주소는 열리지 않는다
- 로컬 NAT64 접두(`64:ff9b:1::/48`)로 DNS64 를 돌리는 IPv6 전용 망에서는 IPv4 피드가 그 접두 안의 주소로 풀려 막힌다. 그 접두를 열면 받지만, 연 대역에서는 사설 IPv4 로 가는 요청도 함께 열린다

수집은 시스템 프록시 설정을 읽지 않는다. 바깥 연결이 프록시를 거쳐야만 하는 망에서는 피드를 받지 못한다.

## 공유 평가

| 변수 | 필수 | 쓰는 곳 | 값 예시 | 바꾸는 것 |
|---|---|---|---|---|
| `YOZMNEWS_JEV_API_KEY` | 예 | `app` → `yozmnews.jev.api-key` | TypeSafe 콘솔에서 만든 키 | 평가 모델 Jev 의 API 키 — [비밀 값](#비밀-값) · [evaluation Spec §7](../specs/evaluation.md#7-설정) |
| `YOZMNEWS_JEV_MODEL` | 아니오 | `app` → `yozmnews.jev.model` | `jev-1.14.0` | 평가 모델 — 기본 `jev-latest` |
| `YOZMNEWS_JEV_BASE_URL` | 아니오 | `app` → `yozmnews.jev.base-url` | `https://openrouter.ai/api` | Jev 를 부르는 기본 주소 — 기본 `https://api.typesafe.ai` |

Jev 비용:

- 앱은 수집한 기사마다 Jev 에 요청 하나를 보내 주제 · 지역 · 형식 · 중요도를 묻는다. 비용은 이 키의 계정에 청구되고 사용자 수와 무관하다. 기본 태그 체계로 잰 기사당 입력 토큰과 하루 비용은 [ADR-0002](../adr/0002-shared-evaluation-with-jev.md)의 후속 기록에 있다
- 흐름 잇기는 점수가 띠에 든 후보만 Jev 에 흐름 소속 판정을 묻는다. 판정할 사건마다 붙일 흐름의 후보와 짝 지을 사건의 후보를 따로 묻는다. 어느 쪽이든 요청 하나로 묻고, 후보는 5개까지 담는다. 띠의 뜻과 같은 후보를 다시 묻는 때는 [흐름 잇기](#흐름-잇기)에 있다. 요청당 입력 토큰의 실측은 [ADR-0194](../adr/0194-storyline-linking-asks-jev-only-for-band-candidates-and-reuses-recorded-probabilities-until-either-side-doubles.md)의 후속 기록에 있다
- 사건 묶기는 가까운 사건과의 점수가 애매한 구간에 든 기사만 Jev 에 사건 소속 판정 요청 하나를 더 보낸다. 요청당 입력 토큰의 실측은 [ADR-0102](../adr/0102-an-event-is-the-reports-of-one-happening-narrowed-by-the-event-membership-question-wording.md)의 후속 기록에 있다. 애매한 구간에 드는 기사의 비율은 임베딩 모델과 기준에 따라 크게 다르다. 운영자 화면의 판정 방식(산식 · Jev)으로 본다([사건 · 흐름 화면 읽기](events.md#사건-배정-기준))
- 가까운 사건끼리 합칠 때도 점수가 애매한 구간에 든 사건 쌍마다 한 번 묻고, 같은 쌍은 다시 묻지 않는다. 기사를 배정할 때 두 사건 사이에서 이미 확률 기준보다 낮은 확률을 받은 쌍은 묻지 않고 합치지 않는다
- 기준을 바꿔 지난 배정을 다시 판정할 때는 Jev 를 부르지 않는다. 그 뒤 병합이 묻는 쌍은 [사건 묶기](#사건-묶기)에 있다

키와 모델:

- 키가 없으면 앱이 뜨지 않는다. 배포 구성은 줄이 없거나 값이 비면 Compose 가 변수 이름을 말하며 멈춘다. 공백 · 제어 문자 · ASCII 밖의 문자가 있거나 512자를 넘는 키도 앱이 뜨지 않는다
- 키가 맞는지는 평가 때 드러난다. 틀린 키면 아래처럼 멈추고 앱 로그에 경고를 남긴다. 키를 고쳐 앱을 다시 띄우면 대기에 남은 것을 그대로 이어 한다
  - 태그 평가 — 경고 `평가기를 쓸 수 없어 회차를 멈췄다`. 기사는 평가 대기에 남는다
  - 사건 묶기 — 애매한 구간의 기사에서 멈추고 경고 `평가기를 쓸 수 없어 배정 회차를 멈췄다` 를 남긴다. 기사는 배정 대기에 남는다
  - 사건 병합 — 경고 `평가기를 쓸 수 없어 병합 회차를 멈췄다`. 키를 고친 뒤 다시 본다
- 모델 기본값 `jev-latest` 는 TypeSafe 가 새 버전을 올리면 따라간다. 평가마다 실제로 답한 버전이 저장된다. 태그 기준 · 저장 기준을 맞춘 뒤에는 버전 ID 로 고정한다. 고정한 버전이 내려가면 평가가 멈추고 태그 평가와 같은 경고가 남는다. 그때는 새 버전으로 바꾼다
- OpenRouter 로 부르려면 아래 셋을 바꾼다. 같은 요청 · 응답 스키마의 호환 경로이고, 실제로 확인한 경로는 TypeSafe 직접이다
  - 기본 주소 — `https://openrouter.ai/api`
  - 모델 — `typesafe/` 이름. 예: `typesafe/jev-1.13`, 최신 별칭은 `~typesafe/jev-latest`
  - 키 — OpenRouter 키
- 네트워크가 바뀌어(호스트의 네트워크 전환 · 공유기나 NAT 장비 재시작) Jev 와의 연결이 신호 없이 끊겨도 앱을 다시 띄울 필요가 없다. 그 연결로 간 요청 하나가 응답 마감(15초)에 걸려 시간 초과가 되고, 다음 요청부터 새 연결로 이어 간다
- 호출 한도 · 일시적인 서버 오류 · 시간 초과 · 연결 실패는 기사마다 1 · 2 · 4 · 8 · 16 · 32분, 그 뒤로는 한 시간마다 다시 시도한다. 횟수에 상한이 없어 기사가 실패로 남지 않고, Jev 장애가 풀리면 한 시간 안에 평가된다. 그동안의 기사 수는 [평가 현황](tag-sets.md#평가-현황으로-근거를-본다)의 "그중 일시 실패로 미룸"으로 본다
- 잔액이 떨어졌을 때 TypeSafe 가 주는 응답은 문서에 없다. 호출 한도로 온다면 잔액을 채울 때까지 기사가 한 시간마다 다시 시도하며 대기에 남는다
- 모델 · 기본 주소의 값을 비운 줄(`YOZMNEWS_JEV_MODEL=`)은 빈 값이 그대로 넘어가 앱이 뜨지 않는다. 쓰지 않을 때는 줄을 지우거나 주석으로 둔다

## 사건 묶기

| 변수 | 필수 | 쓰는 곳 | 값 예시 | 바꾸는 것 |
|---|---|---|---|---|
| `YOZMNEWS_EVENT_ASSIGNMENT_WINDOW` | 아니오 | `app` → `yozmnews.event-assignment.window` | `48h` | 시간 창 — 기사의 발행 시각과 이만큼 떨어진 사건까지 후보로 본다. 기본 72시간 |
| `YOZMNEWS_EVENT_ASSIGNMENT_UPPER` | 아니오 | `app` → `yozmnews.event-assignment.upper` | `0.85` | 위 기준 — 점수가 이 이상이면 Jev 없이 붙인다. 기본 0.90 |
| `YOZMNEWS_EVENT_ASSIGNMENT_LOWER` | 아니오 | `app` → `yozmnews.event-assignment.lower` | `0.50` | 아래 기준 — 이 이상 · 위 기준 미만이면 Jev 에 묻는다. 기본 0.65 |
| `YOZMNEWS_EVENT_ASSIGNMENT_STORE` | 아니오 | `app` → `yozmnews.event-assignment.store` | `0.35` | 저장 기준 — 이 이상인 후보를 점수 · 판정 확률과 함께 남겨 기준을 바꿀 때의 재판정에 쓰고, 사건을 합칠 때 그 쌍을 물을지 정하는 데도 쓴다. 기본 0.40 |
| `YOZMNEWS_EVENT_ASSIGNMENT_PROBABILITY` | 아니오 | `app` → `yozmnews.event-assignment.probability` | `0.60` | 확률 기준 — Jev 가 답한 확률이 이 이상이어야 붙인다. 기본 0.50 |
| `YOZMNEWS_EVENT_ASSIGNMENT_CLOSE_AFTER` | 아니오 | `app` → `yozmnews.event-assignment.close-after` | `10d` | 닫는 기간 — 사건에 마지막으로 기사가 붙은 뒤 이만큼 새 기사가 없으면 닫는다. 기본 4일 |
| `YOZMNEWS_EVENT_ASSIGNMENT_MAX_OPEN` | 아니오 | `app` → `yozmnews.event-assignment.max-open` | `21d` | 최대 기간 — 사건을 연 뒤 이만큼 지나면 새 기사가 있어도 닫는다. 기본 14일(측정 전) |

- 사건 기준(시간 창 · 위 · 아래 · 확률 기준) · 저장 기준 · 닫는 기간의 기본값을 정한 근거는 [ADR-0109](../adr/0109-event-clustering-defaults-chosen-on-the-evaluation-set-with-operator-review-and-closing-from-operating-records.md) · [ADR-0120](../adr/0120-event-membership-probability-threshold-default-chosen-by-merge-precision-among-values-indistinguishable-in-assignment.md)에 있다
- 사건 기준 · 저장 기준의 기본값은 기본 임베딩 모델(로컬 모델)에 맞춘 값이다. 임베딩 모델이 바뀌면 점수 분포가 달라지므로 기준도 함께 본다. 측정한 외부 모델의 권장 기준은 [임베딩](#임베딩)에 있다
- 값을 정할 근거(사건별 점수 · 판정 방식, 판정 기록의 확률)는 운영자 화면에서 본다([사건 · 흐름 화면 읽기](events.md#사건-배정-기준)). 값의 뜻과 규칙은 [event Spec §5](../specs/event.md#사건-배정)에 있고, 닫는 기간 · 최대 기간의 규칙은 [event Spec §5 의 닫기](../specs/event.md#사건-정리)에 있다
- 0 ≤ 저장 기준 ≤ 아래 기준 ≤ 위 기준 ≤ 1, 0 < 확률 기준 ≤ 1, 시간 창은 초 단위여야 한다. 닫는 기간 · 최대 기간도 초 단위이고 시간 창 ≤ 닫는 기간 ≤ 최대 기간이어야 한다. 어기면 앱이 뜨지 않는다. 값을 비운 줄은 앱의 기본값이 되지 않으므로 쓰지 않을 때는 주석으로 둔다

기준을 바꾼 뒤:

- 값을 바꿔 앱을 다시 띄우면, 앱이 지난 배정을 저장해 둔 점수 · 확률로 다시 판정한다. 남은 배정이 있는 동안 200건씩 쉬지 않고 이어 간다([밀린 대기 처리](#밀린-대기-처리)). 이 재판정은 Jev 를 부르지 않는다
- 그 뒤 병합이 열린 사건을 한 번씩 다시 본다. 재판정으로 갈리거나 합쳐진 사건의 새 쌍 가운데 애매한 구간에 든 쌍은 Jev 에 묻는다. 배정할 때 받은 확률이 새 확률 기준보다 낮은 쌍은 묻지 않는다
- 확률 기준을 내리면 배정할 때 받은 확률이 새 기준 이상이 된 쌍을 병합이 묻는다. 이 쌍은 내린 기준만으로 합쳐지지 않는다. 병합 때 이미 물어 받은 확률이 새 기준 이상인 쌍은 다시 묻지 않고 합친다
- 닫힌 사건의 배정은 다시 판정하지 않고 기준만 새것으로 적는다
- 저장 기준보다 낮은 점수의 후보는 남아 있지 않다. 그래서 아래 기준을 판정 때의 저장 기준 아래로 내린 효과는 지난 배정에 보이지 않는다

닫기와 사건 정비:

- 하루 한 번 도는 사건 정비 작업이 사건을 닫는다. 닫는 기간 · 최대 기간을 바꾸면 그 뒤의 닫기에만 쓰고, 이미 닫힌 사건은 다시 열지 않는다
- 같은 작업이 기사 표현(사건 묶기가 기사마다 만든 임베딩과 핵심 말)을 지운다. 지우는 것은 닫힌 사건 기사의 기사 표현과, 만든 지 시간 창에 여유를 더한 기간이 지났는데 열린 사건에 배정되지 않은 기사 표현이다
- 같은 작업이 닫힌 사건을 찾는 장기 검색 인덱스를 모델 버전마다 하나 만든다. 만들려면 앱의 DB 계정이 `events` 테이블의 소유자여야 한다. 배포 구성의 DB 계정은 마이그레이션으로 테이블을 만든 계정이라 따로 할 일이 없다
- 외부 DB 에서 앱 계정이 소유자가 아니면 인덱스를 만들지 못하고 앱 로그에 경고 `장기 검색 인덱스를 만들지 못했다` 를 남긴다. 사건 묶기의 결과는 같고 장기 검색만 느리다. 앱은 다음 날 다시 만들어 본다

사건 묶기를 켜기 전에 저장된 기사는 사건이 없다. 운영자 API `POST /api/admin/event-intake-fills`(본문 `{"days": 일수}`, 1 ~ 30일)로 그 기간에 처음 본 기사 가운데 사건이 없는 기사를 사건 묶기에 넣는다. 이 채우기는 운영자 화면에는 없다. 넣은 기사는 [밀린 대기 처리](#밀린-대기-처리)대로 쉬지 않고 처리되고, 진행은 운영자 화면 처리 현황의 기사 표현 · 사건 배정 · 사건 병합 행에서 본다.

### 임베딩

| 변수 | 필수 | 쓰는 곳 | 값 예시 | 바꾸는 것 |
|---|---|---|---|---|
| `YOZMNEWS_EMBEDDING_PROVIDER` | 아니오 | `app` → `yozmnews.embedding.provider` | `openai-compatible` | 기사 임베딩 방식 — `onnx`(기본, 이미지 안의 로컬 모델) · `openai-compatible`(외부 API) |
| `YOZMNEWS_EMBEDDING_OPENAI_COMPATIBLE_BASE_URL` | 외부 방식에서 예 | `app` → `yozmnews.embedding.openai-compatible.base-url` | `https://api.upstage.ai/v1` · `https://openrouter.ai/api/v1` | 외부 API 주소 — 앱이 뒤에 `/embeddings` 를 붙인다 |
| `YOZMNEWS_EMBEDDING_OPENAI_COMPATIBLE_MODEL` | 외부 방식에서 예 | `app` → `yozmnews.embedding.openai-compatible.model` | `solar-embedding-2-query` · `qwen/qwen3-embedding-4b` | 외부 모델 이름 |
| `YOZMNEWS_EMBEDDING_OPENAI_COMPATIBLE_API_KEY` | 아니오 | `app` → `yozmnews.embedding.openai-compatible.api-key` | 제공자 콘솔에서 만든 키 | 외부 API 키 — [비밀 값](#비밀-값). 비면 인증 헤더를 보내지 않는다(키 없이 받는 직접 띄운 서버) |
| `YOZMNEWS_EMBEDDING_OPENAI_COMPATIBLE_DIMENSIONS` | 외부 방식에서 예 | `app` → `yozmnews.embedding.openai-compatible.dimensions` | `1024` | 모델이 내는 벡터 차원 — 1 ~ 4,000 |
| `YOZMNEWS_EMBEDDING_OPENAI_COMPATIBLE_SEND_DIMENSIONS` | 아니오 | `app` → `yozmnews.embedding.openai-compatible.send-dimensions` | `true` | 요청에 차원(`dimensions`)을 담는다 — 기본 `false`. 차원을 줄여 받는 모델에서만 켠다 |
| `YOZMNEWS_EMBEDDING_OPENAI_COMPATIBLE_INPUT_PREFIX` | 아니오 | `app` → `yozmnews.embedding.openai-compatible.input-prefix` | `query: ` | 텍스트마다 앞에 붙일 문자열 — 기본 없음 |
| `YOZMNEWS_EMBEDDING_OPENAI_COMPATIBLE_BATCH_SIZE` | 아니오 | `app` → `yozmnews.embedding.openai-compatible.batch-size` | `16` | 한 요청에 담는 기사 수 — 1 ~ 256, 기본 32 |

방식:

- 기본(`onnx`)은 이미지에 든 `multilingual-e5-small` int8 모델로 앱 안에서 임베딩한다. 실행 중 외부로 나가는 요청이 없고 추가 비용이 없다. 대신 앱 메모리가 늘고, 크기는 [앱 메모리와 이미지 크기](deployment.md#앱-메모리와-이미지-크기)에 있다. 기본 방식을 정한 근거는 [ADR-0090](../adr/0090-article-embedding-defaults-to-an-in-app-local-model-with-an-openai-compatible-api-by-setting.md) · [ADR-0091](../adr/0091-local-embedding-model-is-multilingual-e5-small-int8-fetched-at-build-into-the-image-with-onnx-telemetry-off.md)에 있다
- 로컬 모델은 ONNX Runtime 의 사용 통계 전송을 끄는 환경 변수(`ORT_DISABLE_TELEMETRY=1`)가 없으면 열리지 않는다. 배포 이미지가 이 값을 갖고 있어 따로 할 일이 없다
- **외부 방식은 기사 제목과 요약문 앞부분을 그 API 제공자에게 보낸다.** 비용은 그 키의 계정에 청구된다. 제공자의 데이터 이용 조건(입력을 학습에 쓰는지 등)은 운영자가 확인한다. 공유 평가도 같은 기사 제목 · 요약문을 Jev 에 보낸다
- 외부 방식은 OpenAI 의 `/embeddings` 와 같은 요청 · 응답을 받는 API 면 쓸 수 있다. 상용 API, OpenRouter 같은 중계, 직접 띄운 임베딩 서버가 그렇다. 응답 벡터는 앱이 정규화하므로 정규화하지 않는 API 도 된다
- 모델에 따라 품질이 크게 다르다. 측정한 모델별 품질 · 비용은 [임베딩 모델 조사](../research/2026-11-embedding-models.md)에 있다
- 외부 방식은 시스템 프록시 설정을 읽지 않고 리다이렉트를 따르지 않는다. 바깥 연결이 프록시를 거쳐야만 하는 망에서는 쓸 수 없다

외부 방식의 값:

- 차원은 모델의 문서에서 확인해 적는다. 응답 벡터의 차원이 이 값과 다르면 앱 로그에 `임베더가 실패해 회차를 멈췄다` 가 남고 처리하지 않는다
- 차원 전송은 차원을 줄여 받을 수 있는 모델(OpenAI text-embedding-3 등)에서만 켠다. 받지 않는 API 는 요청을 거부한다
- 입력 앞 문자열은 모델이 요구할 때만 적는다(예: e5 계열은 `query: `). 끝 공백도 값에 들므로 `deploy/.env` 에서 따옴표로 감싸 적는다
- 아래 가운데 하나면 앱이 뜨지 않고, 기동 로그에 설정 이름과 환경 변수 이름이 나온다. 키가 맞는지는 임베딩 때 드러난다
  - 방식 이름이 `onnx` · `openai-compatible` 이 아니다
  - 외부 방식에서 주소 · 모델 · 차원이 없거나 범위를 벗어난다
  - 키에 공백 · 제어 문자 · ASCII 밖의 문자가 있거나 512자를 넘는다

실행 중 실패는 종류마다 다르게 처리한다([ADR-0092](../adr/0092-embedder-failures-in-three-kinds-with-rejected-articles-isolated-and-dropped-after-a-limit.md)).

- 연결 실패 · 시간 초과 · 호출 한도 · 서버 오류 — 경고 `임베더가 일시 실패해 회차를 멈췄다`. 기사는 대기에 남아 1분 뒤 다시 시도한다. 네트워크가 바뀌어 연결이 신호 없이 끊긴 때도 그 연결로 간 요청 하나만 시간 초과(30초)가 되고, 다음 시도는 새 연결로 간다. 앱을 다시 띄울 필요가 없다
- 틀린 키 · 권한 · 없는 모델 · 읽을 수 없는 응답 — 경고 `임베더를 쓸 수 없어 회차를 멈췄다`. 설정을 고쳐 앱을 다시 띄우면 대기의 기사를 그대로 처리한다
- 입력을 거부한 기사(API 의 400 · 413 · 422 응답) — 그 기사만 가려 거부 수를 센다. 세 번째 거부에 경고 `임베더가 기사를 거부해 사건 묶기에서 뺐다` 를 남기고 사건 묶기에서 뺀다. 뺀 기사는 [채우기](#사건-묶기)로 다시 넣을 수 있다
- API 가 설정 때문에 요청을 거부해도(예: 받지 않는 차원 전송) 같은 응답이라 기사마다 거부로 센다. 정보 로그 `임베더가 기사를 거부했다` 가 여러 기사에 이어지면 설정을 고쳐 앱을 다시 띄우고, 그새 뺀 기사는 채우기로 다시 넣는다

**방식 · 모델을 바꾸면 새 기사는 새 사건을 연다.** 사건은 모델 버전마다 따로라, 바꾼 뒤의 기사는 바꾸기 전 사건에 붙지 않는다.

- 모델마다 코사인 분포가 크게 달라 [사건 기준](#사건-묶기)도 새 모델에 맞춰 다시 본다. 기본값은 기본 로컬 모델에 맞춘 값이다
- 아래 두 외부 모델은 권장 기준이 있다. 입력 앞 문자열 없이 잰 값이고, 시간 창 · 닫는 기간 · 최대 기간은 기본값 그대로 둔다. 기준을 정한 근거는 [ADR-0109](../adr/0109-event-clustering-defaults-chosen-on-the-evaluation-set-with-operator-review-and-closing-from-operating-records.md)에 있다
- 표에 없는 모델은 운영자 화면의 점수 · 판정 기록을 보며 맞춘다. 제공자가 모델을 바꾸거나 내리면 그 행은 맞지 않는다

| 모델(제공자 · 차원) | 위 기준 | 아래 기준 | 확률 기준 | 저장 기준 |
|---|---|---|---|---|
| `qwen/qwen3-embedding-4b`(OpenRouter · 2560) | 0.80 | 0.50 | 0.50 | 0.30 |
| `solar-embedding-2-query`(Upstage · 1024) | 0.80 | 0.45 | 0.50 | 0.30 |

## 흐름 잇기

| 변수 | 필수 | 쓰는 곳 | 값 예시 | 바꾸는 것 |
|---|---|---|---|---|
| `YOZMNEWS_STORYLINE_LINKING_WINDOW` | 아니오 | `app` → `yozmnews.storyline-linking.window` | `21d` | 시간 창 — 판정할 사건의 첫 · 마지막 기사 시각에서 이만큼 떨어진 흐름 · 사건까지 견준다. 기본 14일(측정 전) |
| `YOZMNEWS_STORYLINE_LINKING_LOWER` | 아니오 | `app` → `yozmnews.storyline-linking.lower` | `0.82` | 아래 기준 — 점수가 이 이상 · 위 기준 미만인 후보(띠)는 Jev 에 같은 사안의 전개인지 묻는다. 기본 0.84 |
| `YOZMNEWS_STORYLINE_LINKING_UPPER` | 아니오 | `app` → `yozmnews.storyline-linking.upper` | `0.90` | 위 기준 — 점수가 이 이상이면 Jev 없이 붙이거나 짝으로 새 흐름을 연다. 기본 0.88 |
| `YOZMNEWS_STORYLINE_LINKING_PROBABILITY` | 아니오 | `app` → `yozmnews.storyline-linking.probability` | `0.6` | 확률 기준 — 띠 안 후보는 Jev 가 답한 확률이 이 이상인 것 가운데 가장 높은 것에 붙인다. 기본 0.70 |

- 띠는 점수가 아래 기준 이상 위 기준 미만인 구간이다. 운영자 화면의 소속 근거에 이 이름으로 보인다
- 띠 판정은 Jev 를 부르므로 [공유 평가](#공유-평가)의 Jev 키가 있어야 돈다. 운영자 비용이다. 아래 기준을 위 기준과 같게 두면 띠가 비어 Jev 를 묻지 않고 점수만으로 정한다
- 점수가 아래 기준보다 낮은 후보는 판정에 쓰지 않는다. 소속이 늘어난 사건의 이웃 사건을 잇기 대기에 다시 넣는 하한도 아래 기준이다
- 세 기준의 기본값은 기본 임베딩 모델과 Jev 질문 문구에 맞춘 값이다. 정한 근거는 [ADR-0195](../adr/0195-storyline-linking-band-and-probability-defaults-chosen-for-precision-by-simulator-grid-evaluation-instance-and-operator-sample-review.md)에 있다. 값의 뜻과 규칙은 [storyline Spec §5](../specs/storyline.md#잇기-규칙)와 [띠 판정](../specs/storyline.md#띠-판정)에 있다
- 시간 창은 0 보다 큰 초 단위, 0 < 아래 기준 ≤ 위 기준 ≤ 1, 확률 기준은 0 보다 크고 1 이하여야 한다. 어기면 앱이 뜨지 않는다. 값을 비운 줄은 앱의 기본값이 되지 않으므로 쓰지 않을 때는 주석으로 둔다
- `YOZMNEWS_STORYLINE_LINKING_THRESHOLD`(기준 점수 하나)는 받지 않는 변수다. `deploy/.env` 에 있으면 앱이 뜨지 않고 새 변수 셋을 알린다. 그 줄을 지운다. 그 값을 그대로 쓰려면 아래 · 위 기준에 같은 값을 준다(띠 없음)

값을 고를 때:

- 점수는 작은 차이에 민감하다. 점수의 대부분이 사건 중심의 코사인이고, 기본 임베딩 모델에서는 코사인이 좁은 범위에 몰려 있다
- 같은 분야의 무관한 사건(사건사고 · 날씨처럼 날마다 비슷한 기사가 나오는 분야)이 기준 바로 위 점수로 붙어 한 흐름에 모이는 것을 띠 판정이 거른다. 이렇게 모인 흐름이 분야 모음이다
- 위 기준을 올리거나 아래 기준을 내리면 띠가 넓어져 묻는 후보 · Jev 비용 · 잇기 처리 시간이 는다
- 확률 기준을 내리면 이어지는 사건이 늘지만 분야 모음도 다시 는다
- 값을 바꾼 뒤에는 운영자 화면에서 사건 수가 많은 흐름과 판정 확률로 붙은 소속을 표본으로 확인한다
- 임베딩 모델을 바꾸면 값을 다시 정한다

값을 바꾼 뒤:

- 값을 바꿔 앱을 다시 띄우면 그 뒤의 판정에만 쓴다. 지난 소속은 그대로 남고, 새 기준으로 저절로 다시 판정하지 않는다
- 새 값으로 지난 사건을 다시 보려면 아래 채우기를 쓴다. 채우기는 소속을 더할 수는 있지만 빼지는 않는다
- 띠 안 후보에 물은 확률은 (사건, 후보)마다 기록해 다시 쓴다. 그 사건의 기사 수나 후보 흐름의 사건 수가 물었을 때의 두 배가 되면 다시 묻는다. 기준을 바꿔도 기록은 그대로 쓴다

흐름 잇기를 처음 켜기 전의 사건은 흐름에 들지 않는다. 켠 뒤 바뀌는 사건만 잇기 대기에 들어온다. 운영자 API `POST /api/admin/storyline-linking-fills`(본문 `{"days": 일수}`, 1 ~ 180일)로 그 기간에 마지막 기사가 있는 사건(닫힌 사건 포함)을 잇기 대기에 넣는다. 지금에서 거슬러 세므로, 이을 기간의 처음이 지금에서 며칠 전인지를 일수로 준다. 이 채우기는 운영자 화면에는 없다. 넣은 사건은 [밀린 대기 처리](#밀린-대기-처리)대로 쉬지 않고 판정되고, 진행은 운영자 화면 처리 현황의 흐름 잇기 · 흐름 관계 행에서 본다. 잇기가 소속을 바꾼 흐름이 관계 대기에 들어 흐름 관계가 뒤따른다.

판정 실패:

- 예상하지 못한 오류로 다섯 번 거듭 실패한 사건은 대기에서 빠지고 앱 로그에 오류 `스토리라인 잇기 판정이 거듭 실패해 대기에서 뺐다` 를 남긴다. 원인을 고친 뒤 채우기로 다시 넣는다
- Jev 가 일시 오류(서버 오류 · 호출 한도 · 시간 초과 · 연결 실패)로 답하면 그 사건의 판정을 1분부터 두 배씩(한 시간까지) 미룬다. 대기에서 빠지지 않고, Jev 장애가 풀리면 한 시간 안에 다시 묻는다
- Jev 를 쓸 수 없으면(키 · 크레딧) 판정이 멈추고 오류 `스토리라인 잇기 판정을 멈췄다` 를 남긴다. 잇기는 1분마다 다시 돌므로 원인을 고치면 이어서 판정한다

흐름 정돈:

- 같은 사건들로 된 흐름 둘은 하나로 합쳐진다. 사건 하나만 남은 흐름은 그 사건을 가진 다른 흐름에 합쳐지거나 풀린다. 판정할 때 저절로 하므로 따로 할 일이 없다([storyline Spec §5](../specs/storyline.md#정돈))
- 그런 흐름이 정돈되지 않은 채 남아 있으면 채우기로 그 사건들을 다시 판정해 정돈한다
- 같은 사안이 다른 사건들로 둘로 열린 흐름은 [흐름 관계](#흐름-관계)의 판정이 합친다

## 흐름 관계

흐름 사이의 포함 · 이어짐을 판정하는 기준이다. 판정은 Jev 를 부르므로 [공유 평가](#공유-평가)의 Jev 키가 있어야 돈다. 운영자 비용이다.

| 변수 | 필수 | 쓰는 곳 | 값 예시 | 바꾸는 것 |
|---|---|---|---|---|
| `YOZMNEWS_STORYLINE_RELATION_PROBABILITY` | 아니오 | `app` → `yozmnews.storyline-relation.probability` | `0.7` | 확률 기준 — Jev 가 가장 높게 답한 관계의 확률이 이 이상이어야 맺는다. 기본 0.60(측정 전) |
| `YOZMNEWS_STORYLINE_RELATION_ONE_MATTER` | 아니오 | `app` → `yozmnews.storyline-relation.one-matter` | `0.3` | 한 사안 기준 — 두 흐름이 각각 한 사안의 전개일 확률 가운데 작은 쪽이 이 이상이어야 맺는다. 기본 0.20(측정 전) |
| `YOZMNEWS_STORYLINE_RELATION_MIN_EVENTS` | 아니오 | `app` → `yozmnews.storyline-relation.min-events` | `4` | 사건 수 하한 — 두 흐름 모두 직접 가진 사건이 이 수 이상이어야 묻는다. 기본 3(측정 전) |
| `YOZMNEWS_STORYLINE_RELATION_CANDIDATE_SCORE` | 아니오 | `app` → `yozmnews.storyline-relation.candidate-score` | `0.9` | 후보 점수 기준 — 사건을 함께 갖지 않은 쌍은 흐름 표현끼리의 점수가 이 이상이어야 묻는다. 기본 0.88(측정 전) |
| `YOZMNEWS_STORYLINE_RELATION_MERGE_PROBABILITY` | 아니오 | `app` → `yozmnews.storyline-relation.merge-probability` | `0.75` | 합치기 확률 기준 — Jev 가 두 흐름을 같은 사안의 조각이라고 답한 확률이 이 이상이면 둘을 하나로 합친다. 확률 기준 이상이어야 한다. 기본 0.65(확률 기준을 그보다 높게 정했으면 확률 기준) |
| `YOZMNEWS_STORYLINE_RELATION_WINDOW` | 아니오 | `app` → `yozmnews.storyline-relation.window` | `21d` | 시간 창 — 점수로 후보를 찾을 때 흐름의 첫 · 마지막 기사 시각에서 이만큼 떨어진 흐름까지 본다. 기본 14일(측정 전) |

- 합치기 확률 기준을 뺀 다섯 기준의 기본값은 흐름 쌍을 직접 판정한 세트로 고른 값이다([흐름 품질 재기](storyline-quality.md#관계를-쌍-판정으로-재기)). 정한 근거와 재지 않은 것은 [ADR-0132](../adr/0132-storyline-relations-are-judged-by-jev-on-candidate-pairs-and-linked-only-above-a-probability-threshold.md)에 있다. 값의 뜻과 규칙은 [storyline Spec §5](../specs/storyline.md#스토리라인-사이-관계)에 있다
- 확률 기준 · 후보 점수 기준은 0 보다 크고 1 이하, 합치기 확률 기준은 확률 기준 이상 1 이하, 한 사안 기준은 0 이상 1 이하, 사건 수 하한은 2 이상, 시간 창은 0 보다 큰 초 단위여야 한다. 어기면 앱이 뜨지 않는다. 값을 비운 줄은 앱의 기본값이 되지 않으므로 쓰지 않을 때는 주석으로 둔다

합치기:

- 합치기는 되돌릴 수 없다. 합치기 확률 기준을 올리면 잘못 합치는 일이 줄고 둘로 남는 조각이 는다
- 같은 요청도 확률이 실행마다 조금씩 흔들려, 기준 근처의 쌍은 합쳐지기도 하고 아니기도 하다
- 합치기 확률 기준의 기본값을 정한 근거는 [ADR-0234](../adr/0234-fragments-of-one-matter-are-recognised-by-the-relation-judgement-and-merged-above-a-merge-probability-without-a-way-back.md)에 있다
- 합쳐진 것은 [흐름 상세](events.md#흐름-상세)의 "합쳐진 흐름"에서 판정 원본과 함께 본다

값을 고를 때:

- 확률 기준을 올리면 틀린 관계가 줄고 찾는 관계도 준다
- 한 사안 기준은 종류가 비슷한 일들을 모은 흐름을 관계에서 거른다
- 사건 수 하한 · 후보 점수 기준을 내리면 묻는 쌍이 늘어 Jev 비용이 는다
- 후보 점수 기준은 [흐름 잇기](#흐름-잇기)의 아래 · 위 기준과 같은 눈금이다. 임베딩 모델을 바꾸면 함께 다시 정한다
- 관계는 운영자가 하나씩 고치지 않는다. [흐름 상세](events.md#흐름-상세)의 관계 · 물은 쌍의 결말과 확률을 보고 이 기준을 고른다([ADR-0137](../adr/0137-storyline-relations-are-not-edited-one-by-one-by-operators-and-are-tuned-through-relation-criteria.md))
- 물은 쌍의 확률은 앱이 저장된 판정 원본을 다시 읽어 보인다. Jev 를 부르지 않지만, 화면을 내는 앱(`web` 역할)에 Jev 키가 없으면 확률이 보이지 않는다

판정이 도는 방식:

- 판정은 잇기와 따로 1분마다 도는 반복 작업이 한다. 잇기가 소속이 바뀐 흐름을 관계 대기에 넣는다. 그래서 관계 대기에 든 적이 없는 흐름은 [흐름 잇기 채우기](#흐름-잇기)로 그 사건들을 다시 판정하면 들어간다. 채우기는 그 기간의 흐름 쌍을 Jev 에 묻게 하므로 기간을 넓히기 전에 비용을 가늠한다
- 값을 바꿔 앱을 다시 띄우면 그 뒤의 판정에만 쓴다. 이미 물은 쌍은 작은 쪽 흐름의 사건 수가 물었을 때의 두 배 이상이 되면 다시 묻고, 그때 마지막 판정을 따라 관계가 바뀌거나 지워질 수 있다
- 소프트웨어를 올려 관계 판정의 문구 버전이 바뀌면, 올린 뒤 처음 뜰 때 물은 쌍의 기록을 비우고 모든 흐름을 관계 대기에 넣는다. 모든 쌍을 다시 Jev 에 묻게 되어 한동안 판정 비용이 는다. 지금 관계는 그대로 두고 다시 물은 판정이 고쳐 쓴다([ADR-0236](../adr/0236-raising-the-relation-wording-version-clears-asked-records-and-asks-every-storyline-again.md))
- Jev 가 일시 오류(서버 오류 · 호출 한도 · 시간 초과 · 연결 실패)로 답하면 그 흐름의 판정을 1분부터 두 배씩(한 시간까지) 미룬다. 관계 대기에서 빠지지 않고, Jev 장애가 풀리면 한 시간 안에 다시 묻는다
- Jev 를 쓸 수 없으면(키 · 크레딧) 판정이 멈추고 오류 `스토리라인 관계 판정을 멈췄다` 를 남긴다. 판정은 1분마다 다시 돌므로 원인을 고치면 이어서 판정한다

## 흐름 상태

| 변수 | 필수 | 쓰는 곳 | 값 예시 | 바꾸는 것 |
|---|---|---|---|---|
| `YOZMNEWS_STORYLINE_STATE_QUIET_AFTER` | 아니오 | `app` → `yozmnews.storyline-state.quiet-after` | `10d` | 잠잠 기간 — 흐름의 마지막 기사 뒤 이만큼 새 기사가 없으면 잠잠이다. 기본 7일(측정 전) |
| `YOZMNEWS_STORYLINE_STATE_ENDED_AFTER` | 아니오 | `app` → `yozmnews.storyline-state.ended-after` | `60d` | 끝남 기간 — 마지막 기사 뒤 이만큼 새 기사가 없으면 끝남이다. 기본 30일(측정 전) |

- 값의 뜻과 규칙은 [storyline Spec §5](../specs/storyline.md#상태)에 있다
- 두 기간은 0 보다 큰 초 단위이고 잠잠 기간이 끝남 기간보다 짧아야 한다. 어기면 앱이 뜨지 않는다. 값을 비운 줄은 앱의 기본값이 되지 않으므로 쓰지 않을 때는 주석으로 둔다
- 상태는 저장하지 않고 볼 때마다 정하므로, 값을 바꿔 앱을 다시 띄우면 모든 흐름에 바로 적용된다. 끝난 흐름도 최근 기사가 있는 사건이 붙으면 다시 진행이 된다
- 상태는 [큰 화제 화면](events.md#큰-화제)의 상태 칸에서 본다

## 밀린 대기 처리

사건 묶기(기사 표현 · 사건 배정 · 사건 재판정 · 사건 병합) · 흐름 잇기 · 흐름 관계 · 태그 평가의 반복 작업은 1분마다 돈다. 한 번 돌 때 대기에서 정해진 수(뭉치)를 처리하고, 대기가 남았으면 시작한 지 5분까지 뭉치를 거듭 가져온다([platform Spec](../specs/platform.md#반복-회차)). 설정할 값은 없다.

- 다시 묶기 · 다시 잇기 · 태그 재평가로 대기가 밀리면 Jev 응답 속도로 비운다. 같은 일의 Jev 비용은 같고 시간당 지출이 커진다. 크게 채우기 전에 비용을 가늠하고 크레딧을 확인한다
- Jev 가 일시 오류(서버 오류 · 호출 한도 · 시간 초과 · 연결 실패)로 답하면 그 뭉치 뒤에 쉬고 다음 분에 다시 돈다. 장애가 잦으면 밀린 대기가 그만큼 천천히 빈다
- 사건 묶기는 네 단계를 한 작업에서 차례로 돌리므로, 다시 묶는 동안 한 번 돌기가 20분 남짓 걸릴 수 있다. 그동안 새로 들어온 기사의 사건 묶기가 늦다
- 진행은 운영자 화면 **처리 현황**(`/admin/processing`, API `GET /api/admin/processing`)에서 본다. 단계마다 대기(점유 중 · 미룬 것 포함) · 미룸(다시 시도할 시각을 기다리는 대기와 태그 평가의 정착 시간) · 최근 1시간 처리 수 · 회차 수 · 마지막으로 끝난 때와 까닭을 보인다. 화면은 30초마다 다시 읽는다

## 백그라운드 작업

| 변수 | 필수 | 쓰는 곳 | 값 예시 | 바꾸는 것 |
|---|---|---|---|---|
| `YOZMNEWS_JOB_WORKERS` | 아니오 | `app` → `jobrunr.background-job-server.worker-count` | `8` | 작업 서버가 동시에 실행하는 백그라운드 작업 수 |

- 작업 서버는 작업 역할(`worker`)을 켠 프로세스마다 하나다. 배포 구성에서는 `app` 하나다
- 피드 수집을 비롯한 모든 백그라운드 작업이 이 수를 나눠 쓴다. 그래서 이 값이 동시에 도는 피드 수집 수의 상한이기도 하다
- 앱의 역할은 배포 정의(`deploy/compose.yaml`)가 `SPRING_PROFILES_ACTIVE: web,worker` 로 고정한다. `deploy/.env` 로 바꾸는 값이 아니다([platform Spec](../specs/platform.md#역할)). 측정용 시계를 켜는 profile `measurement` 는 일회용 측정 인스턴스에서만 더한다 — [측정용 시계 쓰기](measurement-clock.md)
- 줄이 없으면 앱의 기본값(`backend/src/main/resources/application.yaml`)을 쓴다. 작업 서버 자체의 기본값은 호스트 코어 수에 따라 달라지므로 앱이 값을 고정해 둔다
- 값을 비운 줄(`YOZMNEWS_JOB_WORKERS=`)은 빈 값이 그대로 넘어가 앱의 기본값이 아니라 작업 서버의 기본값이 된다. 쓰지 않을 때는 줄을 지우거나 주석으로 둔다

## 운영자

| 변수 | 필수 | 쓰는 곳 | 값 예시 | 바꾸는 것 |
|---|---|---|---|---|
| `YOZMNEWS_ADMIN_TOKEN` | 아니오 | `app` → `yozmnews.admin.token` | `openssl rand -hex 32` 의 출력(64자) | 스크립트 · 도구(군집 품질 도구 · 태그 체계 curl · `deploy/smoke.sh`)가 운영자 API 를 `Authorization: Bearer` 로 부를 때 쓰는 운영자 토큰 — [비밀 값](#비밀-값) · [account Spec §7](../specs/account.md#7-설정) |

- 운영자 화면(`/admin`)은 이 토큰이 아니라 운영자 계정으로 로그인해 연다. 첫 운영자는 [계정과 고지](#계정과-고지)에 있다. 줄이 없거나 값이 비면 Bearer 로 부르는 길이 없을 뿐 운영자 화면 · 운영자 API 는 계정 세션으로 쓴다
- 값은 32 ~ 512자이고 영문 대소문자 · 숫자 · `-` `.` `_` `~` `+` `/` 와 끝의 `=` 만 쓴다. 어기면 앱이 뜨지 않는다. 틀린 토큰의 요청을 따로 제한하지 않으므로, 사람이 지은 문자열이 아니라 위 명령 같은 무작위 값을 쓴다
- 토큰을 아는 사람은 모두 운영자 API 를 쓴다(운영자 경로만 연다). 스크립트를 쓰지 않으면 두지 않는다. 바꾸려면 값을 바꿔 앱을 다시 띄운다. 틀린 토큰은 `401 admin-unauthorized` 로 거부된다
- 꺼진 피드를 켜면 앱이 피드를 한 번 받아 확인하므로 응답이 수십 초 걸릴 수 있다([공개 경로와 외부 서비스](deployment.md#공개-경로와-외부-서비스))
- 운영자 화면으로 소스를 등록하는 방법은 [소스 등록](sources.md)에 있다

## 공개

| 변수 | 필수 | 쓰는 곳 | 값 예시 | 바꾸는 것 |
|---|---|---|---|---|
| `PROXY_HOST_ADDRESS` | 아니오 | `proxy` 의 호스트 공개 주소 | `0.0.0.0` | proxy 를 공개할 호스트 주소 |
| `PROXY_HOST_PORT` | 아니오 | `proxy` 의 호스트 공개 포트 | `8080` | proxy 를 공개할 호스트 포트 |
| `YOZMNEWS_TRUSTED_PROXIES` | 아니오 | `proxy`(Caddy `trusted_proxies`) | `172.18.0.0/16` · `10.0.0.0/8 192.168.10.0/24` | 클라이언트 IP 를 믿을 앞단의 범위(CIDR, 공백으로 여럿) — 줄이 없으면 사설 대역(사설 IPv4 · IPv6 과 루프백), **값을 비우면 아무것도 믿지 않는다** |
| `YOZMNEWS_CLIENT_IP_HEADERS` | 아니오 | `proxy`(Caddy `client_ip_headers`) | `CF-Connecting-IP X-Forwarded-For` | 신뢰한 앞단의 요청에서 클라이언트 IP 를 읽을 헤더(공백으로 여럿, 앞의 것부터 보아 값이 있는 첫 헤더) — 줄이 없으면 `X-Forwarded-For` |

- 기본은 이 호스트의 루프백에만 공개한다(기본 주소 · 포트는 `deploy/compose.yaml`). Tunnel 없이 proxy 포트를 직접 공개할 때만 바꾼다
- `app` · `postgres` 는 어떤 설정으로도 호스트에 공개되지 않는다

클라이언트 IP:

- proxy 가 클라이언트 IP 를 정해 앱에 넘기는 방식과, 신뢰 범위를 잘못 둘 때 요청 제한이 무너지는 까닭은 [security.md "악용 방지"](../security.md#악용-방지)에 있다. 앞단을 붙이는 절차는 [배포의 공개 경로와 외부 서비스](deployment.md#공개-경로와-외부-서비스)에 있다
- 같은 호스트의 리버스 프록시 · Cloudflare Tunnel(`cloudflared`)처럼 앞단이 사설 주소로 proxy 에 붙는 구성은 줄을 두지 않아도 된다. 앞단이 다른 주소 대역에서 붙으면 그 대역을 적는다
- **앞단 없이 proxy 포트를 직접 공개**하면 범위를 비운다(`YOZMNEWS_TRUSTED_PROXIES=`). 클라이언트가 보낸 헤더를 믿지 않게 된다
- **앞단 뒤에서는 범위를 비우지 않는다.** `.env.example` 의 예시 줄을 값 없이 주석만 풀지 않는다

## 계정과 고지

| 변수 | 필수 | 쓰는 곳 | 값 예시 | 바꾸는 것 |
|---|---|---|---|---|
| `YOZMNEWS_FIRST_ADMIN_EMAIL` | 아니오 | `app` → `yozmnews.first-admin.email` | `admin@example.com` | 첫 운영자 계정의 이메일. 표시 이름은 `@` 앞부분이다 |
| `YOZMNEWS_FIRST_ADMIN_PASSWORD` | 아니오 | `app` → `yozmnews.first-admin.password` | 8 ~ 128자 | 첫 운영자 계정의 초기 비밀번호 — [비밀 값](#비밀-값). 첫 로그인에서 바꾼다 |

- 쓰는 운영자 계정이 없을 때만 쓴다. 두 변수를 함께 준다
- 운영자가 없는데 아래 가운데 하나면 앱이 뜨지 않는다. 기동 로그가 그 변수 이름과 까닭을 말한다
  - 변수가 하나만 있다
  - 이메일이 아니다
  - 비밀번호가 8 ~ 128자가 아니다
  - 이미 있는 계정의 이메일이다
- 두 변수가 없고 운영자도 없으면 앱은 뜨고 "운영자 계정이 없다" 경고를 남긴다. 그동안 운영자 화면은 쓸 수 없다(운영자 토큰을 둔 인스턴스는 스크립트로 운영자 API 를 부를 수 있다). 두 변수를 주고 다시 띄운다
- 운영자 계정이 생긴 뒤 남은 두 변수는 앱이 뜰 때마다 경고만 낸다(값이 틀려도 경고만 한다)
- 계정을 만들고 두 변수를 지우는 절차는 [배포의 첫 운영자](deployment.md#첫-운영자)에, 이 값으로만 운영자를 만드는 규칙은 [account Spec "계정을 만드는 길"](../specs/account.md#계정을-만드는-길)에 있다
- 공개 가입은 환경 변수가 아니라 운영자 화면(`/admin/accounts`)에서 켜고 끈다. 기본은 닫혀 있다. 공개 가입에는 IP별 요청 제한이 늘 걸리고, 봇 차단은 [봇 차단](#봇-차단) 설정을 따른다. 누구나 가입할 수 있는 인스턴스로 열면 봇 차단을 켜는 것을 고려한다([security.md "악용 방지"](../security.md#악용-방지))
- **(미구현)** 개인정보처리방침 · 이용약관 주소 — 운영자가 문서를 둘 때만 적는다. 적으면 가입 · 키 등록 화면과 바닥글에 링크가 나오고, 비우면 링크가 없다. 설정 이름은 고지 링크를 만들 때 정한다([security.md](../security.md#개인정보))

## 봇 차단

| 변수 | 필수 | 쓰는 곳 | 값 예시 | 바꾸는 것 |
|---|---|---|---|---|
| `YOZMNEWS_HUMAN_CHECK_PROVIDER` | 아니오 | `app` → `yozmnews.human-check.provider` | `turnstile` | 봇 차단 공급자 — `off`(기본) · `turnstile`. 설정의 정의는 [account Spec §7](../specs/account.md#7-설정) |
| `YOZMNEWS_HUMAN_CHECK_TURNSTILE_SITE_KEY` | `turnstile` 이면 예 | `app` → `yozmnews.human-check.turnstile.site-key` | Cloudflare 대시보드의 사이트 키 | 화면의 Turnstile 위젯이 쓰는 사이트 키(공개 값) |
| `YOZMNEWS_HUMAN_CHECK_TURNSTILE_SECRET_KEY` | `turnstile` 이면 예 | `app` → `yozmnews.human-check.turnstile.secret-key` | Cloudflare 대시보드의 비밀 키 | 서버가 토큰을 확인할 때 보내는 비밀 키 — [비밀 값](#비밀-값) |

- 줄이 없으면 봇 차단을 끈다. 켜고 끌 때 로그인 · 복구 코드 사용 · 공개 가입에 걸리는 방어와, 켠 인스턴스가 확인 서비스에 닿지 못할 때의 처리는 [security.md "악용 방지"](../security.md#악용-방지)에 있다
- 켜려면 Cloudflare 대시보드의 Turnstile 에서 위젯을 만들고(호스트 이름에 인스턴스 주소), 그 사이트 키 · 비밀 키를 적는다. Cloudflare 앞단(Tunnel)을 쓰지 않는 인스턴스도 켤 수 있다. 화면의 브라우저와 앱이 닿는 곳은 [배포의 공개 경로와 외부 서비스](deployment.md#공개-경로와-외부-서비스)에 있다
- `turnstile` 인데 사이트 키나 비밀 키가 없거나, 공급자가 `off` · `turnstile` 이 아니면 앱이 뜨지 않고 기동 로그가 변수 이름을 말한다
- 켜면 로그인 · 복구 · 가입 화면에 사람 확인 위젯이 나오고, 확인을 마쳐야 제출할 수 있다. 앱이 Cloudflare 에 닿지 못하면 경고 로그를 남긴다. 네트워크가 바뀌어 연결이 신호 없이 끊긴 때는 그 연결로 간 확인 하나만 닿지 못함(응답 마감 5초)이 되고, 다음 확인은 새 연결로 간다
- 비밀 키가 틀리면 모든 확인이 거부되고 오류 로그가 비밀 키 변수 이름을 말한다
- 시험에는 Cloudflare 의 공식 시험 키를 쓴다
  - 늘 통과 — 사이트 키 `1x00000000000000000000AA` · 비밀 키 `1x0000000000000000000000000000000AA`
  - 늘 거부 — 비밀 키 `2x0000000000000000000000000000000AA`
- 켜면 고지 페이지(`/privacy`)가 봇 차단 서비스로 가는 것을 보인다([security.md "개인정보"](../security.md#개인정보))

## 허용 모델 목록

| 변수 | 필수 | 쓰는 곳 | 값 예시 | 바꾸는 것 |
|---|---|---|---|---|
| `YOZMNEWS_LLM_MODELS_FILE` | 아니오 | `app` → `yozmnews.llm.models-file` | `/etc/yozmnews/llm-models.yaml` | 사용자가 고를 수 있는 LLM 모델의 목록 파일 — 없으면 앱에 든 기본 목록 · [llm Spec §7](../specs/llm.md#7-설정) |

- 사용자는 자기 LLM 키(OpenAI · Anthropic · OpenRouter)로 쓸 모델을 이 목록에서 고른다. 앱에는 기본 목록이 들어 있고, 소프트웨어를 올리면 기본 목록도 함께 바뀐다. 목록을 바꾸지 않을 운영자는 할 일이 없다
- 목록을 바꾸려면 파일을 만들어 배포 디렉터리의 `deploy/config/` 에 두고(예: `deploy/config/llm-models.yaml`), 이 변수에 컨테이너 안 경로 `/etc/yozmnews/llm-models.yaml` 을 적는다. 배포 구성이 `deploy/config/` 를 `app` 의 `/etc/yozmnews` 에 읽기 전용으로 붙인다. 앱은 root 가 아닌 사용자로 돌므로 파일은 누구나 읽을 수 있어야 한다(`chmod 644`)
- 공급자마다 첫 모델이 기본이다. 사용자가 모델을 고르지 않았거나 고른 모델을 쓸 수 없으면(목록에서 빠짐 · 그 공급자의 키가 없거나 무효) 유효한 키가 있는 공급자의 첫 모델을 쓴다([user Spec](../specs/user.md#관심-설정)). 사용자의 비용이 나가는 모델이므로 첫째에 둘 모델을 고른다
- 파일이 목록 전체이고, 기본 목록과 합치지 않는다. 기본 목록의 모델을 남기려면 파일에 함께 적는다. 운영자 파일을 쓰는 동안에는 소프트웨어가 올라가도 새 모델이 저절로 더해지지 않는다

  ```yaml
  providers:
    openai:
      models:
        - id: gpt-6.1-terra
          input-token-budget: 120000
          structured-output: true
    anthropic:
      models:
        - id: claude-sonnet-5-5
          input-token-budget: 120000
          structured-output: true
  ```

  - `providers` 아래는 `openai` · `anthropic` · `openrouter` 다. 공급자를 빼거나 `models: []` 로 두면 그 공급자의 모델을 고를 수 없다. 전체 모델은 하나 이상이어야 한다
  - `id` 는 공급자의 모델 ID, `input-token-budget` 은 그 모델로 하는 생성 한 번(다이제스트 · 변화 리포트)에 보내는 입력의 상한(토큰 수, 1 ~ 10,000,000), `structured-output` 은 그 모델이 JSON 스키마 강제 출력을 지원하는지다. 셋 다 적는다. 지원 여부는 공급자 문서로 확인한다
  - `openrouter` 의 `id` 는 OpenRouter 의 모델 ID(`회사/모델`, 예: `openai/gpt-6.1-terra`)다
  - OpenRouter 요청은 학습에 쓰는 실제 공급자를 빼고 요청 인자를 모두 지원하는 실제 공급자로만 간다([llm Spec](../specs/llm.md#생성-호출)). 더하는 모델에 그런 실제 공급자가 있는지 OpenRouter 의 모델 페이지(엔드포인트 목록)로 확인한다. 없으면 그 모델의 생성이 실패한다. `structured-output: true` 는 구조화 출력을 지원하는 실제 공급자가 있는 모델에만 둔다
  - OpenRouter 로 다른 회사의 모델을 더하면 사용자의 프롬프트가 그 회사로도 간다. 고지 페이지의 외부 전송 항목은 공급자 이름만 적으므로 운영자가 사용자에게 알린다
  - 기본 목록의 예산(모델마다 120,000)은 공급자 입력 한도 초과와 비용 최악값을 막는 안전 상한이다. 평소 분량은 다이제스트는 사용자의 최대 후보 수가, 변화 리포트는 코드 상수인 주간 · 월간 리포트 상한이 정한다. 리포트 상한은 예산과 견줘 작은 값이다([report Spec](../specs/report.md#입력-맞추기)). 예산을 바꾸면 모델의 문맥 한도가 입력과 출력 상한을 함께 받는 안인지 공급자 문서로 확인한다
- 파일은 앱이 뜰 때 한 번 읽으므로, 고친 뒤 앱을 다시 띄운다. 변수가 가리키는 파일이 없거나 형식이 틀리면 앱이 뜨지 않고 기동 로그가 변수 이름과 문제의 줄 · 까닭을 말한다. 기본 목록으로 떨어지지 않는다
- 값을 비운 줄(`YOZMNEWS_LLM_MODELS_FILE=`)은 빈 값이 그대로 넘어가 앱이 뜨지 않는다. 쓰지 않을 때는 줄을 지우거나 주석으로 둔다
- 사용자 키와 프롬프트가 가는 공급자 주소는 바꿀 수 없다. 앱이 공급자(`api.openai.com` · `api.anthropic.com`)로 직접, OpenRouter 는 중계 공급자(`openrouter.ai`)로 보낸다([배포의 공개 경로와 외부 서비스](deployment.md#공개-경로와-외부-서비스))

## LLM 키 암호화

사용자가 등록한 LLM 키는 암호화해 DB 에 둔다. 키마다의 암호화 키(DEK)를 감싸는 키(KEK)를 운영자가 파일로 준다. 규칙은 [credential Spec 의 KEK](../specs/credential.md#kek)에, 봉투 암호의 규칙은 [credential Spec 의 봉투 암호](../specs/credential.md#봉투-암호)에 있다.

| 변수 | 필수 | 쓰는 곳 | 값 예시 | 바꾸는 것 |
|---|---|---|---|---|
| `YOZMNEWS_CREDENTIAL_KEK_FILE` | 아니오 | `app` → `yozmnews.credential.kek-file` | `/etc/yozmnews/kek` | KEK 파일의 컨테이너 안 경로. 줄이 없으면 배포 구성이 `/etc/yozmnews/kek`(호스트의 `deploy/config/kek`)를 넘긴다 |

- **파일은 필수다.** 변수는 경로를 바꿀 때만 적지만, 그 경로의 파일이 없으면 앱이 뜨지 않는다. 기본 경로를 쓰면 `deploy/config/kek` 를 만든다
- 파일은 한 줄에 `버전:값` 하나다. 버전은 1 이상의 정수(겹치지 않게), 값은 32바이트를 표준 Base64 로 적은 것이다. 빈 줄과 `#` 로 시작하는 줄은 건너뛴다. 새 키는 가장 큰 버전으로 감싼다
- 파일이 없거나 읽을 수 없거나 형식이 틀리면 앱이 뜨지 않고, 기동 로그가 변수 이름 · 경로 · 문제의 줄 번호와 까닭을 말한다(값은 찍지 않는다)
- 저장된 키가 가리키는 버전의 줄이 파일에 없어도 앱이 뜨지 않는다. 로그가 그 버전과 키의 수를 말한다
- `app` 은 사용자 `65534` 로 돈다. 파일은 그 사용자가 읽을 수 있어야 한다
- 값을 비운 줄(`YOZMNEWS_CREDENTIAL_KEK_FILE=`)은 기본 경로가 된다
- KEK 파일을 만들고 다루는 절차(권한 · 백업 · 교체 · 잃었을 때)는 [배포의 LLM 키 암호화 키(KEK)](deployment.md#llm-키-암호화-키kek)에 있다

## Compose

| 변수 | 필수 | 쓰는 곳 | 값 예시 | 바꾸는 것 |
|---|---|---|---|---|
| `COMPOSE_PROJECT_NAME` | 아니오 | Compose | `yozmnews-second` | Compose 프로젝트 이름 — 컨테이너 · DB 볼륨 이름이 여기서 정해진다 |

- 기본 이름은 `deploy/compose.yaml` 에 고정돼 있다. 한 호스트에서 두 벌을 띄울 때만 바꾼다. 바꾸면 다른 DB 볼륨을 쓰므로 기존 데이터가 보이지 않는다

## 비밀 값

- 배포 구성의 비밀 값은 아래다
  - `POSTGRES_PASSWORD` — [DB 비밀번호](#db-접속)
  - `YOZMNEWS_ADMIN_TOKEN` — [운영자 토큰](#운영자). 스크립트용이고, 둔 경우만
  - `YOZMNEWS_FIRST_ADMIN_PASSWORD` — [첫 운영자 초기 비밀번호](#계정과-고지). 계정을 만든 뒤 지운다
  - `YOZMNEWS_JEV_API_KEY` — [Jev API 키](#공유-평가)
  - `YOZMNEWS_EMBEDDING_OPENAI_COMPATIBLE_API_KEY` — [임베딩 API 키](#임베딩). 외부 임베딩 방식을 쓸 때만
  - `YOZMNEWS_HUMAN_CHECK_TURNSTILE_SECRET_KEY` — [Turnstile 비밀 키](#봇-차단). 봇 차단을 켤 때만
- [LLM 키 암호화](#llm-키-암호화)의 KEK 는 환경 파일이 아니라 설정 디렉터리의 파일(`deploy/config/kek`)에 둔다
- **(미구현)** Tunnel 토큰
- 비밀 값은 호스트의 환경 파일(`deploy/.env`)에 두고 저장소에 커밋하지 않는다
- **(미구현)** 비밀 값을 Docker secrets 로도 받는다
- KEK 파일을 백업하는 곳과 잃었을 때 무엇을 잃고 어떻게 하는지는 [배포의 LLM 키 암호화 키(KEK)](deployment.md#llm-키-암호화-키kek)에 있다

## 데이터 보존

- 보존 기간의 정본은 [data-model.md 보존 정책](../data-model.md#보존-정책)이다
- **(미구현)** RSS 요약문은 기본으로 지우지 않는다. 운영자는 보존 일수를 정해 그보다 오래된 요약문을 저절로 지우게 할 수 있다(기본 꺼짐). 설정 이름은 이 지우기 기능을 만들 때 정한다([ADR-0029](../adr/0029-indefinite-summary-retention-with-optional-deletion.md))
