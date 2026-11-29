# ADR-0357: 공용 타임라인은 그 꼭대기를 가진 정리된 흐름마다 꼭대기의 글을 보인다

- 상태: 승인. 부분 대체 — 하위 스토리라인의 타임라인([ADR-0360](0360-the-public-timeline-shows-only-tops-and-links-past-tops-the-user-cannot-view-to-the-nearest-viewable-ones.md))
- 날짜: 2026-11-29
- 근거: [이슈 #262](https://github.com/Theia0382/yozm-news/issues/262) — 공용 타임라인이 그 사용자의 흐름 정리가 있어도 보이지 않았다. 구현 커밋 `adc357e`(응답) · `f0ac41b`(화면)
- 관련: [ADR-0290](0290-the-readers-storyline-tab-shows-the-users-summarized-flows-and-the-tracking-list-has-one-row-per-user-storyline.md)(보충 — 셋째 결정 "공용 타임라인은 남기고 개인 흐름 화면의 꼭대기마다 그 타임라인으로 가는 링크를 둔다"의 반대 방향), [ADR-0355](0355-the-public-timeline-opens-only-storylines-in-the-users-summarized-flows-and-cards-also-open-for-the-tracking-list-and-history.md)(열리는 타임라인은 모두 정리된 흐름에 든다)

## 맥락

- 정리는 사용자 스토리라인 전체의 글과 추적 대상 꼭대기마다의 글이다. 갈라지기 전 꼭대기는 사용자 스토리라인 여럿에 들어 글도 여럿이다.
> 부분 대체 — [ADR-0360](0360-the-public-timeline-shows-only-tops-and-links-past-tops-the-user-cannot-view-to-the-nearest-viewable-ones.md). 지금 상태: [`reader` reader-R19](../specs/reader.md#스토리라인-타임라인)
- 공용 타임라인이 보이는 것은 꼭대기 하나 또는 그 나무의 하위다.

## 결정

- **공용 타임라인 머리 아래에 그 스토리라인이 든 세션 사용자의 정리된 흐름마다 흐름 제목(개인 흐름 화면 링크)과 그 꼭대기의 제목 · 흐름 요약을 보인다.** 꼭대기 글이 없으면 흐름 제목 링크만이다. 꼭대기의 최근 전개는 싣지 않는다.

## 결과

> 부분 대체(둘째 문장) — [ADR-0360](0360-the-public-timeline-shows-only-tops-and-links-past-tops-the-user-cannot-view-to-the-nearest-viewable-ones.md). 지금 상태: [`reader` reader-R19](../specs/reader.md#스토리라인-타임라인)
- 보고 있는 갈래의 글이라 아래 사건 줄과 맞는다. 하위 스토리라인에서는 꼭대기의 글이 그 나무 전체의 글이다.
- 갈라지기 전 꼭대기에서는 흐름 여럿의 글이 함께 보인다.

## 검토한 대안

| 대안 | 기각 이유 |
|---|---|
| 흐름 전체의 제목 · 흐름 요약 | 갈래가 여럿인 흐름에서 보고 있는 갈래와 다른 갈래의 이야기가 섞인다 |
| 흐름 제목 링크만 | 정리가 있어도 글을 보이지 않는다 |
