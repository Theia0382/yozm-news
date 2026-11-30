package net.yozmnews.user.application;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * 다른 모듈의 조회를 한 번에 묻는 상한씩 나누는 도우미 — 같은 값은 한 번만 남기고 받은 순서대로 나눈다. 상한은 그 조회가 선언한 상수다.
 */
final class Chunks {

	private Chunks() {
	}

	static <T> List<List<T>> of(Collection<T> values, int size) {
		List<T> distinct = values.stream().distinct().toList();
		List<List<T>> chunks = new ArrayList<>();
		for (int from = 0; from < distinct.size(); from += size) {
			chunks.add(distinct.subList(from, Math.min(distinct.size(), from + size)));
		}
		return chunks;
	}

}
