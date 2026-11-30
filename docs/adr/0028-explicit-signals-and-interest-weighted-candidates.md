# ADR-0028: 관심 신호는 명시적 행동만 쓰고, 관심도를 후보 순위에 반영하되 큰 사건을 끼워 넣는다

- 상태: 승인. 부분 대체 — 관심 신호의 이슈 추적 · 해제와 그 기록 모듈([ADR-0101](0101-shared-storylines-connect-events-and-the-personal-side-is-storyline-subscriptions-and-interests.md)) · 관심 신호와 현재 상태의 기사 단위 좋아요 / 싫어요([ADR-0265](0265-feedback-is-pressed-once-per-digest-item-and-recorded-on-each-event-of-the-item-the-screen-shows-the-item-value-and-signals-use-event-records.md)) · 관심도 산식의 자리([ADR-0366](0366-interest-is-computed-by-user-and-digest-answers-exposures-through-an-interface-declared-by-user.md)) · 후보 선별과 구독 밖 노출의 큰 사건 슬롯([ADR-0103](0103-big-judgement-on-storylines-and-the-storyline-milestone-right-after-event-clustering-takes-over-big-events.md)) · 구독 밖 노출을 큰 슬롯이 늘 맡는 것([ADR-0209](0209-maximum-candidates-and-big-slots-are-user-settings-and-the-big-slot-takes-at-most-half.md)) · 후보 선별 순서의 사건 단위 중복 제거와 기사마다 선정 이유([ADR-0260](0260-digest-candidates-are-events-and-only-assigned-events-with-an-article-first-evaluated-in-the-period-enter.md)) · 후보 선별 순서의 관심 순위([ADR-0279](0279-storyline-interest-multiplies-the-candidate-rank-and-flows-at-or-below-the-exclusion-threshold-leave-subscribed-candidates-and-the-big-slot.md)) · 구독 밖 노출을 큰 사건 슬롯만 맡는 것([ADR-0280](0280-events-of-followed-flows-outside-the-subscribed-topics-enter-one-per-flow-within-a-share-of-the-subscribed-seats-as-interest.md)) · 관심도를 `report` 나 `feedback` 에 두는 대안의 기각 이유([ADR-0366](0366-interest-is-computed-by-user-and-digest-answers-exposures-through-an-interface-declared-by-user.md))
- 날짜: 2026-10-27
- 근거: [이슈 #36](https://github.com/Theia0382/yozm-news/issues/36) — 기점 `e4dbe0d` 의 설계 문서 · ADR 과 Spring Modulith 2.1.1 의 모듈 순환 판정을 대조해 확인
- 관련: [ADR-0002](0002-shared-evaluation-with-jev.md)(개인화 주체 — 이 ADR 이 부분 대체한다), [ADR-0010](0010-tag-taxonomy.md)(주제 구독), [ADR-0025](0025-long-term-personal-news-history-in-v1.md)(관심사 히스토리 · 이슈), [ADR-0026](0026-event-clustering-with-local-embeddings-and-jev.md)(큰 사건)

## 맥락

- 지금 설계에서 개인화는 사용자 LLM 이 다이제스트 생성 단계에서 한다([ADR-0002](0002-shared-evaluation-with-jev.md)). 후보는 구독 주제 기사를 중요도 순으로 고르고([ADR-0010](0010-tag-taxonomy.md)), 피드백은 싫어요 기사를 빼는 데만 쓴다.
- 피드백은 (사용자, 기사)마다 한 행을 덮어쓰고 "없음"이면 지운다. 관심이 언제 생기고 사라졌는지 남지 않는다.
- 관심사 히스토리([ADR-0025](0025-long-term-personal-news-history-in-v1.md))를 만들려면 쌓이는 신호가 필요하다. 원문 클릭 · 열람을 모으려면 링크를 서비스로 우회시켜야 하고 사용자의 읽기 행동을 기록하게 된다.
- 관심도만으로 후보를 고르면 보여 주는 기사가 이미 관심을 보인 주제 쪽으로 좁아지고, 관찰한 관심이 그 좁아짐을 다시 키운다. 구독 주제 안에서만 보여 주면 새 관심이 드러날 자리가 없다.
- 노출 기록(무엇을 보여 줬는지)은 다이제스트가 가진다. 관심도를 계산하는 곳과 노출 기록을 가진 곳이 다르면 모듈 순환이 생긴다.

## 결정

> 부분 대체 — 아래 두 항목의 이슈 추적 · 해제, 추적 여부, `storyline` 은 [ADR-0101](0101-shared-storylines-connect-events-and-the-personal-side-is-storyline-subscriptions-and-interests.md), 첫 항목의 "기사 좋아요 / 싫어요"와 둘째 항목의 "기사 피드백"은 [ADR-0265](0265-feedback-is-pressed-once-per-digest-item-and-recorded-on-each-event-of-the-item-the-screen-shows-the-item-value-and-signals-use-event-records.md). 지금 상태: [`overview` §6](../overview.md#6-횡단-규약) · [feedback Spec](../specs/feedback.md#값과-기록) feedback-R1
- **관심 신호는 사용자의 명시적 행동만 쓴다.** 기사 좋아요 / 싫어요, 이슈 추적 · 해제, 구독 설정 변경이다. 클릭 · 열람은 추적하지 않고, 원문 링크는 원문으로 바로 이동한다.
- **신호는 추가 전용 이벤트 기록이 정본이다.** 현재 상태(기사 피드백 · 추적 여부 · 구독)는 그 투영이다. 신호는 각 모듈이 자기 것을 기록한다(`feedback` · `storyline` · `user`).
> 부분 대체(넷째 문장) — [ADR-0366](0366-interest-is-computed-by-user-and-digest-answers-exposures-through-an-interface-declared-by-user.md). 지금 상태: [user Spec "관심도"](../specs/user.md#관심도) user-R147
- **관심도**는 기간 × 주제마다 신호를 노출 수로 나눈 값이고, 최근 신호에 더 큰 가중치를 준다. 노출은 서비스가 보여 준 다이제스트 항목이라 행동 추적이 아니다. 관심도는 조회할 때 계산한다. 산식은 노출 기록을 가진 `digest` 의 `domain` 한 곳에 둔다. 신호가 없으면 중립이다.
> 부분 대체 — 아래 두 항목의 큰 사건 슬롯은 [ADR-0103](0103-big-judgement-on-storylines-and-the-storyline-milestone-right-after-event-clustering-takes-over-big-events.md), 둘째 항목의 "구독 밖 노출은 큰 사건 슬롯이 맡는다"는 [ADR-0209](0209-maximum-candidates-and-big-slots-are-user-settings-and-the-big-slot-takes-at-most-half.md), 첫 항목의 사건 단위 중복 제거와 기사마다 선정 이유는 [ADR-0260](0260-digest-candidates-are-events-and-only-assigned-events-with-an-article-first-evaluated-in-the-period-enter.md), 첫 항목의 관심 순위는 [ADR-0279](0279-storyline-interest-multiplies-the-candidate-rank-and-flows-at-or-below-the-exclusion-threshold-leave-subscribed-candidates-and-the-big-slot.md), 둘째 항목의 "구독 밖 노출은 큰 사건 슬롯이 맡는다"는 [ADR-0280](0280-events-of-followed-flows-outside-the-subscribed-topics-enter-one-per-flow-within-a-share-of-the-subscribed-seats-as-interest.md)도. 지금 상태: [digest Spec "후보 선별"](../specs/digest.md#후보-선별)
- **후보 선별 순서**: 구독 필터(유지) → 관심 순위(중요도 × 관심도) → 큰 사건 슬롯(구독과 무관, 사용자가 제외한 소스 · 지역 · 형식은 지킨다) → 사건 단위 중복 제거 → 다양성 상한(유지) → 기사마다 선정 이유 기록 · 표시.
- **구독은 사용자가 정한 필터로 남는다.** 구독 밖 주제에 관심이 반복되면 그 주제의 구독을 제안하고, 구독 여부는 사용자가 정한다. 별도의 무작위 탐색 슬롯은 두지 않는다 — 구독 밖 노출은 큰 사건 슬롯이 맡는다.

## 결과

- [ADR-0002](0002-shared-evaluation-with-jev.md)의 "사용자별 관련성 판단과 개인화는 사용자 LLM 이 한다"를 부분 대체한다. 개인화의 일부(후보 순위)가 신호로 계산한 산식으로 옮겨 간다. 다이제스트 종합은 여전히 사용자 LLM 이 한다.
- 신호 이력이 개인정보 수집 항목과 탈퇴 삭제 대상에 더해진다.
- 신호가 드문 사용자는 관심도가 중립에 머문다.
- 큰 사건이 되지 않는 작은 주제의 새 관심은 드러나기 어렵다.
- 선정 이유가 남아 슬롯별 반응을 따로 볼 수 있다.
- 관심도가 노출을 바꾸어도 노출 수로 나누므로 측정이 그만큼 왜곡되지 않는다.

## 검토한 대안

> 부분 대체("관심도를 `report` 나 `feedback` 에 둔다" 행의 기각 이유) — [ADR-0366](0366-interest-is-computed-by-user-and-digest-answers-exposures-through-an-interface-declared-by-user.md). 지금 상태: [user Spec "관심도"](../specs/user.md#관심도)

| 대안 | 기각 이유 |
|---|---|
| 클릭 · 열람을 추적한다 | 링크를 서비스로 우회시켜야 하고, 사용자의 읽기 행동을 기록하게 된다 |
| 관심도를 관찰 · 화면 · 리포트에만 쓰고 순위에는 반영하지 않는다 | 다이제스트가 사용자에게 맞춰지지 않는다 |
| 관심도만으로 순위를 매기고 큰 사건을 넣지 않는다 | 노출이 이미 관심을 보인 주제 쪽으로 좁아지고 관찰이 그 좁아짐을 다시 키운다 |
| 구독 밖 기사를 무작위로 섞는 탐색 슬롯을 둔다 | 큰 사건 슬롯이 구독 밖 노출을 맡으므로, 관련 없는 기사를 더 보여 줄 이유가 작다 |
| 관찰한 관심이 강하면 구독하지 않은 주제의 기사를 후보로 끌어온다 | 사용자가 정한 필터를 서비스가 넘는다. 구독 제안으로 사용자가 정하게 한다 |
| 관심도를 `report` 나 `feedback` 에 둔다 | 노출 기록을 읽으려면 `digest` 에 의존하고, 후보 선별을 위해 `digest` 가 그 모듈에 의존해 순환이 된다 |
| 노출을 이벤트로 받아 사본을 쌓는 별도 모듈에 관심도를 둔다 | 노출 사본이 다이제스트 항목과 정본 둘이 되고, 그 모듈이 `digest` 의 이벤트 타입을 받는 것도 의존으로 세므로 순환이 그대로 남는다 |
| 피드백을 지금처럼 덮어쓴다 | 관심의 시계열이 남지 않는다 |

## 후속 기록

- 2026-11-15: 결정 절 "신호는 추가 전용 이벤트 기록이 정본이다"의 구독 변경 기록에 원인(사용자 · 계정을 만들 때 기본값 · 체계 변경)을 두고, 관심 신호는 원인이 사용자인 행만이다 — [ADR-0175](0175-tag-preferences-follow-tag-set-activation-events-and-are-rewritten-to-active-keys.md) · [`user` user-R45](../specs/user.md#관심-설정)
- 2026-11-17: 결정 절 "신호는 추가 전용 이벤트 기록이 정본이다"의 좋아요 / 싫어요 이력 가운데 지운 기사의 행 — [ADR-0197](0197-feedback-on-removed-articles-is-deleted-from-both-the-current-state-and-the-history-and-recording-and-removal-are-ordered-by-a-fence-lock.md) · [`feedback` feedback-R5](../specs/feedback.md#지운-사건--지운-항목-따르기)
- 2026-11-17: 결정 절 "후보 선별 순서"의 구독 필터가 기간에 넣는 시각 — [ADR-0207](0207-digest-candidates-enter-a-period-by-first-evaluation-time-with-a-published-time-floor.md), 지금 상태는 [digest Spec "후보 선별"](../specs/digest.md#후보-선별)
- 2026-11-18: 결정 절 "관심도는 기간 × 주제마다 신호를 노출 수로 나눈 값이고, 최근 신호에 더 큰 가중치를 준다"의 산식 · 상수 · 노출 정의 — [ADR-0222](0222-interest-per-subtopic-is-smoothed-reactions-over-exposures-with-a-half-life-and-exposures-are-all-ready-citations.md), 스토리라인 구독 변경의 주제 몫 — [ADR-0214](0214-a-storyline-subscription-enters-topic-interest-by-the-topic-shares-of-its-event-representatives.md), 지금 상태는 [user Spec "관심도"](../specs/user.md#관심도)
- 2026-11-18: 결정 절 "후보 선별 순서"의 "기사마다 선정 이유 기록 · 표시" 가운데 관심도(`INTEREST`)의 뜻 — [ADR-0216](0216-the-interest-selection-reason-marks-subscribed-candidates-that-enter-only-by-interest-with-a-weight-above-neutral.md), 지금 상태는 [digest Spec "후보 선별"](../specs/digest.md#후보-선별) digest-R22
- 2026-11-19: 결정 절 "구독 밖 주제에 관심이 반복되면 그 주제의 구독을 제안하고, 구독 여부는 사용자가 정한다"의 제안 기준 — [ADR-0245](0245-a-topic-suggestion-is-made-when-the-current-interest-of-an-unsubscribed-subtopic-reaches-its-own-threshold.md), 거절한 제안을 다시 내는 조건과 거절이 관심 신호가 아님 — [ADR-0246](0246-a-declined-topic-suggestion-returns-only-after-a-period-and-a-higher-interest-and-a-decline-is-not-an-interest-signal.md), 지금 상태는 [user Spec "구독 제안"](../specs/user.md#구독-제안) digest-R41
