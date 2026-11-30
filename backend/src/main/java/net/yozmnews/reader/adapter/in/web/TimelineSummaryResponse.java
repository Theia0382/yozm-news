package net.yozmnews.reader.adapter.in.web;

import net.yozmnews.user.UserStorylineSummaryTop;
import org.jspecify.annotations.Nullable;

/**
 * 타임라인의 스토리라인이 든 정리된 사용자 스토리라인 하나 — 흐름 전체의 제목과 그 꼭대기의 글. docs/specs/reader.md §5 reader-R70. 꼭대기의 최근
 * 전개는 싣지 않는다.
 *
 * @param userStorylineId 사용자 스토리라인 ID — 개인 흐름 화면의 주소
 * @param title 사용자 스토리라인 전체의 제목
 * @param topTitle 그 꼭대기의 제목 — 글이 없으면 null
 * @param topSummary 그 꼭대기의 흐름 요약 — 글이 없으면 null
 */
record TimelineSummaryResponse(long userStorylineId, String title, @Nullable String topTitle,
		@Nullable String topSummary) {

	static TimelineSummaryResponse of(UserStorylineSummaryTop summary) {
		return new TimelineSummaryResponse(summary.userStoryline().id().value(), summary.userStoryline().title(),
				summary.top().title(), summary.top().summary());
	}

}
