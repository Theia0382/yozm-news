# 시스템 개요

요즘뉴스의 1층 문서다. 목적 · 범위 · 품질 목표 · 시스템 구성 · 모듈 지도 · 횡단 규약 · 용어를 담는다. v1 전체의 시스템 지도라 아직 코드가 없는 모듈도 담고, 아직 설계되지 않은 부분은 항목 앞에 **(미설계)** 를 적는다 — 그 부분을 설계하는 이슈가 표시를 지운다. 모듈 하나의 계약 · 내부 구조 · 규칙과 다른 모듈과의 의존은 [모듈 Spec](specs/README.md)이, 결정의 이유는 [ADR](adr/README.md)이 소유한다.

## 1. 목적

매일 확인할 만한 관심 뉴스를 짧은 시간 안에 파악하게 해 주고, 그 기록을 오래 쌓아 뉴스의 흐름과 관심의 변화를 보여 주는 **셀프 호스팅 개인화 뉴스 다이제스트 소프트웨어**다. 핵심 가치는 둘이다 ([ADR-0025](adr/0025-long-term-personal-news-history-in-v1.md)).

- **매일 다이제스트** — 사용자 관심에 맞춰 여러 기사를 종합한 요약과 주요 뉴스. 사용자가 매일 들어오는 기본 기능이다
- **개인 뉴스 히스토리** — 기사 · 사건 · 사용자 반응을 쌓아, 사건들이 이어진 흐름(스토리라인)의 전개와 관심의 변화를 보여 준다. 쌓일수록 가치가 커지는 장기적인 차별점이다

- 어떤 소스를 켜고 누구와 함께 쓸지, 소스의 이용조건을 어떻게 판단할지는 인스턴스를 띄운 운영자가 정한다 ([ADR-0047](adr/0047-self-hosted-software-run-by-instance-operators.md))
- 한 인스턴스를 운영자가 허락한 몇 사람이 함께 쓴다. 운영자가 인스턴스를 인터넷에 열 수 있고 여러 사람의 데이터와 LLM 키가 한곳에 모이므로, 인증 · 데이터 격리 · 키 보관 · 악용 방지는 공개 서비스 수준으로 한다
- 대규모 인프라를 쓰지 않는다. 같은 컨테이너 구성을 운영자의 호스트(집 서버 · VPS · 관리형 클라우드) 어디에든 올린다

```mermaid
flowchart TB
    feeds[[언론사 RSS 피드]]
    subgraph shared[공유 단계 · 사용자와 무관 · 운영자 비용]
        collect[수집 · 정규화 · 중복 제거]
        evaluate[Jev 공유 평가<br/>주제 · 지역 태그 · 형식 · 중요도]
        cluster[사건 묶기<br/>한 번 일어난 일의 기사]
        linking[스토리라인 잇기 · 큰 판정]
    end
    subgraph personal[사용자 단계 · 사용자마다]
        selection[후보 선별 · 항목 묶기<br/>구독 · 제외 · 중요도 × 관심도 · 큰 슬롯]
        generate[다이제스트 생성<br/>사용자 LLM 키]
        summarize[사용자 스토리라인의 정리<br/>사용자 LLM 키]
        report[변화 리포트 주간 · 월간<br/>사용자 LLM 키]
    end
    subgraph history[쌓이는 기록과 계산]
        exposure[(노출 기록)]
        signals[(관심 신호 이력<br/>좋아요 / 싫어요 · 주제 구독 · 흐름 추적)]
        ustory[(사용자 스토리라인)]
        interest[관심도]
        interestHistory[관심사 히스토리]
    end
    ui[웹 UI]

    feeds --> collect
    collect --> evaluate
    collect --> cluster
    cluster --> linking
    evaluate --> selection
    cluster --> selection
    linking --> selection
    selection --> generate
    generate --> exposure
    generate --> ui
    ui --> signals
    signals --> ustory
    linking --> ustory
    exposure --> interest
    signals --> interest
    ustory --> interest
    interest --> selection
    interest --> interestHistory
    generate -. 다이제스트가 끝나면 .-> summarize
    ustory --> summarize
    summarize --> report
    interestHistory --> report
    summarize --> ui
    interestHistory --> ui
    report --> ui
```

화살표는 데이터가 흐르는 방향이다. 공유 단계는 사용자와 무관하게 기사 · 사건 단위로 돌고 비용은 운영자가 낸다. 사용자 단계는 사용자마다 돌고, 생성은 사용자가 등록한 LLM 키로 한다. 다이제스트가 보인 사건(노출 기록)과 화면에서 준 관심 신호가 관심도로 모여 다음 후보 선별에 들어간다. 쌓인 신호는 관심사 히스토리 · 사용자 스토리라인 · 변화 리포트가 된다. 원통은 저장하는 기록이고, 관심도와 관심사 히스토리는 조회할 때 계산한다.

## 2. 범위

### v1 포함

- 운영자가 켠 소스의 RSS 피드에서 기사 수집, 정규화, 중복 제거, 피드 상태 모니터링(실패 · 방치된 피드 감지). 소스는 수집 프로필로 등록하고, 주요 언론사는 프리셋으로 제공한다([ADR-0015](adr/0015-source-presets-and-collection-profiles.md))
- 운영자가 관리하는 태그 체계(주제 2단계 · 지역 · 형식)와 Jev 공유 평가(주제 · 지역 다중 태그, 기사 형식, 중요도)
- 가입 · 로그인: 운영자의 초대 링크 · 계정 생성으로 가입(공개 가입은 운영자 화면에서 연다, 첫 운영자는 환경 변수), 자체 로그인(이메일 · 비밀번호, 복구 코드 재설정, 첫 로그인의 비밀번호 변경)
- LLM API 키 등록(BYOK). 공급자는 OpenAI · Anthropic · 중계 공급자 OpenRouter 다. 키가 없는 사용자는 설정(LLM 키 · 다이제스트 · 계정 탭) · 알림 · 관심 설정 화면만 쓴다
- 관심 설정: 구독 주제, 지역 · 형식 제외, 제외할 소스, 다이제스트 생성 시각
- 한 번 일어난 일을 다룬 기사의 공유 묶기(사건) ([ADR-0026](adr/0026-event-clustering-with-local-embeddings-and-jev.md) · [ADR-0102](adr/0102-an-event-is-the-reports-of-one-happening-narrowed-by-the-event-membership-question-wording.md))
- 사용자별 일일 다이제스트 생성(고른 사건을 스토리라인으로 묶은 항목마다 여러 기사를 종합한 주요 뉴스 + 헤드라인)과 열람(오늘 · 지난 날짜), 출처 기사의 원문 링크
- 스토리라인([ADR-0101](adr/0101-shared-storylines-connect-events-and-the-personal-side-is-storyline-subscriptions-and-interests.md) · [ADR-0103](adr/0103-big-judgement-on-storylines-and-the-storyline-milestone-right-after-event-clustering-takes-over-big-events.md))
  - 사건들을 모든 사용자가 공유하는 스토리라인으로 잇기(운영자 비용)
  - 큰 판정(구독과 무관하게 알릴 만한 스토리라인)
  - 사용자가 관심 신호를 준 스토리라인을 따라가는 사용자 스토리라인과 스토리라인 구독 · 해제
  - 관심이 쌓인 사용자 스토리라인을 사용자 LLM 으로 간추린 정리(사용자 비용). 정리는 그 사용자에게만 보인다
  - 타임라인
