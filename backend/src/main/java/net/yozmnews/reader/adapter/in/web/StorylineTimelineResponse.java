package net.yozmnews.reader.adapter.in.web;

import java.util.List;

/**
 * 꼭대기 하나의 타임라인 — 카드 · 앞 흐름 · 이어진 흐름 · 사건 · 그 꼭대기를 가진 세션 사용자의 정리. docs/specs/reader.md §5 reader-R4 · R5 ·
 * R70. 판정 근거는 싣지 않는다.
 *
 * @param storyline 꼭대기의 카드 — 경로 ID 가 합쳐진 스토리라인이거나 하위면 ID 가 다르다
 * @param preceding 꼭대기 사이 이어짐을 앞으로 따라 처음 닿는 볼 수 있는 꼭대기 — ID 순
 * @param following 꼭대기 사이 이어짐을 뒤로 따라 처음 닿는 볼 수 있는 꼭대기 — ID 순
 * @param events 닫은 사건 집합 — 첫 기사 시각 · 사건 ID 순
 * @param summaries 그 꼭대기를 가진 세션 사용자의 정리된 사용자 스토리라인 — 사용자 스토리라인 ID 순, 비지 않음(볼 수 있는 스토리라인만 타임라인이
 *        열린다)
 */
record StorylineTimelineResponse(StorylineCardResponse storyline, List<StorylineRefResponse> preceding,
		List<StorylineRefResponse> following, List<TimelineEventResponse> events, List<TimelineSummaryResponse> summaries) {
}
