package net.yozmnews.digest.domain.interest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.yozmnews.feedback.FeedbackValue;
import org.junit.jupiter.api.Test;

/**
 * 후보 사건의 가중치 — 사건의 주제 중분류 가중치의 산술 평균. 기대값은 손으로 계산한 리터럴이다.
 */
class TopicInterestsTests {

	private final TopicInterests interests = new TopicInterests(Map.of("a", 1.2, "b", 0.8));

	@Test
	void anArticleOnALikedAndADislikedTopicAveragesBoth() {
		assertThat(this.interests.weightOf(Set.of("a", "b"))).isCloseTo(1.0, within(1e-12));
	}

	@Test
	void aTopicWithoutSignalsCountsAsNeutralInTheAverage() {
		// (1.2 + 1.0) ÷ 2
		assertThat(this.interests.weightOf(Set.of("a", "c"))).isCloseTo(1.1, within(1e-12));
	}

	@Test
	void anArticleWithoutTopicsIsNeutral() {
		assertThat(this.interests.weightOf(Set.of())).isEqualTo(1.0);
		assertThat(this.interests.weight("c")).isEqualTo(1.0);
	}

	@Test
	void theReactionOnAnEventGoesToItsActiveSubtopicOnly() {
		// 활성 키로 푼 주제(econ.new) 하나인 사건 — 노출 1(몫 1) · 좋아요 → x = 1 ÷ 4 → g = 1.125 가 그 주제에 간다. 옛 키(econ.old)로 푸는
		// 일은 tag 의 ActiveKeys 가 한다
		Instant now = Instant.parse("2026-11-17T00:00:00Z");
		TopicInterests weights = new InterestLevels(InterestFormula.levels(
				List.of(new ExposedEvent<>(Map.of("econ.new", 1.0), now, 1.0, FeedbackValue.LIKE)), List.of(), now,
				InterestRules.TOPIC))
			.weights();

		assertThat(weights.weight("econ.new")).isCloseTo(1.125, within(1e-12));
		assertThat(weights.weight("econ.old")).isEqualTo(1.0);
	}

}
