package net.yozmnews.user;

import java.util.Objects;

/**
 * 스토리라인이 든 정리된 사용자 스토리라인 하나와 그 꼭대기의 글 — 소비자 조회 {@link UserStorylineSummaries#summariesOf} 의 값.
 * docs/specs/user.md §3
 *
 * @param userStoryline 정리된 사용자 스토리라인의 ID 와 전체 제목
 * @param top 그 스토리라인의 지금 꼭대기와 그 꼭대기의 글 — 글은 지금 꼭대기가 그것인 저장 추적 대상의 글이고, 없으면 세 칸이 null
 */
public record UserStorylineSummaryTop(UserStorylineSummaryRef userStoryline, TopSummary top) {

	public UserStorylineSummaryTop {
		Objects.requireNonNull(userStoryline, "userStoryline");
		Objects.requireNonNull(top, "top");
	}

}
