package net.yozmnews.tag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.List;
import java.util.Set;

import net.yozmnews.article.ArticleId;
import net.yozmnews.tag.domain.result.GroupShares;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/**
 * 기사 묶음의 값 — 주제 · 지역은 평가 있는 기사 절반 이상에 붙은 키, 중요도는 최대, {@code low_confidence} 는 모두일 때. 사건의 값은 사건의 소속
 * 기사를 한 묶음으로 센 이 값이다.
 * <p>
 * 지키는 규칙: digest-R44
 */
class ArticleGroupFactsTests {

	@Test
	void twoArticlesWithDifferentTopicsGiveTheGroupBothTopics() {
		ArticleGroupFacts facts = ArticleGroupFacts.of(List.of(article(1).subtopics("a").evaluation(),
				article(2).subtopics("b").evaluation()));

		assertThat(facts.subtopics()).containsExactlyInAnyOrder("a", "b");
	}

	@Test
	void aMinorityTopicIsNotTheGroupsTopicAndUnclassifiedArticlesCountInTheDenominator() {
		ArticleGroupFacts majority = ArticleGroupFacts.of(List.of(article(1).subtopics("a").evaluation(),
				article(2).subtopics("a").evaluation(), article(3).subtopics("b").evaluation()));
		assertThat(majority.subtopics()).containsExactly("a");

		// 대조 — 미분류 둘이 분모에 들면 a 는 1/3 이라 주제가 아니다
		ArticleGroupFacts diluted = ArticleGroupFacts.of(List.of(article(1).subtopics("a").evaluation(),
				article(2).unclassified().evaluation(), article(3).unclassified().evaluation()));
		assertThat(diluted.subtopics()).isEmpty();

		// 경계 — 정확히 절반이면 든다
		ArticleGroupFacts half = ArticleGroupFacts.of(List.of(article(1).subtopics("a", "b").evaluation(),
				article(2).subtopics("a").evaluation(), article(3).subtopics("c").evaluation(),
				article(4).subtopics("c").evaluation()));
		assertThat(half.subtopics()).containsExactlyInAnyOrder("a", "c");
	}

	@Test
	void regionsFollowTheSameShareRule() {
		ArticleGroupFacts facts = ArticleGroupFacts.of(List.of(article(1).regions("domestic").evaluation(),
				article(2).regions("domestic", "world.asia").evaluation(), article(3).regions("world.asia").evaluation(),
				article(4).regions("world.europe").evaluation()));

		assertThat(facts.regions()).containsExactlyInAnyOrder("domestic", "world.asia");
	}

	@Test
	void theImportanceIsTheHighestOfTheMembers() {
		ArticleGroupFacts facts = ArticleGroupFacts.of(List.of(article(1).importance(2.0).evaluation(),
				article(2).importance(4.0).evaluation(), article(3).importance(null).evaluation()));
		assertThat(facts.importance()).isEqualTo(4.0);

		ArticleGroupFacts none = ArticleGroupFacts.of(List.of(article(1).importance(null).evaluation()));
		assertThat(none.importance()).isNull();
	}

	@Test
	void lowConfidenceOnlyWhenEveryMemberIsLowConfidence() {
		assertThat(ArticleGroupFacts.of(List.of(article(1).lowConfidence().evaluation(),
				article(2).lowConfidence().evaluation())).lowConfidence()).isTrue();
		assertThat(ArticleGroupFacts.of(List.of(article(1).lowConfidence().evaluation(),
				article(2).evaluation())).lowConfidence()).isFalse();
	}

	@Test
	void aGroupWithoutEvaluatedMembersHasNoValue() {
		assertThatIllegalArgumentException().isThrownBy(() -> ArticleGroupFacts.of(List.of()));
	}

	@Test
	void theShareRuleKeepsKeysAtHalfOrMore() {
		assertThat(GroupShares.keys(List.of())).isEmpty();
		assertThat(GroupShares.keys(List.of(Set.of("a"), Set.of("b"), Set.of("b")))).containsExactly("b");
		assertThat(GroupShares.SHARE_THRESHOLD).isEqualTo(0.5);
	}

	private static Member article(long id) {
		return new Member(id);
	}

	/** 활성 키로 푼 기사 평가 하나 — 정하지 않은 칸은 주제 politics.executive · 지역 domestic · 형식 straight · 주제 판정 · 중요도 3 */
	private static final class Member {

		private final long id;

		private Set<String> subtopics = Set.of("politics.executive");

		private Set<String> regions = Set.of("domestic");

		private TopicStatus status = TopicStatus.TAGGED;

		private @Nullable Double importance = 3.0;

		private Member(long id) {
			this.id = id;
		}

		Member subtopics(String... keys) {
			this.subtopics = Set.of(keys);
			return this;
		}

		Member regions(String... keys) {
			this.regions = Set.of(keys);
			return this;
		}

		Member lowConfidence() {
			this.status = TopicStatus.LOW_CONFIDENCE;
			return this;
		}

		Member unclassified() {
			this.status = TopicStatus.UNCLASSIFIED;
			this.subtopics = Set.of();
			return this;
		}

		Member importance(@Nullable Double importance) {
			this.importance = importance;
			return this;
		}

		ActiveEvaluation evaluation() {
			return new ActiveEvaluation(new ArticleId(this.id), this.subtopics, this.regions, Set.of("straight"),
					this.status, this.importance);
		}

	}

}
