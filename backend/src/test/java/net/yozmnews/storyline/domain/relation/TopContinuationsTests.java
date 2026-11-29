package net.yozmnews.storyline.domain.relation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * 스토리라인마다 그 꼭대기에서 이어짐을 앞 → 뒤로 따라 닿는 꼭대기, 꼭대기 사이의 한 걸음 이어짐(앞 · 뒤), 멈출 꼭대기까지의 걸음.
 * <p>
 * 지키는 규칙: 이어짐의 꼭대기 단위 닫힘(docs/specs/storyline.md §5) · storyline-R37(꼭대기) · storyline-R38(이어짐으로 닿는 꼭대기) ·
 * storyline-R25(순환 금지는 같은 종류의 원래 스토리라인 사이에서만) · storyline-R145(한 걸음 뒤 꼭대기) · storyline-R146(멈출 꼭대기까지의 걸음)
 */
class TopContinuationsTests {

	@Test
	void continuationsFollowTheLinksForwardToTheEndAndNeverBackward() {
		// 1 → 2 → 3
		RelationGraph graph = new RelationGraph(
				List.of(new Relation(1, 2, RelationKind.FOLLOWS), new Relation(2, 3, RelationKind.FOLLOWS)));

		Map<Long, Set<Long>> reached = TopContinuations.of(List.of(1L, 2L, 3L), graph);

		// 앞에서는 끝까지 닿고, 뒤에서는 앞으로 돌아가지 않는다
		assertThat(reached).containsExactlyInAnyOrderEntriesOf(Map.of(1L, Set.of(2L, 3L), 2L, Set.of(3L), 3L, Set.of()));
	}

	@Test
	void nextTopsAreOneStepBetweenTopsWithoutLinksInsideOneTree() {
		// 1 ⊃ 11 · 1 ⊃ 12, 11 → 12(한 나무 안), 11 → 2, 2 → 3, 1 → 3, 4 는 관계가 없다
		RelationGraph graph = new RelationGraph(List.of(new Relation(1, 11, RelationKind.CONTAINS),
				new Relation(1, 12, RelationKind.CONTAINS), new Relation(11, 12, RelationKind.FOLLOWS),
				new Relation(11, 2, RelationKind.FOLLOWS), new Relation(2, 3, RelationKind.FOLLOWS),
				new Relation(1, 3, RelationKind.FOLLOWS)));

		Map<Long, Set<Long>> next = TopContinuations.nextTops(graph);

		// 하위 끝(11)의 이어짐은 꼭대기(1)로 오르고, 1 → 3 은 2 를 거친 길과 따로 남는다. 2 에서 3 너머로는 가지 않는다
		// 대조 — 뒤 꼭대기가 없는 3 · 관계가 없는 4 와 하위 11 · 12 는 키가 아니다
		assertThat(next).containsExactlyInAnyOrderEntriesOf(Map.of(1L, Set.of(2L, 3L), 2L, Set.of(3L)));
	}

	@Test
	void linksBetweenChildrenAreLiftedToTheTopsOfTheirTrees() {
		// 1 ⊃ 11, 2 ⊃ 21, 11 → 21 — 꼭대기로 올리면 1 → 2
		RelationGraph graph = new RelationGraph(List.of(new Relation(1, 11, RelationKind.CONTAINS),
				new Relation(2, 21, RelationKind.CONTAINS), new Relation(11, 21, RelationKind.FOLLOWS)));

		Map<Long, Set<Long>> reached = TopContinuations.of(List.of(1L, 11L, 21L), graph);

		// 하위(11)로 물어도 그 꼭대기(1)에서 닿는 꼭대기(2)를 낸다 — 하위(21)가 아니라 꼭대기다
		assertThat(reached).containsExactlyInAnyOrderEntriesOf(Map.of(1L, Set.of(2L), 11L, Set.of(2L), 21L, Set.of()));
	}

