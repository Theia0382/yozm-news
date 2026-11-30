# ADR-0222: 관심도는 주제 중분류마다 노출로 나눈 반응에 가상 노출을 더해 평활하고 반감기로 감쇠하며, 노출은 덮인 다이제스트를 포함한 인용 전부다

- 상태: 승인. 부분 대체 — 노출 · 반응의 단위(기사)와 노출의 인용 · 기사마다 한 번([ADR-0268](0268-interest-counts-exposures-and-reactions-per-event-splitting-an-item-weight-one-over-n-and-counting-an-event-once-with-its-latest-share.md)) · 관심 x 의 구독 항과 γ([ADR-0295](0295-the-subscription-signal-of-interest-is-a-term-outside-the-exposure-denominator-and-the-topic-value-is-below-the-presence-threshold.md)) · 여러 주제에 걸친 가중치의 단위([ADR-0260](0260-digest-candidates-are-events-and-only-assigned-events-with-an-article-first-evaluated-in-the-period-enter.md)) · 산식 · 상수의 자리([ADR-0366](0366-interest-is-computed-by-user-and-digest-answers-exposures-through-an-interface-declared-by-user.md))
- 날짜: 2026-11-18
- 근거: [이슈 #187](https://github.com/Theia0382/yozm-news/issues/187) — 관심 신호 · 노출 기록의 공개 조회와 후보 선별의 순위를 대조하고, 산식의 꼴 · 노출 정의 · 여러 주제 기사의 가중치를 정함. 구현 커밋 `e6d32cf` · `ff3ba46` · `1487ffe`
- 관련: [ADR-0028](0028-explicit-signals-and-interest-weighted-candidates.md)(결정 "관심도는 기간 × 주제마다 신호를 노출 수로 나눈 값이고, 최근 신호에 더 큰 가중치"의 산식 — 보충), [ADR-0196](0196-feedback-is-accepted-only-on-articles-cited-by-the-users-digest-and-digest-answers-through-an-interface-declared-by-feedback.md)(결과 "덮인 다이제스트에서 온 신호를 관심도가 셀지는 노출 수의 정의와 함께 관심도를 구현하는 작업이 정한다" — 보충), [ADR-0193](0193-the-per-user-storyline-information-is-the-received-news-counted-from-the-digest-shown-for-each-date.md)(받은 소식 — 날짜별로 보이는 다이제스트로 세는 다른 정의)

## 맥락

- 관심도는 사용자 × 주제 × 기간의 관심 크기이고, 후보 순위에 곱한다([ADR-0028](0028-explicit-signals-and-interest-weighted-candidates.md)). 입력은 그 주제가 붙은 기사의 좋아요 · 싫어요, 노출 수(다이제스트가 인용한 기사), 그 주제의 구독 변경이다.
- 좋아요를 드물게 누르는 사용자는 반응을 노출 수로 그대로 나누면 비율이 작아 순위가 거의 움직이지 않는다. 반대로 드물게 노출된 주제는 한 번의 누름으로 끝까지 움직인다 — 노출 1 · 좋아요 1 이면 비율 1 이다.
- 구독 변경은 노출이 없는 신호다. 노출이 0 인 주제에 구독 변경만 있으면 "노출 수로 나눈다"가 0 으로 나누기가 된다.
- 피드백은 그 사용자의 다이제스트가 인용한 기사에만 받고, 같은 날짜의 덮인 다이제스트에서 누른 것도 받는다([ADR-0196](0196-feedback-is-accepted-only-on-articles-cited-by-the-users-digest-and-digest-answers-through-an-interface-declared-by-feedback.md)). 받은 소식은 날짜별로 보이는 다이제스트만 센다([ADR-0193](0193-the-per-user-storyline-information-is-the-received-news-counted-from-the-digest-shown-for-each-date.md)).
- 기사의 주제는 중분류 여럿일 수 있다. 대분류 구독은 하위 중분류 전체를 구독한 것이다.

## 결정

> 부분 대체(둘째 문장의 "노출 기사") — [ADR-0268](0268-interest-counts-exposures-and-reactions-per-event-splitting-an-item-weight-one-over-n-and-counting-an-event-once-with-its-latest-share.md). 지금 상태: [user Spec "관심도"](../specs/user.md#관심도) digest-R23 · R24
- **단위는 활성 태그 체계의 주제 중분류다.** 노출 기사 · 구독 변경의 키는 계보로 활성 중분류로 푼다. 대분류 구독 변경은 그 버전의 하위 중분류로 펼쳐 중분류마다 같은 무게로 센다.
- **산식** — 기준 시각 T(다이제스트 기간 끝)에서 무게 w(at) = 0.5 ^ (max(0, T − at) ÷ 반감기). 중분류 t 마다
  > 부분 대체(아래 두 항목) — [ADR-0268](0268-interest-counts-exposures-and-reactions-per-event-splitting-an-item-weight-one-over-n-and-counting-an-event-once-with-its-latest-share.md). 지금 상태: [user Spec "관심도"](../specs/user.md#관심도) digest-R23 · R24
  - 노출 E = t 가 붙은 노출 기사의 w(노출 시각) 합 — 기사마다 한 번
  - 반응 F = 같은 기사의 w(노출 시각) × (좋아요 +1 · 싫어요 −1 · 없음 0) 합 — 반응은 그 기사의 마지막 값이고 노출 시각으로 감쇠해 F 가 E 를 넘지 않는다
  - 구독 S = t 를 가진 구독 변경의 w(바꾼 시각) × (더함 +1 · 뺌 −1) × 몫
  > 부분 대체 — [ADR-0295](0295-the-subscription-signal-of-interest-is-a-term-outside-the-exposure-denominator-and-the-topic-value-is-below-the-presence-threshold.md). 지금 상태: [user Spec "관심도"](../specs/user.md#관심도) digest-R23
  - 관심 x = clamp((F + γ·S) ÷ (E + K), −1, 1), 가중치 g = 1 + β·x — K 는 가상의 노출 수
> 부분 대체(γ 의 뜻 "구독 변경 하나의 무게"와 그 처음 값) — [ADR-0295](0295-the-subscription-signal-of-interest-is-a-term-outside-the-exposure-denominator-and-the-topic-value-is-below-the-presence-threshold.md). 지금 상태: [user Spec "관심도"](../specs/user.md#관심도) digest-R23 · R49
- **상수는 넷이다** — 반감기(감쇠) · β(가중치의 세기) · γ(구독 변경 하나의 무게) · K(가상 노출). 처음 값은 30일 · 0.5 · 1 · 3 이고 측정 전 목표다. 읽는 범위는 반감기 × 4 로 반감기에서 나온다.
> 부분 대체(인용 · 기사마다 한 번 · 그 기사를 인용한 다이제스트) — [ADR-0268](0268-interest-counts-exposures-and-reactions-per-event-splitting-an-item-weight-one-over-n-and-counting-an-event-once-with-its-latest-share.md). 지금 상태: [user Spec "관심도"](../specs/user.md#관심도) digest-R23 · R24
- **노출은 그 사용자의 `READY` 다이제스트 모두의 인용이다** — 같은 날짜의 덮인 다이제스트도 센다. 기사마다 한 번이고 노출 시각은 그 기사를 인용한 다이제스트 가운데 가장 늦게 끝낸 시각이다. 받은 소식과 다른 정의다.
> 부분 대체(가중치의 단위 "기사") — [ADR-0260](0260-digest-candidates-are-events-and-only-assigned-events-with-an-article-first-evaluated-in-the-period-enter.md). 지금 상태: [user Spec "관심도"](../specs/user.md#관심도) digest-R23
- **여러 주제에 걸친 기사의 가중치는 그 기사 주제 중분류 가중치의 평균이다.** 신호가 없는 주제는 1 로 든다.
- **기준 시각은 기간 끝이고, 읽는 범위의 끝은 부르는 시각이다.** 기간 끝 뒤의 노출 · 반응 · 구독 변경(같은 기간을 다시 만들 때 앞 다이제스트의 노출과 그 뒤 누른 반응)은 무게 1 로 센다.
> 부분 대체(셋째 문장) — [ADR-0366](0366-interest-is-computed-by-user-and-digest-answers-exposures-through-an-interface-declared-by-user.md). 지금 상태: [user Spec "관심도"](../specs/user.md#관심도) user-R147 · R160
- 신호가 없으면 가중치는 1(중립)이다. 조회할 때 계산하고 저장하지 않는다. 산식 · 상수는 `digest` 의 `domain` 한 곳에 둔다.

## 결과

- 노출이 적은 주제는 중립 쪽으로 당겨진다(노출 1 · 좋아요 1 → 가중치 1.125). 노출 0 인 주제의 구독 더함 하나는 1 + 0.5 ÷ 3 이다.
- 가중치는 0.5 ~ 1.5 에 든다 — 관심도만으로 중요도의 순서를 세 배 넘게 뒤집지 않는다.
- 피드백을 받는 범위와 노출을 세는 범위가 같아 반응이 늘 노출 안에 있다. 사용자가 실제로 봤는지 모르는 덮인 다이제스트도 노출로 센다 — 열람은 추적하지 않는다.
- 신호가 드문 사용자는 가중치가 중립 근처에 머문다. 상수는 신호가 쌓인 사용자로 정한다.
- 읽는 범위 시작 앞에 누른 반응은 읽지 않는다 — 범위 경계를 걸쳐 같은 기사가 다시 인용된 경우에만 그 반응을 없음으로 센다.
- 관심도 재료를 읽는 비용(최대 120일의 노출 기사 평가)은 재지 않았다.

## 검토한 대안

| 대안 | 기각 이유 |
|---|---|
| 반응을 노출 수로 그대로 나눈다 | 노출이 적은 주제가 한 번의 누름으로 끝까지 움직이고, 노출 0 에 따로 갈래가 필요하다 |
| 주제의 반응률을 그 사용자 전체 반응률에 견준다 | 반응률이 0 이거나 음수일 때의 처분과 비를 가중치로 옮기는 식이 따로 필요하고, "노출 수로 나눈다"에서 멀어진다 |
| 노출을 날짜별로 보이는 다이제스트의 인용만으로 센다 | 덮인 다이제스트에서 누른 반응이 분모 없이 남는다 |
| 여러 주제 기사의 가중치를 가장 큰 값으로 둔다 | 싫어하는 주제에 함께 걸쳐도 내려가지 않는다 |
| 읽는 범위를 기간 끝에서 닫는다 | 같은 기간을 다시 만들 때 앞 다이제스트에서 받은 반응이 빠진다 |
| 기준 시각을 부르는 시각으로 둔다 | 늦게 도는 생성(멈춘 생성의 재시작)에서 관심도가 기간과 따로 움직인다 |

## 후속 기록

- 2026-11-18: 결정 "기준 시각은 기간 끝이고, 읽는 범위의 끝은 부르는 시각이다"는 다이제스트의 관심도에 적용되는 규칙으로 밝힘([ADR-0225](0225-interest-history-values-read-only-the-window-before-each-reference-time-and-the-period-in-progress-is-measured-at-the-call.md)), 지금 상태는 [user Spec "관심도"](../specs/user.md#관심도) digest-R25
- 2026-11-22: 결정 "상수는 넷이다"의 산식 · 상수를 스토리라인(포함 나무의 꼭대기) 관심에 쓰는 것 — [ADR-0277](0277-storyline-interest-is-counted-per-containment-tree-top-with-the-topic-formula-and-reactions-to-a-flow-seen-within-seven-days-go-to-the-storyline-only.md) · [user Spec "관심도"](../specs/user.md#관심도) digest-R23 · R49
