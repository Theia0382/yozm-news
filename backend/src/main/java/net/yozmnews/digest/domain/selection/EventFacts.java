package net.yozmnews.digest.domain.selection;

import java.util.Objects;
import java.util.Set;

import net.yozmnews.event.EventId;
import net.yozmnews.tag.ArticleGroupFacts;
import org.jspecify.annotations.Nullable;

/**
 * 사건 하나의 공유 값 — 사건의 평가 있는 소속 기사를 한 묶음으로 센 {@code tag} 의 {@link ArticleGroupFacts} 에 사건을 붙인 것이다. 사용자와
 * 무관하고 저장하지 않는다. 규칙(몫 · 최대 · {@code low_confidence})의 정본은 {@code tag} 다 — docs/specs/tag.md §5 · digest-R44.
 *
 * @param id 사건
 * @param subtopics 사건의 주제 중분류 — 비어 있을 수 있다
 * @param regions 사건의 지역
 * @param importance 소속 기사 중요도의 최대 — 중요도가 있는 기사가 없으면 null
 * @param lowConfidence 평가 있는 소속 기사가 모두 {@code low_confidence} 인가
 */
public record EventFacts(EventId id, Set<String> subtopics, Set<String> regions, @Nullable Double importance,
		boolean lowConfidence) {

	public EventFacts {
		Objects.requireNonNull(id, "id");
		subtopics = Set.copyOf(Objects.requireNonNull(subtopics, "subtopics"));
		regions = Set.copyOf(Objects.requireNonNull(regions, "regions"));
	}

	/** {@code tag} 가 센 묶음의 값에 사건을 붙인다 — 칸을 옮기기만 한다 */
	public static EventFacts of(EventId id, ArticleGroupFacts facts) {
		Objects.requireNonNull(facts, "facts");
		return new EventFacts(id, facts.subtopics(), facts.regions(), facts.importance(), facts.lowConfidence());
	}

}
