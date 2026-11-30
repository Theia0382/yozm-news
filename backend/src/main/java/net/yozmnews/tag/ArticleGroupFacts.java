package net.yozmnews.tag;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import net.yozmnews.tag.domain.result.GroupShares;
import org.jspecify.annotations.Nullable;

/**
 * 기사 묶음 하나의 값 — 묶음의 평가 있는 기사 전부로 센다. 사용자와 무관하고 저장하지 않는다 — 정본 · docs/specs/tag.md §5 · digest-R44.
 * <p>
 * 주제 중분류 · 지역은 {@link GroupShares} 의 몫 규칙, 중요도는 기사 중요도의 최대, {@code low_confidence} 는 기사가 모두
 * {@link TopicStatus#LOW_CONFIDENCE} 인가다. 키는 모두 활성 태그 체계 버전의 키다. 사건의 값은 사건의 소속 기사를 한 묶음으로 센 이 값이다.
 *
 * @param subtopics 묶음의 주제 중분류 — 비어 있을 수 있다
 * @param regions 묶음의 지역
 * @param importance 기사 중요도의 최대 — 중요도가 있는 기사가 없으면 null
 * @param lowConfidence 평가 있는 기사가 모두 {@code low_confidence} 인가
 */
public record ArticleGroupFacts(Set<String> subtopics, Set<String> regions, @Nullable Double importance,
		boolean lowConfidence) {

	public ArticleGroupFacts {
		subtopics = Set.copyOf(Objects.requireNonNull(subtopics, "subtopics"));
		regions = Set.copyOf(Objects.requireNonNull(regions, "regions"));
	}

	/**
	 * @param members 묶음의 평가 있는 기사 — 활성 키로 푼 평가
	 * @throws IllegalArgumentException {@code members} 가 비었을 때 — 평가 있는 기사가 없는 묶음은 값이 없다
	 */
	public static ArticleGroupFacts of(Collection<ActiveEvaluation> members) {
		Objects.requireNonNull(members, "members");
		if (members.isEmpty()) {
			throw new IllegalArgumentException("평가 있는 기사가 없는 묶음이다");
		}
		List<ActiveEvaluation> evaluated = List.copyOf(members);
		Double importance = evaluated.stream()
			.map(ActiveEvaluation::importance)
			.filter(Objects::nonNull)
			.max(Double::compare)
			.orElse(null);
		boolean lowConfidence = evaluated.stream()
			.allMatch(member -> member.topicStatus() == TopicStatus.LOW_CONFIDENCE);
		return new ArticleGroupFacts(GroupShares.keys(evaluated.stream().map(ActiveEvaluation::subtopics).toList()),
				GroupShares.keys(evaluated.stream().map(ActiveEvaluation::regions).toList()), importance, lowConfidence);
	}

}
