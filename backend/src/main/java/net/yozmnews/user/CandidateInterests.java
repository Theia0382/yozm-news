package net.yozmnews.user;

import java.util.List;
import java.util.Set;

import net.yozmnews.storyline.StorylineId;
import net.yozmnews.user.domain.interest.CandidateInterestLevels;
import net.yozmnews.user.domain.interest.InterestRules;

/**
 * 후보 선별이 받는 관심 — 사건 가중치 · 주제 거름 · 거른 꼭대기 · 관심 스토리라인의 판정 넷. 산식과 기준은 구현이 갖는다. docs/specs/digest.md §5 ·
 * digest-R18 · digest-R51
 */
public interface CandidateInterests {

	/** 중립 가중치 — 관심이 없거나 0 인 사건의 가중치. 정본은 {@link InterestRules#NEUTRAL} 이고 이것은 그 참조다 */
	double NEUTRAL_WEIGHT = InterestRules.NEUTRAL;

	/** 관심도를 보지 않는 판정 — 모든 가중치가 {@link #NEUTRAL_WEIGHT}, 거른 주제 · 거른 꼭대기 · 관심 스토리라인이 없다 */
	CandidateInterests NEUTRAL = CandidateInterestLevels.NONE;

	/**
	 * 사건의 가중치 — 주제 가중치(주제 중분류 평균) × 스토리라인 가중치(꼭대기 평균). 주제 · 꼭대기가 없으면 그쪽은 중립
	 * @param subtopics 사건의 주제 중분류
	 * @param tops 사건의 꼭대기
	 */
	double weightOf(Set<String> subtopics, List<StorylineId> tops);

	/**
	 * 큰 슬롯 사건의 주제 거름 — 사건 주제의 관심 평균이 거름 기준 이하(경계 포함)인가. 주제가 없으면 거짓
	 * @param subtopics 사건의 주제 중분류
	 */
	boolean topicExcluded(Set<String> subtopics);

	/** 거른 꼭대기 — 스토리라인 관심이 거름 기준 이하인 꼭대기 */
	Set<StorylineId> excludedTops();

	/** 관심 스토리라인 — 관심 스토리라인 기준 이상인 꼭대기와 추적 중인 꼭대기에서 거른 꼭대기를 뺀 것 */
	Set<StorylineId> followedTops();

}
