package net.yozmnews.storyline;

import java.util.Objects;
import java.util.Set;

/**
 * 스토리라인 하나의 포함 나무 꼭대기와, 그 꼭대기에서 꼭대기 사이 이어짐을 앞 · 뒤로 따라 처음 닿는 멈출 꼭대기 · docs/specs/storyline.md §3 ·
 * storyline-R146.
 *
 * @param top 포함 나무의 꼭대기 — 합쳐진 스토리라인이면 남는 스토리라인의 꼭대기
 * @param previous 앞으로 따라 처음 닿는 멈출 꼭대기 — 자기 꼭대기는 없다
 * @param next 뒤로 따라 처음 닿는 멈출 꼭대기 — 자기 꼭대기는 없다. 올린 고리는 순환할 수 있어 {@code previous} 와 겹칠 수 있다
 */
public record NearTops(StorylineId top, Set<StorylineId> previous, Set<StorylineId> next) {

	/**
	 * @throws IllegalArgumentException 앞 · 뒤 꼭대기에 자기 꼭대기가 있을 때
	 */
	public NearTops {
		Objects.requireNonNull(top, "top");
		previous = Set.copyOf(Objects.requireNonNull(previous, "previous"));
		next = Set.copyOf(Objects.requireNonNull(next, "next"));
		if (previous.contains(top) || next.contains(top)) {
			throw new IllegalArgumentException("앞 · 뒤 꼭대기에 자기 꼭대기가 없다: " + top);
		}
	}

}
