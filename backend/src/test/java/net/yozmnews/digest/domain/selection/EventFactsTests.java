package net.yozmnews.digest.domain.selection;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;

import net.yozmnews.event.EventId;
import net.yozmnews.tag.ArticleGroupFacts;
import org.junit.jupiter.api.Test;

/**
 * 사건의 값 — {@code tag} 가 센 묶음의 값에 사건을 붙인다. 규칙(몫 · 최대 · {@code low_confidence})은 {@code tag} 의
 * {@code ArticleGroupFactsTests} 가 지킨다.
 * <p>
 * 지키는 규칙: digest-R44
 */
class EventFactsTests {

	@Test
	void theEventCarriesTheGroupValuesAsTheyAre() {
		EventFacts facts = EventFacts.of(new EventId(7),
				new ArticleGroupFacts(Set.of("a", "b"), Set.of("domestic"), 4.0, true));

		assertThat(facts).isEqualTo(new EventFacts(new EventId(7), Set.of("a", "b"), Set.of("domestic"), 4.0, true));
	}

}
