package net.yozmnews.storyline.domain.relation;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * 꼭대기 사이 이어짐 — 끝까지 닿는 꼭대기 · 한 걸음 고리 · 멈출 꼭대기까지의 걸음의 정본 · docs/specs/storyline.md §5 · storyline-R38.
 * <p>
 * 이어짐은 아무 스토리라인 둘 사이에 맺히므로 두 끝을 포함 나무의 꼭대기({@link StorylineTops#rootOf})로 올려 꼭대기 사이의 고리로 본다. 두
 * 끝의 꼭대기가 같은 고리(한 나무 안의 이어짐)는 버린다. 순환 금지(storyline-R25)는 같은 종류의 원래 스토리라인 사이에서만 확인하므로 올린
 * 고리는 순환을 이룰 수 있다 — 이미 본 꼭대기는 다시 가지 않는다. 닿는 꼭대기({@link #of})는 앞 → 뒤로만 따르고, 멈출 꼭대기까지의
 * 걸음({@link #nearestStops})은 {@link #nextTops} 로 뒤로, {@link #precedingTops} 로 앞으로 걷는다.
 */
public final class TopContinuations {

	private TopContinuations() {
	}

	/**
	 * 스토리라인마다 그 포함 나무의 꼭대기에서 이어짐을 앞 → 뒤로 끝까지 따라 닿는 꼭대기. 뒤 → 앞으로는 따르지 않는다.
	 * @param storylineIds 합쳐지지 않은 스토리라인 — 꼭대기가 아니어도 된다
	 * @return 받은 스토리라인 → 닿는 꼭대기(자기 꼭대기는 없다). 닿는 것이 없으면 빈 집합
	 */
	public static Map<Long, Set<Long>> of(Collection<Long> storylineIds, RelationGraph graph) {
		Objects.requireNonNull(storylineIds, "storylineIds");
		Objects.requireNonNull(graph, "graph");
		Map<Long, Set<Long>> later = nextTops(graph);
		Map<Long, Set<Long>> reached = new LinkedHashMap<>();
		Map<Long, Set<Long>> ofTop = new HashMap<>();
		for (long storylineId : storylineIds) {
			long top = StorylineTops.rootOf(storylineId, graph);
			reached.put(storylineId, ofTop.computeIfAbsent(top, start -> reachable(start, later)));
		}
		return reached;
	}

	/**
	 * 꼭대기 → 이어짐으로 바로 뒤에 오는 꼭대기 — 정본 · storyline-R102 · storyline-R145. 두 끝을 꼭대기로 올리고 자기 고리는 버린다. 닿는 꼭대기({@link #of})와
	 * 꼭대기의 한 걸음 고리({@code StorylineDirectory.topLinksOf})가 함께 쓴다.
	 * @return 뒤 꼭대기가 있는 꼭대기만 키로 든다
	 */
	public static Map<Long, Set<Long>> nextTops(RelationGraph graph) {
		Objects.requireNonNull(graph, "graph");
		Map<Long, Set<Long>> later = new HashMap<>();
		Map<Long, Long> roots = new HashMap<>();
		for (Relation relation : graph.relations()) {
			if (relation.kind() != RelationKind.FOLLOWS) {
				continue;
			}
			long source = roots.computeIfAbsent(relation.sourceId(), id -> StorylineTops.rootOf(id, graph));
			long target = roots.computeIfAbsent(relation.targetId(), id -> StorylineTops.rootOf(id, graph));
			if (source != target) {
				later.computeIfAbsent(source, ignored -> new TreeSet<>()).add(target);
			}
		}
		return later;
	}

	/**
	 * 꼭대기 → 이어짐으로 바로 앞에 오는 꼭대기 — {@link #nextTops} 를 뒤집은 것이다(올림 · 같은 나무 안 고리 버림은 {@link #nextTops} 한 곳).
	 * @return 앞 꼭대기가 있는 꼭대기만 키로 든다
	 */
	public static Map<Long, Set<Long>> precedingTops(RelationGraph graph) {
		Map<Long, Set<Long>> earlier = new HashMap<>();
		nextTops(graph).forEach((source, targets) -> targets
			.forEach(target -> earlier.computeIfAbsent(target, ignored -> new TreeSet<>()).add(source)));
		return earlier;
	}

	/**
	 * 꼭대기에서 고리를 따라 걸어 처음 닿는 멈출 꼭대기 — 멈출 꼭대기가 아닌 꼭대기는 지나가고, 멈출 꼭대기에 닿으면 그 너머로 가지 않는다. 본
	 * 꼭대기는 다시 가지 않아 순환에서도 끝나고, 출발 꼭대기 자신은 내지 않는다. 방향은 넘긴 고리가 정한다 — {@link #nextTops} 면 뒤로,
	 * {@link #precedingTops} 면 앞으로.
	 * @param top 출발 꼭대기
	 * @param stops 멈출 꼭대기 — 꼭대기로 푼 값
	 * @param edges 꼭대기 → 한 걸음 고리
	 * @return 처음 닿는 멈출 꼭대기(ID 순). 닿는 것이 없으면 빈 집합
	 */
	public static Set<Long> nearestStops(long top, Set<Long> stops, Map<Long, Set<Long>> edges) {
		Objects.requireNonNull(stops, "stops");
		Objects.requireNonNull(edges, "edges");
		Set<Long> seen = new TreeSet<>();
		Set<Long> reached = new TreeSet<>();
		Deque<Long> next = new ArrayDeque<>();
		seen.add(top);
		next.add(top);
		while (!next.isEmpty()) {
			for (long target : edges.getOrDefault(next.remove(), Set.of())) {
				if (!seen.add(target)) {
					continue;
				}
				if (stops.contains(target)) {
					reached.add(target);
				}
				else {
					next.add(target);
				}
			}
		}
		return Collections.unmodifiableSet(reached);
	}

	private static Set<Long> reachable(long start, Map<Long, Set<Long>> later) {
		Set<Long> seen = new TreeSet<>();
		Deque<Long> next = new ArrayDeque<>();
		seen.add(start);
		next.add(start);
		while (!next.isEmpty()) {
			for (long target : later.getOrDefault(next.remove(), Set.of())) {
				if (seen.add(target)) {
					next.add(target);
				}
			}
		}
		seen.remove(start);
		return Set.copyOf(seen);
	}

}
