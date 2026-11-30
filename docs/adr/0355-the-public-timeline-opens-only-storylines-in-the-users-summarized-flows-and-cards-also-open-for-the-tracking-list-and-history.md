# ADR-0355: 공용 타임라인은 그 사용자의 정리된 흐름에 든 스토리라인만 열리고, 카드는 추적 목록 · 이력의 스토리라인까지 연다

- 상태: 승인. 부분 대체 — 타임라인 관계 줄의 볼 수 없는 상대([ADR-0360](0360-the-public-timeline-shows-only-tops-and-links-past-tops-the-user-cannot-view-to-the-nearest-viewable-ones.md))
- 날짜: 2026-11-29
- 근거: [이슈 #262](https://github.com/Theia0382/yozm-news/issues/262) — 공용 타임라인 · 카드 처리기가 스토리라인이 있는지만 보아, 키가 있는 사용자는 아무 스토리라인 ID 로 타임라인과 카드를 열었다. 스토리라인 ID 는 차례로 매기는 수라 운영자 화면에만 두기로 한 전체 목록을 독자 화면에서 다시 모을 수 있었다. 화면도 정리 없는 흐름의 타임라인으로 잇는 곳이 넷(관계 줄 · 추적 목록 · 추적 이력 · 변화 리포트) 있었다. 구현 커밋 `96ecfa0`(판정) · `adc357e`(처리기) · `f0ac41b`(화면)
- 관련: [ADR-0290](0290-the-readers-storyline-tab-shows-the-users-summarized-flows-and-the-tracking-list-has-one-row-per-user-storyline.md)(부분 대체 — 결과 "정리가 없는 추적 흐름은 목록에서 공용 타임라인으로 간다". 보충 — 첫째 결정 "공용 스토리라인의 독자 목록 처리기는 없다"를 판정으로 성립시킨다), [ADR-0242](0242-the-storyline-subscription-list-lives-on-the-key-gated-storyline-screen.md)(보충 — 카드 처리기가 여는 범위), [ADR-0192](0192-reader-screens-are-composed-by-the-reader-module-over-module-public-queries.md)(부분 대체 — 결과 "공유 내용만 내는 처리기 … 두 사용자가 같은 응답". 결정 "reader 는 판정이 없다"는 그대로 — 판정은 user 가 한다), [ADR-0289](0289-shown-flows-are-user-storylines-with-a-summary-which-the-summary-job-creates-and-removes.md)(보이는 흐름은 정리가 있는 사용자 스토리라인 — 그대로)

## 맥락

- 독자 탭은 그 사용자의 정리된 흐름만 보인다([ADR-0290](0290-the-readers-storyline-tab-shows-the-users-summarized-flows-and-the-tracking-list-has-one-row-per-user-storyline.md)). 공용 타임라인 · 카드는 그 판정 없이 열렸다.
- 사용자 스토리라인의 추적 대상은 포함 나무의 꼭대기이고, 저장한 추적 대상은 맞추기 사이에 그 뒤의 합침 · 포함 변화를 따르지 못할 수 있다.
- 카드는 흐름 추적 목록 · 이력의 제목을 붙이는 데 쓴다. 추적 직후의 흐름은 다음 다이제스트 뒤에야 정리된다.
- 다른 사용자의 데이터가 새는 문제는 아니다 — 스토리라인은 사용자를 모르고, 받은 날짜는 세션 사용자로 정한다.

## 결정

- **공용 타임라인은 세션 사용자의 정리된 사용자 스토리라인이 저장한 추적 대상 꼭대기와 그 포함 나무의 스토리라인만 열린다.** 그 밖의 스토리라인은 없는 스토리라인과 같은 404 다 — 응답으로 있음 · 없음을 가르지 않는다.
- **판정은 user 의 공개 조회 하나가 정본이다.** 받은 스토리라인과 저장한 추적 대상을 모두 storyline 의 포함 나무 꼭대기로 풀어 꼭대기가 같은 것끼리 맞춘다 — 저장한 꼭대기가 그 뒤 합쳐졌거나 새 상위 아래로 들었어도 맞추기를 기다리지 않는다. reader 는 그 조회가 빈 값이면 404 로 옮긴다. 다이제스트 항목 · 변화 리포트가 정리된 흐름을 찾는 일도 같은 조회를 쓴다.
- **카드는 타임라인을 볼 수 있는 스토리라인에 더해, 세션 사용자의 추적 중인 사용자 스토리라인 헤드와 그 사용자가 직접 한 구독 이력의 스토리라인을 연다.** 그 밖의 ID 는 없는 ID 처럼 빠진다. 줄마다 그 타임라인을 볼 수 있는지 싣는다.
> 부분 대체(둘째 문장) — [ADR-0360](0360-the-public-timeline-shows-only-tops-and-links-past-tops-the-user-cannot-view-to-the-nearest-viewable-ones.md). 지금 상태: [`reader` reader-R23](../specs/reader.md#스토리라인-타임라인)
- **화면은 볼 수 있는 흐름에만 링크를 단다.** 타임라인 관계 줄의 볼 수 없는 상대는 이름 · 상태만 보인다. 추적 목록의 정리 전 흐름 · 변화 리포트의 정리 없는 흐름 이름도 링크가 없다.

## 결과

- 독자 화면에서 공용 스토리라인 목록을 다시 모을 수 없다. 탭 · 타임라인 · 카드가 같은 기준(정리된 흐름)을 쓴다.
- 추적한 흐름은 다음 다이제스트 뒤 정리될 때까지 타임라인이 열리지 않는다. 추적 목록이 정리되면 열린다고 안내한다.
- 다이제스트 항목의 정리 제목은 저장한 꼭대기를 지금 꼭대기로 풀어 찾으므로, 그 뒤 합쳐지거나 하위로 든 흐름도 잇는다.
- 포함이 사라져 하위였던 스토리라인이 제 꼭대기가 된 경우는 다음 맞추기(추적 버튼이 있는 화면의 추적 상태 요청 · 정리 실행)까지 404 다.
- 타임라인 · 카드 요청마다 관계 그래프를 읽는 꼭대기 풀기가 한 번 는다 — 측정 전.
- 사용자 격리 시험은 "다른 사용자도 같은 본문"에서 "다른 사용자에게는 404 · 카드 빠짐"으로 바뀌었다.

## 검토한 대안

| 대안 | 기각 이유 |
|---|---|
| 정리 여부와 무관하게 그 사용자의 사용자 스토리라인(관심 신호 · 추적) 꼭대기를 연다 | "정리된 흐름만 보인다"가 여전히 탭에서만 성립하고, 판정이 신호 창으로 맞추기를 계산하는 조회를 화면 요청마다 부른다 |
| 받은 기사의 사건이 든 스토리라인까지 연다 | 범위가 가장 넓어 정리되지 않은 흐름이 그대로 열린다 |
| 카드도 타임라인과 같은 범위만 | 정리 전 추적 흐름 · 지난 이력 줄이 제목을 잃는다 |
| 카드 처리기를 없애고 추적 목록 제목을 reader 가 엮는다 | 추적 목록은 user 의 화면이고 제목만 카드로 붙인다는 [ADR-0242](0242-the-storyline-subscription-list-lives-on-the-key-gated-storyline-screen.md)를 바꾸며 이동이 크다 |
| reader 가 storyline 의 꼭대기 조회와 user 의 정리 조회를 엮어 판정한다 | reader 는 판정이 없다([ADR-0192](0192-reader-screens-are-composed-by-the-reader-module-over-module-public-queries.md)) — 판정은 그 지식을 가진 user 의 domain 에 둔다 |
| 관계 줄에서 볼 수 없는 상대를 뺀다 | 이어진 흐름이 있다는 사실이 사라져 흐름이 끊긴 것처럼 보인다 |
