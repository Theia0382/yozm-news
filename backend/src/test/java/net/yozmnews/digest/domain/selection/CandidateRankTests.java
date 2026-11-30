package net.yozmnews.digest.domain.selection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import java.util.Set;

import net.yozmnews.digest.CandidateInterestsStub;
import net.yozmnews.digest.domain.interest.CandidateInterests;
import net.yozmnews.storyline.StorylineId;
import org.junit.jupiter.api.Test;

/**
 * 사건 점수 — 중요도 × {@code low_confidence} 가중치 × 주제 가중치(중분류 평균) × 스토리라인 가중치(꼭대기 평균). 기대값은 손으로 센 리터럴이다.
 * <p>
 * 지키는 규칙: digest-R18
 */
class CandidateRankTests {

	private static final StorylineId TREE = new StorylineId(100);

	private static final StorylineId OTHER = new StorylineId(200);

	@Test
	void theStorylineWeightMultipliesTheScore() {
		CandidateEvent event = Facts.withTops(Facts.single(Facts.article(1).importance(2.0)), TREE);
		// 대조 — 사건 가중치가 주제 1.25 × 꼭대기 중립 1 = 1.25 면 2.0 × 1.25 = 2.5
		CandidateInterests topicOnly = CandidateInterestsStub.neutral()
			.weight(Set.of("politics.executive"), List.of(TREE), 1.25);
		assertThat(CandidateRank.score(event, topicOnly).orElseThrow()).isCloseTo(2.5, within(1e-12));

		// 사건 가중치 주제 1.25 × 꼭대기 1.125 = 1.40625 — 2.0 × 1.0 × 1.40625 = 2.8125
		CandidateInterests weights = CandidateInterestsStub.neutral()
			.weight(Set.of("politics.executive"), List.of(TREE), 1.40625);

		assertThat(CandidateRank.score(event, weights).orElseThrow()).isCloseTo(2.8125, within(1e-12));
	}

}
