package net.yozmnews.user.domain.interest;

import java.util.List;
import java.util.Objects;
import java.util.Set;

import net.yozmnews.storyline.StorylineId;
import net.yozmnews.user.CandidateInterests;

/**
 * 기준 시각 하나의 두 관심과 추적 중인 꼭대기로 낸 {@link CandidateInterests} — 판정은 {@link InterestWeights} · {@link InterestLevels} ·
 * {@link StorylineLevels} 의 정본에 맡긴다. docs/specs/digest.md §5
 */
public final class CandidateInterestLevels implements CandidateInterests {

	/** 신호가 없는 관심 — {@link CandidateInterests#NEUTRAL} */
	public static final CandidateInterestLevels NONE = new CandidateInterestLevels(Interests.NONE, Set.of());

	private final Interests levels;

	private final InterestWeights weights;

	private final Set<StorylineId> excludedTops;

	private final Set<StorylineId> followedTops;

	private CandidateInterestLevels(Interests levels, Set<StorylineId> trackedTops) {
		this.levels = levels;
		this.weights = InterestWeights.of(levels);
		this.excludedTops = levels.storylines().excluded();
		this.followedTops = levels.storylines().followed(trackedTops);
	}

	/**
	 * @param levels 기준 시각 하나의 주제 관심 · 스토리라인 관심
	 * @param trackedTops 추적 중인 사용자 스토리라인의 꼭대기({@link UserStorylines#trackedTops})
	 */
	public static CandidateInterestLevels of(Interests levels, Set<StorylineId> trackedTops) {
		Objects.requireNonNull(levels, "levels");
		Objects.requireNonNull(trackedTops, "trackedTops");
		return new CandidateInterestLevels(levels, Set.copyOf(trackedTops));
	}

	@Override
	public double weightOf(Set<String> subtopics, List<StorylineId> tops) {
		return this.weights.weightOf(subtopics, tops);
	}

	@Override
	public boolean topicExcluded(Set<String> subtopics) {
		return this.levels.topics().excluded(subtopics);
	}

	@Override
	public Set<StorylineId> excludedTops() {
		return this.excludedTops;
	}

	@Override
	public Set<StorylineId> followedTops() {
		return this.followedTops;
	}

}