- 관심도를 반영한 사건 단위 후보 선별, 구독과 무관하게 넣는 큰 스토리라인, 항목별 선정 이유 표시, 구독 제안 ([ADR-0028](adr/0028-explicit-signals-and-interest-weighted-candidates.md) · [ADR-0103](adr/0103-big-judgement-on-storylines-and-the-storyline-milestone-right-after-event-clustering-takes-over-big-events.md) · [ADR-0260](adr/0260-digest-candidates-are-events-and-only-assigned-events-with-an-article-first-evaluated-in-the-period-enter.md) · [ADR-0262](adr/0262-chosen-events-are-grouped-into-items-by-containment-tree-top-code-splits-top-stories-and-headlines-the-llm-writes-per-item-and-an-item-has-one-badge.md))
- 관심 신호의 이력과 관심사 히스토리. 관심 신호는 다이제스트 항목에 누르는 좋아요 / 싫어요(그 항목의 사건마다 기록한다)와 주제 · 스토리라인의 구독 변경이다
- 변화 리포트: 주간 · 월간
- 운영자 화면: 피드와 태그 체계, 평가 결과, 사건과 스토리라인
- 운영자가 설정하면 보이는 개인정보처리방침 · 이용약관 링크

### v1 제외

- 외부 API(제3자 조회용)와 MCP 어댑터 — [로드맵](roadmap.md)
- 외부 로그인(OIDC 공급자 로그인 · 외부 계정 연결) — [로드맵](roadmap.md)
- 2단계 인증
- 사용자 피드 추가, 기사 본문 추출(파이프라인 자리만 둔다)
- 분기 · 연간 변화 리포트, 키워드 구독
- 메일 발송(이메일 인증 · 메일 기반 비밀번호 재설정 · 알림, [ADR-0011](adr/0011-no-email-in-v1.md)), 메신저 알림, 모바일 앱

## 3. 품질 목표와 제약

1. **교체 가능한 경계** — 아래 외부 의존은 인터페이스 뒤에 둔다. 특정 공급자의 API 형태가 도메인 모델로 새어 들어오지 않는다
   - 뉴스 공급원(`ArticleSource`)
   - 본문 추출(`ContentExtractor`)
   - 모델 평가(`ArticleEvaluator`). 태그 판정 · 사건 소속 판정 · 스토리라인 소속 판정 · 스토리라인 관계 판정이 거친다
   - 기사 임베딩(`ArticleEmbedder`). `evaluation` 의 임베딩 공개 API 뒤에 있다
   - 다이제스트 생성(`DigestGenerator`)
   - 사용자 스토리라인의 정리 생성(`StorylineSummarizer`)
   - 변화 리포트 생성(`ReportGenerator`)
2. **셀프 호스팅 가능** — 외부 서비스(로그인 · 메일 · 봇 차단 · Cloudflare 등)는 표준 프로토콜(OIDC · SMTP · S3)이나 자체 인터페이스로 연결하고, 설정으로 교체하거나 끌 수 있다. 개발과 테스트는 외부 계정 없이 로컬 대체물로 돈다 ([ADR-0012](adr/0012-swappable-external-dependencies.md))
3. **도메인은 관심 분야를 모른다** — 다루는 주제는 코드가 아니라 태그 체계와 사용자 설정으로 정해진다
4. **비용 주체에 따라 단계를 나눈다** — 사용자 수와 무관한 일(수집 · 공유 평가 · 사건 묶기 · 스토리라인 잇기)은 운영자 비용, 사용자 수에 비례하는 일(다이제스트 · 사용자 스토리라인의 정리 · 변화 리포트 생성)은 사용자 비용이다. 운영자는 생성형 LLM 을 쓰지 않는다. 운영자 비용은 사용자 수가 늘어도 일정하다 ([ADR-0002](adr/0002-shared-evaluation-with-jev.md) · [ADR-0003](adr/0003-byok-personalized-digest.md) · [ADR-0025](adr/0025-long-term-personal-news-history-in-v1.md) · [ADR-0101](adr/0101-shared-storylines-connect-events-and-the-personal-side-is-storyline-subscriptions-and-interests.md))
5. **판단 근거를 남긴다** — 아래를 저장해 임계값 조정과 품질 분석에 쓴다
   - Jev 의 태그별 확률과 모델 버전
   - 태그 체계 버전
   - 사건 소속 판정 원본
   - 임베딩 모델 버전
   - LLM 토큰 사용량
6. **원문은 원문 사이트에서** — 기사 본문을 재게시하지 않는다. 사용자에게는 종합 요약 · 원문 링크 · 출처 표기만 제공하고, RSS 요약문 원문은 운영자 화면에서만 보인다 ([ADR-0068](adr/0068-rss-summaries-shown-only-on-operator-screens-and-users-get-processed-information.md))
7. **LLM 출력은 데이터로 다룬다** — 링크와 기사 정보는 LLM 이 아니라 DB 에서 가져와 렌더링한다. LLM 은 이번 요청의 항목 별칭으로만 항목을 가리키고, 인용은 코드가 정한 그 항목의 표본 기사다([ADR-0262](adr/0262-chosen-events-are-grouped-into-items-by-containment-tree-top-code-splits-top-stories-and-headlines-the-llm-writes-per-item-and-an-item-has-one-badge.md))
8. **작게 운영 가능하게** — v1 은 PostgreSQL 하나 외에 별도 상태 저장소(Redis · 메시지 브로커 · 벡터 DB)를 두지 않는다. 벡터는 pgvector 확장에 둔다 ([ADR-0027](adr/0027-pgvector-for-vector-storage.md))
9. **관심 신호는 명시적 행동만** — 좋아요 / 싫어요 · 구독 변경(주제 · 스토리라인)만 관심 신호로 쓰고, 클릭 · 열람은 추적하지 않는다 ([ADR-0028](adr/0028-explicit-signals-and-interest-weighted-candidates.md))
10. **장기 기능은 RSS 요약문에 기대지 않는다** — 요약문은 기본으로 무기한 보존하지만 운영 설정으로 지울 수 있다. 스토리라인 · 관심사 히스토리 · 변화 리포트 · 검색은 요약문이 없는 기사에서도 동작한다 ([ADR-0029](adr/0029-indefinite-summary-retention-with-optional-deletion.md))

