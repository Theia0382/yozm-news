package net.yozmnews.tag;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;

import net.yozmnews.article.ArticleId;

/**
 * 활성 키로 푼 기사 평가와 기사 묶음의 값 — 공개 조회. 사건의 값은 부르는 쪽이 사건마다 소속 기사를 묶어 넘긴 묶음의 값이다. docs/specs/tag.md §3
 * <p>
 * 맞출 활성 버전({@code active})과 계보 표의 활성 버전이 다르면(조회 사이의 태그 체계 활성 전환) 빈 값이다 — 부르는 쪽이 처음부터 다시 하고,
 * {@link #ATTEMPTS} 번 모두 어긋나면 그친다. 사용자를 모르고 쓰지 않는다. 트랜잭션 없이 조회를 차례로 부른다.
 */
public interface ActiveEvaluations {

	/**
	 * 활성 버전이 어긋날 때 부르는 쪽이 처음부터 다시 하는 횟수를 포함한 전체 시도 수 — 이 조회의 어긋남을 다시 하는 작업이 함께 쓰는 정본
	 */
	int ATTEMPTS = 2;

	/**
	 * @param articles 기사 — 같은 기사가 여러 번 와도 한 번 읽는다. 수의 상한이 없다
	 * @param active 맞출 활성 버전
	 * @return 기사 → 활성 키로 푼 평가(읽은 순서). 평가하지 않았거나 그 사이 지운 기사는 없다. 계보 표의 활성 버전이 {@code active} 와 다르면 빈 값
	 */
	Optional<Map<ArticleId, ActiveEvaluation>> of(Collection<ArticleId> articles, TagSetId active);

	/**
	 * 묶음마다 그 기사 가운데 평가 있는 기사로 센 값({@link ArticleGroupFacts#of}).
	 * @param groups 묶음 키 → 기사. 키는 부르는 쪽이 정한다
	 * @param active 맞출 활성 버전
	 * @return 묶음 키 → 묶음의 값(받은 순서). 평가 있는 기사가 없는 묶음은 빠진다. 계보 표의 활성 버전이 {@code active} 와 다르면 빈 값
	 */
	<K> Optional<Map<K, ArticleGroupFacts>> groupFacts(Map<K, ? extends Collection<ArticleId>> groups, TagSetId active);

}
