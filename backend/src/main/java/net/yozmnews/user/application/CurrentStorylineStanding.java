package net.yozmnews.user.application;

import java.util.Optional;

import net.yozmnews.platform.UserId;

/**
 * 사용자 하나의 지금 스토리라인 판정 — 사용자 스토리라인의 정리 실행({@link StorylineSummaryRun})이 새로 정리할 스토리라인 · 남길 스토리라인을
 * 가리려고 부른다. 구현은 {@link StorylineStandingService} 이고, 시험이 대체물을 끼우는 자리다. docs/specs/user.md §4
 * <p>
 * 사용자를 인자로 받는다 — 백그라운드 작업이 그 작업의 사용자로 부른다. 쓰지 않는다.
 */
interface CurrentStorylineStanding {

	/**
	 * @return 지금을 기준 시각으로 둔 관심 스토리라인 · 남길 스토리라인의 꼭대기. 계정이 없으면 빈 값
	 * @throws IllegalStateException 재료의 태그 체계 활성 버전이 거듭 어긋나 판정을 내지 못했을 때
	 */
	Optional<StorylineStanding> standingOf(UserId user);

}
