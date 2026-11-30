package net.yozmnews.storyline;

import java.util.Objects;
import java.util.Set;

/**
 * 스토리라인 하나의 포함 나무 꼭대기와 그 꼭대기의 한 걸음 고리 · docs/specs/storyline.md §3 · storyline-R145.
 *
 * @param top 포함 나무의 꼭대기 — 합쳐진 스토리라인이면 남는 스토리라인의 꼭대기
 * @param next 그 꼭대기에서 이어짐으로 바로 뒤에 오는 꼭대기 — 이어짐의 두 끝을 꼭대기로 올린 것이고 자기 꼭대기는 없다
 * @param descendants 그 꼭대기 나무의 하위 스토리라인 수 — 꼭대기 자신은 세지 않는다
 */
public record TopLinks(StorylineId top, Set<StorylineId> next, int descendants) {

	/**
	 * @throws IllegalArgumentException 뒤 꼭대기에 자기 꼭대기가 있거나 하위 수가 0 보다 작을 때
	 */
	public TopLinks {
		Objects.requireNonNull(top, "top");
		next = Set.copyOf(Objects.requireNonNull(next, "next"));
		if (next.contains(top)) {
			throw new IllegalArgumentException("뒤 꼭대기에 자기 꼭대기가 없다: " + top);
		}
		if (descendants < 0) {
			throw new IllegalArgumentException("하위 수는 0 이상이다: " + descendants);
		}
	}

}
