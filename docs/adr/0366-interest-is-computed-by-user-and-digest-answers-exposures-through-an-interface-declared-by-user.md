# ADR-0366: 관심도는 `user` 가 계산하고, 노출은 `user` 가 선언한 공급 인터페이스로 `digest` 가 섹션 사건에서 답한다

- 상태: 승인
- 날짜: 2026-11-30
- 근거: [이슈 #307](https://github.com/Theia0382/yozm-news/issues/307) — 관심도가 노출 기록을 가진 `digest` 에 있어, `user` 의 사용자 스토리라인 맞추기 · 구독 제안 거절 · 정리 실행이 관심을 물으려고 공급 인터페이스 셋으로 `digest` 를 다녀왔다. 구현 커밋 `0019217`(노출 공급) · `6c2ed41`(후보 선별이 받는 관심) · `571ecf6`(이동) · `6436f50`(공급 인터페이스 정리)
- 관련: [ADR-0028](0028-explicit-signals-and-interest-weighted-candidates.md)(부분 대체 — 결정 "관심도"의 산식의 자리, 대안 "관심도를 `report` 나 `feedback` 에 둔다"의 기각 이유), [ADR-0101](0101-shared-storylines-connect-events-and-the-personal-side-is-storyline-subscriptions-and-interests.md)(부분 대체 — 관심사의 자리), [ADR-0222](0222-interest-per-subtopic-is-smoothed-reactions-over-exposures-with-a-half-life-and-exposures-are-all-ready-citations.md) · [ADR-0226](0226-new-and-lost-interests-are-neighbouring-periods-crossing-one-threshold-on-the-interest-value.md) · [ADR-0229](0229-interest-history-periods-are-monday-weeks-and-calendar-months-in-the-users-zone-and-the-query-takes-a-span-or-reference-times.md) · [ADR-0245](0245-a-topic-suggestion-is-made-when-the-current-interest-of-an-unsubscribed-subtopic-reaches-its-own-threshold.md) · [ADR-0278](0278-followed-flows-are-tops-at-or-above-the-follow-threshold-or-subscribed-less-the-excluded-and-the-keep-threshold-is-0-2.md)(부분 대체 — 산식 · 판정 · 기간 경계의 자리), [ADR-0228](0228-consumer-queries-scoped-by-a-user-argument-may-be-called-on-screen-paths-with-the-session-user.md) · [ADR-0248](0248-the-digest-interests-and-topic-suggestion-queries-may-be-called-on-screen-paths-with-the-session-user.md)(부분 대체 — 화면 경로 대상의 모듈과 지금 관심 공급), [ADR-0247](0247-topic-suggestion-declines-are-kept-by-user-with-the-recorded-version-and-digest-answers-the-interest-at-decline-through-an-interface-declared-by-user.md) · [ADR-0282](0282-flow-tracking-points-to-a-user-storyline-which-user-handlers-store-under-the-settings-lock-while-readers-get-the-result-of-the-same-rule.md) · [ADR-0287](0287-user-storyline-summaries-are-made-and-stored-by-user-with-the-users-key-and-digest-supplies-the-flow-standing.md)(부분 대체 — 거절 때 관심 · 관심 창의 시작 · 스토리라인 판정을 `digest` 의 공급 인터페이스로 묻는 것), [ADR-0308](0308-account-authentication-and-security-live-in-the-account-module-while-interests-and-notices-stay-in-user.md)(`user` 는 사용자 한 사람의 관심과 그 사람에게 보이는 기록을 갖는다 — 그대로), [ADR-0196](0196-feedback-is-accepted-only-on-articles-cited-by-the-users-digest-and-digest-answers-through-an-interface-declared-by-feedback.md) · [ADR-0356](0356-flow-tracking-accepts-only-flows-that-reached-the-user.md)(받는 쪽이 선언하고 `digest` 가 답하는 같은 꼴), [ADR-0367](0367-event-values-and-active-key-resolution-are-a-public-tag-query-over-article-groups.md)(같은 이슈 — 노출 사건의 주제를 세는 자리)

## 맥락

- 관심도 · 관심사 히스토리 · 구독 제안 · 스토리라인 판정(관심 스토리라인 · 남길 스토리라인)은 노출 기록을 가진 `digest` 가 계산했다. 순환을 피하려고 `user` 는 관심을 계산하지 않았다.
- 관심도는 `user` 의 기록을 재료로 쓴다. 주제 · 스토리라인 구독 이력과 사용자 스토리라인(추적 씨앗을 옮기고 물려받은 결과)이다. 거꾸로 `user` 의 사용자 스토리라인 맞추기는 관심 창의 길이를, 정리 실행은 스토리라인 판정을, 구독 제안 거절은 거절 때 관심을 쓴다. 관심과 `user` 는 어디서 잘라도 서로를 부른다.
- 그래서 `user` 가 선언하고 `digest` 가 구현하는 공급 인터페이스 셋(`TopicInterestNow` · `InterestSignalWindow` · `StorylineStandingNow`)이 있었다.
- `digest` 와 관심 사이는 좁은 계약 둘이다. 노출(보인 섹션 사건)과, 후보 선별이 받는 판정(가중치 · 주제 거름 · 거른 꼭대기 · 관심 스토리라인)이다.

## 결정

- **관심도 · 관심사 히스토리 · 구독 제안 · 스토리라인 판정은 `user` 가 계산한다.** 산식 · 상수 · 판정의 정본은 `user` 의 `domain` 한 곳이다. 반응 이력은 지금처럼 `feedback` 에서 읽고, `feedback` 은 바꾸지 않는다.
- **노출은 `user` 가 선언한 공급 인터페이스(`DigestExposures`)로 `digest` 가 섹션 사건에서 답한다.** 노출의 정의(그 사용자의 `READY` 다이제스트 · 같은 날짜의 가려진 다이제스트 포함 · 항목 몫)는 이 계약이고, 섹션 사건이 노출의 유일한 정본이다. 사본 · 마이그레이션은 없다.
- **후보 선별은 관심을 판정 넷만 가진 공개 인터페이스(`CandidateInterests`)로 받는다.** 가중치 · 주제 거름 · 거른 꼭대기 · 관심 스토리라인이다. 산식은 `user` 안에 남고, `digest` 는 관심 값과 `user` 의 내부 타입을 모른다.
- **공급 인터페이스 셋은 없앤다.** 거절 때 관심 · 관심 창의 시작 · 스토리라인 판정은 `user` 안의 호출이다.

## 결과

- 모듈 사이에 새 의존 선이 없다. `digest` 는 관심 판정을 읽고 노출 공급을 구현하며, `reader` · `report` 는 관심사 히스토리 · 구독 제안을 `user` 에서 읽는다.
- 후보 선별이 `user` 의 관심을 부르면 관심도가 `digest` 의 노출 구현을 부른다. 실행 중 `digest` 구현을 다시 부르는 것은 항목 확인(`DigestItems`)과 같은 꼴이다.
- `user` 의 main 코드가 2,631줄 커지고(12,466 → 15,097줄) `digest` 의 것이 2,694줄 준다(11,254 → 8,560줄, 기점 `9267494` 와 구현 뒤의 견줌). 관심과 닿지 않는 화면 내 알림 · 사용자 스토리라인의 정리를 떼는 일은 따로 정한다.
- 규칙 식별자가 `digest` 에서 `user` 로 옮겨, `digest` Spec 의 폐지한 규칙이 새 번호를 가리킨다.
- 화면 응답과 화면용 API 명세는 바뀌지 않는다.

## 검토한 대안

| 대안 | 기각 이유 |
|---|---|
| `feedback` 을 넓혀 관심도를 두고 이름은 그대로 둔다 | 이름이 책임과 어긋나고, 반응 기록과 관심 계산을 한 모듈이 진다. `user` 가 관심을 부르려면 `user` → `feedback` 방향을 뒤집어야 한다 |
| `feedback` 을 넓히고 이름을 바꿔 `digest` 와 `user` 사이에 둔다 | 관심과 `user` 가 서로를 불러 공급 인터페이스와 왕복이 그대로 남는다 |
| 관심도만 둔 새 모듈 | 위와 같은 왕복이 남고, 떠오르는 이름 `interest` 가 관심 설정의 코드 이름과 겹친다 |
| `feedback` 을 `user` 로 합친다 | 반응 기록은 `digest` 항목과 트랜잭션으로 묶이고(항목 확인 · 지운 항목의 기록 지우기), `user` 와는 읽기 하나로 닿는다 |
| 다이제스트를 끝내는 트랜잭션에서 `user` 의 공개 API 로 노출 사본을 쓴다 | 섹션 사건과 사본이 같은 사실의 정본 둘이 되고, 지운 기사 따르기가 사본도 지워야 값이 같다. 이미 있는 노출을 옮기는 마이그레이션이 든다 |
| 다이제스트 끝남 이벤트로 `user` 가 노출 사본을 쌓는다 | 위의 정본 둘에 더해, 비동기라 끝난 직후의 관심도에서 빠질 수 있다 |
| 후보 선별에 관심 값을 record 로 넘긴다 | 서로 맞지 않는 값을 만들 수 있고, `user` 의 내부 타입이 공개 시그니처에 실린다 |
