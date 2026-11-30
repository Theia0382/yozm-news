package net.yozmnews.tag.application;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import net.yozmnews.article.ArticleId;
import net.yozmnews.tag.ActiveEvaluation;
import net.yozmnews.tag.ActiveEvaluations;
import net.yozmnews.tag.ArticleEvaluationView;
import net.yozmnews.tag.ArticleEvaluations;
import net.yozmnews.tag.ArticleGroupFacts;
import net.yozmnews.tag.TagKeyLineage;
import net.yozmnews.tag.TagKeyMapping;
import net.yozmnews.tag.TagSetId;
import net.yozmnews.tag.domain.result.ActiveKeys;
import org.springframework.stereotype.Service;

/**
 * {@link ActiveEvaluations} 의 구현 — 기사들의 평가를 읽어 활성 키로 풀고, 기사 묶음의 값을 센다. docs/specs/tag.md §4
 * <p>
 * 평가는 {@link ArticleEvaluations#MAX_ARTICLES} 씩 나눠 읽고, 평가 버전마다 계보 표를 한 번 읽는다. 표의 활성 버전이 부르는 쪽이 맞출 버전과
 * 다르면(조회 사이의 태그 체계 활성 전환) 빈 값이다 — 부르는 쪽이 처음부터 다시 한다. 트랜잭션 없이 공개 조회를 차례로 부른다.
 */
@Service
class ActiveEvaluationsService implements ActiveEvaluations {

	private final ArticleEvaluations evaluations;

	private final TagKeyLineage lineage;

	ActiveEvaluationsService(ArticleEvaluations evaluations, TagKeyLineage lineage) {
		this.evaluations = Objects.requireNonNull(evaluations, "evaluations");
		this.lineage = Objects.requireNonNull(lineage, "lineage");
	}

	@Override
	public Optional<Map<ArticleId, ActiveEvaluation>> of(Collection<ArticleId> articles, TagSetId active) {
		Objects.requireNonNull(articles, "articles");
		Objects.requireNonNull(active, "active");
		List<ArticleId> distinct = articles.stream().distinct().toList();
		Map<ArticleId, ArticleEvaluationView> views = new LinkedHashMap<>();
		for (int i = 0; i < distinct.size(); i += ArticleEvaluations.MAX_ARTICLES) {
			int end = Math.min(distinct.size(), i + ArticleEvaluations.MAX_ARTICLES);
			views.putAll(this.evaluations.findAll(distinct.subList(i, end)));
		}
		Map<TagSetId, TagKeyMapping> mappings = new HashMap<>();
		Map<ArticleId, ActiveEvaluation> resolved = new LinkedHashMap<>();
		for (ArticleEvaluationView view : views.values()) {
			TagKeyMapping mapping = mappings.computeIfAbsent(view.tagSetId(), this.lineage::toActive);
			if (!mapping.to().equals(active)) {
				return Optional.empty();
			}
			resolved.put(view.articleId(), ActiveKeys.resolve(view, mapping));
		}
		return Optional.of(resolved);
	}

	@Override
	public <K> Optional<Map<K, ArticleGroupFacts>> groupFacts(Map<K, ? extends Collection<ArticleId>> groups,
			TagSetId active) {
		Objects.requireNonNull(groups, "groups");
		Objects.requireNonNull(active, "active");
		Optional<Map<ArticleId, ActiveEvaluation>> evaluated = of(
				groups.values().stream().flatMap(Collection::stream).toList(), active);
		if (evaluated.isEmpty()) {
			return Optional.empty();
		}
		Map<K, ArticleGroupFacts> facts = new LinkedHashMap<>();
		groups.forEach((group, articles) -> {
			List<ActiveEvaluation> ofGroup = articles.stream()
				.map(evaluated.get()::get)
				.filter(Objects::nonNull)
				.toList();
			if (!ofGroup.isEmpty()) {
				facts.put(group, ArticleGroupFacts.of(ofGroup));
			}
		});
		return Optional.of(facts);
	}

}