## 4. 시스템 구성

```mermaid
flowchart LR
    user([사용자 브라우저])
    admin([운영자])
    subgraph CF[Cloudflare]
        edge[DNS · CDN · WAF]
    end
    subgraph Host[운영자의 호스트: 집 서버 / VPS / 관리형 클라우드]
        tunnel[cloudflared]
        proxy[proxy<br/>SPA 정적 파일 + 리버스 프록시]
        web[app: web 역할<br/>REST API · 인증]
        worker[app: worker 역할<br/>수집 · 평가 · 사건 묶기 · 스토리라인 · 다이제스트 · 리포트]
        db[(PostgreSQL)]
    end
    feeds[[언론사 RSS 피드]]
    jev[[Jev<br/>TypeSafe System One API]]
    llm[[LLM 공급자<br/>OpenAI · Anthropic · OpenRouter]]

    user --> edge --> tunnel --> proxy
    admin --> edge
    proxy -->|/api| web
    web --> db
    worker --> db
    worker --> feeds
    web -->|피드 켜기 미리보기| feeds
    worker --> jev
    worker -->|사용자 키| llm
    web -->|키 검증| llm
```

- 브라우저에는 **단일 오리진**으로 서비스한다. `proxy` 가 React SPA 정적 파일을 내려주고 `/api/**` 를 `web` 으로 넘긴다
- `web` 과 `worker` 는 **같은 컨테이너 이미지**를 Spring profile 로 역할만 나눠 실행한다. 기본 배포 구성은 두 profile 을 함께 켠 프로세스 하나(서비스 `app`)이고, 나눠 띄울 때는 `web` · `worker` 두 서비스로 둔다 ([operations/deployment.md](operations/deployment.md#서비스))
- 역할 profile 을 하나도 켜지 않으면 두 역할을 함께 하고, 다른 profile 만 켜 역할이 하나도 없으면 기동하지 않는다. 어느 구성요소가 어느 역할에 속하는지는 [platform Spec](specs/platform.md#역할)(platform-R8 · R9, [ADR-0042](adr/0042-app-roles-as-web-worker-profiles-marked-by-platform-annotations.md))에 있다. `web` 도 피드 켜기의 미리보기로 피드에 요청한다([ADR-0041](adr/0041-activation-gate-previews-a-feed-on-enable-and-judges-by-code-constants.md))
- Cloudflare 는 권장 구성이며 필수가 아니다 — 일반 리버스 프록시나 다른 터널로 대체할 수 있다 ([operations/deployment.md](operations/deployment.md#공개-경로와-외부-서비스))

| 역할 | 하는 일 | 확장 |
|---|---|---|
| `web` | 화면용 REST API(자체 로그인 · 세션 · 키 등록과 검증 포함)와 운영자 API | 무상태(세션은 DB). 여러 개로 늘릴 수 있다 |
| `worker` | 백그라운드 작업(아래 목록) | 작업 큐가 DB 로 작업을 분배하므로 여러 개로 늘릴 수 있다 |

`worker` 의 백그라운드 작업은 아래다.

- 피드 수집
- Jev 평가
- 사건 묶기 · 스토리라인 잇기 · 스토리라인 사이 관계
- 다이제스트 · 사용자 스토리라인의 정리 · 변화 리포트 생성
- 사용자 LLM 키 재암호화
- 실패한 이벤트 발행 재처리
- 보존 기한이 지난 행 지우기

## 5. 모듈 지도

기본 패키지 `net.yozmnews` 바로 아래 패키지 하나가 Spring Modulith 모듈 하나다. 모듈 내부 구조(실용적 헥사고날의 `domain` / `application` / `adapter`)와 패턴은 [ADR-0013](adr/0013-architecture-patterns.md)을 따른다. 아래 표는 모듈마다의 목적이고, 모듈 책임의 정본은 각 Spec 의 §1 이다. 각 모듈의 REST 컨트롤러는 그 모듈 안(`adapter/in/web`)에 있다 — 운영자 화면은 `admin`, 뉴스 내용을 보이는 독자 화면은 `reader` 가 각 모듈의 공개 API 를 엮어 낸다([ADR-0045](adr/0045-admin-module-serves-operator-api-over-module-public-operation-apis.md) · [ADR-0192](adr/0192-reader-screens-are-composed-by-the-reader-module-over-module-public-queries.md)).

| 모듈 | 목적 |
|---|---|
| [`source`](specs/source.md) | 운영자가 등록한 뉴스 소스(언론사)의 피드를 수집 프로필대로 수집하고, 새 항목마다 정규화한 기사를 넘긴다. 소스 · 피드의 켜기와 끄기, 숨김과 삭제, 피드 상태를 맡는다. 모든 피드 수집이 이 모듈을 거친다 |
| [`article`](specs/article.md) | 수집한 항목이 같은 기사인지 판정해 기사를 한 건으로 저장하고, 어느 피드에서 언제 봤는지를 남긴다. 운영자가 소스 · 피드를 삭제하면 그것만 가진 기사를 삭제한다 |
| [`tag`](specs/tag.md) | 기사에 붙일 태그 체계를 갖고, 사용자와 무관하게 기사마다 한 번 평가한 결과를 저장해 조회할 때 판정한다. 평가는 `evaluation` 의 태그 판정에 맡긴다. 사용자를 모른다 |
| [`evaluation`](specs/evaluation.md) | 운영자 비용의 모델로 기사를 평가하는 관문이다. 판정마다 모델 요청을 조립해 부르고 결과를 대조해 판정 원본을 기록하며, 기사 임베딩도 이 관문을 거친다. 사용자 · 태그 체계 · 사건 · 스토리라인을 모른다 |
| [`digest`](specs/digest.md) | 사용자마다 일정에 따라 다이제스트를 만들고 저장한다. `user` 의 관심을 받아 후보 사건을 고르고 항목으로 묶어 사용자의 LLM 키로 생성한다. 다이제스트 조회와 노출(섹션에 쓴 사건)도 낸다 |
| [`llm`](specs/llm.md) | 사용자 LLM 키(BYOK)로 하는 모든 LLM 호출과 키 검증의 관문이다. 공급자와 그 라이브러리를 아는 코드는 이 모듈에만 있다 |
| [`credential`](specs/credential.md) | 사용자 LLM 키를 암호화해 보관하고, 사용자가 키를 등록 · 다시 검증 · 삭제하게 한다. 저장한 키는 `llm` 이 물을 때만 복호화한다 |
| [`account`](specs/account.md) | 계정과 그 인증을 맡는다. 계정을 만드는 길과 자체 로그인, 앱의 보안 구성, 요청 방어가 이 모듈에 있다 |
| [`user`](specs/user.md) | 사용자 한 사람의 관심과 그 사람에게 보이는 기록을 맡는다. 관심 설정 · 관심도와 관심사 히스토리 · 구독 제안 · 화면 내 알림 · 사용자 스토리라인과 그 정리 · 스토리라인 구독이 이 모듈에 있다 |
| [`feedback`](specs/feedback.md) | 다이제스트 항목에 누르는 좋아요 / 싫어요를 받아, 그 항목에 누른 값과 그 항목의 사건마다의 값을 기록한다 |
| [`admin`](specs/admin.md) | 운영자 화면이 부르는 HTTP API 를 낸다. 기능마다 그 지식을 가진 모듈의 공개 API 를 부르고 결과를 응답으로 옮긴다 |
| [`platform`](specs/platform.md) | 여러 모듈에 걸친 공통 장치를 맡는다. 역할과 그 기동 검사, 이벤트 발행 재처리, 화면용 API 규약과 오류 응답 형식, 앱 시계가 그 예다. 다른 모듈의 타입에 의존하지 않는다 |
| [`event`](specs/event.md) | 한 번 일어난 일을 다룬 기사를 사용자와 무관하게 공유 사건으로 묶는다. 사건의 병합 · 정비와 기간 집계를 맡고, 바뀐 사건을 알린다. 사용자를 모른다 |
| [`storyline`](specs/storyline.md) | 사건들을 모든 사용자가 공유하는 스토리라인으로 잇고, 스토리라인 사이 관계(포함 · 이어짐)와 큰 판정을 맡는다. 사용자를 모른다([ADR-0101](adr/0101-shared-storylines-connect-events-and-the-personal-side-is-storyline-subscriptions-and-interests.md)) |
| [`report`](specs/report.md) | 사용자마다 주간 · 월간 변화 리포트를 만들고 저장하고 조회로 낸다. 그 사용자와 관계된 재료만 모아 사용자의 LLM 키로 생성하고, 실패를 알린다 |
| [`reader`](specs/reader.md) | 독자 화면이 부르는 HTTP API 를 낸다. 각 모듈의 공개 조회를 엮어 응답 모양을 정하고, 데이터 · 판정을 갖지 않는다 |

```mermaid
flowchart TB
    %% ~~~ 는 줄을 맞추는 보이지 않는 연결이고 의존이 아니다
    subgraph screens[화면 API]
        direction LR
        admin ~~~ reader
    end
    subgraph personal[사용자]
        direction TB
        account
        credential
        llm
        user
        digest
        feedback
        report
        account ~~~ digest
        credential ~~~ feedback
        llm ~~~ report
        user ~~~ report
    end
    subgraph shared[공유]
        source
        article
        tag
        evaluation
        event
        storyline
    end
    subgraph base[공통]
        platform
    end

    screens --> personal
    screens --> shared
    personal --> shared
    source ==> article
    article ==> tag
    article ==> event
    event ==> storyline
    shared ~~~ base
```

- 모듈은 공유 · 사용자 · 화면 API 세 층과 `platform` 으로 나뉜다. 층 규칙은 셋이다
  - 공유 모듈은 사용자 모듈과 화면 API 를 모른다
  - 화면 API(`admin` · `reader`)에는 어떤 모듈도 의존하지 않는다
  - `platform` 은 다른 모듈을 모른다
- 층 규칙을 기계로 검사하는 장치는 없다. Modulith 검증 테스트가 막는 것은 순환과 다른 모듈의 하위 패키지 접근이다
- 모듈 간에는 **공개 API(모듈 최상위 패키지의 타입)와 도메인 이벤트로만** 연결한다. 다른 모듈의 하위 패키지 접근은 Modulith 검증 테스트가 막는다
- 이벤트는 Spring Modulith 이벤트 발행 레지스트리(JDBC)에 기록된다. 리스너가 실패한 발행은 반복 작업이 주기적으로 다시 처리하고, 처리 도중 프로세스가 죽어 멈춘 발행은 정해진 시간이 지나면 실패로 바뀌어 같은 경로로 다시 처리된다. 정해진 횟수를 넘긴 발행과 이벤트를 읽을 수 없는 발행은 다시 처리하지 않고 남기며, 운영자가 화면에서 다시 처리하거나 폐기한다 — 규칙은 [platform Spec](specs/platform.md#이벤트-발행-재처리)([ADR-0023](adr/0023-jobrunr-oss-framework-schema-and-event-resubmission.md))
- 그림을 읽는 법은 아래와 같다
  - 가는 화살표는 층 사이의 의존이다. 시작 층의 모듈이 끝 층 모듈의 공개 API 나 이벤트를 쓴다. 같은 층 안의 의존은 그리지 않는다
  - 굵은 화살표는 공유 층에서 기사가 처리되는 흐름이고 의존이 아니다. 수집(`source`)한 항목이 같은 기사 판정 · 저장(`article`)을 거쳐 태그 평가(`tag`)와 사건 묶기(`event`)로 가고, 사건이 스토리라인 잇기(`storyline`)로 간다. `evaluation` 은 흐름의 단계가 아니라 모델 관문이다
  - `platform` 은 `article` 밖의 모든 모듈이 의존하고 다른 모듈을 모른다. 그 선은 그리지 않는다
- **모듈 사이 의존(공개 API · 이벤트)의 정본은 의존하는 쪽 모듈 Spec 의 §4 "다른 모듈" 표다.** 의존받는 모듈 하나가 표 한 행이고, 받는 이벤트와 다른 모듈이 선언한 인터페이스의 구현도 의존하는 쪽 행에 있다. 이벤트를 내는 쪽 Spec 은 §3 에 그 이벤트를 선언한다. 이 절은 층과 층 규칙만 갖는다([ADR-0361](adr/0361-module-dependencies-live-in-the-other-modules-table-of-the-depending-spec-and-the-overview-map-keeps-layers-and-layer-rules.md))
- 각 모듈의 화면 · 작업 진입점은 `platform` 의 역할 애너테이션(공개 타입)에 의존한다 — 그래서 `platform` 은 다른 모듈의 타입에 의존하지 않는다([ADR-0042](adr/0042-app-roles-as-web-worker-profiles-marked-by-platform-annotations.md))
- 운영자가 소스 · 피드를 삭제하면 `article` 이 그 소스 · 피드만 가진 기사를 삭제하고 삭제한 기사 ID 를 `ArticlesRemoved` 로 알린다. 기사를 ID 로 가리키는 모듈은 그 이벤트를 받아 자기 행을 지운다([ADR-0060](adr/0060-article-deletion-announced-by-removed-article-ids-and-followed-by-referencing-modules.md)). 따르는 모듈은 [`tag`](specs/tag.md#들어오는-쪽) · [`evaluation`](specs/evaluation.md#들어오는-쪽) · [`event`](specs/event.md#들어오는-쪽) · [`digest`](specs/digest.md#들어오는-쪽) · [`user`](specs/user.md#들어오는-쪽)이고, 지우는 행은 각 Spec 의 들어오는 쪽에 있다
- 기사를 빼 사건이 비면 `event` 가 그 사건을 지우고 지운 사건 ID 를 `EventsRemoved` 로 알린다. 사건을 ID 로 가리키는 [`feedback`](specs/feedback.md#들어오는-쪽)이 받아 자기 행을 지운다([ADR-0267](adr/0267-removed-events-are-announced-by-event-and-feedback-deletes-their-feedback-with-recording-and-removal-ordered-by-a-fence.md))
- **(미설계)** 주인이 정해지지 않은 보존 정리가 셋 있다 — 판정 원본 지우기, RSS 요약문 지우기(운영 설정), 탈퇴한 사용자의 비식별화와 삭제. 기간은 [data-model.md 보존 정책](data-model.md#보존-정책)이 정하고, 이 작업들의 소속은 아직 설계되지 않았다
- 모듈 사이 순환 의존은 Modulith 검증 테스트가 실패로 판정하고, 다른 모듈의 이벤트 타입을 받는 것도 의존으로 센다. 그래서 관심도는 `user` 가 계산하고 노출은 `user` 가 선언한 공급 인터페이스로 `digest` 가 내주고, `storyline` 은 `digest` · `user` 를 모르며(구독은 `user` 가 스토리라인 ID 로 갖는다), `report` 는 다른 모듈을 읽고 실패만 `user` 가 선언한 이벤트로 알린다. 판정 공개 API 넷과 임베딩의 인자 · 반환 타입은 `evaluation` 이 소유한다 ([ADR-0025](adr/0025-long-term-personal-news-history-in-v1.md) · [ADR-0026](adr/0026-event-clustering-with-local-embeddings-and-jev.md) · [ADR-0101](adr/0101-shared-storylines-connect-events-and-the-personal-side-is-storyline-subscriptions-and-interests.md))

코드가 있는 모듈의 공개 인터페이스 · 작업은 그 모듈 Spec 에 있다.

## 6. 횡단 규약

| 규약 | 내용 | 근거 |
|---|---|---|
| aggregate 참조 | aggregate 사이 참조는 ID 로만 한다. 다른 모듈의 엔티티를 객체로 붙잡지 않는다 | [ADR-0013](adr/0013-architecture-patterns.md) · [ADR-0014](adr/0014-spring-data-jdbc.md) |
| 데이터 접근 | 쓰기는 aggregate(Spring Data JDBC), 화면 · 운영자 조회와 후보 선별 · 대량 처리는 SQL 조회 모델(JdbcClient). `domain` 의 저장소 인터페이스는 파생 쿼리 · `@Lock` 까지이고, SQL 문은 `adapter/out/persistence` 의 JdbcClient 구현에만 둔다(봉인 시험 `DomainRepositoryQueryTests`). 스키마의 정본은 Flyway 마이그레이션 — 예외는 사건의 장기 검색 HNSW 인덱스(모델 버전마다)이고 작업 역할이 실행 중에 만든다 | [ADR-0014](adr/0014-spring-data-jdbc.md) · [ADR-0089](adr/0089-long-term-hnsw-indexes-on-closed-events-created-per-model-version-at-runtime-by-the-worker-role.md) · [ADR-0368](adr/0368-domain-repositories-carry-no-sql-and-queries-spring-data-cannot-derive-go-behind-a-narrow-domain-interface-implemented-with-jdbcclient.md) |
| 트랜잭션 경계 | 외부 호출(LLM · Jev · 피드)은 DB 트랜잭션 밖에서 한다 — 진행 표시(상태 · 점유)를 커밋 → 외부 호출 → 새 트랜잭션에서 결과 저장 | [ADR-0013](adr/0013-architecture-patterns.md) · [ADR-0033](adr/0033-feed-polling-db-lease-per-feed-new-items-and-per-source-request-spacing.md) |
| 상태 전이 · 작업 | 상태 전이는 aggregate 메서드로만(피드의 수집 상태 · 피드 상태는 `domain` 의 상태 객체 · 판정 함수가 계산하고 SQL 로 쓴다), 백그라운드 작업과 이벤트 리스너는 다시 실행해도 결과가 같다(이벤트는 최소 한 번 처리된다) | [ADR-0013](adr/0013-architecture-patterns.md) · [ADR-0023](adr/0023-jobrunr-oss-framework-schema-and-event-resubmission.md) · [ADR-0033](adr/0033-feed-polling-db-lease-per-feed-new-items-and-per-source-request-spacing.md) · [ADR-0040](adr/0040-feed-status-stored-in-poll-state-and-rejudged-hourly-by-health-check.md) |
| 사용자 범위 | 화면 · API 의 사용자 데이터 조회는 세션의 `userId` 로만 범위를 정한다. 요청으로 받은 사용자 ID 는 신뢰하지 않는다 — 화면용 API 처리기는 사용자를 세션에서 채우는 인자 `UserId` 로만 받고, 운영자 경로 밖의 처리기는 공개 표시(`@PublicApi`)가 있거나 사용자 격리 시험에 등록된다 | [security.md](security.md) · [account Spec](specs/account.md#화면용-api-의-공개와-세션-사용자) · [ADR-0125](adr/0125-screen-api-handlers-need-a-session-unless-marked-public-and-take-the-user-only-as-a-session-filled-argument.md) |
| 비밀 값 | BYOK 키와 운영자 비밀(표 아래 목록)은 로그 · 오류 문구 · 응답에 남지 않는다. 운영자 비밀은 그 비밀을 가진 모듈이 설정에서 읽어 값을 숨기는 타입으로만 다룬다. BYOK 키의 평문은 `platform` 의 `SecretValue` 로 감싸 다루고 직렬화에도 남지 않는다. 저장한 키는 `llm` 이 저장한 키의 길에서 물을 때만 `credential` 의 공급 구현이 복호화하고, 평문은 `SecretValue` 로 `llm` 에만 건너가 호출이 끝날 때까지만 있다. 사용자 키와 프롬프트는 공급자에만 간다 — 공급자 주소는 코드 상수다 | [ADR-0343](adr/0343-operator-secrets-like-byok-keys-never-reach-logs-error-messages-or-responses-and-the-convention-lives-in-overview.md) · [platform Spec](specs/platform.md#비밀-값) · [llm Spec](specs/llm.md#공급자-클라이언트) · [credential Spec](specs/credential.md#저장한-키와-상태) · [credential Spec "KEK"](specs/credential.md#kek) · [evaluation Spec §4](specs/evaluation.md#4-내부-구조) · [account Spec "운영자 접근 통제"](specs/account.md#운영자-접근-통제) · [account Spec "요청 방어"](specs/account.md#요청-방어) · [account Spec "첫 운영자와 운영자의 계정 운영"](specs/account.md#첫-운영자와-운영자의-계정-운영) |
| LLM 입출력 | RSS 내용은 신뢰할 수 없는 입력, LLM 출력은 스키마로 검증하는 데이터 | [digest Spec](specs/digest.md#프롬프트-구성) · [platform Spec](specs/platform.md#llm-출력-읽기) · [security.md](security.md) |
| 외부 의존성 | 표준 프로토콜 · 자체 인터페이스 뒤, 설정으로 교체 · 비활성, 로컬 대체물(profile `local` 에서만 등록하고 켜는 운영 설정은 없다). 평가기는 핵심 기능이라 교체만 하고 끄지 않는다 — 작업 역할은 평가기 없이 운영하지 않는다 | [ADR-0012](adr/0012-swappable-external-dependencies.md) · [ADR-0057](adr/0057-local-substitutes-registered-only-in-local-profile-without-operator-switch.md) · [ADR-0061](adr/0061-worker-role-does-not-run-without-an-evaluator.md) |
| 시각 | 앱의 지금은 `platform` 의 앱 시계(`AppClock` bean 하나)에서 읽는다 — 다른 곳에서 벽시계를 직접 읽지 않는다. 진행 중 작업의 멈춤(임대 · 기한)과 걸린 시간은 시계가 넘긴 시간을 뺀 경과로 잰다. 측정용 시계(지난 데이터로 여러 날을 확인하는 일회용 인스턴스)는 profile `measurement` 와 DB 의 시계 행이 함께 있을 때만 뜨고, 그때는 수집하지 않는다 | [ADR-0250](adr/0250-the-apps-now-comes-from-one-appclock-bean-that-is-not-a-java-time-clock.md) · [ADR-0251](adr/0251-the-measurement-clock-starts-only-with-the-measurement-profile-and-a-clock-row-and-moves-forward-through-the-operator-api.md) · [ADR-0252](adr/0252-the-stall-and-duration-of-work-in-progress-are-measured-as-elapsed-time-without-the-jumps-of-the-clock.md) · [ADR-0253](adr/0253-the-measurement-clock-does-not-collect-feeds.md) · [platform Spec](specs/platform.md#앱-시계) |
| 판정 시점 | 바뀔 수 있는 임계값은 저장 시점이 아니라 조회 시점에 적용한다(피드 상태는 저장하되 매 실행 현재 기준으로 다시 판정한다). 사건 배정처럼 판정 결과가 누적 상태라 조회 시점에 판정할 수 없으면, 판정 재료(저장 기준 이상의 점수 · 확률)와 판정에 쓴 기준을 남기고 기준이 바뀌면 그 재료로 다시 판정한다. 예외로 사건의 닫기 · 병합과 스토리라인의 합치기(구성 사건이 같거나 같은 사안의 조각으로 판정됨)는 한 방향이다 — 기준이 바뀌면 그 뒤의 닫기 · 병합 · 합치기에만 쓰고, 닫힌 사건의 배정과 합친 스토리라인은 다시 판정하지 않는다 | [ADR-0010](adr/0010-tag-taxonomy.md) · [ADR-0040](adr/0040-feed-status-stored-in-poll-state-and-rejudged-hourly-by-health-check.md) · [ADR-0081](adr/0081-event-assignment-criteria-in-settings-and-rejudgement-within-stored-scores.md) · [ADR-0087](adr/0087-closed-event-assignments-are-not-rejudged-and-closing-and-merging-are-not-undone.md) · [ADR-0234](adr/0234-fragments-of-one-matter-are-recognised-by-the-relation-judgement-and-merged-above-a-merge-probability-without-a-way-back.md) |
| 신호 이력 | 관심 신호(좋아요 / 싫어요 · 주제와 스토리라인의 구독 변경)는 추가 전용 이벤트 기록이 정본이고, 현재 상태는 그 투영이다. 신호는 각 모듈이 자기 것을 기록한다 — 좋아요 / 싫어요는 `feedback`(항목에 누르고 그 항목의 사건마다), 구독 변경은 `user`. 이력은 고쳐 쓰지 않는다 — 지운 사건의 좋아요 / 싫어요 이력은 그 사건을 따라 지운다 | [ADR-0028](adr/0028-explicit-signals-and-interest-weighted-candidates.md) · [ADR-0101](adr/0101-shared-storylines-connect-events-and-the-personal-side-is-storyline-subscriptions-and-interests.md) · [ADR-0265](adr/0265-feedback-is-pressed-once-per-digest-item-and-recorded-on-each-event-of-the-item-the-screen-shows-the-item-value-and-signals-use-event-records.md) · [ADR-0267](adr/0267-removed-events-are-announced-by-event-and-feedback-deletes-their-feedback-with-recording-and-removal-ordered-by-a-fence.md) |
| 화면용 API 계약 | 정본은 커밋된 OpenAPI 명세 `api/openapi.json` 이고 백엔드 검사가 코드와 대조한다. 객체 속성은 모두 필수이고, null 이 될 수 있는 속성은 JSpecify `@Nullable` 로 표시한다. 응답 · 요청 타입의 단순 이름과 처리기 메서드 이름은 화면용 API 전체에서 겹치지 않는다 — 겹치면 명세 생성이 실패한다. 프론트엔드 타입은 이 명세에서 생성한다 | [ADR-0020](adr/0020-screen-api-contract-from-committed-openapi-spec.md) · [ADR-0345](adr/0345-screen-api-schema-names-stay-simple-and-a-name-shared-by-two-types-fails-spec-generation.md) · [ADR-0346](adr/0346-screen-api-operation-ids-are-handler-method-names-and-a-duplicate-fails-spec-generation-instead-of-a-suffix.md) |
| 오류 응답 형식 | 판정 결과는 판별자 `result` 하나의 평평한 200 응답이고, 요청의 문제만 HTTP 오류다. 오류 본문은 RFC 9457 의 필드 이름을 따르는 `application/problem+json`(`platform` 의 `ApiProblem`)이고 모든 속성이 값을 갖는다 | [ADR-0044](adr/0044-screen-api-results-as-flat-discriminated-200-and-rfc9457-problems.md) · [platform Spec](specs/platform.md#오류-응답-형식) |
| 운영자 인가 | 운영자 경로(`/api/admin/**`)는 `ADMIN` 역할만 쓴다 — `ADMIN` 계정 세션(CSRF)으로 열고, 스크립트 · 도구는 선택 운영자 토큰으로 연다. LLM 키는 보지 않는다 | [ADR-0183](adr/0183-admin-paths-open-with-admin-account-sessions-and-keep-the-operator-token-as-an-optional-script-bearer-with-csrf-only-for-sessions.md) · [ADR-0185](adr/0185-admin-paths-stay-outside-the-llm-key-gate-and-look-only-at-the-role.md) · [security.md](security.md#인가와-데이터-격리) · [account Spec](specs/account.md#운영자-접근-통제) |
| 요청 방어 · 클라이언트 IP | 요청 제한 · 봇 차단은 처리기에 `platform` 의 표시를 달고 `account` 의 세션 체인이 처리기 앞에서 건다 — 각 모듈은 처리기에 표시만 단다. 클라이언트 IP 는 배포 proxy 가 신뢰 범위에서 정해 헤더 하나(`X-Real-IP`)로 넘기고, 앱은 그 헤더만 읽는다 | [ADR-0168](adr/0168-client-ip-is-read-by-the-proxy-from-trusted-ranges-right-to-left-and-passed-as-one-overwritten-header.md) · [ADR-0169](adr/0169-request-limits-and-bot-checks-are-platform-marks-applied-by-the-user-session-chain-before-the-handler.md) · [account Spec](specs/account.md#요청-방어) |

"비밀 값" 행의 운영자 비밀은 운영자가 설정으로 주고 앱 모듈이 읽는 아래 여섯이다. DB 비밀번호는 앱 모듈이 아니라 프레임워크의 연결 설정이 다뤄 이 규약 밖이다.

- Jev 키
- 외부 임베딩 키
- 봇 차단 비밀 키
- 운영자 토큰
- 첫 운영자 초기 비밀번호
- KEK

## 7. 기술 스택

| 영역 | 선택 | 근거 |
|---|---|---|
| 언어 · 프레임워크 | Java 25, Spring Boot 4, Spring Modulith | [ADR-0004](adr/0004-tech-stack.md) · [ADR-0013](adr/0013-architecture-patterns.md) |
| 데이터 | PostgreSQL(pgvector 확장), Flyway, Spring Data JDBC + JdbcClient | [ADR-0004](adr/0004-tech-stack.md) · [ADR-0014](adr/0014-spring-data-jdbc.md) · [ADR-0027](adr/0027-pgvector-for-vector-storage.md) |
| 사건 묶기 | ONNX Runtime · DJL tokenizers(로컬 임베딩 multilingual-e5-small int8, 기본) 또는 OpenAI 호환 임베딩 API(설정), Lucene Nori(고유명사) | [ADR-0026](adr/0026-event-clustering-with-local-embeddings-and-jev.md) · [ADR-0090](adr/0090-article-embedding-defaults-to-an-in-app-local-model-with-an-openai-compatible-api-by-setting.md) · [ADR-0091](adr/0091-local-embedding-model-is-multilingual-e5-small-int8-fetched-at-build-into-the-image-with-onnx-telemetry-off.md) |
| LLM · 평가 | Spring AI 2.x(공급자 공식 SDK 위, 스타터 없이)로 OpenAI · Anthropic 을 부르고, OpenRouter 는 OpenAI SDK 로 부른다. 평가는 Jev | [ADR-0008](adr/0008-v1-llm-providers.md) · [ADR-0202](adr/0202-openrouter-is-added-as-a-user-llm-provider-and-its-default-models-are-the-two-providers-models-under-openrouter-ids.md) · [ADR-0149](adr/0149-llm-calls-use-spring-ai-2-without-the-starter-and-build-sdk-clients-with-explicit-address-key-and-log-level-and-close-them.md) · [ADR-0002](adr/0002-shared-evaluation-with-jev.md) |
| 인증 | Spring Security(이메일 · 비밀번호), Spring Session JDBC | [ADR-0009](adr/0009-authentication-google-and-local.md) · [ADR-0011](adr/0011-no-email-in-v1.md) · [ADR-0123](adr/0123-v1-login-is-local-only-and-oidc-and-account-linking-come-after-v1.md) |
| 백그라운드 작업 · RSS | JobRunr OSS(PostgreSQL 저장소), Apache HttpClient 5(피드 요청), Rome(피드 형식 판별 · 제목 · 링크), jsoup(피드 텍스트의 HTML 제거), snakeyaml-engine(수집 프로필 YAML) | [ADR-0004](adr/0004-tech-stack.md) · [ADR-0023](adr/0023-jobrunr-oss-framework-schema-and-event-resubmission.md) · [ADR-0024](adr/0024-collection-profile-yaml-and-preset-reference-or-own-profile.md) · [ADR-0030](adr/0030-feed-xml-own-parser-and-rome-for-format-title-link.md) · [ADR-0031](adr/0031-feed-request-blocks-internal-addresses-with-apache-httpclient-deadline.md) |
| 빌드 · 테스트 | Gradle(Kotlin DSL), JUnit 5, Testcontainers, WireMock. 검사는 컨테이너에서 돌고 CI(GitHub Actions)와 로컬이 같은 Compose 정의를 쓴다 | [ADR-0004](adr/0004-tech-stack.md) · [ADR-0016](adr/0016-containerized-checks.md) · [테스트 전략](qa/test-strategy.md) |
| 프론트엔드 | React + TypeScript + Vite, React Router, TanStack Query, Tailwind + shadcn/ui, OpenAPI → TS 타입 생성 | [ADR-0005](adr/0005-frontend-react-spa.md) · [ADR-0020](adr/0020-screen-api-contract-from-committed-openapi-spec.md) |
| 배포 | Docker 이미지 + Docker Compose, Cloudflare(선택) | [ADR-0006](adr/0006-deployment-compose-cloudflare.md) |

라이브러리 버전의 정본은 `backend/build.gradle.kts` 다.

## 8. 용어

주인을 한 모듈로 정할 수 없는 횡단 용어와 제품 전체를 부르는 말을 둔다. 한 모듈이 소유한 개념의 용어는 그 모듈 Spec 의 §2 에, 화면 이름과 개발 용어의 대응은 [화면 Spec §2](specs/web.md#2-용어)에 있다([ADR-0333](adr/0333-a-term-is-defined-in-the-spec-of-the-module-owning-the-concept-and-only-cross-cutting-terms-go-to-the-overview.md)). 코드 이름 열은 그 용어를 부르는 코드의 말이다.

| 용어 | 코드 이름 | 뜻 |
|---|---|---|
| 인스턴스 | — | 운영자가 자기 서버에 띄운 요즘뉴스 한 벌 |
| 운영자 | `ADMIN` | 인스턴스를 띄우고 소스 · 태그 체계 · 함께 쓸 사람을 정하는 사람 |
| BYOK | — | Bring Your Own Key. 사용자가 자기 LLM API 키를 등록해 다이제스트 · 사용자 스토리라인의 정리 · 변화 리포트 생성 비용을 직접 부담하는 방식 |
| 기사(Article) | `article` | 중복 제거된 기사 1건. 여러 피드에서 같은 기사가 들어와도 1건으로 저장한다 |
| 사건(Event) | `event` | 한 번 일어난 일을 다룬 기사를 사용자와 무관하게 묶은 공유 기사 모음. 다른 주체의 반응 · 같은 사안의 다음 단계는 다른 사건이다. 비용은 운영자가 부담한다. 범위는 [ADR-0102](adr/0102-an-event-is-the-reports-of-one-happening-narrowed-by-the-event-membership-question-wording.md)에 있다 |
| 스토리라인 | `storyline` | 사건들이 이어진 전개. 같은 큰 일에서 나뉜 전개와 시간이 지나 생긴 후속을 담는다. 모든 사용자가 공유하고 운영자 비용으로 잇는다([ADR-0101](adr/0101-shared-storylines-connect-events-and-the-personal-side-is-storyline-subscriptions-and-interests.md)). 사건은 스토리라인 여럿에 들 수 있다. 스토리라인 사이에는 포함과 이어짐 관계가 있다([storyline Spec](specs/storyline.md#스토리라인-사이-관계)). 포함은 상위 스토리라인과 하위 스토리라인의 관계이고 상위는 하나다. 이어짐은 앞 스토리라인이 뒤 스토리라인을 낳은 관계다. 큰 판정([storyline Spec §2](specs/storyline.md#2-용어))을 지난 것은 큰 스토리라인이고, 다이제스트의 큰 슬롯 · 선정 이유가 쓴다([ADR-0103](adr/0103-big-judgement-on-storylines-and-the-storyline-milestone-right-after-event-clustering-takes-over-big-events.md)). 화면 이름은 [화면 Spec §2](specs/web.md#2-용어)에 있다 |
| 꼭대기 | `top` | 포함 나무에서 상위가 없는 스토리라인. 사건의 꼭대기는 그 사건이 직접 든 합쳐지지 않은 스토리라인에서 포함의 상위를 끝까지 따른 뿌리이고, 상위가 없으면 그 스토리라인이다([storyline Spec](specs/storyline.md#공개-조회) storyline-R98). 정본 타입은 `StorylineTops` 다 |
| 사용자 스토리라인 | `UserStoryline` | 사용자가 관심 신호(좋아요 · 싫어요 · 스토리라인 구독)를 준 스토리라인. 신호를 받은 꼭대기에서 이어짐을 앞에서 뒤로 따라 닿는 헤드마다 하나이고, 추적 씨앗과 추적 대상인 묶음을 갖는다. 공용 스토리라인과 다른 개체이고 `user` 가 갖는다. 공용 스토리라인의 개발 이름은 `Storyline` 이다([ADR-0326](adr/0326-development-names-call-a-shared-storyline-storyline-a-user-storyline-user-storyline-and-a-judgement-candidate-of-unknown-kind-candidate.md) · [ADR-0281](adr/0281-a-user-storyline-is-a-flow-that-received-interest-signals-and-tracks-the-tops-reached-forward-along-follows-from-its-seeds-as-one-group.md)) |
| 헤드 | `head` | 사용자 스토리라인의 끝. 추적 대상 꼭대기 가운데 뒤 스토리라인(이어짐)이 없는 꼭대기다. 사용자 스토리라인마다 하나이고 서로 겹치지 않아, 다른 모듈은 사용자 스토리라인을 헤드로 가리킨다. 갈라지기 전 꼭대기는 헤드가 다른 사용자 스토리라인 여럿에 든다 |
| 묶음 | `group` | 사용자 스토리라인 하나의 꼭대기 집합. 헤드마다 하나이고, 스토리라인 관심의 키다. 갈라지기 전 꼭대기는 묶음 여럿에 들고, 묶음이 없는 꼭대기는 스토리라인 관심이 없다([user Spec](specs/user.md#관심도) user-R157). 정본 타입은 `UserStorylineGroups` 다 |
| 공급 인터페이스 | `StoredKeySource` · `DigestItems` · `DigestExposures` · `ReceivedStorylineTops` | 한 모듈이 다른 모듈에서 값을 받으려고 선언하고 그 다른 모듈이 구현하는 공개 인터페이스. 받는 쪽 모듈의 최상위 패키지에 있어, 선언한 모듈은 구현한 모듈을 모른다. 외부 의존을 가리는 포트가 아니다 |
| 판별자 | `result` · `reading` · `use` · `kind` | 평평한 응답이나 행에서 그 값의 종류를 가리는 칸. 종류마다 쓰이는 속성이 정해져 있다. 판정 결과 응답의 판별자는 `result` 다(§6 "오류 응답 형식", [ADR-0044](adr/0044-screen-api-results-as-flat-discriminated-200-and-rfc9457-problems.md)) |
| 다이제스트(Digest) | `Digest` | 한 사용자의 한 기간(기본: 하루)에 대해 LLM 이 여러 기사를 종합해 만든 결과물 |
| 관심사 | — | 한 사용자의 관심과 그 변화. 관심도 · 관심사 히스토리로 나타낸다. 스토리라인 구독과 다른 개념이다 |
| 변화 리포트 | `report` | 한 사용자의 한 기간(주간 · 월간)에 무엇이 달라졌는지 LLM 이 써 낸 결과물 |

한 모듈이 소유한 용어 가운데 여러 문서가 자주 쓰는 것의 자리는 아래다.

| 용어 | 정의가 있는 곳 |
|---|---|
| 소스 · 피드 · 수집 프로필 · 프리셋 · 운영자 프로필 | [source Spec §2](specs/source.md#2-용어) |
| 태그 체계 · 태그 종류 · 태그 기준 · 주제 · 공유 평가 | [tag Spec §2](specs/tag.md#2-용어) |
| 후보 · 항목 · 받은 소식 · 주요 뉴스 · 선정 이유 | [digest Spec §2](specs/digest.md#2-용어) |
| 관심도 · 관심사 히스토리 · 구독 제안 | [user Spec §2](specs/user.md#2-용어) |
| 큰 판정 | [storyline Spec §2](specs/storyline.md#2-용어) |
| 정리 · 스토리라인 구독 | [user Spec §2](specs/user.md#2-용어) |
