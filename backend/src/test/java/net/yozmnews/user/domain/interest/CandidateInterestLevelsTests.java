package net.yozmnews.user.domain.interest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import java.util.Map;
import java.util.Set;

import net.yozmnews.storyline.StorylineId;
import net.yozmnews.user.CandidateInterests;
import org.junit.jupiter.api.Test;

/**
 * 후보 선별이 받는 관심 — 기준 시각 하나의 두 관심과 추적 중인 꼭대기로 낸 판정 넷. 관심은 리터럴로 주고, 기대값은 손으로 셈한 리터럴이다(주제 ·
 * 스토리라인 모두 β 0.5 — 가중치 g = 1 + 0.5 × x).
 * <p>
 * 지키는 규칙: digest-R18 · digest-R51
 */
class CandidateInterestLevelsTests {

	private static final StorylineId TREE = new StorylineId(100);

	private static final StorylineId OTHER = new StorylineId(200);

	private static final StorylineId TRACKED = new StorylineId(300);

	/** 주제 a −0.25 · b −0.19 · c 1.0, 꼭대기 TREE 1.0 · OTHER −1.0 */
	private static final Interests LEVELS = new Interests(new InterestLevels(Map.of("a", -0.25, "b", -0.19, "c", 1.0)),
			new StorylineLevels(Map.of(TREE, 1.0, OTHER, -1.0)));

	@Test
	void theWeightIsTheTopicAverageTimesTheTopAverage() {
		CandidateInterests interests = CandidateInterestLevels.of(LEVELS, Set.of());

		// 주제 (0.875 + 1.5) ÷ 2 = 1.1875 × 꼭대기 (1.5 + 0.5) ÷ 2 = 1.0 → 1.1875
		assertThat(interests.weightOf(Set.of("a", "c"), List.of(TREE, OTHER))).isCloseTo(1.1875, within(1e-12));
		// 주제 c 1.5 × 꼭대기 TREE 1.5 = 2.25
		assertThat(interests.weightOf(Set.of("c"), List.of(TREE))).isCloseTo(2.25, within(1e-12));
		// 주제 · 꼭대기가 없으면 중립
		assertThat(interests.weightOf(Set.of(), List.of())).isEqualTo(1.0);
	}

	@Test
	void aTopicAtOrBelowTheExclusionThresholdIsExcluded() {
		CandidateInterests interests = CandidateInterestLevels.of(LEVELS, Set.of());

		assertThat(interests.topicExcluded(Set.of("a"))).isTrue();
		// 대조 — −0.19 는 거름 기준 −0.2 위
		assertThat(interests.topicExcluded(Set.of("b"))).isFalse();
		assertThat(interests.topicExcluded(Set.of())).isFalse();
	}

	@Test
	void followedTopsAreAboveTheFollowThresholdOrTrackedLessTheExcluded() {
		CandidateInterests interests = CandidateInterestLevels.of(LEVELS, Set.of(TRACKED, OTHER));

		assertThat(interests.excludedTops()).containsExactly(OTHER);
		// TREE 1.0 ≥ 0.35, 추적 중인 TRACKED · OTHER 가운데 거른 OTHER 는 빠진다
		assertThat(interests.followedTops()).containsExactlyInAnyOrder(TREE, TRACKED);
	}

	@Test
	void theNeutralInterestsWeighEverythingOneAndExcludeOrFollowNothing() {
		assertThat(CandidateInterests.NEUTRAL.weightOf(Set.of("a", "c"), List.of(TREE, OTHER))).isEqualTo(1.0);
		assertThat(CandidateInterests.NEUTRAL.topicExcluded(Set.of("a"))).isFalse();
		assertThat(CandidateInterests.NEUTRAL.excludedTops()).isEmpty();
		assertThat(CandidateInterests.NEUTRAL.followedTops()).isEmpty();
		assertThat(CandidateInterests.NEUTRAL_WEIGHT).isEqualTo(1.0);
	}

}
