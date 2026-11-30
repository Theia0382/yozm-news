package net.yozmnews.clusterquality.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * B-cubed — 오라클은 손으로 셈한 리터럴이다.
 */
class BCubedTest {

	static final Map<Long, String> GOLD = new LinkedHashMap<>(Map.of(1L, "a", 2L, "a", 3L, "a", 4L, "b"));

	static Map<Long, Long> system(Long first, Long second, Long third, Long fourth) {
		Map<Long, Long> system = new HashMap<>();
		system.put(1L, first);
		system.put(2L, second);
		system.put(3L, third);
		system.put(4L, fourth);
		return system;
	}

	@Test
	void splitAndMerge() {
		// 시스템 {1,2} · {3,4}: 정밀도 (1 + 1 + 1/2 + 1/2)/4 = 3/4, 재현율 (2/3 + 2/3 + 1/3 + 1)/4 = 2/3, F1 = 12/17
		BCubed result = BCubed.of(GOLD, system(10L, 10L, 11L, 11L));
		assertThat(result.precision()).isCloseTo(0.75, within(1e-12));
		assertThat(result.recall()).isCloseTo(2.0 / 3, within(1e-12));
		assertThat(result.f1()).isCloseTo(12.0 / 17, within(1e-12));
		assertThat(List.of(result.articles(), result.goldEvents(), result.systemEvents())).containsExactly(4, 2, 2);
		assertThat(List.of(result.unassigned(), result.goldSingletons(), result.systemSingletons())).containsExactly(0, 1, 0);
	}

	@Test
	void identicalPartitionIsPerfect() {
		BCubed result = BCubed.of(GOLD, system(10L, 10L, 10L, 11L));
		assertThat(List.of(result.precision(), result.recall(), result.f1())).containsExactly(1.0, 1.0, 1.0);
	}

	@Test
	void unassignedArticleIsItsOwnCluster() {
		BCubed result = BCubed.of(GOLD, system(10L, 10L, 10L, null));
		assertThat(List.of(result.precision(), result.recall(), result.f1())).containsExactly(1.0, 1.0, 1.0);
		assertThat(List.of(result.unassigned(), result.systemSingletons(), result.systemEvents())).containsExactly(1, 1, 2);
	}

	@Test
	void unassignedArticlesAreNotGroupedTogether() {
		// 3 · 4 가 함께 배정 없음 — 한 묶음으로 세면 3 · 4 의 정밀도가 1/2 이라 P = 3/4 가 된다
		BCubed result = BCubed.of(GOLD, system(10L, 10L, null, null));
		assertThat(result.precision()).isEqualTo(1.0);
		assertThat(result.recall()).isCloseTo(2.0 / 3, within(1e-12));
		assertThat(List.of(result.unassigned(), result.systemSingletons(), result.systemEvents())).containsExactly(2, 2, 3);
	}

	@Test
	void mismatchedOrEmptyInput() {
		assertThatThrownBy(() -> BCubed.of(GOLD, Map.of(1L, 10L, 2L, 10L, 3L, 10L)))
			.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> BCubed.of(Map.of(), Map.of())).isInstanceOf(IllegalArgumentException.class);
	}
}
