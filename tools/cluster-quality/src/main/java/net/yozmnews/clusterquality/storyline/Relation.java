package net.yozmnews.clusterquality.storyline;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import net.yozmnews.clusterquality.common.CodePoints;

/**
 * 두 스토리라인의 관계 하나.
 *
 * @param source 앞 표지
 * @param target 뒤 표지
 * @param kind 종류
 */
public record Relation(String source, String target, Kind kind) {

	/** 관계의 종류. */
	public enum Kind {
		/** source 가 target 을 포함한다 — target 의 구성 사건은 source 에도 든다. */
		CONTAINS,
		/** target 이 source 에 이어진다. */
		FOLLOWS
	}

	/**
	 * 종류 이름의 종류.
	 *
	 * @param name 읽은 값
	 * @return 종류 — 모르는 이름이거나 문자열이 아니면 {@code null}
	 */
	public static Kind kindOf(Object name) {
		if (name instanceof String text) {
			for (Kind kind : Kind.values()) {
				if (kind.name().equals(text)) {
					return kind;
				}
			}
		}
		return null;
	}

	/**
	 * 표지 → CONTAINS 의 상위 표지. 상위가 여럿일 수 있다.
	 *
	 * @param relations 관계들
	 * @return 하위 → 상위들
	 */
	public static Map<String, Set<String>> parents(Collection<Relation> relations) {
		Map<String, Set<String>> parents = new HashMap<>();
		for (Relation relation : relations) {
			if (relation.kind() == Kind.CONTAINS) {
				parents.computeIfAbsent(relation.target(), key -> new HashSet<>()).add(relation.source());
			}
		}
		return parents;
	}

	/**
	 * 표지들과, 상위를 거슬러 오른 표지 전부(위로 닫힘) — 정답 · 시스템이 함께 쓰는 정본. 상위가 돌아 제자리로 와도 멈춘다.
	 *
	 * @param labels 적은 표지들
	 * @param parents 하위 → 상위들
	 * @return 닫힌 표지 집합
	 */
	public static Set<String> closeUpward(Collection<String> labels, Map<String, Set<String>> parents) {
		Set<String> result = new HashSet<>();
		Deque<String> pending = new ArrayDeque<>(labels);
		while (!pending.isEmpty()) {
			String label = pending.pop();
			if (result.add(label)) {
				pending.addAll(parents.getOrDefault(label, Set.of()));
			}
		}
		return Set.copyOf(result);
	}

	/**
	 * CONTAINS 가 도는 길(처음 표지로 끝난다) — 표지 순으로 찾는다.
	 *
	 * @param relations 관계들
	 * @return 도는 길 — 없으면 빈 목록
	 */
	public static List<String> cycle(Collection<Relation> relations) {
		Map<String, List<String>> children = new TreeMap<>(CodePoints.ORDER);
		relations.stream()
			.filter(relation -> relation.kind() == Kind.CONTAINS)
			.sorted((left, right) -> {
				int bySource = CodePoints.compare(left.source(), right.source());
				return bySource != 0 ? bySource : CodePoints.compare(left.target(), right.target());
			})
			.forEach(relation -> children.computeIfAbsent(relation.source(), key -> new ArrayList<>()).add(relation.target()));
		Set<String> done = new HashSet<>();
		for (String start : children.keySet()) {
			List<String> found = visit(start, new LinkedHashSet<>(), new ArrayList<>(), children, done);
			if (!found.isEmpty()) {
				return found;
			}
		}
		return List.of();
	}

	private static List<String> visit(String storyline, Set<String> onPath, List<String> path,
		Map<String, List<String>> children, Set<String> done) {
		if (onPath.contains(storyline)) {
			List<String> loop = new ArrayList<>(path.subList(path.indexOf(storyline), path.size()));
			loop.add(storyline);
			return loop;
		}
		if (done.contains(storyline)) {
			return List.of();
		}
		onPath.add(storyline);
		path.add(storyline);
		for (String child : children.getOrDefault(storyline, List.of())) {
			List<String> found = visit(child, onPath, path, children, done);
			if (!found.isEmpty()) {
				return found;
			}
		}
		onPath.remove(storyline);
		path.removeLast();
		done.add(storyline);
		return List.of();
	}
}
