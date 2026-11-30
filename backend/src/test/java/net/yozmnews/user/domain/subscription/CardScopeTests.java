package net.yozmnews.user.domain.subscription;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

/**
 * 카드를 볼 수 있는 스토리라인 — 공용 타임라인을 볼 수 있는 것, 추적 중인 사용자 스토리라인의 헤드, 직접 한 구독 이력의 스토리라인. 헤드와
 * 이력은 남는 스토리라인으로 견준다.
 * <p>
 * 지키는 규칙: docs/specs/user.md §5 user-R144. 기대값은 손으로 쓴 값이다.
 */
class CardScopeTests {

	@Test
	void eachOfTheThreeSourcesOpensACardAndNothingElseDoes() {
		Map<Long, Long> asked = new LinkedHashMap<>();
		asked.put(1L, 1L); // 공용 타임라인을 볼 수 있다
		asked.put(2L, 2L); // 추적 중인 헤드
		asked.put(3L, 3L); // 구독 이력에 있다
		asked.put(4L, 4L); // 어느 것도 아니다

		assertThat(CardScope.of(asked, Set.of(1L), Set.of(2L), Set.of(3L))).containsExactly(1L, 2L, 3L);
	}

	@Test
	void headsAndHistoryAreComparedByTheSurvivor() {
		// 받은 옛 ID 5 · 6 은 남는 20 · 30 으로 풀린다 — 헤드 20, 이력 30 과 같다
		Map<Long, Long> asked = new LinkedHashMap<>();
		asked.put(5L, 20L);
		asked.put(6L, 30L);
		asked.put(7L, 70L);

		assertThat(CardScope.of(asked, Set.of(), Set.of(20L), Set.of(30L))).containsExactly(5L, 6L);
	}

	@Test
	void nothingAskedOpensNothing() {
		assertThat(CardScope.of(Map.of(), Set.of(1L), Set.of(2L), Set.of(3L))).isEmpty();
	}

}
