package net.yozmnews.reader.adapter.in.web;

import java.util.List;

/**
 * 변화 리포트가 가리키는 스토리라인 하나의 표시 — 지금 스토리라인 ID · 그 스토리라인의 정리된 사용자 스토리라인. docs/specs/reader.md §5
 * reader-R16. 스토리라인의 대표 기사는 싣지 않는다.
 *
 * @param storylineId 지금 스토리라인 — 정리가 없으면 화면은 링크 없이 ID 로 적는다(공용 타임라인은 볼 수 있는 스토리라인만 열린다 — reader-R69)
 * @param userStorylines 그 스토리라인의 지금 꼭대기를 추적 대상으로 가진 정리된 사용자 스토리라인 — 사용자 스토리라인 ID 순, 없으면 빈 목록
 */
record ReportStorylineResponse(long storylineId, List<UserStorylineResponses.RefResponse> userStorylines) {

	ReportStorylineResponse {
		userStorylines = List.copyOf(userStorylines);
	}

}
