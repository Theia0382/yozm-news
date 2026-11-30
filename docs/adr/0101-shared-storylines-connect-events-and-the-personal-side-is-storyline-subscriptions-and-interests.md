# ADR-0101: 사건을 잇는 흐름은 모든 사용자가 공유하는 스토리라인이 맡고, 개인 쪽은 스토리라인 구독과 관심사로 나눈다

- 상태: 승인. 부분 대체 — 개인 쪽의 개체가 둘이라는 것과 사용자마다 달라지는 스토리라인 정보의 자리([ADR-0281](0281-a-user-storyline-is-a-flow-that-received-interest-signals-and-tracks-the-tops-reached-forward-along-follows-from-its-seeds-as-one-group.md)) · 관심사의 자리([ADR-0366](0366-interest-is-computed-by-user-and-digest-answers-exposures-through-an-interface-declared-by-user.md))
- 날짜: 2026-11-09
- 근거: [이슈 #116](https://github.com/Theia0382/yozm-news/issues/116) — 라벨 기준 2판 검토(#100)에서 정한 층과 이름을 바탕으로, 스토리라인의 소속 · 관계 · 행사 · 개인 쪽 모듈 배치를 정함
- 관련: [ADR-0025](0025-long-term-personal-news-history-in-v1.md)(세 층 가운데 이슈 항목 · 다이제스트 입출력의 이슈 문장 · 모듈 항목, 변화 리포트 입력의 이슈 변화, 결과의 이슈 세 항목, 검토한 대안의 이름 행 — 부분 대체), [ADR-0026](0026-event-clustering-with-local-embeddings-and-jev.md)(결정 "그보다 긴 전개는 사용자별 이슈가 잇는다" — 부분 대체), [ADR-0028](0028-explicit-signals-and-interest-weighted-candidates.md)(관심 신호의 이슈 추적 · 해제와 그 기록 모듈 — 부분 대체), [ADR-0029](0029-indefinite-summary-retention-with-optional-deletion.md)(다이제스트 호출에 넘기는 이슈 상태 요약 — 부분 대체), [ADR-0086](0086-events-close-after-an-idle-period-since-the-last-join-or-a-maximum-period-since-opening.md)(긴 전개를 잇는 단위 — 부분 대체), [ADR-0102](0102-an-event-is-the-reports-of-one-happening-narrowed-by-the-event-membership-question-wording.md)(사건의 범위), [ADR-0103](0103-big-judgement-on-storylines-and-the-storyline-milestone-right-after-event-clustering-takes-over-big-events.md)(큰 판정의 단위와 마일스톤)

## 맥락

- [ADR-0025](0025-long-term-personal-news-history-in-v1.md)는 공유 사건 위에 사용자별 이슈(`storyline`)를 두었다. 이슈는 다이제스트를 만드는 사용자 LLM 호출이 그 사용자의 진행 중 이슈 목록을 받아 열거나 잇는다(BYOK).
- 라벨 기준 2판은 정답 사건을 한 번 일어난 일로 좁혔고([ADR-0097](0097-event-clustering-evaluation-labels-reports-of-one-happening-narrower-than-the-system-event.md)), 시스템의 사건도 같은 범위로 좁힌다([ADR-0102](0102-an-event-is-the-reports-of-one-happening-narrowed-by-the-event-membership-question-wording.md)). 그러면 선거 하나 · 법안 하나처럼 갈래가 많은 일은 사건 여럿이 되고, 그 갈래를 잇는 일은 사건보다 큰 단위가 맡아야 한다.
- 사용자별 이슈는 그 사용자의 다이제스트에 들어온 기사로만 이어지고, 사용자마다 다르다. 갈래 전체의 보도량이나 "구독과 무관하게 알릴 만한 흐름"을 사용자 사이에 공유해 판정할 수 없다. 한 사용자의 LLM 출력으로 공유 단위를 만들면 다른 사람의 키로 만든 결과를 공유하는 문제([ADR-0003](0003-byok-personalized-digest.md))가 생긴다.
- "이슈"는 GitHub 이슈와 이름이 겹쳐 개발 대화와 문서에서 헷갈린다.
- `storyline` · `digest` · `user` · `report` 모듈은 아직 코드가 없다.

## 결정

- **층은 기사 → 사건 → 스토리라인이다.** 사건(`event`)은 한 번 일어난 일을 다룬 보도들이다([ADR-0102](0102-an-event-is-the-reports-of-one-happening-narrowed-by-the-event-membership-question-wording.md)). 스토리라인(`storyline`)은 사건들이 이어진 흐름이다 — 같은 큰 일의 여러 갈래와, 시간이 지나 생긴 후속을 함께 담는다.
- **스토리라인은 모든 사용자가 공유한다.** 사용자를 모르고, 생성형 LLM 없이 잇고, 비용은 운영자가 낸다. 다이제스트를 만드는 사용자 LLM 은 스토리라인을 열거나 잇지 않는다.
- **사건은 스토리라인 여럿에 들 수 있다(0개 이상).** 주 소속을 둘지, 여러 스토리라인의 합계에서 같은 사건을 어떻게 한 번만 셀지, 겹치는 묶음의 평가 지표, 소속을 정하는 방법은 스토리라인을 구현할 때 정한다.
- **스토리라인 사이에는 관계가 있다.** 종류는 둘이다 — 포함(큰 흐름과 그 갈래)과 이어짐 · 인과(앞 흐름이 뒤 흐름을 낳음). 관계를 소속에서 끌어낼지 명시 고리로 둘지, 판정 방법, 데이터는 스토리라인을 구현할 때 정한다.
- **행사(포럼 · 박람회)는 스토리라인이다.** 강연 · 발표 · 행사 자체를 다룬 보도는 각각 사건이고 그 행사의 스토리라인에 든다. 발표 사건은 그 내용의 흐름에도 들 수 있다.
- **주제는 스토리라인 층 밖이다.** 주제(태그)는 기사의 분류이고, 흐름이 아니다.
> 부분 대체 — 첫 문장은 [ADR-0281](0281-a-user-storyline-is-a-flow-that-received-interest-signals-and-tracks-the-tops-reached-forward-along-follows-from-its-seeds-as-one-group.md), 셋째 문장은 [ADR-0281](0281-a-user-storyline-is-a-flow-that-received-interest-signals-and-tracks-the-tops-reached-forward-along-follows-from-its-seeds-as-one-group.md) · [ADR-0366](0366-interest-is-computed-by-user-and-digest-answers-exposures-through-an-interface-declared-by-user.md). 지금 상태: [user Spec "사용자 스토리라인"](../specs/user.md#사용자-스토리라인) user-R66 · [user Spec "관심도"](../specs/user.md#관심도)
- **개인 쪽은 스토리라인 구독과 관심사 둘이다.** 스토리라인 구독(사용자와 스토리라인의 관계와 그 변경 이력)은 주제 구독과 같은 자리인 `user` 에 둔다. 사용자마다 달라지는 스토리라인 정보(그 사용자가 받은 소식 등 — 둘지는 다이제스트 설계)와 관심사(관심도 · 관심사 히스토리)는 `digest` 에 둔다. 관심사를 개체로 세울지는 관심도를 설계할 때 정한다.
- **이름은 개발 이름과 코드가 같다** — 사건은 `event`, 스토리라인은 `storyline`. "이슈"는 개발 이름으로 쓰지 않는다. 화면 문구는 화면을 만들 때 따로 정한다. 사건 단위의 구독은 두지 않는다 — 개인이 따라가는 단위는 스토리라인이다.
- **모듈 `storyline` 은 공유 스토리라인이 이어받는다.** 지금 설계의 사용자별 일(추적 · 해제 · 상태 전이)은 스토리라인 구독(`user`)과 `digest` 로 옮긴다. 공유 스토리라인의 책임 · 계약은 구현할 때 정한다.

## 결과

- [ADR-0025](0025-long-term-personal-news-history-in-v1.md)가 사건만 두는 대안을 기각한 이유("임베딩 기반 묶음은 몇 주에 걸쳐 내용이 바뀌어 가는 전개를 잘 잇지 못한다")는 스토리라인을 잇는 방법이 풀어야 할 요구다. 그 방법은 아직 설계되지 않았다.
- 다이제스트 호출의 입력에 사용자별 이슈 목록이, 출력에 이슈 연결이 들지 않는다. 다이제스트가 스토리라인을 어떻게 쓰는지는 다이제스트를 설계할 때 정한다.
- 스토리라인이 사건을 한 번만 센다는 보장이 소속 하나에서 오지 않는다. 보도량 · 큰 판정 · 리포트의 합계 규칙을 따로 정해야 한다.
- 관심 신호의 스토리라인 쪽 신호는 구독 변경이고, `user` 가 기록한다.
- 스토리라인의 코드가 생길 때까지 개요 · 설계 문서의 `storyline` 계약은 미설계로 표시된다.
- 큰 판정의 단위와 마일스톤 순서는 [ADR-0103](0103-big-judgement-on-storylines-and-the-storyline-milestone-right-after-event-clustering-takes-over-big-events.md)이 정한다.

## 검토한 대안

| 대안 | 기각 이유 |
|---|---|
| 사용자별 이슈(다이제스트 LLM 이 열고 잇는다)를 유지한다 | 갈래 전체의 보도량과 큰 판정을 사용자 사이에 공유할 수 없고, 그 사용자의 다이제스트에 들어온 기사로만 이어진다 |
| 사건은 스토리라인 하나에만 든다 | 여러 흐름에 걸친 사건(예: 공장 방문에서 낸 지원책 발표 — 산업 정책 · 순방)을 하나만 골라야 하고, 다른 흐름을 구독한 사람이 그 사건을 놓친다 |
| 주 스토리라인 하나와 보조 소속을 둔다 | 주 · 보조를 가르는 기준이 하나 더 생긴다. 구현할 때 소속 여럿 위에서 고를 수 있다 |
| 스토리라인 사이에 관계를 두지 않는다(평평한 한 층) | 큰 흐름과 그 갈래, 앞뒤로 이어진 흐름의 방향을 담을 자리가 없다 |
| 포함을 상위 스토리라인(깊이 2)으로 지금 정한다 | 관계를 나타내는 방법과 판정 근거가 아직 없다 — 스토리라인을 구현할 때 정한다 |
| 행사는 스토리라인으로 묶지 않고 주제로만 모은다 | 행사 자체 보도(개막 · 현장)가 갈 곳이 애매하고, 같은 행사 소식이 흩어진다 |
| `storyline` 이 공유 층과 사용자별 구독까지 갖는다 | 공유 층이 사용자를 알게 된다 — 사건(`event`)과 같은 "사용자를 모른다" 경계를 잃는다 |
| 새 모듈(예: `subscription`)이 스토리라인 구독과 사용자별 정보를 갖는다 | 주제 구독은 `user` 에 남아 구독이 두 모듈로 갈리고, 모듈이 늘어난다 |
| 공유 층의 이름을 "이슈"(`issue`)로 둔다 | GitHub 이슈와 겹친다 |

## 후속 기록

- 2026-11-10: 결정 "공유 스토리라인의 책임 · 계약은 구현할 때 정한다" — [ADR-0105](0105-storylines-link-incrementally-from-event-change-notifications-and-events-publish-changed-event-ids.md)(증분 잇기 · 사건 변화 알림 · 소속 데이터의 틀), 지금 상태는 [storyline Spec](../specs/storyline.md)
- 2026-11-10: 결정 "소속을 정하는 방법은 스토리라인을 구현할 때 정한다" — [ADR-0106](0106-provisional-storyline-linking-opens-only-with-a-partner-event-and-adds-the-single-best-storyline-without-removal.md)(임시 판 — 주 소속 · 합계 규칙 · 평가 지표는 정하지 않았다), 지금 상태는 [storyline Spec "잇기 규칙"](../specs/storyline.md#잇기-규칙)
- 2026-11-10: 결정 "공유 스토리라인의 책임 · 계약은 구현할 때 정한다"의 상태 · 정돈 — [ADR-0107](0107-storyline-state-is-judged-at-query-time-from-the-last-article-and-an-ended-storyline-still-links.md)(조회 때 정하는 상태), [ADR-0108](0108-storylines-with-the-same-events-merge-and-a-storyline-left-with-one-event-merges-or-dissolves.md)(합치기 · 풀기), 지금 상태는 [storyline Spec "상태"](../specs/storyline.md#상태) · ["정돈"](../specs/storyline.md#정돈)
- 2026-11-11: 결정 "겹치는 묶음의 평가 지표 … 는 스토리라인을 구현할 때 정한다" — [ADR-0110](0110-storyline-evaluation-labels-system-events-of-a-fixed-dump-and-measures-overlapping-clusters-from-random-seed-events.md)(평가 방법과 지표), 지금 상태는 [스토리라인 평가하기 "재는 것"](../operations/storyline-quality.md#재는-것)
- 2026-11-11: 결정 "같은 큰 일의 여러 갈래와, 시간이 지나 생긴 후속을 함께 담는다"와 결정 "스토리라인 사이에는 관계가 있다"의 정답 쪽 경계 — [ADR-0111](0111-storyline-gold-links-by-matter-with-mixed-events-on-their-central-happening-and-events-without-a-happening-following-their-matter.md), 지금 상태는 [스토리라인 평가하기 "라벨 기준 1판"](../operations/storyline-quality.md#라벨-기준-1판)
- 2026-11-12: 결정 "주 소속을 둘지 … 소속을 정하는 방법은 스토리라인을 구현할 때 정한다" — [ADR-0121](0121-storyline-linking-scores-centroid-cosine-plus-idf-weighted-key-term-overlap-without-time-decay-jev-or-topic-tags.md)(평가 세트로 정한 잇기의 점수와 판정의 꼴 — 주 소속을 두지 않는다), 지금 상태는 [storyline Spec "잇기 규칙"](../specs/storyline.md#잇기-규칙)
- 2026-11-13: 결정 "관계를 소속에서 끌어낼지 명시 고리로 둘지, 판정 방법, 데이터는 스토리라인을 구현할 때 정한다"와 검토한 대안 "포함을 상위 스토리라인(깊이 2)으로 지금 정한다" — [ADR-0131](0131-storyline-relations-are-explicit-links-with-containment-as-a-single-parent-tree-gathered-at-query-time.md)(관계의 표현과 구조) · [ADR-0132](0132-storyline-relations-are-judged-by-jev-on-candidate-pairs-and-linked-only-above-a-probability-threshold.md)(판정 방법), 지금 상태는 [storyline Spec "스토리라인 사이 관계"](../specs/storyline.md#스토리라인-사이-관계)
- 2026-11-16: 결정 "개인 쪽은 스토리라인 구독과 관심사 둘이다"의 스토리라인 구독 — 합치거나 지운 스토리라인을 따르는 방식과 사라진 구독 알림([ADR-0188](0188-storyline-subscriptions-follow-retired-storylines-by-event-and-before-each-use-and-notices-point-to-the-remaining-event.md)), 끝난 스토리라인의 구독([ADR-0189](0189-subscriptions-to-ended-storylines-stay-and-the-query-carries-the-current-state.md)), 소비자 조회([ADR-0191](0191-the-consumer-query-of-storyline-subscriptions-is-opened-with-the-subscriptions-and-resolves-ids-without-writing.md)), 지금 상태는 [user Spec "스토리라인 구독"](../specs/user.md#스토리라인-구독)
- 2026-11-16: 결정 "개인 쪽은 스토리라인 구독과 관심사 둘이다"의 "사용자마다 달라지는 스토리라인 정보(그 사용자가 받은 소식 등 — 둘지는 다이제스트 설계)" — [ADR-0193](0193-the-per-user-storyline-information-is-the-received-news-counted-from-the-digest-shown-for-each-date.md)(타임라인의 받은 소식 하나), 지금 상태는 [digest Spec "받은 소식"](../specs/digest.md#받은-소식)
- 2026-11-16: 결정 "이름은 개발 이름과 코드가 같다"의 "화면 문구는 화면을 만들 때 따로 정한다" — 스토리라인 화면의 이름(이슈 #180), 지금 상태는 [web Spec §2](../specs/web.md#2-용어)
- 2026-11-18: 결정 "개인 쪽은 스토리라인 구독과 관심사 둘이다"의 "관심사를 개체로 세울지는 관심도를 설계할 때 정한다" — [ADR-0215](0215-interests-are-not-stored-entities-and-are-computed-from-signal-history-at-query-time.md)(세우지 않는다), 결정 "주제는 스토리라인 층 밖이다" 위에서 스토리라인 구독이 주제별 관심도에 드는 법 — [ADR-0214](0214-a-storyline-subscription-enters-topic-interest-by-the-topic-shares-of-its-event-representatives.md), 지금 상태는 [user Spec "관심도"](../specs/user.md#관심도)
- 2026-11-18: 결과 "다이제스트가 스토리라인을 어떻게 쓰는지는 다이제스트를 설계할 때 정한다" — [ADR-0220](0220-big-slot-candidates-are-grouped-by-big-storyline-row-in-the-prompt-and-the-digest-llm-neither-makes-nor-links-groups.md)(큰 슬롯 후보를 큰 판정 행마다 묶어 보이고 묶음을 새로 만들거나 잇지 않음), 지금 상태는 [digest Spec "프롬프트 구성"](../specs/digest.md#프롬프트-구성)
- 2026-11-18: 결정 "이름은 개발 이름과 코드가 같다"의 "화면 문구는 화면을 만들 때 따로 정한다" — 다이제스트의 선정 이유 · 큰 슬롯의 화면 이름(구독 주제 · 관심 반영 · 큰 화제 — [ADR-0241](0241-selection-reasons-mark-only-citations-outside-subscribed-topics-named-interest-and-big-topic.md)), 지금 상태는 [web Spec §2](../specs/web.md#2-용어)
- 2026-11-22: 결정 "개인 쪽은 스토리라인 구독과 관심사 둘이다"의 관심사에 드는 스토리라인 관심 — [ADR-0277](0277-storyline-interest-is-counted-per-containment-tree-top-with-the-topic-formula-and-reactions-to-a-flow-seen-within-seven-days-go-to-the-storyline-only.md) · [user Spec "관심도"](../specs/user.md#관심도) digest-R49
- 2026-11-22: 결정 "개인 쪽은 스토리라인 구독과 관심사 둘이다"의 스토리라인 구독 — 구독은 사용자 스토리라인을 가리킨다([ADR-0282](0282-flow-tracking-points-to-a-user-storyline-which-user-handlers-store-under-the-settings-lock-while-readers-get-the-result-of-the-same-rule.md)), 지금 상태는 [user Spec "스토리라인 구독"](../specs/user.md#스토리라인-구독) user-R52 · R53
