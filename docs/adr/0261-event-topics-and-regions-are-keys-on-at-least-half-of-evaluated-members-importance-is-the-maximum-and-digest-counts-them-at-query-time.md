# ADR-0261: 사건의 주제 · 지역은 평가 있는 소속 기사의 절반 이상에 붙은 키, 중요도는 최대이고, `digest` 가 조회 때 센다

- 상태: 승인. 부분 대체 — 스토리라인 구독의 주제 몫([ADR-0277](0277-storyline-interest-is-counted-per-containment-tree-top-with-the-topic-formula-and-reactions-to-a-flow-seen-within-seven-days-go-to-the-storyline-only.md)) · 세는 모듈과 규칙의 정본([ADR-0367](0367-event-values-and-active-key-resolution-are-a-public-tag-query-over-article-groups.md))
- 날짜: 2026-11-19
- 근거: [이슈 #225](https://github.com/Theia0382/yozm-news/issues/225) — 몫의 문턱(절반 이상)과 사건 중요도(최대)를 골랐다. 측정 인스턴스의 14일치 후보 사건에서 최대 · 평균 · 합의 순위와 몫 문턱 셋(엄격 과반 · 절반 이상 · 최빈)의 결과를 견주었다 — 주제 구독과 관심도를 걸지 않은 전체 집단이다. 구현 커밋 `f545d30`(사건의 값 · 스토리라인 주제 몫) · `4c4a33b`(선별 · 큰 슬롯이 쓰고 읽기를 한 곳으로)
- 관련: [ADR-0214](0214-a-storyline-subscription-enters-topic-interest-by-the-topic-shares-of-its-event-representatives.md)(부분 대체 — 사건 대표 기사의 주제 대신 사건의 주제로 몫을 센다. 몫 = 붙은 사건 수 ÷ 사건 수 · 구독 변경을 몫으로 나누기는 그대로), [ADR-0260](0260-digest-candidates-are-events-and-only-assigned-events-with-an-article-first-evaluated-in-the-period-enter.md)(후보는 사건), [ADR-0099](0099-importance-judged-by-what-the-matter-changes-and-its-reach-with-levels-written-as-reach-without-article-type-examples.md)(기사 중요도는 그 기사가 다루는 사안의 중요도)

## 맥락

- 후보가 사건이면 구독 필터 · 지역 제외 · 순위가 사건의 주제 · 지역 · 중요도를 묻는다. 태그와 중요도는 기사마다 있다.
- 측정에서 사건 중요도의 최대와 평균은 거의 같은 순위를 냈다 — 기사 중요도는 사안의 중요도로 매긴다. 둘이 갈리는 곳은 기사가 많은 사건이었고, 평균은 중요도가 낮은 기사가 섞인 큰 사건을 끌어내리고 그 자리에 기사 한 건짜리 사건을 올렸다. 합은 보도량과 거의 함께 움직여 큰 판정(보도 강도)과 같은 축을 다시 셌다.
- 몫 문턱에서 엄격 과반은 기사 둘이 서로 다른 주제인 사건을 미분류로 만들었다. 최빈(가장 많이 붙은 키)은 과반 기사에 붙은 주제도 더 많이 붙은 주제가 있으면 빼고, 태그가 흩어진 사건에서는 소수 태그를 올렸다. 기사 한 건짜리 사건은 어느 규칙이든 그 기사의 값이다.
- `event` 는 태그를 모르고 사용자를 모른다.

## 결정

- **사건의 주제 중분류 · 지역은 평가 있는 소속 기사 가운데 그 키가 붙은 기사의 몫이 절반 이상(경계 포함)인 키다.** 키는 활성 태그 체계의 키로 푼 것이고, 미분류 기사도 분모에 든다. 절반은 측정 전 목표다.
- **사건 중요도는 평가 있는 소속 기사 중요도의 최대다.** 중요도가 있는 기사가 없으면 없다(순위 맨 뒤). **사건의 `low_confidence` 는 평가 있는 소속 기사가 모두 `low_confidence` 일 때다.**
- **사건의 값은 사건의 평가 있는 소속 기사 전부로 센다** — 다이제스트 기간 · 사용자의 제외와 무관한 공유 값이다. 평가 있는 소속 기사가 없는 사건은 값이 없다.
> 부분 대체 — 아래 두 항목의 스토리라인 구독 주제 몫은 [ADR-0277](0277-storyline-interest-is-counted-per-containment-tree-top-with-the-topic-formula-and-reactions-to-a-flow-seen-within-seven-days-go-to-the-storyline-only.md), 아래 첫 항목의 세는 모듈과 규칙의 정본은 [ADR-0367](0367-event-values-and-active-key-resolution-are-a-public-tag-query-over-article-groups.md). 지금 상태: [user Spec "관심도"](../specs/user.md#관심도) user-R149 · [tag Spec "활성 키와 묶음의 값"](../specs/tag.md#활성-키와-묶음의-값) tag-R199
- **저장하지 않고 `digest` 가 읽을 때 센다.** 규칙의 정본은 `digest` 의 `domain` 한 곳이고, 후보 선별 · 큰 슬롯 · 스토리라인 구독의 주제 몫이 같은 읽기를 쓴다.
- **스토리라인 구독의 주제 몫은 닫은 사건마다 사건의 주제로 센다** — 몫 = 그 중분류가 사건의 주제인 사건 수 ÷ 평가 있는 소속 기사가 있는 사건 수.

## 결과

- 기사 둘이 서로 다른 주제인 사건은 두 주제를 다 갖는다 — 사건 하나가 구독 행 여럿에 걸칠 수 있다.
- 기간에 든 기사의 태그가 구독 밖이어도 사건의 주제가 구독이면 후보다. 반대로 기간에 든 기사의 태그가 구독이어도 사건의 주제가 아니면 후보가 아니다.
- 소속 기사가 늘면 같은 사건의 값이 바뀐다 — 조회할 때 정한다.
- 후보 선별과 관심도가 사건마다 소속 기사 전부의 평가를 읽는다 — 큰 스토리라인을 구독하면 읽는 행이 는다. 비용은 재지 않았다.
> 부분 대체(스토리라인 주제 몫) — [ADR-0277](0277-storyline-interest-is-counted-per-containment-tree-top-with-the-topic-formula-and-reactions-to-a-flow-seen-within-seven-days-go-to-the-storyline-only.md). 지금 상태: [user Spec "관심도"](../specs/user.md#관심도) digest-R25
- 몫을 세는 산식(붙은 수 ÷ 전체 수)은 사건의 키와 스토리라인 주제 몫에 따로 있다 — 앞은 키를 정하는 문턱, 뒤는 관심도에 나눠 더할 몫이라 따로 바뀔 수 있다.

## 검토한 대안

| 대안 | 기각 이유 |
|---|---|
| 몫이 절반을 넘는 키(엄격 과반) | 기사 둘이 서로 다른 주제인 사건이 미분류가 되어 구독 필터를 지나지 못한다 |
| 가장 많이 붙은 키(같으면 모두) | 과반 기사에 붙은 주제가 빠지고, 태그가 흩어진 사건에서는 소수 태그가 사건의 주제가 된다 |
| 중요도의 평균 | 중요도가 낮은 기사가 섞인 큰 사건을 끌어내린다 |
| 중요도의 합 | 보도량을 다시 세 큰 판정과 같은 축이 된다 |
| `event` 가 집계해 공개 조회로 낸다 | 태그 · 몫 규칙은 다이제스트의 판단이고 `event` 는 태그를 모른다 |
| 사건의 값을 저장한다 | 사건이 자라고 합쳐질 때, 태그 체계 · 기준이 바뀔 때마다 다시 맞춰야 한다 |