	@Test
	void aLinkInsideOneTreeIsDroppedAndContainmentAloneReachesNothing() {
		// 1 ⊃ 11 · 1 ⊃ 12, 11 → 12 — 두 끝의 꼭대기가 같다
		RelationGraph graph = new RelationGraph(List.of(new Relation(1, 11, RelationKind.CONTAINS),
				new Relation(1, 12, RelationKind.CONTAINS), new Relation(11, 12, RelationKind.FOLLOWS)));

		Map<Long, Set<Long>> reached = TopContinuations.of(List.of(1L, 11L, 12L, 30L), graph);

		// 대조 — 포함만 있는 나무와 관계가 없는 스토리라인(30)은 닿는 것이 없다
		assertThat(reached)
			.containsExactlyInAnyOrderEntriesOf(Map.of(1L, Set.of(), 11L, Set.of(), 12L, Set.of(), 30L, Set.of()));
	}

	// 순환에서 멈추지 않으면 끝나지 않는다 — 따로 둔 스레드의 제한 시간으로 실패하게 한다
	@Test
	@Timeout(value = 10, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
	void aCycleMadeByLiftingEndsWithoutReturningToTheStart() {
		// 1 ⊃ 11, 2 ⊃ 21, 11 → 2 · 21 → 1 — 원래 스토리라인으로는 순환이 아니지만 꼭대기로 올리면 1 → 2 → 1
		RelationGraph graph = new RelationGraph(
				List.of(new Relation(1, 11, RelationKind.CONTAINS), new Relation(2, 21, RelationKind.CONTAINS),
						new Relation(11, 2, RelationKind.FOLLOWS), new Relation(21, 1, RelationKind.FOLLOWS)));

		Map<Long, Set<Long>> reached = TopContinuations.of(List.of(1L, 2L), graph);

		assertThat(reached).containsExactlyInAnyOrderEntriesOf(Map.of(1L, Set.of(2L), 2L, Set.of(1L)));
	}

	@Test
	void branchesAndJoinsAreAllReached() {
		// 1 → 2 · 1 → 3 · 2 → 4 · 3 → 4, 5 → 4
		RelationGraph graph = new RelationGraph(
				List.of(new Relation(1, 2, RelationKind.FOLLOWS), new Relation(1, 3, RelationKind.FOLLOWS),
						new Relation(2, 4, RelationKind.FOLLOWS), new Relation(3, 4, RelationKind.FOLLOWS),
						new Relation(5, 4, RelationKind.FOLLOWS)));

		Map<Long, Set<Long>> reached = TopContinuations.of(List.of(1L, 5L, 4L), graph);

		assertThat(reached)
			.containsExactlyInAnyOrderEntriesOf(Map.of(1L, Set.of(2L, 3L, 4L), 5L, Set.of(4L), 4L, Set.of()));
	}

	@Test
	void precedingTopsAreNextTopsTurnedAround() {
		// nextTops 시험과 같은 그래프 — 1 ⊃ 11 · 1 ⊃ 12, 11 → 12(한 나무 안), 11 → 2, 2 → 3, 1 → 3
		RelationGraph graph = new RelationGraph(List.of(new Relation(1, 11, RelationKind.CONTAINS),
				new Relation(1, 12, RelationKind.CONTAINS), new Relation(11, 12, RelationKind.FOLLOWS),
				new Relation(11, 2, RelationKind.FOLLOWS), new Relation(2, 3, RelationKind.FOLLOWS),
				new Relation(1, 3, RelationKind.FOLLOWS)));

		// 하위 11 의 이어짐은 꼭대기 1 의 앞 고리로 오르고 한 나무 안 고리(11 → 12)는 없다. 앞 꼭대기가 없는 1 은 키가 아니다
		assertThat(TopContinuations.precedingTops(graph))
			.containsExactlyInAnyOrderEntriesOf(Map.of(2L, Set.of(1L), 3L, Set.of(1L, 2L)));
		// 대조 — 같은 그래프의 뒤 고리
		assertThat(TopContinuations.nextTops(graph))
			.containsExactlyInAnyOrderEntriesOf(Map.of(1L, Set.of(2L, 3L), 2L, Set.of(3L)));
	}

	@Test
	void aLiftedCycleMakesTwoTopsEachOthersPreceding() {
		// 1 ⊃ 11 · 2 ⊃ 21, 11 → 2 · 21 → 1 — 꼭대기로 올리면 1 → 2 → 1
		RelationGraph graph = new RelationGraph(
				List.of(new Relation(1, 11, RelationKind.CONTAINS), new Relation(2, 21, RelationKind.CONTAINS),
						new Relation(11, 2, RelationKind.FOLLOWS), new Relation(21, 1, RelationKind.FOLLOWS)));

		assertThat(TopContinuations.precedingTops(graph))
			.containsExactlyInAnyOrderEntriesOf(Map.of(1L, Set.of(2L), 2L, Set.of(1L)));
	}

	@Test
	void aWalkPassesTopsThatAreNotStopsAndStopsAtTheFirstStops() {
		// 1 → 2 → 3 → 4, 2 → 5 → 6, 6 → 4, 7 은 1 뒤에 바로
		RelationGraph graph = new RelationGraph(List.of(new Relation(1, 2, RelationKind.FOLLOWS),
				new Relation(2, 3, RelationKind.FOLLOWS), new Relation(3, 4, RelationKind.FOLLOWS),
				new Relation(2, 5, RelationKind.FOLLOWS), new Relation(5, 6, RelationKind.FOLLOWS),
				new Relation(6, 4, RelationKind.FOLLOWS), new Relation(1, 7, RelationKind.FOLLOWS)));
		Map<Long, Set<Long>> next = TopContinuations.nextTops(graph);

		// 멈출 4 · 6 · 7: 7 은 바로, 6 은 2 · 5 를 건너, 4 는 2 · 3 을 건너 닿는다. 6 너머의 4 쪽으로는 6 에서 멈춰 가지 않는다
		assertThat(TopContinuations.nearestStops(1, Set.of(4L, 6L, 7L), next)).containsExactly(4L, 6L, 7L);
		// 멈출 2 · 4: 2 에서 멈춰 그 너머 4 는 내지 않는다(1 의 다른 길 7 은 멈출 꼭대기가 아니라 지나가고 끝난다)
		assertThat(TopContinuations.nearestStops(1, Set.of(2L, 4L), next)).containsExactly(2L);
		// 끝까지 멈출 꼭대기가 없으면 빈 집합
		assertThat(TopContinuations.nearestStops(1, Set.of(99L), next)).isEmpty();
		// 대조 — 멈출 집합이 비면 아무것도 닿지 않고, 모두 멈출 꼭대기면 한 걸음 고리와 같다
		assertThat(TopContinuations.nearestStops(1, Set.of(), next)).isEmpty();
		assertThat(TopContinuations.nearestStops(1, Set.of(1L, 2L, 3L, 4L, 5L, 6L, 7L), next))
			.containsExactlyElementsOf(next.get(1L));
	}

	@Test
	void aWalkBackwardUsesTheSameRuleOverPrecedingTops() {
		// 1 → 2 → 3 — 3 에서 앞으로, 2 를 건너 1 에서 멈춘다
		RelationGraph graph = new RelationGraph(
				List.of(new Relation(1, 2, RelationKind.FOLLOWS), new Relation(2, 3, RelationKind.FOLLOWS)));

		assertThat(TopContinuations.nearestStops(3, Set.of(1L), TopContinuations.precedingTops(graph)))
			.containsExactly(1L);
		// 대조 — 같은 멈출 집합으로 뒤로 걸으면 3 뒤에는 아무것도 없다
		assertThat(TopContinuations.nearestStops(3, Set.of(1L), TopContinuations.nextTops(graph))).isEmpty();
	}

	@Test
	@Timeout(5)
	void aWalkThroughACycleEndsAndNeverReturnsTheStart() {
		// 1 → 2 → 3 → 1, 멈출 꼭대기는 출발 1 과 없는 99 — 순환을 한 바퀴 돌아도 1 은 내지 않고 끝난다
		RelationGraph graph = new RelationGraph(List.of(new Relation(1, 2, RelationKind.FOLLOWS),
				new Relation(2, 3, RelationKind.FOLLOWS), new Relation(3, 1, RelationKind.FOLLOWS)));
		Map<Long, Set<Long>> next = TopContinuations.nextTops(graph);

		assertThat(TopContinuations.nearestStops(1, Set.of(1L, 99L), next)).isEmpty();
		// 대조 — 순환 가운데 멈출 꼭대기가 있으면 거기서 멈춘다
		assertThat(TopContinuations.nearestStops(1, Set.of(3L), next)).containsExactly(3L);
	}

}
