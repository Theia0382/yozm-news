package net.yozmnews.tag.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.LongStream;

import net.yozmnews.article.ArticleId;
import net.yozmnews.tag.ActiveEvaluation;
import net.yozmnews.tag.ArticleEvaluationView;
import net.yozmnews.tag.ArticleEvaluations;
import net.yozmnews.tag.ArticleGroupFacts;
import net.yozmnews.tag.EvaluationPeriod;
import net.yozmnews.tag.TagKeyMapping;
import net.yozmnews.tag.TagKind;
import net.yozmnews.tag.TagProbability;
import net.yozmnews.tag.TagSetId;
import net.yozmnews.tag.TopicStatus;
import org.junit.jupiter.api.Test;

/**
 * 활성 키로 푼 평가와 기사 묶음의 값의 조회 — 평가는 버전 1(옛) · 2(활성)에 있고, 버전 1 의 주제 econ.old 는 활성 버전에서 econ.new 다. 평가 ·
 * 계보 표는 시험 대체물이 낸다.
 * <p>
 * 지키는 규칙: digest-R44 · digest-R109
 */
class ActiveEvaluationsServiceTests {

	private static final TagSetId V1 = new TagSetId(1);

	private static final TagSetId V2 = new TagSetId(2);

	private static final TagKeyMapping V1_TO_V2 = new TagKeyMapping(V1, V2,
			Map.of(TagKind.TOPIC, Map.of("econ.old", Set.of("econ.new"), "politics.x", Set.of("politics.x")),
					TagKind.REGION, Map.of("kr", Set.of("kr")), TagKind.FORMAT, Map.of("straight", Set.of("straight"))));

	private static final TagKeyMapping V2_TO_V2 = new TagKeyMapping(V2, V2,
			Map.of(TagKind.TOPIC, Map.of("econ.new", Set.of("econ.new"), "politics.x", Set.of("politics.x")),
					TagKind.REGION, Map.of("kr", Set.of("kr")), TagKind.FORMAT, Map.of("straight", Set.of("straight"))));

	private final Map<ArticleId, ArticleEvaluationView> stored = new LinkedHashMap<>();

	private final List<Integer> askedSizes = new ArrayList<>();

	private final ActiveEvaluationsService service = new ActiveEvaluationsService(new StoredEvaluations(),
			from -> from.equals(V1) ? V1_TO_V2 : V2_TO_V2);

	@Test
	void anOldVersionEvaluationIsResolvedToTheActiveKeysAndAnUnevaluatedArticleIsAbsent() {
		store(1, V1, "econ.old");
		store(2, V2, "politics.x");

		Map<ArticleId, ActiveEvaluation> resolved = this.service
			.of(List.of(new ArticleId(1), new ArticleId(2), new ArticleId(3), new ArticleId(1)), V2)
			.orElseThrow();

		assertThat(resolved).containsOnlyKeys(new ArticleId(1), new ArticleId(2));
		assertThat(resolved.get(new ArticleId(1)).subtopics()).containsExactly("econ.new");
		assertThat(resolved.get(new ArticleId(2)).subtopics()).containsExactly("politics.x");
	}

	@Test
	void anotherActiveVersionGivesNothing() {
		store(1, V1, "econ.old");

		assertThat(this.service.of(List.of(new ArticleId(1)), new TagSetId(3))).isEmpty();
		assertThat(this.service.groupFacts(Map.of("g", List.of(new ArticleId(1))), new TagSetId(3))).isEmpty();
		// 대조 — 맞는 버전이면 낸다
		assertThat(this.service.of(List.of(new ArticleId(1)), V2)).isPresent();
	}

	@Test
	void moreArticlesThanOneReadAreReadInChunks() {
		LongStream.rangeClosed(1, ArticleEvaluations.MAX_ARTICLES + 1).forEach(id -> store(id, V2, "politics.x"));

		Map<ArticleId, ActiveEvaluation> resolved = this.service
			.of(LongStream.rangeClosed(1, ArticleEvaluations.MAX_ARTICLES + 1).mapToObj(ArticleId::new).toList(), V2)
			.orElseThrow();

		assertThat(resolved).hasSize(1001);
		assertThat(this.askedSizes).containsExactly(1000, 1);
	}

	@Test
	void eachGroupIsCountedFromItsEvaluatedArticlesAndAGroupWithoutAnyIsAbsent() {
		store(1, V1, "econ.old");
		store(2, V2, "econ.new");
		store(3, V2, "politics.x");

		Map<String, ArticleGroupFacts> facts = this.service
			.groupFacts(Map.of("pair", List.of(new ArticleId(1), new ArticleId(2), new ArticleId(9)), "single",
					List.of(new ArticleId(3)), "none", List.of(new ArticleId(9))), V2)
			.orElseThrow();

		assertThat(facts).containsOnlyKeys("pair", "single");
		// 옛 버전 기사도 활성 키로 풀려 둘 다 econ.new — 평가 없는 9 는 분모에 들지 않는다
		assertThat(facts.get("pair").subtopics()).containsExactly("econ.new");
		assertThat(facts.get("single").subtopics()).containsExactly("politics.x");
	}

	private void store(long id, TagSetId version, String topic) {
		this.stored.put(new ArticleId(id), new ArticleEvaluationView(new ArticleId(id), version, TopicStatus.TAGGED,
				List.of(new TagProbability(topic, 0.9)), List.of(), List.of(new TagProbability("kr", 0.9)), "straight",
				3.0));
	}

	/** 저장한 평가를 낸다 — 한 번에 {@link ArticleEvaluations#MAX_ARTICLES} 를 넘게 물으면 실제 조회처럼 거부한다 */
	private final class StoredEvaluations implements ArticleEvaluations {

		@Override
		public Optional<ArticleEvaluationView> find(ArticleId articleId) {
			return Optional.ofNullable(ActiveEvaluationsServiceTests.this.stored.get(articleId));
		}

		@Override
		public Map<ArticleId, Double> importances(Collection<ArticleId> articleIds) {
			throw new UnsupportedOperationException();
		}

		@Override
		public Map<ArticleId, ArticleEvaluationView> findAll(Collection<ArticleId> articleIds) {
			if (articleIds.size() > MAX_ARTICLES) {
				throw new IllegalArgumentException("한 번에 묻는 기사 수를 넘었다: " + articleIds.size());
			}
			ActiveEvaluationsServiceTests.this.askedSizes.add(articleIds.size());
			Map<ArticleId, ArticleEvaluationView> found = new LinkedHashMap<>();
			articleIds.forEach(id -> {
				ArticleEvaluationView view = ActiveEvaluationsServiceTests.this.stored.get(id);
				if (view != null) {
					found.put(id, view);
				}
			});
			return found;
		}

		@Override
		public List<ArticleId> firstEvaluatedIn(EvaluationPeriod period) {
			throw new UnsupportedOperationException();
		}

	}

}
