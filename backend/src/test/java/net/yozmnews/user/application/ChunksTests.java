package net.yozmnews.user.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * 다른 모듈의 조회를 한 번에 묻는 상한씩 나누는 도우미 — 같은 값은 한 번만, 받은 순서대로, 마지막 조각은 상한보다 작을 수 있다.
 */
class ChunksTests {

	@Test
	void valuesAreSplitIntoChunksOfAtMostTheLimitInTheOrderReceived() {
		assertThat(Chunks.of(List.of(1L, 2L, 3L, 4L, 5L), 2)).containsExactly(List.of(1L, 2L), List.of(3L, 4L),
				List.of(5L));
		// 대조 — 상한과 수가 같으면 한 조각
		assertThat(Chunks.of(List.of(1L, 2L), 2)).containsExactly(List.of(1L, 2L));
	}

	@Test
	void aRepeatedValueIsAskedOnce() {
		assertThat(Chunks.of(List.of(1L, 2L, 1L, 3L, 2L), 2)).containsExactly(List.of(1L, 2L), List.of(3L));
	}

	@Test
	void noValuesGiveNoChunks() {
		assertThat(Chunks.of(List.<Long>of(), 2)).isEmpty();
	}

}
